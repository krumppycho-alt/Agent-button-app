package com.krumppy.agentbutton

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Bundle
import android.text.InputType
import android.widget.CheckBox
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView

class EditButtonActivity : Activity() {

    private var original: PromptButton? = null
    private var pkg: String = PromptButton.PKG_CLAUDE

    private lateinit var labelField: EditText
    private lateinit var promptField: EditText
    private lateinit var appButton: android.widget.Button
    private lateinit var autoSend: CheckBox
    private lateinit var modeGroup: RadioGroup
    private lateinit var iconGroup: RadioGroup
    private lateinit var sendHints: EditText
    private lateinit var inputHint: EditText
    private lateinit var linkField: EditText
    private lateinit var groupBox: CheckBox
    private val memberBoxes = mutableListOf<Pair<String, CheckBox>>()
    /** 전체 호출 버튼일 때 숨기는 칸들 */
    private val singleOnly = mutableListOf<android.view.View>()
    private lateinit var memberSection: android.widget.LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        original = ButtonStore.get(this, intent.getStringExtra(EXTRA_ID))
        title = if (original == null) "버튼 추가" else "버튼 수정"
        original?.let { pkg = it.packageName }

        val col = Ui.column(this)
        col.addView(Ui.header(this, title.toString()))

        col.addView(Ui.text(this, "위젯에 보일 이름", bold = true))
        labelField = Ui.field(EditText(this)).apply { setSingleLine(); hint = "예: 지" }
        col.addView(labelField)

        groupBox = CheckBox(this).apply {
            text = "전체 호출 버튼 (아래 버튼들에 같은 프롬프트를 차례로 보내기)"
            setOnCheckedChangeListener { _, _ -> applyGroupVisibility() }
        }
        col.addView(groupBox)
        memberSection = Ui.column(this, 0)
        memberSection.addView(Ui.text(this, "보낼 대상 (아무것도 안 고르면 모든 버튼)", bold = true))
        ButtonStore.all(this).filter { !it.group && it.id != original?.id }.forEach { m ->
            val box = CheckBox(this).apply { text = "${m.label}  (${Ui.appLabel(context, m.packageName)})" }
            memberBoxes.add(m.id to box)
            memberSection.addView(box)
        }
        memberSection.addView(
            Ui.text(this, "앱을 하나씩 열어야 해서 위 순서대로 보내요. 한 명이 끝나면 다음으로 넘어가고, 결과는 진단 기록에 남아요.", 12f)
        )
        col.addView(memberSection)

        val appTitle = Ui.text(this, "보낼 앱", bold = true)
        col.addView(appTitle)
        appButton = Ui.button(this, "", Ui.NEUTRAL) { pickApp() }
        col.addView(appButton)
        singleOnly += listOf(appTitle, appButton)

        val singleStart = col.childCount
        col.addView(Ui.text(this, "열 링크 (선택)", bold = true))
        linkField = Ui.field(EditText(this)).apply {
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            hint = "예: https://chatgpt.com/g/g-... (GPT 링크)"
        }
        col.addView(linkField)
        col.addView(
            Ui.text(
                this,
                "비우면 앱만 열어요. ChatGPT의 GPT(예: DOTS) 링크나 특정 대화 링크를 넣으면 그 화면으로 바로 가서 입력해요.",
                12f
            )
        )
        for (i in singleStart until col.childCount) singleOnly += col.getChildAt(i)

