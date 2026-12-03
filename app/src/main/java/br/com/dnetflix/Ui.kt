package br.com.dnetflix

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView

object Ui {
    val BG = 0xFF141414.toInt()
    val RED = 0xFFE50914.toInt()
    val CARD = 0xFF2A2A2A.toInt()
    val GRAY = 0xFFB3B3B3.toInt()

    fun isTv(c: Context): Boolean =
        c.packageManager.hasSystemFeature("android.software.leanback") ||
            (c.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION

    /** Unidade da interface: 1 "dp" = 1/900 da largura da tela. O app fica do mesmo tamanho em qualquer TV. */
    private fun unit(c: Context): Float = c.resources.displayMetrics.widthPixels / 900f

    fun dp(c: Context, v: Float): Int = (v * unit(c) + 0.5f).toInt()

    fun rect(c: Context, color: Int, r: Float, stroke: Int = 0, sw: Float = 0f): GradientDrawable {
        val g = GradientDrawable()
        g.cornerRadius = dp(c, r).toFloat()
        g.setColor(color)
        if (stroke != 0) g.setStroke(maxOf(1, dp(c, sw)), stroke)
        return g
    }

    fun text(c: Context, t: String, sp: Float, color: Int = Color.WHITE, bold: Boolean = false): TextView {
        val v = TextView(c)
        v.text = t
        v.setTextColor(color)
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp * unit(c))
        if (bold) v.typeface = Typeface.DEFAULT_BOLD
        return v
    }

    /** Botão arredondado que funciona com toque e com controle remoto (foco). */
    fun pill(c: Context, t: String, primary: Boolean, click: () -> Unit): TextView {
        val v = text(c, t, 14f, if (primary) Color.BLACK else Color.WHITE, true)
        v.gravity = Gravity.CENTER
        v.setPadding(dp(c, 18f), dp(c, 9f), dp(c, 18f), dp(c, 9f))
        v.isFocusable = true
        v.isClickable = true
        val base = if (primary) Color.WHITE else 0xFF33333D.toInt()
        v.background = rect(c, base, 8f)
        v.setOnClickListener { click() }
        v.setOnFocusChangeListener { view, f ->
            view.background = rect(c, base, 8f, if (f) RED else 0, 2.5f)
            val s = if (f) 1.07f else 1f
            view.animate().scaleX(s).scaleY(s).setDuration(120).start()
        }
        return v
    }
}
