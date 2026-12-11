package com.krumppy.agentbutton

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 위젯 버튼이 등록한 일(PendingJob)이 있을 때만 움직인다.
 * 대상 앱이 앞에 뜨면 입력창에 프롬프트를 넣고, 자동 보내기가 켜져 있으면 보내기 버튼을 누른다.
 */
class AgentAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var runningJobId: Long = -1L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        val job = PendingJobStore.get(this) ?: return
        if (pkg != job.packageName) return
        start(job, 700)
    }

    /** 위젯을 누른 쪽에서 직접 깨운다 (이벤트가 늦게 오거나 안 오는 경우 대비) */
    private fun startFromKick() {
        val job = PendingJobStore.get(this) ?: return
        start(job, 1200)
    }

    private fun start(job: PendingJob, delayMs: Long) {
        if (runningJobId == job.id) return
        runningJobId = job.id
        handler.postDelayed({ typeStep(job, 0) }, delayMs)
    }

    private fun isCurrent(job: PendingJob) = PendingJobStore.get(this)?.id == job.id

    private fun rootFor(pkg: String): AccessibilityNodeInfo? {
        rootInActiveWindow?.let { if (it.packageName?.toString() == pkg) return it }
        for (w in windows) {
            val r = w.root ?: continue
            if (r.packageName?.toString() == pkg) return r
        }
        return null
    }

    private fun typeStep(job: PendingJob, attempt: Int) {
        if (!isCurrent(job)) return
        val root = rootFor(job.packageName)
        val input = root?.let { NodeFinder.findInput(it, job.inputHint) }

        if (!job.needsTyping) {
            // 공유로 이미 글이 들어간 경우: 보내기만
            handler.postDelayed({ sendStep(job, 0) }, 500)
            return
        }

        if (input == null) {
            if (attempt < 16) {
                handler.postDelayed({ typeStep(job, attempt + 1) }, 500)
            } else {
                fail(job, root, "입력창을 못 찾았어요. 프롬프트는 복사돼 있으니 붙여넣어 주세요")
            }
            return
        }

        input.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        input.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, job.prompt)
        }
        var ok = input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) ok = input.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        if (!ok) {
            fail(job, root, "글자를 넣지 못했어요. 붙여넣고 보내 주세요")
            return
        }

        if (!job.autoSend) {
            done(job, "입력했어요. 보내기만 누르세요")
            return
        }
        handler.postDelayed({ sendStep(job, 0) }, 600)
    }

    private fun sendStep(job: PendingJob, attempt: Int) {
        if (!isCurrent(job)) return
        val root = rootFor(job.packageName)
        val input = root?.let { NodeFinder.findInput(it, job.inputHint) }
        val btn = root?.let { NodeFinder.findSend(it, job.sendHints, input) }

        if (btn == null || !NodeFinder.clickUp(btn)) {
            if (attempt < 10) {
                handler.postDelayed({ sendStep(job, attempt + 1) }, 400)
            } else {
                fail(job, root, "보내기 버튼을 못 찾았어요. 직접 눌러 주세요 (설정 > 실패 기록 참고)")
            }
            return
        }
        done(job, null)
    }

    private fun done(job: PendingJob, msg: String?) {
        if (isCurrent(job)) PendingJobStore.clear(this)
        msg?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
    }

    private fun fail(job: PendingJob, root: AccessibilityNodeInfo?, msg: String) {
        val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.KOREA).format(Date())
        val summary = root?.let { NodeFinder.clickableSummary(it) } ?: "(대상 앱 화면을 읽지 못함)"
        PendingJobStore.saveFailureLog(
            this,
            "[$time] ${job.packageName}\n$msg\n\n화면에서 찾은 것들:\n$summary"
        )
        done(job, msg)
    }

    companion object {
        @Volatile
        private var instance: AgentAccessibilityService? = null

        fun kick() {
            val s = instance ?: return
            s.handler.post { s.startFromKick() }
        }
    }
}
