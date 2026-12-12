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
        )
    }
}

object ButtonStore {
    private const val PREFS = "buttons"
    private const val KEY = "list"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun defaults(): List<PromptButton> = listOf(
        PromptButton(id = "ken", label = "켄", packageName = PromptButton.PKG_CHATGPT, prompt = "허브 확인해"),
        PromptButton(id = "ji", label = "지", packageName = PromptButton.PKG_CLAUDE, prompt = "허브 확인해"),
    )

    fun all(ctx: Context): List<PromptButton> {
        val raw = prefs(ctx).getString(KEY, null) ?: return defaults().also { saveAll(ctx, it) }
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { PromptButton.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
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
