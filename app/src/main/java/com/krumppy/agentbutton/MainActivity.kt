package com.krumppy.agentbutton

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

class MainActivity : Activity() {

    private lateinit var list: LinearLayout
    private lateinit var status: android.widget.TextView
    private lateinit var a11yButton: android.widget.Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.app_name)

        val col = Ui.column(this)
        status = Ui.text(this, "", 15f, bold = true)
        col.addView(status)
        a11yButton = Ui.button(this, "접근성 설정 열기 (자동 입력 켜기)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        col.addView(a11yButton)

        col.addView(Ui.text(this, "버튼", 18f, bold = true).apply { setPadding(0, Ui.dp(context, 16), 0, 0) })
        list = Ui.column(this, 0)
        col.addView(list)
        col.addView(Ui.button(this, "+ 버튼 추가") {
            startActivity(Intent(this, EditButtonActivity::class.java))
        })

        col.addView(
            Ui.text(
                this,
                "홈 화면 빈 곳을 길게 눌러 위젯 > '에이전트 버튼'에서 1개짜리 또는 줄(최대 4개) 위젯을 고르세요. " +
                    "줄 위젯은 위 목록의 순서대로 앞 4개를 보여 줘요.",
                13f
            ).apply { setPadding(0, Ui.dp(context, 16), 0, 0) }
        )
        col.addView(Ui.button(this, "실패 기록 보기") { showFailureLog() })

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val on = Trigger.isServiceEnabled(this)
        status.text = if (on) "자동 입력: 켜짐" else "자동 입력: 꺼짐 (지금은 복사 후 앱 열기만 해요)"
        a11yButton.visibility = if (on) View.GONE else View.VISIBLE

        list.removeAllViews()
        val buttons = ButtonStore.all(this)
        if (buttons.isEmpty()) list.addView(Ui.text(this, "버튼이 없어요."))
        buttons.forEach { b ->
            val card = Ui.column(this, 8)
            card.addView(Ui.text(this, "${b.label}  →  ${Ui.appLabel(this, b.packageName)}", 16f, bold = true))
            val sendText = if (b.autoSend) "자동 보내기" else "입력만"
            card.addView(Ui.text(this, "\"${b.prompt}\"  ·  ${b.mode.title}  ·  $sendText", 13f))
            val row = Ui.row(this)
            row.addView(Ui.button(this, "실행") { Trigger.fire(this, b) }, Ui.weight1())
            row.addView(Ui.button(this, "수정") {
                startActivity(Intent(this, EditButtonActivity::class.java).putExtra(EditButtonActivity.EXTRA_ID, b.id))
            }, Ui.weight1())
            row.addView(Ui.button(this, "▲") { ButtonStore.move(this, b.id, -1); changed() }, Ui.wrap())
            row.addView(Ui.button(this, "▼") { ButtonStore.move(this, b.id, 1); changed() }, Ui.wrap())
            card.addView(row)
            list.addView(card)
        }
    }

    private fun changed() {
        Widgets.refreshAll(this)
        render()
    }

    private fun showFailureLog() {
        val log = PendingJobStore.failureLog(this) ?: "아직 실패 기록이 없어요."
        AlertDialog.Builder(this)
            .setTitle("마지막 실패 기록")
            .setMessage(log + "\n\n여기 보이는 보내기 버튼의 단서(예: send message)를 버튼 수정 > '보내기 버튼 단서'에 넣으면 돼요.")
            .setPositiveButton("닫기", null)
            .setNeutralButton("복사") { _, _ -> Trigger.copyToClipboard(this, log) }
            .show()
    }
}
