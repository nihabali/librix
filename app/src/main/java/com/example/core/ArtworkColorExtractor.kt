package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.Color
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Ultra-fast, zero-dependency vibrant dominant color extractor for artwork theming.
 * Samples a tiny 24x24 scaled bitmap and caches results in memory.
 */
object ArtworkColorExtractor {
  private val cache = ConcurrentHashMap<String, Color>()

  suspend fun extractAccent(context: Context, imageUrl: String): Color? {
    if (imageUrl.isBlank()) return null
    cache[imageUrl]?.let { return it }

    return withContext(Dispatchers.Default) {
      runCatching {
        val request = ImageRequest.Builder(context)
          .data(imageUrl)
          .size(64)
          .allowHardware(false)
          .build()
        val result = context.imageLoader.execute(request)
        val bmp = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
        val color = dominantVibrantColor(bmp)
        if (color != null) cache[imageUrl] = color
        color
      }.getOrNull()
    }
  }

  private fun dominantVibrantColor(source: Bitmap): Color? {
    val scaled = Bitmap.createScaledBitmap(source, 24, 24, true)
    val hsv = FloatArray(3)
    var bestColor: Int? = null
    var bestScore = -1f
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0

    for (y in 0 until scaled.height) {
      for (x in 0 until scaled.width) {
        val pixel = scaled.getPixel(x, y)
        val a = android.graphics.Color.alpha(pixel)
        if (a < 180) continue
        val r = android.graphics.Color.red(pixel)
        val g = android.graphics.Color.green(pixel)
        val b = android.graphics.Color.blue(pixel)
        rSum += r; gSum += g; bSum += b; count++

        android.graphics.Color.colorToHSV(pixel, hsv)
        val sat = hsv[1]
        val value = hsv[2]
        // Favor rich mid-bright accents over muddy darks or washed-out whites
        if (value in 0.22f..0.92f && sat >= 0.20f) {
          val score = sat * 1.6f + (1f - kotlin.math.abs(value - 0.58f))
          if (score > bestScore) {
            bestScore = score
            bestColor = pixel
          }
        }
      }
    }
    if (scaled !== source) scaled.recycle()

    val chosen = bestColor ?: if (count > 0) {
      android.graphics.Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    } else return null

    // Keep accent readable against dark/light player backdrops
    android.graphics.Color.colorToHSV(chosen, hsv)
    hsv[1] = hsv[1].coerceIn(0.32f, 0.85f)
    hsv[2] = hsv[2].coerceIn(0.45f, 0.88f)
    return Color(android.graphics.Color.HSVToColor(hsv))
  }
}
