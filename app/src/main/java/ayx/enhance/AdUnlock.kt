package ayx.enhance

import android.content.Context

/**
 * Ads-unlock watch time, same pattern as the imayx.in backend apps:
 * first install gets [FREE_TRIAL_MS] free, after that one verified ad
 * watch grants [AD_REWARD_MS].
 *
 * Server pattern (imayx.in/api/v1): register device -> trial balance,
 * POST /ads/start -> single-use session, ad-network S2S callback credits
 * expires_at = max(now, current) + reward. [BACKEND_BASE] is where that
 * verification lands; until the provider SDK is wired, [grantAdReward]
 * is only called from the ad-completion callback in the UI layer.
 */
object AdUnlock {
    const val FREE_TRIAL_MS = 90L * 60L * 1000L        // 1.5 hours
    const val AD_REWARD_MS = 2L * 60L * 60L * 1000L    // 1 ad = 2 hours
    const val BACKEND_BASE = "https://imayx.in/api/v1"

    private const val PREFS = "ayx_enhance_unlock"
    private const val KEY_FIRST_INSTALL = "first_install_at"
    private const val KEY_UNLOCKED_UNTIL = "unlocked_until"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Epoch ms until which the app is unlocked. Starts the trial on first call. */
    fun unlockedUntil(context: Context): Long {
        val p = prefs(context)
        var until = p.getLong(KEY_UNLOCKED_UNTIL, 0L)
        if (until == 0L) {
            val now = System.currentTimeMillis()
            if (p.getLong(KEY_FIRST_INSTALL, 0L) == 0L) {
                p.edit().putLong(KEY_FIRST_INSTALL, now).apply()
            }
            until = now + FREE_TRIAL_MS
            p.edit().putLong(KEY_UNLOCKED_UNTIL, until).apply()
        }
        return until
    }

    fun remainingMs(context: Context): Long =
        (unlockedUntil(context) - System.currentTimeMillis()).coerceAtLeast(0L)

    fun isLocked(context: Context): Boolean = remainingMs(context) <= 0L

    /** Credit one verified ad watch. Stacks on top of remaining time. */
    fun grantAdReward(context: Context): Long {
        val now = System.currentTimeMillis()
        val until = maxOf(now, unlockedUntil(context)) + AD_REWARD_MS
        prefs(context).edit().putLong(KEY_UNLOCKED_UNTIL, until).apply()
        return until
    }

    fun formatRemaining(ms: Long): String {
        val totalMin = (ms / 60_000L).toInt()
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m left"
            h > 0 -> "${h}h left"
            m > 0 -> "${m}m left"
            else -> "Locked"
        }
    }
}
