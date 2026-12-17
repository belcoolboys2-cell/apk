package app.pushduel

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Date

class DuelWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        renderCached(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun renderCached(context: Context, manager: AppWidgetManager?, ids: IntArray?) {
            val mgr = manager ?: AppWidgetManager.getInstance(context)
            val widgetIds = ids ?: mgr.getAppWidgetIds(ComponentName(context, DuelWidgetProvider::class.java))
            val cache = JSONObject(context.getSharedPreferences("pushduel", Context.MODE_PRIVATE)
                .getString("widget_cache", "{}") ?: "{}")
            val views = RemoteViews(context.packageName, R.layout.widget_duel)
            views.setTextViewText(R.id.widget_me, cache.optInt("me", 0).toString())
            views.setTextViewText(R.id.widget_friend, cache.optInt("friend", 0).toString())
            views.setTextViewText(R.id.widget_me_name, cache.optString("meName", "Ты"))
            views.setTextViewText(R.id.widget_friend_name, cache.optString("friendName", "Друг"))
            val days = cache.optLong("days", -1)
            views.setTextViewText(R.id.widget_days, if (days >= 0) "$days дн" else "нет дуэли")
            val intent = Intent(context, MainActivity::class.java)
            views.setOnClickPendingIntent(
                R.id.widget_title,
                PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            )
            mgr.updateAppWidget(widgetIds, views)
        }

        fun refresh(context: Context) {
            val repo = DuelRepository(context)
            if (!repo.isReady()) {
                renderCached(context, null, null)
                return
            }
            scope.launch {
                val state = withContext(Dispatchers.IO) {
                    try {
                        val prefs = Prefs(context)
                        val me = prefs.userId
                        val duels = repo.myDuels().filter { it.myTotal() }
                        val duel = duels.maxByOrNull { it.endAt }
                        if (duel == null) {
                            JSONObject().put("me", 0).put("friend", 0).put("days", -1)
                        } else {
                            repo.loadScores(duel)
                            val myName = prefs.userName.ifBlank { "Ты" }
                            val friendName = if (duel.hostId == me) duel.guestName ?: "Друг" else duel.hostName
                            JSONObject()
                                .put("me", duel.myScore)
                                .put("friend", duel.friendScore)
                                .put("meName", myName)
                                .put("friendName", friendName)
                                .put("days", duel.daysLeft())
                        }
                    } catch (e: Exception) {
                        JSONObject()
                    }
                }
                if (state.length() > 0) {
                    context.getSharedPreferences("pushduel", Context.MODE_PRIVATE)
                        .edit().putString("widget_cache", state.toString()).apply()
                }
                renderCached(context, null, null)
            }
        }
    }
}
