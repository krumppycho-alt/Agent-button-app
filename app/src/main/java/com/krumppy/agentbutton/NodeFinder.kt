package com.krumppy.agentbutton

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/** 앱 화면 구조에서 입력창과 보내기 버튼을 느슨하게 찾는다 (앱 업데이트에 덜 깨지도록) */
object NodeFinder {
    private const val MAX_NODES = 4000

    /** 보내기 단서와 겹쳐도 보내기 버튼이 아닌 것들 */
    private val NOT_SEND = listOf(
        "voice", "음성", "dictat", "mic", "마이크", "stop", "중지", "attach", "첨부",
        "camera", "카메라", "photo", "사진", "file", "파일", "share", "공유",
        "받아쓰기", "녹음", "record", "더보기", "more", "plus", "추가"
    )

    fun walk(root: AccessibilityNodeInfo, visit: (AccessibilityNodeInfo) -> Unit) {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var count = 0
        while (queue.isNotEmpty() && count < MAX_NODES) {
            val n = queue.removeFirst()
            count++
            visit(n)
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { queue.add(it) }
            }
        }
    }

    fun bounds(n: AccessibilityNodeInfo): Rect = Rect().also { n.getBoundsInScreen(it) }

    fun describe(n: AccessibilityNodeInfo): String {
        val parts = mutableListOf<CharSequence?>(n.text, n.contentDescription, n.viewIdResourceName)
        parts += n.hintText
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) parts += n.tooltipText
        return parts.filterNotNull().joinToString(" | ").lowercase()
    }

    private fun isInput(n: AccessibilityNodeInfo): Boolean =
        n.isVisibleToUser && (n.isEditable || n.className?.toString()?.contains("EditText") == true)

    /** 입력창: 단서가 있으면 단서에 맞는 것, 없으면 화면 맨 아래 입력창 */
    fun findInput(root: AccessibilityNodeInfo, inputHint: String): AccessibilityNodeInfo? {
        val cands = mutableListOf<AccessibilityNodeInfo>()
        walk(root) { if (isInput(it)) cands += it }
        if (inputHint.isNotBlank()) {
            val h = inputHint.lowercase()
            cands.firstOrNull { describe(it).contains(h) }?.let { return it }
        }
        return cands.maxByOrNull { bounds(it).bottom }
    }

    /** 보내기 버튼: 단서가 들어 있고, 입력창 근처에 있고, 화면 아래쪽에 있는 것 */
    /**
     * 보내기 버튼 판단용 단서: 버튼 설명(contentDescription), 뷰 id, 툴팁.
     * 화면 글자(text)는 버튼 종류일 때만 본다. 입력창 안내 문구("켄에게 메시지 보내기" 같은 것)를
     * 보내기 버튼으로 착각하지 않기 위해서다.
     */
    private fun describeForSend(n: AccessibilityNodeInfo): String {
        val parts = mutableListOf<CharSequence?>(n.contentDescription, n.viewIdResourceName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) parts += n.tooltipText
        if (n.className?.toString()?.contains("Button") == true) parts += n.text
        return parts.filterNotNull().joinToString(" | ").lowercase()
    }

    fun findSend(
        root: AccessibilityNodeInfo,
        hints: List<String>,
        input: AccessibilityNodeInfo?,
    ): AccessibilityNodeInfo? {
        if (hints.isEmpty()) return null
        val lower = hints.map { it.lowercase() }
        val inputRect = input?.let { bounds(it) }
        val inputHintText = input?.hintText?.toString()?.lowercase()?.trim().orEmpty()
        val cands = mutableListOf<AccessibilityNodeInfo>()
        walk(root) { n ->
            if (!n.isVisibleToUser || isInput(n)) return@walk
            val r = bounds(n)
            // 입력창 안쪽에 있는 것(안내 문구 등)은 보내기 버튼이 아니다
            if (inputRect != null && inputRect.contains(r.centerX(), r.centerY())) return@walk
            val d = describeForSend(n)
            if (d.isEmpty() || d.length > 60) return@walk
            if (inputHintText.isNotEmpty() && d.contains(inputHintText)) return@walk
            val hit = lower.firstOrNull { d.contains(it) } ?: return@walk
            if (NOT_SEND.any { d.contains(it) && !hit.contains(it) }) return@walk
            cands += n
        }
        if (cands.isEmpty()) return null
        val near = if (inputRect != null) {
            cands.filter {
                val c = bounds(it).centerY()
                c >= inputRect.top - 200 && c <= inputRect.bottom + 300
            }
        } else emptyList()
        // 짧은 설명(진짜 버튼일 가능성 높음) 우선, 같으면 아래쪽
        return (near.ifEmpty { cands }).minWithOrNull(
            compareBy<AccessibilityNodeInfo>({ describeForSend(it).length }, { -bounds(it).bottom })
        )
    }

    /**
     * 단서로 못 찾을 때: 입력창과 같은 줄 오른쪽 끝에 있는 눌리는 버튼.
     * 글자를 넣은 뒤에는 대부분의 채팅 앱에서 그 자리가 보내기 버튼이다.
     */
    fun findSendByPosition(root: AccessibilityNodeInfo, input: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        val ir = input?.let { bounds(it) } ?: return null
        val cands = mutableListOf<AccessibilityNodeInfo>()
        walk(root) { n ->
            if (!n.isVisibleToUser || !n.isClickable || !n.isEnabled || isInput(n)) return@walk
            val r = bounds(n)
            if (r.isEmpty || r.width() > ir.width()) return@walk
            val cy = r.centerY()
            if (cy < ir.top - 150 || cy > ir.bottom + 250) return@walk
            if (r.centerX() <= ir.centerX()) return@walk
            if (ir.contains(r.centerX(), r.centerY())) return@walk
            val d = describe(n)
            if (NOT_SEND.any { d.contains(it) }) return@walk
            cands += n
        }
        return cands.maxWithOrNull(compareBy<AccessibilityNodeInfo>({ bounds(it).right }, { bounds(it).bottom }))
    }

    /** 눌리는 노드가 나올 때까지 부모로 올라가서 누른다 (Compose 앱은 아이콘이 아니라 부모가 눌리는 경우가 많음) */
    fun clickUp(n: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = n
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur.isClickable && cur.isEnabled) {
                return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            cur = cur.parent
            depth++
        }
        return false
    }

    /** 실패 기록용: 화면에 보이는 눌리는 것들의 단서 목록 */
    fun clickableSummary(root: AccessibilityNodeInfo, limit: Int = 25): String {
        val lines = mutableListOf<String>()
        walk(root) { n ->
            if (lines.size >= limit) return@walk
            if (n.isVisibleToUser && (n.isClickable || n.isEditable)) {
                val d = describe(n)
                val kind = if (n.isEditable) "입력창" else "버튼"
                lines += "$kind: ${d.ifEmpty { "(단서 없음) " + (n.className ?: "") }}"
            }
        }
        return lines.joinToString("\n")
    }
}
