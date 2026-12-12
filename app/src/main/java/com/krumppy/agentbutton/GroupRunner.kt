package com.krumppy.agentbutton

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject

/**
 * 전체 호출: 폰에서는 앱을 하나씩 열어야 하므로 대상 버튼들에 차례로 보낸다.
 * 한 버튼이 끝나면(보냄/실패/시간 초과) 다음 버튼으로 넘어가고, 결과는 진단 기록에 남긴다.
 */
object GroupRunner {
    private const val PREFS = "group_run"
    private const val KEY = "run"
    /** 한 버튼이 이 시간 안에 끝나지 않으면 실패로 보고 다음으로 */
    private const val STEP_TIMEOUT_MS = 40_000L
    /** 다음 앱을 열기 전 잠깐 쉬는 시간 */
    private const val GAP_MS = 1_500L
    /** 이보다 오래된 진행 기록은 버린다 */
    private const val RUN_TTL_MS = 5 * 60_000L

    private val handler = Handler(Looper.getMainLooper())

    private data class Run(
        val runId: Long,
        val label: String,
        val prompt: String,
        val ids: List<String>,
        val index: Int,
        val results: List<String>,
        val startedAt: Long,
    ) {
        fun toJson() = JSONObject().apply {
            put("runId", runId); put("label", label); put("prompt", prompt)
            put("ids", JSONArray(ids)); put("index", index)
            put("results", JSONArray(results)); put("startedAt", startedAt)
        }
        companion object {
            fun fromJson(o: JSONObject): Run {
                val ids = o.getJSONArray("ids"); val res = o.getJSONArray("results")
                return Run(
                    o.getLong("runId"), o.getString("label"), o.getString("prompt"),
                    (0 until ids.length()).map { ids.getString(it) }, o.getInt("index"),
                    (0 until res.length()).map { res.getString(it) }, o.getLong("startedAt"),
                )
            }
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun load(ctx: Context): Run? {
        val raw = prefs(ctx).getString(KEY, null) ?: return null
        val run = runCatching { Run.fromJson(JSONObject(raw)) }.getOrNull()
        if (run == null || System.currentTimeMillis() - run.startedAt > RUN_TTL_MS) {
            clear(ctx); return null
        }
        return run
    }

    private fun save(ctx: Context, run: Run) {
        prefs(ctx).edit().putString(KEY, run.toJson().toString()).commit()
    }

    private fun clear(ctx: Context) {
        prefs(ctx).edit().remove(KEY).commit()
    }

    fun isRunning(ctx: Context): Boolean = load(ctx) != null

    fun start(ctx: Context, g: PromptButton) {
        val app = ctx.applicationContext
        if (load(app) != null) {
            Trigger.toast(app, "전체 호출이 아직 진행 중이에요. 끝나면 다시 눌러 주세요")
            return
        }
        val members = ButtonStore.membersOf(app, g)
        if (members.isEmpty()) {
            Trigger.toast(app, "전체 호출에 넣을 버튼이 없어요")
            return
        }
        if (!Trigger.isServiceEnabled(app)) {
            DiagLog.add(app, "전체 호출 중단: 자동 입력(접근성)이 꺼져 있음")
            Trigger.toast(app, "전체 호출은 자동 입력(접근성)을 켜야 써요")
            return
        }
        val run = Run(System.nanoTime(), g.label, g.prompt, members.map { it.id }, 0, emptyList(), System.currentTimeMillis())
        save(app, run)
        DiagLog.add(app, "▶▶ '${g.label}' 시작: ${members.joinToString(" → ") { it.label }}")
        Trigger.toast(app, "${members.size}명에게 차례로 보내요: ${members.joinToString(", ") { it.label }}")
        fireCurrent(app, run)
    }

    private fun fireCurrent(ctx: Context, run: Run) {
        val b = ButtonStore.get(ctx, run.ids.getOrNull(run.index))
        if (b == null || b.group) {
            advance(ctx, run, "${run.ids.getOrNull(run.index) ?: "?"}: 버튼 없음, 건너뜀", immediate = true)
            return
        }
        DiagLog.add(ctx, "전체 호출 ${run.index + 1}/${run.ids.size}: ${b.label}")
        val pending = Trigger.fire(ctx, b.copy(prompt = run.prompt), fromGroup = true)
        if (!pending) {
            // 자동 입력이 없는 버튼(복사만 하기 등)은 앱만 열고 바로 다음으로
            advance(ctx, run, "${b.label}: 앱만 열고 복사함 (자동 입력 안 함)", immediate = false)
            return
        }
        val index = run.index
        handler.postDelayed({
            val now = load(ctx)
            if (now != null && now.runId == run.runId && now.index == index) {
                PendingJobStore.clear(ctx)
                DiagLog.add(ctx, "${b.label}: 시간 초과, 다음으로")
                advance(ctx, now, "${b.label}: 시간 초과", immediate = true)
            }
        }, STEP_TIMEOUT_MS)
    }

    /** 접근성 서비스가 한 버튼을 끝냈을 때 부른다 */
    fun onJobFinished(ctx: Context, packageName: String, outcome: String) {
        val app = ctx.applicationContext
        val run = load(app) ?: return
        val b = ButtonStore.get(app, run.ids.getOrNull(run.index)) ?: return
        if (b.packageName != packageName) return
        advance(app, run, "${b.label}: $outcome", immediate = false)
    }

    private fun advance(ctx: Context, run: Run, result: String, immediate: Boolean) {
        val next = run.copy(index = run.index + 1, results = run.results + result)
        if (next.index >= next.ids.size) {
            clear(ctx)
            val ok = next.results.count { it.endsWith(": 보냄") }
            DiagLog.add(ctx, "■ '${run.label}' 끝 · 보냄 $ok / ${next.ids.size}\n  " + next.results.joinToString("\n  "))
            Trigger.toast(ctx, "전체 호출 끝: 보냄 $ok / ${next.ids.size} (자세한 건 진단 기록)")
            return
        }
        save(ctx, next)
        handler.postDelayed({
            val now = load(ctx)
            if (now != null && now.runId == next.runId && now.index == next.index) fireCurrent(ctx, now)
        }, if (immediate) 300 else GAP_MS)
    }
}
