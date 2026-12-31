package ayx.enhance

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Optional HD face-restore model pack, downloaded on first use (not in APK):
 *  - GFPGAN v1.4 ONNX fp16, 170 MB, Apache-2.0 (TencentARC), Hugging Face
 *    momoapps/optimix-models, SHA-256 verified after download.
 *  - CodeFormer ONNX, 377 MB, Hugging Face zacharyhavers/crisp-local-models.
 * Total pack ~547 MB. Wi-Fi recommended; progress shown in UI.
 */
object ModelPack {

    data class Model(val fileName: String, val url: String, val sizeMb: Int, val sha256: String?)

    val MODELS = listOf(
        Model(
            "gfpgan-v1.4.onnx",
            "https://huggingface.co/momoapps/optimix-models/resolve/main/gfpgan-v1.4.onnx",
            170,
            "6b12e9428c2a0983b2726604f09c4eec9e2e250370c79946a31b139f9befc1ea",
        ),
        Model(
            "codeformer.onnx",
            "https://huggingface.co/zacharyhavers/crisp-local-models/resolve/main/codeformer_web.onnx",
            377,
            null,
        ),
    )

    val totalMb: Int get() = MODELS.sumOf { it.sizeMb }

    fun dir(context: Context): File = File(context.filesDir, "models").apply { mkdirs() }
    fun file(context: Context, model: Model): File = File(dir(context), model.fileName)
    fun isDownloaded(context: Context): Boolean =
        MODELS.all { file(context, it).let { f -> f.exists() && f.length() > 10_000_000 } }
    fun gfpganFile(context: Context): File? =
        file(context, MODELS[0]).takeIf { it.exists() && it.length() > 10_000_000 }
    fun codeFormerFile(context: Context): File? =
        file(context, MODELS[1]).takeIf { it.exists() && it.length() > 10_000_000 }

    fun delete(context: Context) { MODELS.forEach { file(context, it).delete() } }

    /** Downloads missing models. onProgress: 0..100 overall. Returns error or null. */
    suspend fun download(context: Context, onProgress: (Int) -> Unit): String? =
        withContext(Dispatchers.IO) {
            try {
                val totalBytes = MODELS.sumOf { it.sizeMb.toLong() } * 1_000_000L
                var doneBytes = 0L
                for (model in MODELS) {
                    val target = file(context, model)
                    if (target.exists() && target.length() > 10_000_000) {
                        doneBytes += model.sizeMb * 1_000_000L
                        onProgress((doneBytes * 100 / totalBytes).toInt())
                        continue
                    }
                    val part = File(dir(context), model.fileName + ".part")
                    val conn = URL(model.url).openConnection() as HttpURLConnection
                    conn.instanceFollowRedirects = true
                    conn.connectTimeout = 30_000
                    conn.readTimeout = 60_000
                    conn.connect()
                    if (conn.responseCode !in 200..299) {
                        return@withContext "Download fail: HTTP ${conn.responseCode}"
                    }
                    conn.inputStream.use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(256 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                doneBytes += n
                                onProgress((doneBytes * 100 / totalBytes).toInt().coerceAtMost(99))
                            }
                        }
                    }
                    if (model.sha256 != null && sha256(part) != model.sha256) {
                        part.delete()
                        return@withContext "Model file corrupt hai, dobara download karo"
                    }
                    if (target.exists()) target.delete()
                    if (!part.renameTo(target)) return@withContext "Model save fail hua"
                }
                onProgress(100)
                null
            } catch (e: Exception) {
                "Download fail: ${e.message ?: "network error"}"
            }
        }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
