package org.systemoverload.team.data

import kotlinx.coroutines.tasks.await
import org.systemoverload.team.model.*

/** How a season's Wrapped is out (settings/wrapped on the website, mod-wrapped in index.html). */
enum class WrappedRelease(val key: String, val label: String) {
    SoFar("sofar", "So far"), Overall("overall", "Overall");
    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
}

// Nobody sees a season's Wrapped until one of the two owners releases it (Arnan, 2026-12-24). It lives in settings/wrapped
// { seasons: { <season id>: "sofar" | "overall" }, by, byName, at }: a season that isn't listed isn't out. Badges count
// released seasons only. The website and the iPhone app read and write the same document: change all three together.

private val AppModel.wrappedReleases: Map<String, String>
    get() = settings["wrapped"]?.map("seasons")?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }?.toMap() ?: emptyMap()

fun AppModel.wrappedRelease(s: Season): WrappedRelease? = WrappedRelease.of(wrappedReleases[s.id])

/** Only the seasons passed in change, on top of what's saved now (null takes one back). */
suspend fun AppModel.releaseWrapped(changes: Map<String, WrappedRelease?>) {
    val next = wrappedReleases.toMutableMap()
    changes.forEach { (id, r) -> if (r == null) next.remove(id) else next[id] = r.key }
    if (demo) { settings = settings + ("wrapped" to mapOf("seasons" to next)); return }
    if (!isOwner) return
    db.document("settings/wrapped").set(mapOf("seasons" to next, "by" to uid, "byName" to (profile?.name ?: authName), "at" to nowMs)).await()
}
