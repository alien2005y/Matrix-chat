package ir.pitist.chat.data

import android.content.Context

/**
 * ذخیره نشست ورود در حافظه خصوصی اپ.
 * توجه: نسخه اول بدون رمزنگاری با Android Keystore است (در نقشه راه).
 */
class SessionStore(context: Context) {

    data class Saved(
        val accessToken: String,
        val refreshToken: String?,
        val userId: String,
        val deviceId: String,
        val homeserverUrl: String,
        val slidingSyncVersion: String = "UNSTABLE",
    )

    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    fun load(): Saved? {
        val token = prefs.getString("accessToken", null) ?: return null
        val user = prefs.getString("userId", null) ?: return null
        val device = prefs.getString("deviceId", null) ?: return null
        val url = prefs.getString("homeserverUrl", null) ?: return null
        val sliding = prefs.getString("slidingSyncVersion", null) ?: "UNSTABLE"
        return Saved(token, prefs.getString("refreshToken", null), user, device, url, sliding)
    }

    fun save(s: Saved) {
        prefs.edit()
            .putString("accessToken", s.accessToken)
            .putString("refreshToken", s.refreshToken)
            .putString("userId", s.userId)
            .putString("deviceId", s.deviceId)
            .putString("homeserverUrl", s.homeserverUrl)
            .putString("slidingSyncVersion", s.slidingSyncVersion)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    fun hasSession(): Boolean = prefs.getString("accessToken", null) != null
}
