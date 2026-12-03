package org.systemoverload.team.data

import kotlinx.coroutines.tasks.await
import org.systemoverload.team.model.*

/** "Require an update": settings/updateRequest. Only the two team owners write it; anyone on an older version is locked out until they update. */
data class UpdateRequest(
    val active: Boolean = false, val minIos: String = "", val minAndroid: String = "", val message: String = "",
    val iosUrl: String = "", val androidUrl: String = "", val byName: String = "",
) {
    constructor(d: Doc) : this(d.bool("active"), d.str("minIos"), d.str("minAndroid"), d.str("message"), d.str("iosUrl"), d.str("androidUrl"), d.str("byName"))
}

/** 1.0.10 > 1.0.9; missing parts count as 0. */
fun versionIsOlder(a: String, than: String): Boolean {
    val x = a.split(".").map { it.toIntOrNull() ?: 0 }
    val y = than.split(".").map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(x.size, y.size)) {
        val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }
        if (p != q) return p < q
    }
    return false
}

/** Where the Update button goes unless an owner types another link. */
const val APP_STORE_URL = "https://apps.apple.com/app/id6838974108"
const val APK_URL = "https://github.com/arnan-bajaj/SOR-Android/releases/latest/download/sor-team.apk"

private val OWNER_EMAILS = listOf("rishik.kasula42@gmail.com", "arnanbajaj@gmail.com")

/** Must match isAutoAdmin()'s owner list in firestore.rules. */
val AppModel.isOwner: Boolean get() = !demo && authEmail in OWNER_EMAILS

val AppModel.updateRequest: UpdateRequest get() = settings["updateRequest"]?.let { UpdateRequest(it) } ?: UpdateRequest()

val AppModel.updateRequired: Boolean
    get() {
        if (demo) return false
        val r = updateRequest
        return r.active && r.minAndroid.isNotEmpty() && versionIsOlder(version, r.minAndroid)
    }

suspend fun AppModel.requestUpdate(minIos: String, minAndroid: String, message: String, iosUrl: String, androidUrl: String) {
    if (!isOwner) return
    db.document("settings/updateRequest").set(mapOf(
        "active" to true, "minIos" to minIos, "minAndroid" to minAndroid, "message" to message, "iosUrl" to iosUrl, "androidUrl" to androidUrl,
        "by" to uid, "byName" to (profile?.name ?: authName), "at" to nowMs,
    )).await()
}

suspend fun AppModel.clearUpdateRequest() {
    if (!isOwner) return
    runCatching {
        db.document("settings/updateRequest").set(
            mapOf("active" to false, "by" to uid, "byName" to (profile?.name ?: authName), "at" to nowMs),
            com.google.firebase.firestore.SetOptions.merge(),
        ).await()
    }.onFailure { toast = AppModel.friendly(it) }
}
