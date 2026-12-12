package com.krumppy.agentbutton

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView

/** 위젯을 놓거나 다시 설정할 때: 가로/세로, 넣을 버튼 1~4개(누른 순서대로) */
class WidgetConfigActivity : Activity() {

    private val picked = mutableListOf<String>()
    private val boxes = mutableMapOf<String, CheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        )
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish(); return
        }
        title = "위젯 설정"
        val old = Widgets.load(this, widgetId)

        val col = Ui.column(this)
        col.addView(Ui.header(this, title.toString()))
        col.addView(Ui.text(this, "방향", bold = true))
        val orient = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val h = RadioButton(this).apply { id = 2001; text = "가로" }
        val v = RadioButton(this).apply { id = 2002; text = "세로" }
        orient.addView(h); orient.addView(v)
        orient.check(if (old?.vertical == true) 2002 else 2001)
        col.addView(orient)

        col.addView(Ui.text(this, "넣을 버튼 (최대 ${Widgets.MAX_BUTTONS}개, 누른 순서대로 놓여요)", bold = true).apply {
            setPadding(0, Ui.dp(context, 12), 0, 0)
        })
        val buttons = ButtonStore.all(this)
        if (buttons.isEmpty()) col.addView(Ui.text(this, "먼저 앱에서 버튼을 추가해 주세요."))
        old?.buttonIds?.filter { id -> buttons.any { it.id == id } }?.let { picked.addAll(it.take(Widgets.MAX_BUTTONS)) }
        if (old == null && buttons.isNotEmpty()) picked.add(buttons.first().id)

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        buttons.forEach { b ->
            val cb = CheckBox(this)
            cb.setOnClickListener {
                if (cb.isChecked) {
                    if (picked.size >= Widgets.MAX_BUTTONS) {
                        cb.isChecked = false
                        Trigger.toast(this, "버튼은 ${Widgets.MAX_BUTTONS}개까지 넣을 수 있어요")
                    } else picked.add(b.id)
                } else picked.remove(b.id)
                renderLabels(buttons)
            }
            boxes[b.id] = cb
            list.addView(cb)
        }
        col.addView(list)
        renderLabels(buttons)

        col.addView(Ui.button(this, "위젯에 적용", Ui.BLUE) {
            if (picked.isEmpty()) {
                Trigger.toast(this, "버튼을 하나 이상 골라 주세요")
                return@button
            }
            Widgets.save(this, widgetId, WidgetConfig(orient.checkedRadioButtonId == 2002, picked.toList()))
            Widgets.update(this, AppWidgetManager.getInstance(this), widgetId)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        })
        col.addView(Ui.text(this, "놓은 뒤 위젯을 길게 눌러 크기를 바꾸거나, 다시 설정할 수 있어요.", 12f))

        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(col) })
    }

    private fun renderLabels(buttons: List<PromptButton>) {
        buttons.forEach { b ->
            val cb = boxes[b.id] ?: return@forEach
            val pos = picked.indexOf(b.id)
            cb.isChecked = pos >= 0
            cb.text = (if (pos >= 0) "${pos + 1}. " else "") + "${b.label}  ·  \"${b.prompt}\""
        }
    }
}
