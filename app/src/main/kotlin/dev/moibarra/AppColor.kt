package dev.moibarra

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color

// Colore della Now Bar: quello dominante dell'icona dell'app, oppure uno scelto a mano
object AppColor {
    val choices = listOf(
        0xFF1FA855, 0xFF1E88E5, 0xFF8E44EC, 0xFFD81B60, 0xFFE53935,
        0xFFEF6C00, 0xFF00897B, 0xFF3949AB, 0xFF607D8B,
    ).map { it.toInt() }

    private val cache = HashMap<String, Int>()

    fun of(context: Context, pkg: String): Int = cache.getOrPut(pkg) {
        runCatching {
            val icon = context.packageManager.getApplicationIcon(pkg)
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            icon.setBounds(0, 0, 32, 32)
            icon.draw(Canvas(bitmap))
            val pixels = IntArray(32 * 32)
            bitmap.getPixels(pixels, 0, 32, 0, 0, 32, 32)

            // Raggruppa per tinta i pixel colorati e fa la media del gruppo più grande
            val hsv = FloatArray(3)
            val main = pixels.filter {
                Color.colorToHSV(it, hsv)
                Color.alpha(it) > 200 && hsv[1] > 0.35f && hsv[2] > 0.25f
            }.groupBy {
                Color.colorToHSV(it, hsv)
                (hsv[0] / 30).toInt()
            }.values.maxByOrNull { it.size } ?: return@runCatching 0

            Color.rgb(
                main.sumOf { Color.red(it) } / main.size,
                main.sumOf { Color.green(it) } / main.size,
                main.sumOf { Color.blue(it) } / main.size,
            )
        }.getOrDefault(0)
    }
}
