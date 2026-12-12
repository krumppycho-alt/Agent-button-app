package com.krumppy.agentbutton

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import org.json.JSONArray
import org.json.JSONObject

/** 위젯 하나의 설정: 가로/세로와 넣을 버튼(최대 4개, 고른 순서대로) */
data class WidgetConfig(val vertical: Boolean, val buttonIds: List<String>)

object Widgets {
    private const val PREFS = "widgets"
    const val MAX_BUTTONS = 4

    fun save(ctx: Context, widgetId: Int, cfg: WidgetConfig) {
        val o = JSONObject().apply {
            put("vertical", cfg.vertical)
            put("ids", JSONArray(cfg.buttonIds.take(MAX_BUTTONS)))
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("w$widgetId", o.toString()).apply()
    }

    fun load(ctx: Context, widgetId: Int): WidgetConfig? {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("w$widgetId", null)
            ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val arr = o.getJSONArray("ids")
            WidgetConfig(o.optBoolean("vertical", false), (0 until arr.length()).map { arr.getString(it) })
        }.getOrElse {
            // 예전 버전(버튼 1개 위젯)은 버튼 id만 저장했다
            WidgetConfig(false, listOf(raw))
        }
    }

    fun forget(ctx: Context, widgetId: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("w$widgetId").apply()
    }

    fun fireIntent(ctx: Context, buttonId: String, requestCode: Int): PendingIntent {
        val i = Intent(ctx, TriggerActivity::class.java).apply {
            data = Uri.parse("agentbutton://fire/$buttonId")
            putExtra(TriggerActivity.EXTRA_BUTTON_ID, buttonId)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        }
        return PendingIntent.getActivity(
            ctx, requestCode, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun configIntent(ctx: Context, widgetId: Int): PendingIntent {
        val i = Intent(ctx, WidgetConfigActivity::class.java).apply {
            data = Uri.parse("agentbutton://config/$widgetId")
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(
            ctx, 50_000 + widgetId, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private val SLOTS = intArrayOf(R.id.slot0, R.id.slot1, R.id.slot2, R.id.slot3)
    private val ICONS = intArrayOf(R.id.icon0, R.id.icon1, R.id.icon2, R.id.icon3)
    private val LABELS = intArrayOf(R.id.label0, R.id.label1, R.id.label2, R.id.label3)

    fun update(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
        val cfg = load(ctx, widgetId)
        val views = RemoteViews(ctx.packageName, if (cfg?.vertical == true) R.layout.widget_v else R.layout.widget_h)
        val buttons = cfg?.buttonIds.orEmpty().mapNotNull { ButtonStore.get(ctx, it) }.take(MAX_BUTTONS)

        views.setViewVisibility(R.id.empty, if (buttons.isEmpty()) View.VISIBLE else View.GONE)
        if (buttons.isEmpty()) views.setOnClickPendingIntent(R.id.empty, configIntent(ctx, widgetId))
        SLOTS.forEachIndexed { i, slot ->
            val b = buttons.getOrNull(i)
            if (b == null) {
                views.setViewVisibility(slot, View.GONE)
            } else {
                val tone = Ui.toneFor(b.icon, i)
                views.setViewVisibility(slot, View.VISIBLE)
                views.setInt(slot, "setBackgroundResource", tone.pill)
                val res = Ui.iconRes(b.icon)
                if (res != null) {
                    views.setViewVisibility(ICONS[i], View.VISIBLE)
                    views.setImageViewResource(ICONS[i], res)
                } else {
                    views.setViewVisibility(ICONS[i], View.GONE)
                }
                views.setTextViewText(LABELS[i], b.label)
                views.setTextColor(LABELS[i], tone.ink)
                views.setContentDescription(slot, "${b.label}에게 ${b.prompt} 보내기")
                views.setOnClickPendingIntent(slot, fireIntent(ctx, b.id, widgetId * 10 + i))
            }
        }
        mgr.updateAppWidget(widgetId, views)
    }

    /** 버튼을 바꾸면 홈 화면 위젯도 다시 그린다 */
    fun refreshAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        mgr.getAppWidgetIds(ComponentName(ctx, SingleWidgetProvider::class.java))
            .forEach { update(ctx, mgr, it) }
    }
}

class SingleWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { Widgets.update(ctx, mgr, it) }
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        ids.forEach { Widgets.forget(ctx, it) }
    }
}
