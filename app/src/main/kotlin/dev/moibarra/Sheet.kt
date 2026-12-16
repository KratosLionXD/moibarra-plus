package dev.moibarra

import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.moibarra.Ui.add
import dev.moibarra.Ui.column
import dev.moibarra.Ui.dp
import dev.moibarra.Ui.label
import dev.moibarra.Ui.rounded

// Finestre di dialogo con la stessa grafica dell'app, al posto di quelle di sistema
object Sheet {

    fun show(
        activity: Activity,
        title: String? = null,
        message: String? = null,
        field: EditText? = null,
        options: List<String> = emptyList(),
        selected: Int = -1,
        onSelect: (Int) -> Unit = {},
        positive: String? = null,
        negative: String? = null,
        onPositive: () -> Unit = {},
    ) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = with(activity) {
            box(title).apply {
                if (message != null) add(label(message, 15f, Ui.MUTED), if (title == null) 0 else 12)
                if (field != null) add(style(field), 16)
                options.forEachIndexed { index, name ->
                    val chosen = index == selected
                    val option = label(name, 16f, if (chosen) Ui.BACKGROUND else Ui.TEXT, chosen)
                    option.background = rounded(if (chosen) Ui.ACCENT else Ui.RAISED, 18)
                    option.setPadding(dp(18), dp(14), dp(18), dp(14))
                    option.setOnClickListener {
                        dialog.dismiss()
                        onSelect(index)
                    }
                    Motion.pressable(option)
                    add(option, if (index == 0) 16 else 8)
                }
                if (positive != null || negative != null) {
                    val buttons = LinearLayout(activity).apply { gravity = Gravity.END }
                    negative?.let { buttons.addView(button(it, false) { dialog.dismiss() }) }
                    positive?.let {
                        buttons.addView(
                            button(it, true) {
                                dialog.dismiss()
                                onPositive()
                            },
                            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) },
                        )
                    }
                    add(buttons, 20)
                }
            }
        }
        val scroll = ScrollView(activity).apply {
            background = activity.rounded(Ui.SURFACE, 28)
            clipToOutline = true
            addView(box)
        }
        dialog.setContentView(scroll)
        val width = minOf(activity.resources.displayMetrics.widthPixels - activity.dp(40), activity.dp(420))
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(0))
            setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.6f)
            setWindowAnimations(0)
            if (field != null) setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        enter(scroll)
        dialog.show()
        field?.requestFocus()
    }

    fun Activity.box(title: String?): LinearLayout = column().apply {
        setPadding(dp(24), dp(24), dp(24), dp(20))
        if (title != null) add(label(title, 21f, bold = true))
    }

    fun style(field: EditText): EditText = field.apply {
        val context = field.context
        with(context) {
            background = rounded(Ui.BACKGROUND, 18)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        setTextColor(Ui.TEXT)
        setHintTextColor(Ui.MUTED)
    }

    fun Activity.button(text: String, primary: Boolean, onClick: () -> Unit): TextView =
        label(text, 15f, if (primary) Ui.BACKGROUND else Ui.ACCENT, true).apply {
            background = rounded(if (primary) Ui.ACCENT else Ui.RAISED, 20)
            setPadding(dp(22), dp(12), dp(22), dp(12))
            setOnClickListener { onClick() }
            Motion.pressable(this)
        }

    // Comparsa: cresce leggermente mentre si schiarisce
    fun enter(view: View) {
        view.alpha = 0f
        view.scaleX = 0.92f
        view.scaleY = 0.92f
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220)
            .setInterpolator(PathInterpolator(0.33f, 1f, 0.68f, 1f)).start()
    }
}
