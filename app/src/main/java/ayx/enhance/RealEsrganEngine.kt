package ayx.enhance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Real on-device AI super-resolution: Real-ESRGAN-General-x4v3 (SRVGGNetCompact,
 * BSD-3-Clause, upstream xinntao/Real-ESRGAN) exported to TFLite, bundled in
 * assets/real_esrgan_x4v3.tflite (4.7 MB, from john-rocky/LiteRT-Models v1).
 *
 * Model contract: input [1,128,128,3] float32 NHWC RGB 0..1,
 * output [1,512,512,3] float32 NHWC RGB 0..1 (4x). Larger photos are split
 * into 128px tiles with 16px overlap; each tile contributes its centre region
 * (overlap margins cropped) so seams do not show.
 *
 * The photo never leaves the phone. Any failure (model load, OOM, shape
 * mismatch) returns null and the caller falls back to the colour pipeline.
 */
object RealEsrganEngine {

    private const val MODEL_ASSET = "real_esrgan_x4v3.tflite"
    private const val OVERLAP = 16
    // Cap model-input pixels so tile count / output bitmap stay phone-safe.
    private const val MAX_INPUT_PIXELS = 1_000_000.0
    private const val MAX_INPUT_LONG_SIDE = 1280.0

    @Volatile
    private var interpreter: Interpreter? = null

    @Synchronized
    private fun interpreter(context: Context): Interpreter {
        interpreter?.let { return it }
        val fd = context.assets.openFd(MODEL_ASSET)
        val buffer: ByteBuffer = FileInputStream(fd.fileDescriptor).use { stream ->
            stream.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        }
        val options = Interpreter.Options().apply {
            setNumThreads(max(2, min(4, Runtime.getRuntime().availableProcessors())))
            @Suppress("DEPRECATION")
            setUseXNNPACK(true)
        }
        return Interpreter(buffer, options).also { interpreter = it }
    }

    /**
     * AI-upscale [source] towards [targetW]x[targetH] (model produces 4x of its
     * input, then we scale to the exact target). Returns null on any failure.
     */
    fun upscale(
        context: Context,
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        onProgress: (Int) -> Unit = {},
    ): Bitmap? {
        var modelInput: Bitmap? = null
        var modelOutput: Bitmap? = null
        return try {
            val interp = interpreter(context)
            val inShape = interp.getInputTensor(0).shape()   // [1,128,128,3]
            val outShape = interp.getOutputTensor(0).shape() // [1,512,512,3]
            require(interp.getInputTensor(0).dataType() == DataType.FLOAT32)
            require(inShape.size == 4 && outShape.size == 4 && inShape[3] == 3)
            val tile = inShape[1]
            val outTile = outShape[1]
            require(tile > OVERLAP && outTile % tile == 0)
            val scale = outTile / tile

            modelInput = prepareInput(source, tile)
            val inW = modelInput.width
            val inH = modelInput.height
            modelOutput = Bitmap.createBitmap(inW * scale, inH * scale, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(modelOutput)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)

            val xs = tileStarts(inW, tile)
            val ys = tileStarts(inH, tile)
            val total = xs.size * ys.size
            var done = 0

            val inputBuffer = ByteBuffer
                .allocateDirect(tile * tile * 3 * 4)
                .order(ByteOrder.nativeOrder())
            val outputBuffer = ByteBuffer
                .allocateDirect(outTile * outTile * 3 * 4)
                .order(ByteOrder.nativeOrder())
            val tilePixels = IntArray(tile * tile)
            val outPixels = IntArray(outTile * outTile)

            for ((yi, ty) in ys.withIndex()) {
                for ((xi, tx) in xs.withIndex()) {
                    // --- fill input tile (RGB float 0..1, NHWC) ---
                    modelInput.getPixels(tilePixels, 0, tile, tx, ty, tile, tile)
                    inputBuffer.rewind()
                    for (p in tilePixels) {
                        inputBuffer.putFloat(((p shr 16) and 0xFF) / 255f)
                        inputBuffer.putFloat(((p shr 8) and 0xFF) / 255f)
                        inputBuffer.putFloat((p and 0xFF) / 255f)
                    }
                    inputBuffer.rewind()
                    outputBuffer.rewind()
                    interp.run(inputBuffer, outputBuffer)

                    // --- output tile -> bitmap pixels ---
                    outputBuffer.rewind()
                    val floats = outputBuffer.asFloatBuffer()
                    for (i in outPixels.indices) {
                        val r = (floats.get() * 255f).roundToInt().coerceIn(0, 255)
                        val g = (floats.get() * 255f).roundToInt().coerceIn(0, 255)
                        val b = (floats.get() * 255f).roundToInt().coerceIn(0, 255)
                        outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    val tileBitmap = Bitmap.createBitmap(outTile, outTile, Bitmap.Config.ARGB_8888)
                    tileBitmap.setPixels(outPixels, 0, outTile, 0, 0, outTile, outTile)

                    // --- paste centre region only (crop overlap margins) ---
                    // Split each overlap at its midpoint (last tile may
                    // overlap more than OVERLAP, so compute from neighbours).
                    val left = if (xi == 0) 0 else (xs[xi - 1] + tile + tx) / 2 - tx
                    val top = if (yi == 0) 0 else (ys[yi - 1] + tile + ty) / 2 - ty
                    val right = if (xi == xs.lastIndex) tile else (tx + tile + xs[xi + 1]) / 2 - tx
                    val bottom = if (yi == ys.lastIndex) tile else (ty + tile + ys[yi + 1]) / 2 - ty
                    val srcRect = Rect(left * scale, top * scale, right * scale, bottom * scale)
                    val dstRect = Rect(
                        (tx + left) * scale, (ty + top) * scale,
                        (tx + right) * scale, (ty + bottom) * scale,
                    )
                    canvas.drawBitmap(tileBitmap, srcRect, dstRect, paint)
                    tileBitmap.recycle()

                    done++
                    onProgress((done * 100) / total)
                }
            }

            val result = if (modelOutput.width == targetW && modelOutput.height == targetH) {
                modelOutput
            } else {
                Bitmap.createScaledBitmap(modelOutput, targetW, targetH, true)
            }
            if (result !== modelOutput) modelOutput.recycle()
            modelOutput = null
            result
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        } finally {
            if (modelInput != null && modelInput !== source) modelInput.recycle()
            modelOutput?.recycle()
        }
    }

    /** Downscale huge photos so tile count stays sane; pad tiny ones to a tile. */
    private fun prepareInput(source: Bitmap, tile: Int): Bitmap {
        val longSide = max(source.width, source.height).toDouble()
        val pixels = source.width.toDouble() * source.height.toDouble()
        var factor = min(1.0, MAX_INPUT_LONG_SIDE / longSide)
        factor = min(factor, sqrt(MAX_INPUT_PIXELS / pixels))
        var w = max(1, (source.width * factor).roundToInt())
        var h = max(1, (source.height * factor).roundToInt())
        // Model needs at least one full tile in each dimension.
        if (w < tile || h < tile) {
            val up = max(tile.toDouble() / w, tile.toDouble() / h)
            w = ceil(w * up).toInt()
            h = ceil(h * up).toInt()
        }
        if (w == source.width && h == source.height) return source
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    private fun tileStarts(length: Int, tile: Int): List<Int> {
        if (length <= tile) return listOf(0)
        val stride = tile - OVERLAP
        val starts = mutableListOf<Int>()
        var pos = 0
        while (pos + tile < length) {
            starts.add(pos)
            pos += stride
        }
        val last = length - tile
        if (starts.lastOrNull() != last) starts.add(last)
        return starts
    }
}
