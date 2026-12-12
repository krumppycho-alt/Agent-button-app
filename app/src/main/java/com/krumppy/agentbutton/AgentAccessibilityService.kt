package com.krumppy.agentbutton

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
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
        DiagLog.add(this, "접근성 서비스 연결됨")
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
        start(job, "앱 화면 감지")
    }

    private fun startFromKick() {
        val job = PendingJobStore.get(this) ?: return
        start(job, "버튼에서 시작")
    }

    private fun start(job: PendingJob, why: String) {
        if (runningJobId == job.id) return
        runningJobId = job.id
        DiagLog.add(this, "시작 ($why)")
        val delay = if (job.openedByLink) 2200L else 900L
        handler.postDelayed({ typeStep(job, 0) }, delay)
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
        if (!job.needsTyping) {
            handler.postDelayed({ sendStep(job, 0) }, 500)
            return
        }
        val input = root?.let { NodeFinder.findInput(it, job.inputHint) }
        if (input == null) {
            if (attempt == 0 || attempt % 6 == 5) {
                DiagLog.add(this, if (root == null) "대상 앱 화면을 아직 못 읽음 (${attempt + 1}번째)" else "입력창 없음 (${attempt + 1}번째)")
            }
            if (attempt < 24) {
                handler.postDelayed({ typeStep(job, attempt + 1) }, 500)
            } else {
                fail(job, root, "입력창을 못 찾았어요. 프롬프트는 복사돼 있으니 붙여넣어 주세요")
            }
            return
        }
        DiagLog.add(this, "입력창 찾음: ${NodeFinder.describe(input).take(60)}")

        input.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        if (!input.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            tap(NodeFinder.bounds(input))
        }
        // 키보드가 뜨고 입력창이 준비될 시간을 조금 준다
        handler.postDelayed({ fillStep(job) }, 350)
    }

    private fun fillStep(job: PendingJob) {
        if (!isCurrent(job)) return
        val root = rootFor(job.packageName)
        val input = root?.let { NodeFinder.findInput(it, job.inputHint) }
        if (input == null) {
            fail(job, root, "입력창이 사라졌어요. 붙여넣고 보내 주세요")
            return
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, job.prompt)
        }
        val setOk = input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        DiagLog.add(this, "글자 넣기(SET_TEXT): ${if (setOk) "성공 응답" else "거부"}")

        handler.postDelayed({ verifyStep(job, triedPaste = false) }, 300)
    }

    /** 실제로 글자가 들어갔는지 확인하고, 안 들어갔으면 붙여넣기로 한 번 더 */
    private fun verifyStep(job: PendingJob, triedPaste: Boolean) {
        if (!isCurrent(job)) return
        val root = rootFor(job.packageName)
        val input = root?.let { NodeFinder.findInput(it, job.inputHint) }
        input?.refresh()
        val now = input?.text?.toString() ?: ""
        val inserted = now.contains(job.prompt.trim().take(20))
        if (inserted) {
            DiagLog.add(this, "입력 확인됨")
            if (!job.autoSend) {
                done(job, "입력했어요. 보내기만 누르세요")
            } else {
                handler.postDelayed({ sendStep(job, 0) }, 500)
            }
            return
        }
        if (!triedPaste && input != null) {
            DiagLog.add(this, "입력창에 글자가 안 보임 (지금: '${now.take(30)}'), 붙여넣기 시도")
            input.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val pasteOk = input.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            DiagLog.add(this, "붙여넣기(PASTE): ${if (pasteOk) "성공 응답" else "거부"}")
            handler.postDelayed({ verifyStep(job, triedPaste = true) }, 400)
            return
        }
        // 확인은 못 했지만 일부 앱은 text를 숨긴다. 자동 보내기면 보내기 버튼 상태로 한 번 더 판단한다.
        if (job.autoSend) {
            DiagLog.add(this, "입력 확인 못 함 (앱이 글자를 숨길 수 있음), 보내기 버튼으로 진행")
            handler.postDelayed({ sendStep(job, 0) }, 400)
        } else {
            fail(job, root, "글자를 넣지 못했어요. 붙여넣고 보내 주세요")
        }
    }

    private fun sendStep(job: PendingJob, attempt: Int, usePosition: Boolean = false) {
        if (!isCurrent(job)) return
        val root = rootFor(job.packageName)
        val input = root?.let { NodeFinder.findInput(it, job.inputHint) }
        var btn = if (usePosition) null else root?.let { NodeFinder.findSend(it, job.sendHints, input) }
        var byPosition = false
        if (btn == null && (usePosition || attempt >= 4) && root != null) {
            btn = NodeFinder.findSendByPosition(root, input)
            byPosition = btn != null
            if (byPosition) DiagLog.add(this, "입력창 오른쪽 버튼을 보내기로 봄")
        }

        if (btn == null) {
            if (attempt < 10) {
                handler.postDelayed({ sendStep(job, attempt + 1, usePosition) }, 400)
            } else {
                fail(job, root, "보내기 버튼을 못 찾았어요. 직접 눌러 주세요 (앱 > 진단 기록 참고)")
            }
            return
        }
        if (!btn.isEnabled) {
            if (attempt < 10) {
                handler.postDelayed({ sendStep(job, attempt + 1, usePosition) }, 400)
            } else {
                fail(job, root, "보내기 버튼이 비활성 상태예요. 직접 눌러 주세요")
            }
            return
        }
        DiagLog.add(this, "보내기 버튼 찾음: ${NodeFinder.describe(btn).take(60)} ${NodeFinder.bounds(btn).toShortString()}")
        // 화면 좌표 탭은 쓰지 않는다. 같은 자리가 '중지' 버튼으로 바뀌면 엉뚱한 걸 누를 수 있어서.
        if (!NodeFinder.clickUp(btn)) {
            fail(job, root, "보내기를 누르지 못했어요. 직접 눌러 주세요")
            return
        }
        DiagLog.add(this, "보내기 누름 (클릭), 전송 확인 중")
        handler.postDelayed({ confirmSent(job, triedPosition = byPosition || usePosition, check = 0) }, 1500)
    }

    /**
     * 입력창에 글자가 그대로 남아 있으면 아직 안 보내진 것.
     * 앱이 느릴 수 있으니 두 번 더 지켜본 뒤에만, 딱 한 번 다른 버튼으로 다시 누른다.
     */
    private fun confirmSent(job: PendingJob, triedPosition: Boolean, check: Int) {
        if (!isCurrent(job)) return
        val root = rootFor(job.packageName)
        val input = root?.let { NodeFinder.findInput(it, job.inputHint) }
        input?.refresh()
        val stillThere = input?.text?.toString()?.contains(job.prompt.trim().take(20)) == true
        if (!stillThere) {
            DiagLog.add(this, "입력창이 비워짐, 보낸 것으로 봄 (말풍선은 직접 확인)")
            done(job, null)
            return
        }
        if (check < 2) {
            handler.postDelayed({ confirmSent(job, triedPosition, check + 1) }, 1000)
            return
        }
        if (!triedPosition) {
            DiagLog.add(this, "3.5초 지나도 글자가 그대로, 입력창 오른쪽 버튼으로 한 번만 다시 시도")
            sendStep(job, 0, usePosition = true)
        } else {
            fail(job, root, "보내기를 눌렀지만 전송을 확인하지 못했어요. 직접 눌러 주세요 (다시 누르지 않음)")
        }
    }

    private fun tap(r: Rect): Boolean {
        if (r.isEmpty) return false
        val path = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun done(job: PendingJob, msg: String?, failed: Boolean = false) {
        val current = isCurrent(job)
        if (current) PendingJobStore.clear(this)
        DiagLog.add(this, "끝 ${msg ?: "(보냄)"}")
        msg?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        if (current) {
            val outcome = when {
                msg == null -> "보냄"
                failed -> "실패 ($msg)"
                else -> "입력만 함"
            }
            GroupRunner.onJobFinished(this, job.packageName, outcome)
        }
    }

    private fun fail(job: PendingJob, root: AccessibilityNodeInfo?, msg: String) {
        val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.KOREA).format(Date())
        val summary = root?.let { NodeFinder.clickableSummary(it) } ?: "(대상 앱 화면을 읽지 못함)"
        PendingJobStore.saveFailureLog(
            this,
            "[$time] ${job.packageName}\n$msg\n\n화면에서 찾은 것들:\n$summary"
        )
        DiagLog.add(this, "실패: $msg")
        done(job, msg, failed = true)
    }

    companion object {
        @Volatile
        private var instance: AgentAccessibilityService? = null

        /** 서비스가 연결돼 있으면 바로 깨우고 true */
        fun kick(): Boolean {
            val s = instance ?: return false
            s.handler.post { s.startFromKick() }
            return true
        }
    }
}
