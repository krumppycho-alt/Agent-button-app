package com.krumppy.agentbutton

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

/** 버튼 1개를 실행: 프롬프트 복사 → 할 일 등록 → 대상 앱(또는 링크) 열기 */
object Trigger {

    private var lastFireId: String? = null
    private var lastFireAt = 0L

    /** @return 접근성 서비스가 이어서 입력·전송할 일을 남겼으면 true */
    fun fire(ctx: Context, b: PromptButton, fromGroup: Boolean = false): Boolean {
        if (!fromGroup) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (b.id == lastFireId && now - lastFireAt < 4000) {
                DiagLog.add(ctx, "'${b.label}' 4초 안에 다시 눌려서 무시 (중복 전송 방지)")
                toast(ctx, "방금 보냈어요. 잠시 후 다시 눌러 주세요")
                return false
            }
            lastFireId = b.id
            lastFireAt = now
            if (b.group) {
                GroupRunner.start(ctx, b)
                return false
            }
            if (GroupRunner.isRunning(ctx)) {
                toast(ctx, "전체 호출이 진행 중이에요. 끝나면 다시 눌러 주세요")
                return false
            }
        }
        copyToClipboard(ctx, b.prompt)

        val serviceOn = isServiceEnabled(ctx)
        DiagLog.add(ctx, "▶ '${b.label}' 실행 · 자동 입력 ${if (serviceOn) "켜짐" else "꺼짐"} · ${b.mode.title}")

        var needsTyping = b.mode == FillMode.TYPE
        var launchIntent: Intent? = null
        var openedByLink = false

        if (b.mode == FillMode.SHARE) {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, b.prompt)
                setPackage(b.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (share.resolveActivity(ctx.packageManager) != null) {
                launchIntent = share
                DiagLog.add(ctx, "공유로 열기")
            } else {
                needsTyping = true
                DiagLog.add(ctx, "이 앱은 공유를 받지 않아 직접 입력으로 바꿈")
            }
        }

        val link = b.link.trim()
        if (launchIntent == null && link.isNotEmpty()) {
            val view = Intent(Intent.ACTION_VIEW, Uri.parse(link)).apply {
                setPackage(b.packageName) // 브라우저가 아니라 그 앱에서 열기
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (view.resolveActivity(ctx.packageManager) != null) {
                launchIntent = view
                openedByLink = true
                DiagLog.add(ctx, "링크로 열기: $link")
            } else {
                DiagLog.add(ctx, "이 앱이 링크를 받지 않아 앱만 열기")
                toast(ctx, "이 앱이 링크를 열지 못해서 앱만 열어요")
            }
        }

        if (launchIntent == null) {
            launchIntent = ctx.packageManager.getLaunchIntentForPackage(b.packageName)
                ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        if (launchIntent == null) {
            DiagLog.add(ctx, "앱을 찾을 수 없음: ${b.packageName}")
            toast(ctx, "앱을 찾을 수 없어요: ${b.packageName}")
            return false
        }

        val wantsService = b.mode != FillMode.CLIPBOARD && (needsTyping || b.autoSend)
        if (wantsService && serviceOn) {
            PendingJobStore.set(
                ctx,
                PendingJob(
                    id = System.nanoTime(),
                    packageName = b.packageName,
                    prompt = b.prompt,
                    needsTyping = needsTyping,
                    autoSend = b.autoSend,
                    sendHints = b.sendHintList(),
                    inputHint = b.inputHint,
                    createdAt = System.currentTimeMillis(),
                    openedByLink = openedByLink,
                )
            )
        } else {
            PendingJobStore.clear(ctx)
        }

        try {
            ctx.startActivity(launchIntent)
        } catch (e: ActivityNotFoundException) {
            PendingJobStore.clear(ctx)
            DiagLog.add(ctx, "앱을 열지 못함: ${e.message}")
            toast(ctx, "앱을 열지 못했어요")
            return false
        }

        when {
            wantsService && serviceOn -> {
                if (!AgentAccessibilityService.kick()) {
                    DiagLog.add(ctx, "접근성 서비스가 켜져 있지만 아직 연결 안 됨 (이벤트를 기다림)")
                }
            }
            b.mode == FillMode.CLIPBOARD -> toast(ctx, "프롬프트를 복사했어요. 붙여넣고 보내 주세요")
            !serviceOn -> toast(ctx, "자동 입력(접근성)이 꺼져 있어서 복사만 했어요. 앱에서 켜 주세요")
        }
        return wantsService && serviceOn
    }

    fun copyToClipboard(ctx: Context, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("prompt", text))
    }

    fun isServiceEnabled(ctx: Context): Boolean {
        val enabled = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val me = ComponentName(ctx, AgentAccessibilityService::class.java)
        return enabled.split(':').any {
            ComponentName.unflattenFromString(it) == me
        }
    }

    fun toast(ctx: Context, msg: String) {
        Toast.makeText(ctx.applicationContext, msg, Toast.LENGTH_LONG).show()
    }
}
