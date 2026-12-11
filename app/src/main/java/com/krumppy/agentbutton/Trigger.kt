package com.krumppy.agentbutton

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

/** 버튼 1개를 실행: 프롬프트 복사 → 할 일 등록 → 대상 앱 열기 */
object Trigger {

    fun fire(ctx: Context, b: PromptButton) {
        copyToClipboard(ctx, b.prompt)

        val serviceOn = isServiceEnabled(ctx)
        var needsTyping = b.mode == FillMode.TYPE
        var launchIntent: Intent? = null

        if (b.mode == FillMode.SHARE) {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, b.prompt)
                setPackage(b.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (share.resolveActivity(ctx.packageManager) != null) {
                launchIntent = share
            } else {
                needsTyping = true // 공유를 받지 않는 앱이면 직접 입력으로 바꾼다
            }
        }

        if (launchIntent == null) {
            launchIntent = ctx.packageManager.getLaunchIntentForPackage(b.packageName)
                ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        if (launchIntent == null) {
            toast(ctx, "앱을 찾을 수 없어요: ${b.packageName}")
            return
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
                )
            )
        } else {
            PendingJobStore.clear(ctx)
        }

        try {
            ctx.startActivity(launchIntent)
        } catch (e: ActivityNotFoundException) {
            PendingJobStore.clear(ctx)
            toast(ctx, "앱을 열지 못했어요")
            return
        }

        when {
            wantsService && serviceOn -> AgentAccessibilityService.kick()
            b.mode == FillMode.CLIPBOARD || !serviceOn ->
                toast(ctx, "프롬프트를 복사했어요. 붙여넣고 보내 주세요")
        }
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
