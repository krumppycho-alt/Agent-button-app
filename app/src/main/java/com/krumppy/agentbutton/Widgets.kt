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

object Widgets {
    private const val PREFS = "widgets"

    fun setButtonFor(ctx: Context, widgetId: Int, buttonId: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("w$widgetId", buttonId).apply()
    }

    fun buttonFor(ctx: Context, widgetId: Int): String? =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("w$widgetId", null)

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

    private fun openAppIntent(ctx: Context): PendingIntent =
        PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    fun updateSingle(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
        val views = RemoteViews(ctx.packageName, R.layout.widget_single)
        val b = ButtonStore.get(ctx, buttonFor(ctx, widgetId))
        if (b == null) {
            views.setTextViewText(R.id.label, "설정")
            views.setOnClickPendingIntent(R.id.root, openAppIntent(ctx))
        } else {
            views.setTextViewText(R.id.label, b.label)
            views.setOnClickPendingIntent(R.id.root, fireIntent(ctx, b.id, widgetId))
        }
        mgr.updateAppWidget(widgetId, views)
    }

    private val SLOTS = intArrayOf(R.id.slot0, R.id.slot1, R.id.slot2, R.id.slot3)

    fun updateBar(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
        val views = RemoteViews(ctx.packageName, R.layout.widget_bar)
        val list = ButtonStore.all(ctx).take(SLOTS.size)
        views.setViewVisibility(R.id.empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
        if (list.isEmpty()) views.setOnClickPendingIntent(R.id.root, openAppIntent(ctx))
        SLOTS.forEachIndexed { i, slot ->
            val b = list.getOrNull(i)
            if (b == null) {
                views.setViewVisibility(slot, View.GONE)
            } else {
                views.setViewVisibility(slot, View.VISIBLE)
                views.setTextViewText(slot, b.label)
                views.setOnClickPendingIntent(slot, fireIntent(ctx, b.id, 10_000 + widgetId * 10 + i))
            }
        }
        mgr.updateAppWidget(widgetId, views)
    }

    /** 버튼을 바꾸면 홈 화면 위젯도 다시 그린다 */
    fun refreshAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        mgr.getAppWidgetIds(ComponentName(ctx, SingleWidgetProvider::class.java))
            .forEach { updateSingle(ctx, mgr, it) }
        mgr.getAppWidgetIds(ComponentName(ctx, BarWidgetProvider::class.java))
            .forEach { updateBar(ctx, mgr, it) }
    }
}

class SingleWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { Widgets.updateSingle(ctx, mgr, it) }
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        ids.forEach { Widgets.forget(ctx, it) }
    }
}

class BarWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { Widgets.updateBar(ctx, mgr, it) }
    }
}
