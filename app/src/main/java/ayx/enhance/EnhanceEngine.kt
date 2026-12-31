package ayx.enhance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class EnhanceSettings(
    val upscale2x: Boolean = true,
    val backgroundBlur: Boolean = true,
    val blurStrength: Float = 0.6f, // 0..1
)

/**
 * Sab default auto-adjust model se hota hai, user ko kuch set nahi karna:
 * photo type/face auto-detect -> Real-ESRGAN AI upscale -> HD face restore
 * (model pack download ho to GFPGAN/CodeFormer) -> background bokeh blur
 * (subject sharp) -> halki detail sharpen. Photo phone se bahar nahi jati.
 */
object EnhanceEngine {

    suspend fun enhance(
        context: Context,
        source: Bitmap,
        settings: EnhanceSettings,
        onProgress: (Int) -> Unit = {},
    ): Bitmap = withContext(Dispatchers.Default) {
        val detected = PhotoDetect.detect(source)
        val longSide = max(source.width, source.height)
        val factor = min(if (settings.upscale2x) 2f else 1f, 4096f / longSide)
        val targetW = max(1, (source.width * factor).roundToInt())
        val targetH = max(1, (source.height * factor).roundToInt())

        val ai = RealEsrganEngine.upscale(context, source, targetW, targetH, onProgress)
        var result = ai ?: upscale(source, settings.upscale2x)

        // HD face restore, sirf jab model pack download ho.
        if (detected.faceCount > 0 && ModelPack.isDownloaded(context)) {
            val restored = FaceRestoreEngine.restore(context, result, detected)
            if (restored != null) {
                if (result !== source) result.recycle()
                result = restored
            }
        }

        if (settings.backgroundBlur && settings.blurStrength > 0.02f) {
            val blurred = backgroundBlur(result, detected, settings.blurStrength)
            if (blurred !== result) {
                if (result !== source) result.recycle()
                result = blurred
            }
        }

        val sharp = sharpen(result, 0.22f)
        if (sharp !== result && result !== source) result.recycle()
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

    /**
     * Portrait bokeh: poori photo blur, subject (face ke aas-paas ka hissa,
     * face na mile to center) sharp, feather mask se blend.
     */
    private fun backgroundBlur(
        source: Bitmap, detected: PhotoDetect.Result, strength: Float,
    ): Bitmap {
        val w = source.width
        val h = source.height
        // Downscale-upscale blur, strength se radius control.
        val scale = (1f - strength * 0.92f).coerceIn(0.04f, 0.5f)
        val smallW = max(8, (w * scale).roundToInt())
        val smallH = max(8, (h * scale).roundToInt())
        var blurred = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        // Do pass aur smooth bokeh ke liye.
        blurred = Bitmap.createScaledBitmap(blurred, max(8, smallW / 2), max(8, smallH / 2), true)
        blurred = Bitmap.createScaledBitmap(blurred, w, h, true)

        val cx = (detected.faceCenter?.x ?: 0.5f) * w
        val cy = (detected.faceCenter?.y ?: 0.42f) * h
        val radius = if (detected.faceCount > 0) {
            max(detected.faceRadius * w * 4.2f, min(w, h) * 0.42f)
        } else min(w, h) * 0.55f

        val out = blurred.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val layer = canvas.saveLayer(RectF(0f, 0f, w.toFloat(), h.toFloat()), null)
        canvas.drawBitmap(source, 0f, 0f, null)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00FFFFFF),
                floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP,
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskPaint)
        canvas.restoreToCount(layer)
        return out
    }

    /** 3x3 unsharp convolution. */
    private fun sharpen(source: Bitmap, amount: Float): Bitmap {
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
                val r = ((c shr 16 and 0xFF) * center - k * ((up shr 16 and 0xFF) + (down shr 16 and 0xFF) + (left shr 16 and 0xFF) + (right shr 16 and 0xFF))).roundToInt()
                val g = ((c shr 8 and 0xFF) * center - k * ((up shr 8 and 0xFF) + (down shr 8 and 0xFF) + (left shr 8 and 0xFF) + (right shr 8 and 0xFF))).roundToInt()
                val b = ((c and 0xFF) * center - k * ((up and 0xFF) + (down and 0xFF) + (left and 0xFF) + (right and 0xFF))).roundToInt()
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
