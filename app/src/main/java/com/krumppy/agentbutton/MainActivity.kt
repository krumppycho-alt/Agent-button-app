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
    private lateinit var statusCard: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.app_name)

        val col = Ui.column(this)
        col.addView(Ui.header(this, getString(R.string.app_name)))
        statusCard = Ui.card(this)
        status = Ui.text(this, "", 15f, bold = true)
        statusCard.addView(status)
        a11yButton = Ui.button(this, "접근성 설정 열기 (자동 입력 켜기)", Ui.BLUE) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        statusCard.addView(a11yButton)
        col.addView(statusCard)

        col.addView(Ui.text(this, "내 버튼", 20f, bold = true).apply { setPadding(Ui.dp(context, 4), Ui.dp(context, 14), 0, 0) })
        list = Ui.column(this, 0)
        col.addView(list)
        col.addView(Ui.button(this, "+ 버튼 추가", Ui.NEUTRAL) {
            startActivity(Intent(this, EditButtonActivity::class.java))
        })
        col.addView(Ui.button(this, "+ 전체 호출 버튼 추가", Ui.NEUTRAL) {
            startActivity(Intent(this, EditButtonActivity::class.java).putExtra(EditButtonActivity.EXTRA_GROUP, true))
        })

        col.addView(
            Ui.text(
                this,
                "홈 화면 빈 곳을 길게 눌러 위젯 > '에이전트 버튼'을 놓고, 가로·세로와 버튼 1~4개를 고르세요. " +
                    "놓은 위젯은 길게 눌러 다시 설정하거나 크기를 바꿀 수 있어요.",
                13f
            ).apply { setPadding(0, Ui.dp(context, 16), 0, 0) }
        )
        col.addView(Ui.button(this, "진단 기록 보기", Ui.NEUTRAL) { showDiagnostics() })
        col.addView(Ui.button(this, "업데이트 확인", Ui.NEUTRAL) { Updater.check(this) })
        col.addView(Ui.text(this, "버전 " + Updater.currentVersion(this).second, 12f))

        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(col) })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val on = Trigger.isServiceEnabled(this)
        status.text = if (on) "자동 입력: 켜짐" else
            "자동 입력: 꺼짐 (지금은 복사 후 앱 열기만 해요)\n\n" +
                "아래 버튼 > 설치된 앱 > 에이전트 버튼 자동 입력 > 켜기.\n" +
                "회색으로 막혀 있으면: 설정 > 애플리케이션 > 에이전트 버튼 > 오른쪽 위 ⋮ > 제한된 설정 허용 후 다시 켜기.\n" +
                "앱을 새로 설치(업데이트)하면 꺼질 수 있으니 다시 확인해 주세요."
        a11yButton.visibility = if (on) View.GONE else View.VISIBLE
        (statusCard.background as? android.graphics.drawable.GradientDrawable)?.setColor(
            android.graphics.Color.parseColor(if (on) "#EAF7F2" else "#FFF6E8")
        )

        list.removeAllViews()
        val buttons = ButtonStore.all(this)
        if (buttons.isEmpty()) {
            list.addView(android.widget.ImageView(this).apply {
                setImageResource(R.drawable.empty_state)
                adjustViewBounds = true
                contentDescription = "버튼이 없어요"
            })
            list.addView(Ui.text(this, "아직 버튼이 없어요. 아래에서 추가해 주세요."))
        }
        buttons.forEachIndexed { i, b ->
            val tone = Ui.toneFor(b.icon, i)
            val card = Ui.card(this)
            val sendText = if (b.autoSend) "자동 보내기" else "입력만"
            val sub = if (b.group) "전체 호출 → " + ButtonStore.membersOf(this, b).joinToString(", ") { it.label }.ifBlank { "대상 없음" }
                else "${Ui.appLabel(this, b.packageName)} · ${b.mode.title} · $sendText"
            card.addView(Ui.agentChip(this, b, i, sub))
            card.addView(Ui.text(this, "\"${b.prompt}\"", 14f).apply { setPadding(Ui.dp(context, 4), Ui.dp(context, 8), 0, Ui.dp(context, 2)) })
            val row = Ui.row(this)
            row.addView(Ui.button(this, "실행", tone) { Trigger.fire(this, b) }, Ui.weight1())
            row.addView(Ui.button(this, "수정", Ui.NEUTRAL) {
                startActivity(Intent(this, EditButtonActivity::class.java).putExtra(EditButtonActivity.EXTRA_ID, b.id))
            }, Ui.weight1())
            row.addView(Ui.button(this, "▲", Ui.NEUTRAL) { ButtonStore.move(this, b.id, -1); changed() }, Ui.wrap())
            row.addView(Ui.button(this, "▼", Ui.NEUTRAL) { ButtonStore.move(this, b.id, 1); changed() }, Ui.wrap())
            card.addView(row)
            list.addView(card)
            Ui.enter(card)
        }
    }

    private fun changed() {
        Widgets.refreshAll(this)
        render()
    }

    private fun showDiagnostics() {
        val diag = DiagLog.read(this).ifBlank { "아직 기록이 없어요. 위젯이나 '실행'을 한 번 눌러 보세요." }
        val fail = PendingJobStore.failureLog(this)
        val all = buildString {
            append("자동 입력: ").append(if (Trigger.isServiceEnabled(this@MainActivity)) "켜짐" else "꺼짐").append("\n\n")
            append(diag)
            if (fail != null) append("\n\n--- 마지막 실패 때 화면 ---\n").append(fail)
        }
        AlertDialog.Builder(this)
            .setTitle("진단 기록")
            .setMessage(all)
            .setPositiveButton("닫기", null)
            .setNeutralButton("복사") { _, _ -> Trigger.copyToClipboard(this, all) }
            .setNegativeButton("지우기") { _, _ -> DiagLog.clear(this) }
            .show()
    }
}
