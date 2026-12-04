package org.systemoverload.team.data

import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import org.systemoverload.team.model.*

/** A notification one of the two owners sent from the app: broadcasts/{id}. The app only writes the request; the Slack bot
 *  (slack-bot/lib/push.mjs) sends it to the phones and writes back how many it reached. Only the owners can write or read these. */
data class Broadcast(val id: String, val title: String, val body: String, val byName: String, val at: Double, val status: String, val phones: Int) {
    constructor(id: String, d: Doc) : this(id, d.str("title"), d.str("body"), d.str("byName"), d.num("at"), d.str("status"), d.num("phones").toInt())
    val statusLabel get() = when (status) {
        "sent" -> if (phones == 1) "Sent to 1 phone" else "Sent to $phones phones"
        "expired" -> "Not sent (the server was off)"
        else -> "Waiting to send"
    }
}

/** Everyone approved, by name: who can get a notification. */
val AppModel.notifiablePeople: List<Person> get() = users.filter { it.role.rank >= Role.viewer.rank }.sortedBy { it.name.lowercase() }

/** No [uids] = everyone. */
suspend fun AppModel.sendBroadcast(title: String, body: String, uids: List<String>) {
    if (!isOwner) return
    db.collection("broadcasts").add(mapOf(
        "title" to title, "body" to body, "uids" to uids, "by" to uid, "byName" to (profile?.name ?: authName), "at" to nowMs, "status" to "new",
    )).await()
}

/** The last 20 sent, newest first (owners only). */
fun AppModel.wantBroadcasts() {
    if (!isOwner) return
    lazyListen("broadcasts", db.collection("broadcasts").orderBy("at", Query.Direction.DESCENDING).limit(20)) { d ->
        broadcasts = d.map { Broadcast(it.id, it.data ?: emptyMap()) }
    }
}

/** An owner changing one kind of notification for someone else. The rules allow it because owners are admins. */
fun AppModel.setPush(kind: PushKind, on: Boolean, person: Person) {
    if (!isOwner) return
    db.document("users/${person.id}").update("push.${kind.name}", on).addOnFailureListener { toast = AppModel.friendly(it) }
}

/** Deleting an account: what Who's Online kept about this phone goes too. */
suspend fun AppModel.forgetPresence(me: String) {
    stopPresenceUpdates()
    runCatching { db.document("presence/$me").delete().await() }
}
