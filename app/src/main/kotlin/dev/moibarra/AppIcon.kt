package dev.moibarra

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon

// Icona a colori dell'app di origine, da sola o come bollino sulla foto
object AppIcon {
    private const val SIZE = 144
    private val resources = HashMap<String, Icon>()
    private val bitmaps = HashMap<String, Icon>()

    private fun drawable(context: Context, pkg: String): Drawable? =
        runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull()

    private fun bitmap(draw: (Canvas) -> Unit): Icon {
        val result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        draw(Canvas(result))
        return Icon.createWithBitmap(result)
    }

    // Come LiveBridge: l'icona presa direttamente dal pacchetto dell'app, per la pillola in alto
    fun resource(context: Context, pkg: String): Icon? = resources[pkg] ?: runCatching {
        val icon = context.packageManager.getApplicationInfo(pkg, 0).icon
        if (icon == 0) null else Icon.createWithResource(pkg, icon)
    }.getOrNull()?.also { resources[pkg] = it }

    fun of(context: Context, pkg: String): Icon? {
        bitmaps[pkg]?.let { return it }
        val app = drawable(context, pkg) ?: return null
        return bitmap { canvas ->
            app.setBounds(0, 0, SIZE, SIZE)
            app.draw(canvas)
        }.also { bitmaps[pkg] = it }
    }

    fun badged(context: Context, pkg: String, photo: Icon?): Icon? {
        val image = photo?.let { runCatching { it.loadDrawable(context) }.getOrNull() }
            ?: return of(context, pkg)
        val app = drawable(context, pkg) ?: return photo
        return bitmap { canvas ->
            image.setBounds(0, 0, SIZE, SIZE)
            image.draw(canvas)
            val badge = SIZE * 2 / 5
            val start = SIZE - badge
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawCircle(start + badge / 2f, start + badge / 2f, badge / 2f, ring)
            app.setBounds(start + 3, start + 3, SIZE - 3, SIZE - 3)
            app.draw(canvas)
        }
    }
}
