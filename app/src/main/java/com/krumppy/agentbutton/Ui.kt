package com.krumppy.agentbutton

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** 레이아웃 XML 없이 화면을 만드는 도우미. 비비드한 풍선(통통한 입체) 스타일 */
object Ui {
    /** 풍선 색: 분홍, 파랑, 초록, 주황, 보라 */
    val BALLOONS = intArrayOf(
        R.drawable.balloon_pink, R.drawable.balloon_blue, R.drawable.balloon_lime,
        R.drawable.balloon_orange, R.drawable.balloon_purple,
    )
    val VIVID = intArrayOf(
        Color.parseColor("#FF4F9A"), Color.parseColor("#3D8BFF"), Color.parseColor("#22CC6E"),
        Color.parseColor("#FF9F1C"), Color.parseColor("#8B5CFF"),
    )
    const val PINK = 0
    const val BLUE = 1
    const val LIME = 2
    const val ORANGE = 3
    const val PURPLE = 4

    private val INK = Color.parseColor("#2B2140")

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()
    private fun sdp(v: Int): Int = (v * Resources.getSystem().displayMetrics.density).toInt()

    fun column(ctx: Context, padDp: Int = 18): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        val p = dp(ctx, padDp)
        setPadding(p, p, p, p)
    }

    fun row(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun text(ctx: Context, s: String, sizeSp: Float = 15f, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            text = s
            textSize = sizeSp
            setTextColor(INK)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(ctx, 4), 0, dp(ctx, 4))
        }

    /** 화면 맨 위 큰 제목 */
    fun header(ctx: Context, title: String): TextView = TextView(ctx).apply {
        text = "🎈 $title"
        textSize = 26f
        setTextColor(INK)
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(dp(ctx, 4), dp(ctx, 6), 0, dp(ctx, 14))
    }

    /** 통통한 풍선 버튼 */
    fun button(ctx: Context, s: String, color: Int = PINK, onClick: () -> Unit): Button = Button(ctx).apply {
        text = s
        isAllCaps = false
        textSize = 16f
        setTypeface(Typeface.DEFAULT_BOLD)
        setTextColor(Color.WHITE)
        setShadowLayer(3f, 0f, 2f, Color.parseColor("#55000000"))
        setBackgroundResource(BALLOONS[Math.floorMod(color, BALLOONS.size)])
        stateListAnimator = null
        minHeight = dp(ctx, 54)
        setPadding(dp(ctx, 18), dp(ctx, 8), dp(ctx, 18), dp(ctx, 13))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(ctx, 2), dp(ctx, 5), dp(ctx, 2), dp(ctx, 5)) }
        // 누르면 살짝 쪼그라드는 풍선 느낌
        setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
        setOnClickListener { onClick() }
    }

    /** 흰 바탕에 색 테두리가 있는 둥근 카드 */
    fun card(ctx: Context, color: Int = PINK): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        val c = VIVID[Math.floorMod(color, VIVID.size)]
        background = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(ctx, 28).toFloat()
            setStroke(dp(ctx, 3), c)
        }
        elevation = dp(ctx, 4).toFloat()
        val p = dp(ctx, 16)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(ctx, 2), dp(ctx, 8), dp(ctx, 2), dp(ctx, 8)) }
    }

    /** 둥근 입력칸 */
    fun <T : EditText> field(et: T): T = et.apply {
        setBackgroundResource(R.drawable.field_bg)
        val p = dp(context, 14)
        setPadding(p, p, p, p)
        textSize = 16f
        setTextColor(INK)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(context, 4), 0, dp(context, 10)) }
    }

    fun wrap(): LinearLayout.LayoutParams = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { setMargins(sdp(3), sdp(5), sdp(3), sdp(5)) }

    fun weight1(): LinearLayout.LayoutParams = LinearLayout.LayoutParams(
        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
    ).apply { setMargins(sdp(3), sdp(5), sdp(3), sdp(5)) }

    fun appLabel(ctx: Context, pkg: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault("설치 안 됨 ($pkg)")
}
