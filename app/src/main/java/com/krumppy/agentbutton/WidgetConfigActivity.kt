package com.krumppy.agentbutton

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.ScrollView

/** 1개짜리 위젯을 놓을 때 어떤 버튼을 연결할지 고르는 화면 */
class WidgetConfigActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        )
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish(); return
        }
        title = "위젯에 연결할 버튼"

        val col = Ui.column(this)
        val buttons = ButtonStore.all(this)
        if (buttons.isEmpty()) {
            col.addView(Ui.text(this, "먼저 앱에서 버튼을 추가해 주세요."))
        }
        buttons.forEach { b ->
            col.addView(Ui.button(this, "${b.label}  ·  \"${b.prompt}\"") {
                Widgets.setButtonFor(this, widgetId, b.id)
                Widgets.updateSingle(this, AppWidgetManager.getInstance(this), widgetId)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                finish()
            })
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(col) })
    }
}
