package dev.moibarra

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView

// Animazioni delle schermate, con gli stessi tempi e curve di GameBells e UnraidManager
object Motion {
    private val easeOut = PathInterpolator(0.33f, 1f, 0.68f, 1f)
    private val easeIn = PathInterpolator(0.32f, 0f, 0.67f, 0f)

    enum class Kind { TAB, OPEN, CLOSE }

    // La schermata vecchia esce mentre la nuova entra. dir: 1 verso destra, -1 verso sinistra.
    fun change(frame: FrameLayout, scroll: ScrollView, kind: Kind, dir: Int, render: () -> Unit) {
        val width = scroll.width.toFloat()
        if (width <= 0f || scroll.height <= 0) return render()

        // Fotografia della schermata che sta uscendo
        val bitmap = Bitmap.createBitmap(scroll.width, scroll.height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            translate(0f, -scroll.scrollY.toFloat())
            scroll.getChildAt(0).draw(this)
        }
        // Via le fotografie di un'animazione non ancora finita
        (frame.childCount - 1 downTo 0).map(frame::getChildAt).filter { it !== scroll }.forEach(frame::removeView)
        val old = ImageView(frame.context).apply {
            setImageBitmap(bitmap)
            setBackgroundColor(Ui.BACKGROUND)
        }
        // Aprendo un dettaglio la schermata nuova scorre sopra; negli altri casi resta sopra quella che esce
        val position = if (kind == Kind.OPEN) 0 else -1
        frame.addView(old, position, FrameLayout.LayoutParams(scroll.width, scroll.height))
        scroll.setBackgroundColor(Ui.BACKGROUND)
        render()

        val (enterFrom, exitTo, time) = when (kind) {
            Kind.TAB -> Triple(0.12f * dir, -0.12f * dir, 300L)
            Kind.OPEN -> Triple(1f, -0.25f, 350L)
            Kind.CLOSE -> Triple(-0.25f, 1f, 350L)
        }
        scroll.animate().cancel()
        scroll.translationX = enterFrom * width
        scroll.alpha = 0f
        // Si parte dopo il primo disegno, altrimenti il tempo di costruzione mangia l'animazione
        scroll.post {
            scroll.animate().translationX(0f).alpha(1f).setDuration(time).setInterpolator(easeOut).start()
            old.animate().translationX(exitTo * width).alpha(0f).setDuration(time)
                .setInterpolator(if (kind == Kind.TAB) easeIn else easeOut)
                .withEndAction { frame.removeView(old) }.start()
        }
    }

    // La voce scelta nella barra in basso resta un po' più grande, con un piccolo rimbalzo
    fun select(view: View, animate: Boolean) {
        if (!animate) {
            view.scaleX = 1.15f
            view.scaleY = 1.15f
            return
        }
        view.animate().scaleX(1.15f).scaleY(1.15f).setDuration(450)
            .setInterpolator(OvershootInterpolator(3f)).start()
    }

    // Riscontro al tocco: il riquadro si abbassa leggermente
    fun pressable(view: View) {
        view.setOnTouchListener { v, event ->
            val scale = when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> 0.95f
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> 1f
                else -> return@setOnTouchListener false
            }
            v.animate().scaleX(scale).scaleY(scale).setDuration(120).setInterpolator(easeOut).start()
            false
        }
    }
}
