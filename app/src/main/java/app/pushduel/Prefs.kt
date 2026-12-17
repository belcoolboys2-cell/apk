package app.pushduel

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.util.UUID

class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("pushduel", Context.MODE_PRIVATE)

    var userId: String
        get() = sp.getString(KEY_USER_ID, null) ?: UUID.randomUUID().toString().also { sp.edit().putString(KEY_USER_ID, it).apply() }
        set(v) = sp.edit().putString(KEY_USER_ID, v).apply()

    var userName: String
        get() = sp.getString(KEY_NAME, "") ?: ""
        set(v) = sp.edit().putString(KEY_NAME, v).apply()

    var fbApiKey: String?
        get() = sp.getString(KEY_FB_KEY, null)
        set(v) = sp.edit().putString(KEY_FB_KEY, v).apply()

    var fbProjectId: String?
        get() = sp.getString(KEY_FB_PROJECT, null)
        set(v) = sp.edit().putString(KEY_FB_PROJECT, v).apply()

    var fbAppId: String?
        get() = sp.getString(KEY_FB_APP, null)
        set(v) = sp.edit().putString(KEY_FB_APP, v).apply()

    var fbSenderId: String?
        get() = sp.getString(KEY_FB_SENDER, null)
        set(v) = sp.edit().putString(KEY_FB_SENDER, v).apply()

    var today: String
        get() = sp.getString(KEY_TODAY, "") ?: ""
        set(v) = sp.edit().putString(KEY_TODAY, v).apply()

    var todayCount: Int
        get() = sp.getInt(KEY_TODAY_COUNT, 0)
        set(v) = sp.edit().putInt(KEY_TODAY_COUNT, v).apply()

    var totalCount: Int
        get() = sp.getInt(KEY_TOTAL_COUNT, 0)
        set(v) = sp.edit().putInt(KEY_TOTAL_COUNT, v).apply()

    val isFirebaseConfigured: Boolean
        get() = !fbApiKey.isNullOrBlank() && !fbProjectId.isNullOrBlank() && !fbAppId.isNullOrBlank()

    fun applyFirebaseJson(json: String): Boolean {
        return try {
            val o = JSONObject(json.trim())
            fbApiKey = o.getString("apiKey")
            fbProjectId = o.getString("projectId")
            fbAppId = o.getString("appId")
            fbSenderId = o.optString("messagingSenderId", null)
            isFirebaseConfigured
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        private const val KEY_USER_ID = "user_id"
        private const val KEY_NAME = "user_name"
        private const val KEY_FB_KEY = "fb_api_key"
        private const val KEY_FB_PROJECT = "fb_project"
        private const val KEY_FB_APP = "fb_app_id"
        private const val KEY_FB_SENDER = "fb_sender"
        private const val KEY_TODAY = "today"
        private const val KEY_TODAY_COUNT = "today_count"
        private const val KEY_TOTAL_COUNT = "total_count"
    }
}
