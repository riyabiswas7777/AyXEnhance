package ayx.enhance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * HD face restore with the downloaded model pack (GFPGAN v1.4 / CodeFormer
 * ONNX, input 512x512 RGB -1..1 face crop). Face crop auto-detected,
 * restored face feather-blended back. Any failure returns null and the
 * normal Real-ESRGAN pipeline result is used.
 */
object FaceRestoreEngine {

    fun restore(context: Context, source: Bitmap, detected: PhotoDetect.Result): Bitmap? {
        val modelFile = ModelPack.gfpganFile(context) ?: ModelPack.codeFormerFile(context)
            ?: return null
        val center = detected.faceCenter ?: return null
        return try {
            runModel(modelFile, source, center.x, center.y, detected.faceRadius)
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    private fun runModel(
        modelFile: File, source: Bitmap, cx: Float, cy: Float, faceRadius: Float,
    ): Bitmap? {
        val w = source.width
        val h = source.height
        // Face crop: generous box around detected face (eyes distance ~0.4 of face width).
        val half = max(faceRadius * w * 1.9f, min(w, h) * 0.22f)
        val left = (cx * w - half).roundToInt().coerceIn(0, w - 1)
        val top = (cy * h - half * 1.15f).roundToInt().coerceIn(0, h - 1)
        val right = (cx * w + half).roundToInt().coerceIn(left + 1, w)
        val bottom = (cy * h + half * 1.15f).roundToInt().coerceIn(top + 1, h)
        val crop = Bitmap.createBitmap(source, left, top, right - left, bottom - top)
        val input512 = Bitmap.createScaledBitmap(crop, 512, 512, true)

        val pixels = IntArray(512 * 512)
        input512.getPixels(pixels, 0, 512, 0, 0, 512, 512)
        val data = FloatArray(3 * 512 * 512)
        for (i in pixels.indices) {
            val p = pixels[i]
            data[i] = ((p shr 16 and 0xFF) / 127.5f) - 1f
            data[512 * 512 + i] = ((p shr 8 and 0xFF) / 127.5f) - 1f
            data[2 * 512 * 512 + i] = ((p and 0xFF) / 127.5f) - 1f
        }

        val env = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(4)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val restored512: Bitmap
        env.createSession(modelFile.absolutePath, options).use { session ->
            val inputName = session.inputNames.first()
            OnnxTensor.createTensor(
                env, FloatBuffer.wrap(data), longArrayOf(1, 3, 512, 512)
            ).use { tensor ->
                val inputs = mutableMapOf<String, OnnxTensor>(inputName to tensor)
                // CodeFormer takes a fidelity weight as second input.
                val extra = session.inputNames.drop(1)
                var weightTensor: OnnxTensor? = null
                if (extra.isNotEmpty()) {
                    weightTensor = OnnxTensor.createTensor(
                        env, FloatBuffer.wrap(floatArrayOf(0.7f)), longArrayOf(1)
                    )
                    inputs[extra.first()] = weightTensor
                }
                try {
                    session.run(inputs).use { result ->
                        @Suppress("UNCHECKED_CAST")
                        val out = result[0].value as Array<Array<Array<FloatArray>>>
                        val outPixels = IntArray(512 * 512)
                        for (y in 0 until 512) {
                            for (x in 0 until 512) {
                                val r = ((out[0][0][y][x] + 1f) * 127.5f).roundToInt().coerceIn(0, 255)
                                val g = ((out[0][1][y][x] + 1f) * 127.5f).roundToInt().coerceIn(0, 255)
                                val b = ((out[0][2][y][x] + 1f) * 127.5f).roundToInt().coerceIn(0, 255)
                                outPixels[y * 512 + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                            }
                        }
                        restored512 = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                        restored512.setPixels(outPixels, 0, 512, 0, 0, 512, 512)
                    }
                } finally {
                    weightTensor?.close()
                }
            }
        }

        // Feather-blend restored crop back over the photo.
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val restoredCrop = Bitmap.createScaledBitmap(restored512, right - left, bottom - top, true)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                (left + right) / 2f, (top + bottom) / 2f,
                max(right - left, bottom - top) / 2f,
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00FFFFFF),
                floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP,
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        val layer = canvas.saveLayer(
            Rect(left, top, right, bottom).let {
                android.graphics.RectF(it)
            }, null
        )
        canvas.drawBitmap(restoredCrop, left.toFloat(), top.toFloat(), null)
        canvas.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), maskPaint)
        canvas.restoreToCount(layer)
        return out
    }
}
