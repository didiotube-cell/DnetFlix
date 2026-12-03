package br.com.streamhub

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView

object Ui {
    const val BG = 0xFF141414.toInt()
    const val ACC = 0xFFE31B23.toInt()
    const val DIM = 0xFFA0A0B0.toInt()
    const val CARD = 0xFF222226.toInt()

    const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    fun dp(c: Context, v: Float): Int = (v * c.resources.displayMetrics.density).toInt()

    fun rect(c: Context, color: Int, radius: Float, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(c, radius).toFloat()
            if (stroke != 0) setStroke(dp(c, 3f), stroke)
        }

    fun text(c: Context, s: String, sp: Float, bold: Boolean, color: Int): TextView = TextView(c).apply {
        text = s
        textSize = sp
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    fun btn(c: Context, label: String, onClick: () -> Unit): TextView = TextView(c).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(c, 16f), dp(c, 10f), dp(c, 16f), dp(c, 10f))
        isFocusable = true
        isClickable = true
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), rect(c, ACC, 10f))
            addState(intArrayOf(android.R.attr.state_pressed), rect(c, ACC, 10f))
            addState(intArrayOf(), rect(c, 0x33FFFFFF, 10f))
        }
        setOnClickListener { onClick() }
    }

    fun edit(c: Context, hint: String): EditText = EditText(c).apply {
        this.hint = hint
        setHintTextColor(0xFF70707C.toInt())
        setTextColor(Color.WHITE)
        textSize = 16f
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        setPadding(dp(c, 14f), dp(c, 12f), dp(c, 14f), dp(c, 12f))
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), rect(c, 0x33FFFFFF, 10f, ACC))
            addState(intArrayOf(), rect(c, 0x22FFFFFF, 10f))
        }
    }

    /** Botão grande do destaque (Assistir / Mais informações). */
    fun heroBtn(c: Context, label: String, primary: Boolean, onClick: () -> Unit): TextView {
        val t = TextView(c)
        t.text = label
        t.textSize = 17f
        t.typeface = Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER
        t.setPadding(dp(c, 26f), dp(c, 12f), dp(c, 26f), dp(c, 12f))
        t.isFocusable = true
        t.isClickable = true
        fun style(f: Boolean) {
            val white = f || primary
            t.background = rect(c, if (white) 0xFFFFFFFF.toInt() else 0x99555555.toInt(), 6f, if (f) ACC else 0)
            t.setTextColor(if (white) Color.BLACK else Color.WHITE)
        }
        style(false)
        t.setOnFocusChangeListener { v, f ->
            style(f)
            v.animate().scaleX(if (f) 1.08f else 1f).scaleY(if (f) 1.08f else 1f).setDuration(120).start()
        }
        t.setOnClickListener { onClick() }
        return t
    }

    /** Aba do menu superior. */
    fun navTab(c: Context, label: String, onClick: () -> Unit): TextView {
        val t = TextView(c)
        t.text = label
        t.textSize = 17f
        t.typeface = Typeface.DEFAULT_BOLD
        t.setTextColor(0xFFB3B3B3.toInt())
        t.gravity = Gravity.CENTER
        t.setPadding(dp(c, 14f), dp(c, 8f), dp(c, 14f), dp(c, 8f))
        t.isFocusable = true
        t.isClickable = true
        t.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), rect(c, 0x40FFFFFF, 8f))
            addState(intArrayOf(), rect(c, 0x00000000, 8f))
        }
        t.setOnClickListener { onClick() }
        return t
    }

    fun fmtTime(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, sec) else String.format("%d:%02d", m, sec)
    }
}
