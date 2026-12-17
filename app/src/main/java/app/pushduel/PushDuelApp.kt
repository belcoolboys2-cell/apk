package app.pushduel

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

class PushDuelApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val prefs = Prefs(this)
        if (prefs.isFirebaseConfigured && FirebaseApp.getApps(this).isEmpty()) {
            try {
                val options = FirebaseOptions.Builder()
                    .setApiKey(prefs.fbApiKey!!)
                    .setProjectId(prefs.fbProjectId!!)
                    .setApplicationId(prefs.fbAppId!!)
                    .apply { prefs.fbSenderId?.let { setGcmSenderId(it) } }
                    .build()
                FirebaseApp.initializeApp(this, options)
            } catch (e: Exception) {
                // Firebase will stay unconfigured; duels screen shows a hint
            }
        }
        WidgetSyncScheduler.schedule(this)
    }
}
