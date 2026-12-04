package org.systemoverload.team.data

import android.os.Build
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.systemoverload.team.BuildConfig
import org.systemoverload.team.model.*

/** What the two owners can see about each phone running the app: presence/{uid}. Every signed-in phone writes only its own
 *  document (once a minute while the app is open, online=false when it leaves); only the two owners can read them. */
data class PresenceEntry(
    val id: String, val name: String, val platform: String, val version: String, val build: String, val device: String, val os: String,
    val push: Boolean, val online: Boolean, val lastSeen: Double, val opens: Int, val days: Map<String, Int>,
) {
    constructor(id: String, d: Doc) : this(
        id, d.str("name"), d.str("platform"), d.str("version"), d.str("build"), d.str("device"), d.str("os"),
        d.bool("push"), d.bool("online"), d.num("lastSeen"), d.num("opens").toInt(),
        d.map("days")?.mapValues { (it.value as? Number)?.toInt() ?: 0 } ?: emptyMap(),
    )
    /** Online and heard from in the last 3 minutes (a killed app never says goodbye). */
    fun isOnNow(now: Double) = online && now - lastSeen < 180_000
    val platformLabel get() = if (platform == "ios") "iPhone" else "Android"
    val totalMinutes get() = days.values.sum()
    val daysActive get() = days.values.count { it > 0 }
}

private var presenceJob: Job? = null

/** [opened] counts a new open; [tick] adds a minute to today's activity. */
suspend fun AppModel.setPresence(online: Boolean, opened: Boolean = false, tick: Boolean = false) {
    if (demo || phase != AppModel.Phase.Ready || uid.isEmpty()) return
    val data = mutableMapOf<String, Any>(
        "uid" to uid, "name" to (profile?.name ?: authName), "platform" to "android", "version" to version,
        "build" to BuildConfig.VERSION_CODE.toString(), "device" to "${Build.MANUFACTURER} ${Build.MODEL}", "os" to "Android ${Build.VERSION.RELEASE}",
        "push" to pushAllowed, "online" to online, "lastSeen" to nowMs,
    )
    if (opened) data["opens"] = FieldValue.increment(1)
    if (tick) data["days"] = mapOf(Day.iso() to FieldValue.increment(1))
    runCatching { db.document("presence/$uid").set(data, SetOptions.merge()).await() }
}

/** Call when the app comes to the front: says "here" now and every minute until [presenceStop]. */
fun AppModel.presenceStart() {
    presenceJob?.cancel()
    presenceJob = scope.launch {
        var first = true
        while (isActive) { setPresence(true, opened = first, tick = !first); first = false; delay(60_000) }
    }
}

fun stopPresenceUpdates() { presenceJob?.cancel(); presenceJob = null }

fun AppModel.presenceStop() {
    stopPresenceUpdates()
    scope.launch { setPresence(false) }
}

/** The two owners only: everyone's presence, newest first. */
fun AppModel.wantPresence() {
    if (!isOwner) return
    lazyListen("presence", db.collection("presence")) { d -> presence = d.map { PresenceEntry(it.id, it.data ?: emptyMap()) }.sortedByDescending { it.lastSeen } }
}
