package com.krumppy.agentbutton

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 프롬프트를 대상 앱에 넣는 방식 */
enum class FillMode(val title: String) {
    /** 앱을 열고 접근성 서비스가 입력창에 직접 입력 (지금 보던 대화에 그대로 들어감) */
    TYPE("자동 입력"),
    /** 안드로이드 공유(텍스트 보내기)로 넣기 (앱에 따라 새 대화로 열릴 수 있음) */
    SHARE("공유로 넣기"),
    /** 클립보드에 복사하고 앱만 열기 */
    CLIPBOARD("복사만 하고 열기");
}

/** 버튼 상징 (Soft Signal): 색과 모양으로 구분. 피아는 모양만 추가했고 보낼 앱은 버튼 설정을 따른다 */
enum class AgentIcon(val title: String) {
    KEN("켄 (파랑 십자)"),
    JI("지 (분홍 겹원)"),
    PIA("피아 (보라 별)"),
    HUB("허브 (초록 격자)"),
    NONE("없음");

    companion object {
        fun guess(label: String, pkg: String): AgentIcon = when {
            label.contains("켄") || pkg == PromptButton.PKG_CHATGPT -> KEN
            label.contains("피아") -> PIA
            label.contains("허브") -> HUB
            label.contains("지") || pkg == PromptButton.PKG_CLAUDE -> JI
            else -> NONE
        }
    }
}

data class PromptButton(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val packageName: String,
    val prompt: String,
    val autoSend: Boolean = true,
    val mode: FillMode = FillMode.TYPE,
    /** 보내기 버튼을 찾을 때 쓰는 단서들 (쉼표로 구분, 설명/텍스트/뷰 id에 포함되면 후보) */
    val sendHints: String = DEFAULT_SEND_HINTS,
    /** 입력창이 여러 개일 때 고를 단서 (비우면 화면 맨 아래 입력창) */
    val inputHint: String = "",
    /** 선택: 앱 대신 이 링크로 연다 (예: ChatGPT의 GPT 링크 chatgpt.com/g/... 나 대화 링크) */
    val link: String = "",
    val icon: AgentIcon = AgentIcon.guess(label, packageName),
    /** 전체 호출 버튼이면 true: 앱을 직접 열지 않고 다른 버튼들에 이 프롬프트를 차례로 보낸다 */
    val group: Boolean = false,
    /** 전체 호출 대상 버튼 id. 비우면 전체 호출이 아닌 모든 버튼 (목록 순서대로) */
    val members: List<String> = emptyList(),
) {
    fun sendHintList(): List<String> =
        sendHints.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("packageName", packageName)
        put("prompt", prompt)
        put("autoSend", autoSend)
        put("mode", mode.name)
        put("sendHints", sendHints)
        put("inputHint", inputHint)
        put("link", link)
        put("icon", icon.name)
        put("group", group)
        put("members", JSONArray(members))
    }

    companion object {
        const val DEFAULT_SEND_HINTS = "send,보내기,전송,submit"
        const val PKG_CHATGPT = "com.openai.chatgpt"
        const val PKG_CLAUDE = "com.anthropic.claude"

        fun fromJson(o: JSONObject): PromptButton = PromptButton(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            label = o.optString("label"),
            packageName = o.optString("packageName"),
            prompt = o.optString("prompt"),
            autoSend = o.optBoolean("autoSend", true),
            mode = runCatching { FillMode.valueOf(o.optString("mode")) }.getOrDefault(FillMode.TYPE),
            sendHints = o.optString("sendHints", DEFAULT_SEND_HINTS),
            inputHint = o.optString("inputHint", ""),
            link = o.optString("link", ""),
            icon = runCatching { AgentIcon.valueOf(o.optString("icon")) }
                .getOrElse { AgentIcon.guess(o.optString("label"), o.optString("packageName")) },
            group = o.optBoolean("group", false),
            members = o.optJSONArray("members")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
        )
    }
}

object ButtonStore {
    private const val PREFS = "buttons"
    private const val KEY = "list"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val KEY_GROUP_SEEDED = "group_seeded"
    const val GROUP_PROMPT = "허브 확인하고 지금 진행 상황을 3줄로 보고해줘"

    fun groupDefault() = PromptButton(
        id = "all", label = "전체 호출", packageName = "", prompt = GROUP_PROMPT,
        icon = AgentIcon.HUB, group = true,
    )

    fun defaults(): List<PromptButton> = listOf(
        PromptButton(id = "ken", label = "켄", packageName = PromptButton.PKG_CHATGPT, prompt = "허브 확인해"),
        PromptButton(id = "ji", label = "지", packageName = PromptButton.PKG_CLAUDE, prompt = "허브 확인해"),
        groupDefault(),
    )

    fun all(ctx: Context): List<PromptButton> {
        val raw = prefs(ctx).getString(KEY, null)
        if (raw == null) {
            prefs(ctx).edit().putBoolean(KEY_GROUP_SEEDED, true).apply()
            return defaults().also { saveAll(ctx, it) }
        }
        val list = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { PromptButton.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        // 이전 버전 사용자에게도 전체 호출 버튼을 한 번만 넣어 준다 (지우면 다시 안 생김)
        if (!prefs(ctx).getBoolean(KEY_GROUP_SEEDED, false)) {
            prefs(ctx).edit().putBoolean(KEY_GROUP_SEEDED, true).apply()
            if (list.none { it.group }) return (list + groupDefault()).also { saveAll(ctx, it) }
        }
        return list
    }

    /** 전체 호출 버튼이 실제로 보낼 버튼들 (전체 호출 버튼끼리는 제외) */
    fun membersOf(ctx: Context, g: PromptButton): List<PromptButton> {
        val singles = all(ctx).filter { !it.group }
        return if (g.members.isEmpty()) singles
        else singles.filter { it.id in g.members }
    }

    fun get(ctx: Context, id: String?): PromptButton? =
        if (id == null) null else all(ctx).firstOrNull { it.id == id }

    fun saveAll(ctx: Context, list: List<PromptButton>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    fun upsert(ctx: Context, b: PromptButton) {
        val list = all(ctx).toMutableList()
        val i = list.indexOfFirst { it.id == b.id }
        if (i >= 0) list[i] = b else list.add(b)
        saveAll(ctx, list)
    }

    fun delete(ctx: Context, id: String) = saveAll(ctx, all(ctx).filterNot { it.id == id })

    fun move(ctx: Context, id: String, delta: Int) {
        val list = all(ctx).toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j < 0 || j >= list.size) return
        val t = list[i]; list[i] = list[j]; list[j] = t
        saveAll(ctx, list)
    }
}
