package com.krumppy.agentbutton

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 자동 입력이 어디서 멈췄는지 보기 위한 짧은 기록 (최근 80줄, 폰 안에만 저장) */
object DiagLog {
    private const val PREFS = "diag"
    private const val KEY = "lines"
    private const val MAX = 80

    @Synchronized
    fun add(ctx: Context, line: String) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val time = SimpleDateFormat("HH:mm:ss", Locale.KOREA).format(Date())
        val lines = (p.getString(KEY, "") ?: "").split('\n').filter { it.isNotBlank() }.toMutableList()
        lines += "$time $line"
        while (lines.size > MAX) lines.removeAt(0)
        p.edit().putString(KEY, lines.joinToString("\n")).apply()
    }

    fun read(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
