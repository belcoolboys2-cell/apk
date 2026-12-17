package app.pushduel

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ScoreStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun todayKey(now: Date = Date()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)

    fun addPushUp(context: Context): Int {
        val prefs = Prefs(context)
        val today = todayKey()
        if (prefs.today != today) {
            prefs.today = today
            prefs.todayCount = 0
        }
        prefs.todayCount = prefs.todayCount + 1
        prefs.totalCount = prefs.totalCount + 1
        syncDuels(context, prefs.totalCount)
        return prefs.todayCount
    }

    fun currentToday(context: Context): Int {
        val prefs = Prefs(context)
        if (prefs.today != todayKey()) {
            prefs.today = todayKey()
            prefs.todayCount = 0
        }
        return prefs.todayCount
    }

    fun syncDuels(context: Context, total: Int) {
        val repo = DuelRepository(context)
        if (!repo.isReady()) return
        scope.launch {
            try {
                repo.myDuels().filter { it.status == "active" }.forEach { repo.pushScore(it.id, total) }
            } catch (e: Exception) {
                // offline: Firestore cache will retry on next sync
            }
        }
    }
}
