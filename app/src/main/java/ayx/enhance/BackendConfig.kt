package ayx.enhance

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Backend control: imayx.in admin panel (AyX Enhance section) se UI + feature
 * config. App launch par GET /api/enhance/config, offline ho to last saved.
 */
data class BackendConfig(
    val accentColor: String = "#25D366",
    val cardCornerDp: Int = 28,
    val bannerText: String = "",
    val backgroundBlurDefault: Boolean = true,
    val blurStrength: Int = 60,
    val upscaleDefault: Boolean = true,
    val modelPackEnabled: Boolean = true,
    val freeTrialMinutes: Int = 90,
    val rewardMinutesPerAd: Int = 120,
    val forceLock: Boolean = false,
) {
    companion object {
        private const val URL_CONFIG = "https://imayx.in/api/enhance/config"
        private const val PREFS = "enhance_backend_config"

        fun cached(context: Context): BackendConfig {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("config", null) ?: return BackendConfig()
            return try { parse(JSONObject(raw)) } catch (e: Exception) { BackendConfig() }
        }

        suspend fun fetch(context: Context): BackendConfig = withContext(Dispatchers.IO) {
            try {
                val conn = URL(URL_CONFIG).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val cfgJson = JSONObject(body).optJSONObject("config") ?: return@withContext cached(context)
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString("config", cfgJson.toString()).apply()
                parse(cfgJson)
            } catch (e: Exception) {
                cached(context)
            }
        }

        private fun parse(o: JSONObject): BackendConfig = BackendConfig(
            accentColor = o.optString("accentColor", "#25D366"),
            cardCornerDp = o.optInt("cardCornerDp", 28).coerceIn(8, 40),
            bannerText = o.optString("bannerText", ""),
            backgroundBlurDefault = o.optBoolean("backgroundBlurDefault", true),
            blurStrength = o.optInt("blurStrength", 60).coerceIn(0, 100),
            upscaleDefault = o.optBoolean("upscaleDefault", true),
            modelPackEnabled = o.optBoolean("modelPackEnabled", true),
            freeTrialMinutes = o.optInt("freeTrialMinutes", 90),
            rewardMinutesPerAd = o.optInt("rewardMinutesPerAd", 120),
            forceLock = o.optBoolean("forceLock", false),
        )
    }
}
