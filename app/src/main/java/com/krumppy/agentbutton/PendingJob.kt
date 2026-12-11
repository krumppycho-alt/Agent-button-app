package com.krumppy.agentbutton

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 위젯을 누른 직후 접근성 서비스가 처리할 일 1건.
 * 오래된 일은 무시해서, 버튼을 누르지 않았을 때 서비스가 다른 앱에 손대지 않게 한다.
 */
data class PendingJob(
    val id: Long,
    val packageName: String,
    val prompt: String,
    val needsTyping: Boolean,
    val autoSend: Boolean,
    val sendHints: List<String>,
    val inputHint: String,
    val createdAt: Long,
    /** 링크로 열었으면 화면이 바뀔 때까지 조금 더 기다린다 */
    val openedByLink: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("packageName", packageName)
        put("prompt", prompt)
        put("needsTyping", needsTyping)
        put("autoSend", autoSend)
        put("sendHints", JSONArray(sendHints))
        put("inputHint", inputHint)
        put("createdAt", createdAt)
        put("openedByLink", openedByLink)
    }

    companion object {
        fun fromJson(o: JSONObject): PendingJob {
            val hints = o.optJSONArray("sendHints") ?: JSONArray()
            return PendingJob(
                id = o.getLong("id"),
                packageName = o.getString("packageName"),
                prompt = o.getString("prompt"),
                needsTyping = o.optBoolean("needsTyping", true),
                autoSend = o.optBoolean("autoSend", true),
                sendHints = (0 until hints.length()).map { hints.getString(it) },
                inputHint = o.optString("inputHint", ""),
                createdAt = o.getLong("createdAt"),
                openedByLink = o.optBoolean("openedByLink", false),
            )
        }
    }
}

object PendingJobStore {
    /** 이 시간이 지나면 일을 버린다 */
    const val TTL_MS = 30_000L
    private const val PREFS = "pending"
    private const val KEY = "job"
    private const val KEY_LOG = "last_failure"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun set(ctx: Context, job: PendingJob) {
        prefs(ctx).edit().putString(KEY, job.toJson().toString()).commit()
    }

    fun get(ctx: Context): PendingJob? {
        val raw = prefs(ctx).getString(KEY, null) ?: return null
        val job = runCatching { PendingJob.fromJson(JSONObject(raw)) }.getOrNull()
        if (job == null || System.currentTimeMillis() - job.createdAt > TTL_MS) {
            clear(ctx)
            return null
        }
        return job
    }

    fun clear(ctx: Context) {
        prefs(ctx).edit().remove(KEY).apply()
    }

    /** 실패했을 때 화면에서 본 버튼 단서들을 남겨 두면, 설정에서 단서를 고칠 때 참고할 수 있다 */
    fun saveFailureLog(ctx: Context, text: String) {
        prefs(ctx).edit().putString(KEY_LOG, text).apply()
    }

    fun failureLog(ctx: Context): String? = prefs(ctx).getString(KEY_LOG, null)
}