        col.addView(Ui.text(this, "프롬프트", bold = true))
        promptField = Ui.field(EditText(this)).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
            hint = "예: 허브 확인해"
        }
        col.addView(promptField)

        autoSend = CheckBox(this).apply { text = "입력 후 보내기 버튼까지 자동으로 누르기" }
        col.addView(autoSend)
        singleOnly += autoSend

        col.addView(Ui.text(this, "상징 아이콘", bold = true))
        iconGroup = RadioGroup(this)
        AgentIcon.values().forEachIndexed { i, ic ->
            iconGroup.addView(RadioButton(this).apply {
                id = 3000 + i
                text = ic.title
                Ui.iconRes(ic)?.let { res ->
                    val d = getDrawable(res)!!.mutate()
                    val size = Ui.dp(context, 28)
                    d.setBounds(0, 0, size, size)
                    setCompoundDrawablesRelative(null, null, d, null)
                    compoundDrawablePadding = Ui.dp(context, 8)
                }
            })
        }
        col.addView(iconGroup)

        val modeStart = col.childCount
        col.addView(Ui.text(this, "넣는 방식", bold = true))
        modeGroup = RadioGroup(this)
        FillMode.values().forEachIndexed { i, m ->
            modeGroup.addView(RadioButton(this).apply { id = 1000 + i; text = m.title })
        }
        col.addView(modeGroup)
        col.addView(
            Ui.text(
                this,
                "자동 입력: 앱을 열고 지금 보던 대화 입력창에 넣어요 (추천).\n" +
                    "공유로 넣기: 안드로이드 공유로 넣어요. 앱에 따라 새 대화로 열릴 수 있어요.\n" +
                    "복사만 하고 열기: 접근성 권한 없이 쓰는 방법이에요.",
                12f
            )
        )

        col.addView(Ui.text(this, "고급: 보내기 버튼 단서 (쉼표로 구분)", bold = true))
        sendHints = Ui.field(EditText(this)).apply { setSingleLine() }
        col.addView(sendHints)
        col.addView(Ui.text(this, "고급: 입력창 단서 (비우면 화면 맨 아래 입력창)", bold = true))
        inputHint = Ui.field(EditText(this)).apply { setSingleLine(); hint = "예: composer, 메시지" }
        col.addView(inputHint)
        for (i in modeStart until col.childCount) singleOnly += col.getChildAt(i)

        val row = Ui.row(this)
        row.addView(Ui.button(this, "저장", Ui.BLUE) { save() }, Ui.weight1())
        if (original != null) {
            row.addView(Ui.button(this, "삭제", Ui.PINK) { confirmDelete() }, Ui.weight1())
        }
        col.addView(row)
        if (original != null) {
            col.addView(Ui.button(this, "홈 화면에 아이콘 바로가기 추가", Ui.NEUTRAL) { pinShortcut() })
        }

        val b = original ?: PromptButton(label = "", packageName = pkg, prompt = "")
        labelField.setText(b.label)
        promptField.setText(b.prompt)
        autoSend.isChecked = b.autoSend
        modeGroup.check(1000 + b.mode.ordinal)
        iconGroup.check(3000 + b.icon.ordinal)
        sendHints.setText(b.sendHints)
        inputHint.setText(b.inputHint)
        linkField.setText(b.link)
        groupBox.isChecked = b.group
        memberBoxes.forEach { (id, box) -> box.isChecked = id in b.members }
        if (original == null) groupBox.isChecked = intent.getBooleanExtra(EXTRA_GROUP, false)
        updateAppButton()
        applyGroupVisibility()

        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(col) })
    }

    private fun applyGroupVisibility() {
        val g = groupBox.isChecked
        singleOnly.forEach { it.visibility = if (g) android.view.View.GONE else android.view.View.VISIBLE }
        memberSection.visibility = if (g) android.view.View.VISIBLE else android.view.View.GONE
        if (g && promptField.text.isNullOrBlank()) promptField.setText(ButtonStore.GROUP_PROMPT)
    }

    private fun updateAppButton() {
        appButton.text = "${Ui.appLabel(this, pkg)}  (바꾸기)"
    }

    private fun pickApp() {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .sortedWith(compareBy<Pair<String, String>> {
                when (it.first) {
                    PromptButton.PKG_CHATGPT, PromptButton.PKG_CLAUDE -> 0
                    else -> 1
                }
            }.thenBy { it.second.lowercase() })
        val names = apps.map { "${it.second}\n${it.first}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("보낼 앱 고르기")
            .setItems(names) { _, which ->
                pkg = apps[which].first
                updateAppButton()
            }
            .show()
    }

    private fun current(): PromptButton {
        val modeIndex = (modeGroup.checkedRadioButtonId - 1000).coerceIn(0, FillMode.values().size - 1)
        return PromptButton(
            id = original?.id ?: java.util.UUID.randomUUID().toString(),
            label = labelField.text.toString().trim(),
            packageName = pkg,
            prompt = promptField.text.toString(),
            autoSend = autoSend.isChecked,
            mode = FillMode.values()[modeIndex],
            icon = AgentIcon.values()[(iconGroup.checkedRadioButtonId - 3000).coerceIn(0, AgentIcon.values().size - 1)],
            sendHints = sendHints.text.toString().ifBlank { PromptButton.DEFAULT_SEND_HINTS },
            inputHint = inputHint.text.toString().trim(),
            link = linkField.text.toString().trim(),
            group = groupBox.isChecked,
            members = if (groupBox.isChecked) memberBoxes.filter { it.second.isChecked }.map { it.first } else emptyList(),
        ).let { if (it.group) it.copy(packageName = "", icon = if (it.icon == AgentIcon.NONE) AgentIcon.HUB else it.icon) else it }
    }

    private fun save() {
        val b = current()
        if (b.label.isBlank() || b.prompt.isBlank()) {
            Trigger.toast(this, "이름과 프롬프트를 채워 주세요")
            return
        }
        ButtonStore.upsert(this, b)
        Widgets.refreshAll(this)
        finish()
    }

    private fun confirmDelete() {
        val b = original ?: return
        AlertDialog.Builder(this)
            .setMessage("'${b.label}' 버튼을 지울까요?")
            .setPositiveButton("지우기") { _, _ ->
                ButtonStore.delete(this, b.id)
                Widgets.refreshAll(this)
                finish()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun pinShortcut() {
        val b = original ?: return
        val sm = getSystemService(ShortcutManager::class.java)
        if (sm == null || !sm.isRequestPinShortcutSupported) {
            Trigger.toast(this, "이 홈 화면은 바로가기 추가를 지원하지 않아요")
            return
        }
        val intent = Intent(this, TriggerActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(TriggerActivity.EXTRA_BUTTON_ID, b.id)
        }
        val info = ShortcutInfo.Builder(this, "btn_${b.id}")
            .setShortLabel(b.label)
            .setIcon(Icon.createWithResource(this, Ui.iconRes(b.icon) ?: R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        sm.requestPinShortcut(info, null)
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_GROUP = "group"
    }
}
