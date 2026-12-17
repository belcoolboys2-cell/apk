package app.pushduel

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.ceil

data class Duel(
    val id: String,
    val hostId: String,
    val hostName: String,
    val guestId: String?,
    val guestName: String?,
    val inviteCode: String,
    val status: String,
    val startAt: Date,
    val endAt: Date,
    var myScore: Int = 0,
    var friendScore: Int = 0
) {
    fun daysLeft(now: Date = Date()): Long =
        maxOf(0, ceil((endAt.time - now.time).toDouble() / TimeUnit.DAYS.toMillis(1)).toLong())

    fun myTotal(now: Date = Date()): Boolean = endAt.after(now)
}

class DuelRepository(private val context: Context) {

    private val prefs = Prefs(context)

    fun isReady(): Boolean =
        prefs.isFirebaseConfigured && FirebaseApp.getApps(context).isNotEmpty()

    private fun db(): FirebaseFirestore =
        FirebaseFirestore.getInstance(FirebaseApp.getApps(context).first())

    fun newInviteCode(): String =
        UUID.randomUUID().toString().replace("-", "").take(6).uppercase()

    suspend fun createDuel(): Duel = withContext(Dispatchers.IO) {
        val now = Date()
        val end = Date(now.time + TimeUnit.DAYS.toMillis(7))
        val data = mapOf(
            "inviteCode" to newInviteCode(),
            "status" to "waiting",
            "hostId" to prefs.userId,
            "hostName" to prefs.userName.ifBlank { "Игрок" },
            "startAt" to Timestamp(now),
            "endAt" to Timestamp(end)
        )
        val ref = db().collection("duels").add(data).await()
        getDuel(ref.id) ?: throw IllegalStateException("duel not created")
    }

    suspend fun joinByCode(code: String): Duel = withContext(Dispatchers.IO) {
        val snap = db().collection("duels")
            .whereEqualTo("inviteCode", code.trim().uppercase())
            .orderBy("startAt", Query.Direction.DESCENDING)
            .limit(1)
            .get().await()
        val doc = snap.documents.firstOrNull() ?: throw NoSuchElementException("Дуэль с кодом $code не найдена")
        if (doc.getString("status") == "finished") throw IllegalStateException("Дуэль уже завершена")
        val guestId = doc.getString("guestId")
        if (guestId != null && guestId != prefs.userId) throw IllegalStateException("К дуэли уже присоединился другой игрок")
        if (guestId == null) {
            doc.reference.update(
                mapOf(
                    "guestId" to prefs.userId,
                    "guestName" to prefs.userName.ifBlank { "Игрок" },
                    "status" to "active"
                )
            ).await()
        }
        getDuel(doc.id) ?: throw IllegalStateException("Дуэль не найдена")
    }

    suspend fun getDuel(id: String): Duel? = withContext(Dispatchers.IO) {
        val doc = Tasks.await(db().collection("duels").document(id).get())
        docToDuel(doc)
    }

    fun docToDuel(doc: DocumentSnapshot): Duel? {
        val hostId = doc.getString("hostId") ?: return null
        val startAt = doc.getTimestamp("startAt")?.toDate() ?: return null
        val endAt = doc.getTimestamp("endAt")?.toDate() ?: return null
        return Duel(
            id = doc.id,
            hostId = hostId,
            hostName = doc.getString("hostName") ?: "Игрок",
            guestId = doc.getString("guestId"),
            guestName = doc.getString("guestName"),
            inviteCode = doc.getString("inviteCode") ?: "",
            status = doc.getString("status") ?: "waiting",
            startAt = startAt,
            endAt = endAt
        )
    }

    suspend fun myDuels(): List<Duel> = withContext(Dispatchers.IO) {
        val me = prefs.userId
        val db = db()
        val host = db.collection("duels").whereEqualTo("hostId", me).get().await().documents
        val guest = db.collection("duels").whereEqualTo("guestId", me).get().await().documents
        host.plus(guest).mapNotNull { docToDuel(it) }.sortedByDescending { it.startAt }
    }

    suspend fun loadScores(duel: Duel): Duel = withContext(Dispatchers.IO) {
        val me = prefs.userId
        val friendId = if (duel.hostId == me) duel.guestId else duel.hostId
        val scores = Tasks.await(db().collection("duels").document(duel.id).collection("scores").get())
        duel.myScore = scores.documents.firstOrNull { it.id == me }?.getLong("total")?.toInt() ?: 0
        duel.friendScore = friendId
            ?.let { fid -> scores.documents.firstOrNull { it.id == fid }?.getLong("total")?.toInt() }
            ?: 0
        duel
    }

    suspend fun pushScore(duelId: String, total: Int) = withContext(Dispatchers.IO) {
        db().collection("duels").document(duelId)
            .collection("scores").document(prefs.userId)
            .set(
                mapOf(
                    "name" to prefs.userName.ifBlank { "Игрок" },
                    "total" to total,
                    "updatedAt" to Timestamp(Date())
                )
            ).await()
    }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { if (cont.isActive) cont.resume(it) }
            addOnFailureListener { if (cont.isActive) cont.cancel(it) }
        }
}
