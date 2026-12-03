package org.systemoverload.team.data

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.systemoverload.team.model.*

/** Who is in the app right now: presence/{uid}, written once a minute while the app is open; only the two owners read it. */
data class PresenceEntry(val id: String, val name: String, val platform: String, val version: String, val online: Boolean, val lastSeen: Double) {
    constructor(id: String, d: Doc) : this(id, d.str("name"), d.str("platform"), d.str("version"), d.bool("online"), d.num("lastSeen"))
    /** Online and heard from in the last 3 minutes (a killed app never says goodbye). */
    fun isOnNow(now: Double) = online && now - lastSeen < 180_000
}

private var presenceJob: Job? = null

suspend fun AppModel.setPresence(online: Boolean) {
    if (demo || phase != AppModel.Phase.Ready || uid.isEmpty()) return
    runCatching {
        db.document("presence/$uid").set(mapOf(
            "uid" to uid, "name" to (profile?.name ?: authName), "platform" to "android", "version" to version,
            "online" to online, "lastSeen" to nowMs,
        )).await()
    }
}

/** Call when the app comes to the front: says "here" now and every minute until [presenceStop]. */
fun AppModel.presenceStart() {
    presenceJob?.cancel()
    presenceJob = scope.launch {
        while (isActive) { setPresence(true); delay(60_000) }
    }
}

fun AppModel.presenceStop() {
    presenceJob?.cancel(); presenceJob = null
    scope.launch { setPresence(false) }
}

/** The two owners only: everyone's presence, newest first. */
fun AppModel.wantPresence() {
    if (!isOwner) return
    lazyListen("presence", db.collection("presence")) { d -> presence = d.map { PresenceEntry(it.id, it.data ?: emptyMap()) }.sortedByDescending { it.lastSeen } }
}
