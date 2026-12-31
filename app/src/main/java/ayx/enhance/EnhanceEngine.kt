package ayx.enhance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class EnhanceSettings(
    val sharpness: Float = 0.65f,   // 0..1
    val contrast: Float = 0.18f,    // 0..1
    val saturation: Float = 0.16f,  // 0..1
    val brightness: Float = 0.04f,  // 0..1
    val upscale2x: Boolean = true,
)

/**
 * On-device enhancer. No photo ever leaves the phone.
 *
 * Pipeline: Real-ESRGAN-General-x4v3 AI super-resolution on-device
 * ([RealEsrganEngine], target capped at 4096px long side) -> colour grade
 * (contrast/saturation/brightness via ColorMatrix) -> mild unsharp detail.
 * If the AI model fails for any reason, falls back to plain 2x scale +
 * colour grade so Enhance always produces a result.
 */
object EnhanceEngine {

    suspend fun enhance(
        context: Context,
        source: Bitmap,
        settings: EnhanceSettings,
        onProgress: (Int) -> Unit = {},
    ): Bitmap = withContext(Dispatchers.Default) {
        val longSide = max(source.width, source.height)
        val factor = min(if (settings.upscale2x) 2f else 1f, 4096f / longSide)
        val targetW = max(1, (source.width * factor).roundToInt())
        val targetH = max(1, (source.height * factor).roundToInt())

        val ai = RealEsrganEngine.upscale(context, source, targetW, targetH, onProgress)
        val base = ai ?: upscale(source, settings.upscale2x)
        val graded = colourGrade(base, settings)
        if (base !== source && base !== graded) base.recycle()
        // AI output already has detail; sharpen only mildly on top of it.
        val sharp = sharpen(graded, if (ai != null) settings.sharpness * 0.35f else settings.sharpness)
        if (sharp !== graded) graded.recycle()
        sharp
    }

    private fun upscale(source: Bitmap, enabled: Boolean): Bitmap {
        if (!enabled) return source
        val longSide = max(source.width, source.height)
        val factor = min(2f, 4096f / longSide)
        if (factor <= 1.05f) return source
        val w = (source.width * factor).roundToInt().coerceAtLeast(1)
        val h = (source.height * factor).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    private fun colourGrade(source: Bitmap, s: EnhanceSettings): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val contrast = 1f + s.contrast * 0.9f
        val translate = (-0.5f * contrast + 0.5f + s.brightness * 0.35f) * 255f
        val matrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        matrix.postConcat(ColorMatrix().apply { setSaturation(1f + s.saturation * 1.1f) })
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        Canvas(out).drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /** 3x3 unsharp convolution. Amount 0 returns the input untouched. */
    private fun sharpen(source: Bitmap, amount: Float): Bitmap {
        if (amount <= 0.01f) return source
        val w = source.width
        val h = source.height
        if (w < 3 || h < 3) return source
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val dst = src.copyOf()
        val k = amount * 1.6f
        val center = 1f + 4f * k
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val c = src[i]
                val up = src[i - w]
                val down = src[i + w]
                val left = src[i - 1]
                val right = src[i + 1]
                var r = 0; var g = 0; var b = 0
                // unrolled per-channel convolution
                r = ((c shr 16 and 0xFF) * center - k * ((up shr 16 and 0xFF) + (down shr 16 and 0xFF) + (left shr 16 and 0xFF) + (right shr 16 and 0xFF))).roundToInt()
                g = ((c shr 8 and 0xFF) * center - k * ((up shr 8 and 0xFF) + (down shr 8 and 0xFF) + (left shr 8 and 0xFF) + (right shr 8 and 0xFF))).roundToInt()
                b = ((c and 0xFF) * center - k * ((up and 0xFF) + (down and 0xFF) + (left and 0xFF) + (right and 0xFF))).roundToInt()
                dst[i] = (c and 0xFF000000.toInt()) or
                    (r.coerceIn(0, 255) shl 16) or
                    (g.coerceIn(0, 255) shl 8) or
                    b.coerceIn(0, 255)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(dst, 0, w, 0, 0, w, h)
        return out
    }
}
