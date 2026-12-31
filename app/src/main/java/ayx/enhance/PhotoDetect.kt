package ayx.enhance

import android.graphics.Bitmap
import android.graphics.PointF
import android.media.FaceDetector

/** Default auto-adjust: photo type khud detect hota hai, user ko kuch set nahi karna. */
object PhotoDetect {
    data class Result(val faceCount: Int, val faceCenter: PointF?, val faceRadius: Float)

    fun detect(bitmap: Bitmap): Result {
        return try {
            val targetW = bitmap.width.coerceAtMost(640).let { it - it % 2 }.coerceAtLeast(2)
            val targetH = (bitmap.height * targetW / bitmap.width).coerceAtLeast(2)
            val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
            val rgb = scaled.copy(Bitmap.Config.RGB_565, false)
            val faces = arrayOfNulls<FaceDetector.Face>(4)
            val count = FaceDetector(rgb.width, rgb.height, 4).findFaces(rgb, faces)
            val first = faces.firstOrNull()
            if (count > 0 && first != null) {
                val mid = PointF()
                first.getMidPoint(mid)
                Result(count, PointF(mid.x / rgb.width, mid.y / rgb.height),
                    first.eyesDistance() / rgb.width)
            } else Result(0, null, 0f)
        } catch (e: Exception) {
            Result(0, null, 0f)
        }
    }
}
