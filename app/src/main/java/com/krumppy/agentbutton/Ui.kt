package com.krumppy.agentbutton

import android.animation.AnimatorInflater
import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Soft Signal 스타일: 옅은 단색 바탕, 얇은 테두리, 작은 풍선 상징, 짧고 조용한 눌림 모션 (켄 디자인) */
object Ui {
    data class Tone(val bg: Int, val stroke: Int, val ink: Int, val pill: Int)

    private fun c(s: String) = Color.parseColor(s)
    val BLUE = Tone(c("#EEF4FF"), c("#C9D8F5"), c("#1E3A8A"), R.drawable.soft_pill_blue)
    val PINK = Tone(c("#FFF0F5"), c("#F3C6D6"), c("#7A1E4A"), R.drawable.soft_pill_pink)
    val PURPLE = Tone(c("#F3EEFF"), c("#D8CCF5"), c("#4C1D95"), R.drawable.soft_pill_purple)
    val GREEN = Tone(c("#EAF7F2"), c("#C2E6D6"), c("#14532D"), R.drawable.soft_pill_green)
    val NEUTRAL = Tone(c("#FFFFFF"), c("#D5DCE6"), c("#16213A"), R.drawable.soft_pill_neutral)
    private val CYCLE = listOf(BLUE, PINK, PURPLE, GREEN)
    private val INK = c("#16213A")
    private val SUB = c("#4A5872")

    fun toneFor(icon: AgentIcon, index: Int = 0): Tone = when (icon) {
        AgentIcon.KEN -> BLUE
        AgentIcon.JI -> PINK
        AgentIcon.PIA -> PURPLE
        AgentIcon.HUB -> GREEN
        AgentIcon.NONE -> CYCLE[Math.floorMod(index, CYCLE.size)]
    }

    fun iconRes(icon: AgentIcon): Int? = when (icon) {
        AgentIcon.KEN -> R.drawable.ic_ken
        AgentIcon.JI -> R.drawable.ic_ji
        AgentIcon.PIA -> R.drawable.ic_pia
        AgentIcon.HUB -> R.drawable.ic_hub
        AgentIcon.NONE -> null
    }

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()
    private fun sdp(v: Int): Int = (v * Resources.getSystem().displayMetrics.density).toInt()

    fun column(ctx: Context, padDp: Int = 20): LinearLayout = LinearLayout(ctx).apply {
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
            setTextColor(if (bold) INK else SUB)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(ctx, 4), 0, dp(ctx, 4))
        }

    fun header(ctx: Context, title: String): TextView = TextView(ctx).apply {
        text = title
        textSize = 28f
        setTextColor(INK)
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(dp(ctx, 2), dp(ctx, 8), 0, dp(ctx, 16))
    }

    private fun pressFeedback(v: View) {
        v.stateListAnimator = AnimatorInflater.loadStateListAnimator(v.context, R.animator.soft_signal_press_feedback)
    }

    /** 옅은 단색 버튼 */
    fun button(ctx: Context, s: String, tone: Tone = NEUTRAL, onClick: () -> Unit): Button = Button(ctx).apply {
        text = s
        isAllCaps = false
        textSize = 15f
        setTypeface(Typeface.DEFAULT_BOLD)
        setTextColor(tone.ink)
        background = GradientDrawable().apply {
            setColor(tone.bg)
            cornerRadius = dp(ctx, 18).toFloat()
            setStroke(dp(ctx, 1), tone.stroke)
        }
        pressFeedback(this)
        minHeight = dp(ctx, 50)
        setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 16), dp(ctx, 10))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(ctx, 5), 0, dp(ctx, 5)) }
        setOnClickListener { onClick() }
    }

    /** 흰 카드 */
    fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(ctx, 24).toFloat()
            setStroke(dp(ctx, 1), c("#E3E8F0"))
        }
        elevation = dp(ctx, 1).toFloat()
        val p = dp(ctx, 16)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(ctx, 6), 0, dp(ctx, 6)) }
    }

    /** 상징 아이콘 + 이름이 들어간 버튼 머리줄 (앱 안 컨트롤) */
    fun agentChip(ctx: Context, b: PromptButton, index: Int, subtitle: String): LinearLayout = row(ctx).apply {
        val tone = toneFor(b.icon, index)
        background = GradientDrawable().apply {
            setColor(tone.bg)
            cornerRadius = dp(ctx, 18).toFloat()
        }
        setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
        iconRes(b.icon)?.let { res ->
            addView(ImageView(ctx).apply {
                setImageResource(res)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 40)).apply { marginEnd = dp(ctx, 12) })
        }
        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(ctx).apply {
            text = b.label
            textSize = 18f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(tone.ink)
        })
        texts.addView(TextView(ctx).apply {
            text = subtitle
            textSize = 13f
            setTextColor(SUB)
        })
        addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }

    /** 카드가 나타날 때 한 번, 아래 8dp에서 올라오며 보이기 (애니메이션 끔 설정이면 바로 표시) */
    fun enter(v: View) {
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            AnimatorInflater.loadAnimator(v.context, R.animator.soft_signal_panel_enter).apply {
                setTarget(v); start()
            }
        }
    }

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
