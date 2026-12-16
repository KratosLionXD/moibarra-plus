package dev.moibarra

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// Colori e mattoncini della grafica (stile scuro ispirato a LiveBridge)
object Ui {
    const val BACKGROUND = 0xFF0C1514.toInt()
    const val SURFACE = 0xFF1C2626.toInt()
    const val RAISED = 0xFF2C3E3D.toInt()
    const val ACCENT = 0xFF71D3C9.toInt()
    const val TEXT = 0xFFF3F6F4.toInt()
    const val MUTED = 0xFFA8AFAC.toInt()
    const val ERROR = 0xFFFF6B6B.toInt()
    const val WARNING = 0xFFE29A9A.toInt()

    fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    fun Context.rounded(color: Int, radius: Int = 24) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    fun Context.label(value: String, size: Float = 16f, color: Int = TEXT, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    fun Context.card() = column().apply {
        background = rounded(SURFACE)
        setPadding(dp(20), dp(8), dp(20), dp(8))
    }

    fun LinearLayout.add(view: View, top: Int = 0) {
        addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(top) })
    }

    fun LinearLayout.section(title: String) = add(context.label(title, 17f, MUTED), 24)

    // Riga con icona facoltativa, titolo, sottotitolo e un elemento a destra
    fun Context.row(
        title: String,
        subtitle: String? = null,
        icon: Drawable? = null,
        end: View? = null,
        onClick: (() -> Unit)? = null,
    ) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(14), 0, dp(14))
        if (icon != null) {
            addView(
                ImageView(context).apply { setImageDrawable(icon) },
                LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(16) },
            )
        }
        val texts = column()
        texts.add(label(title))
        if (!subtitle.isNullOrEmpty()) texts.add(label(subtitle, 13f, MUTED), 2)
        addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        if (end != null) addView(end)
        if (onClick != null) setOnClickListener { onClick() }
    }
}
