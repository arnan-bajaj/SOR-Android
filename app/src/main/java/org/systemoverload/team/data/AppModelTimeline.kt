package org.systemoverload.team.data

import kotlinx.coroutines.tasks.await
import org.systemoverload.team.model.*
import java.util.UUID

// The Timeline's plan and the changes people make to it. Every write is the website's (`mod-timeline` in index.html).

/** This season's tasks as a plan: what's due when, and what's running late because of something else. */
val AppModel.seasonPlan: SeasonPlan get() = SeasonPlan(tasks.map {
    SeasonPlan.Item(it.id, it.title, it.subteamId, it.startDate, it.dueDate, it.newDueDate, it.blockedBy, it.childIds, it.isGoal, isDone(it))
}, SeasonPlan.day(Day.iso())!!)

/** Business and Outreach, the subteams the Operations VP covers: on the Schedule only inside a goal with technical steps. */
val AppModel.opsSubteams: Set<String> get() =
    settings["leadership"]?.docs("positions")?.firstOrNull { it.str("id") == "ovp" }?.strs("subteamIds").orEmpty().ifEmpty { listOf("biz", "media") }.toSet()

/** One change to one task, and what it was before. */
data class TaskChange(val id: String, val patch: Map<String, Any?>, val before: Map<String, Any?>)

private fun AppModel.change(id: String, patch: Map<String, Any?>): TaskChange? {
    val t = task(id) ?: return null
    val was = mapOf("dueDate" to t.dueDate, "newDueDate" to t.newDueDate, "startDate" to t.startDate, "blockedBy" to t.blockedBy, "childIds" to t.childIds)
    return TaskChange(id, patch, was.filterKeys { it in patch })
}

/** Writes them together: all of them or none. */
fun AppModel.applyChanges(changes: List<TaskChange>, undo: Boolean = false) {
    val writes = changes.map { it.id to (if (undo) it.before else it.patch) + mapOf("updatedAt" to nowMs, "updatedBy" to uid) }
    if (demo) { writes.forEach { (id, p) -> task(id)?.let { update(it, p) } }; return }
    val batch = db.batch()
    writes.forEach { (id, p) -> batch.update(db.document("tasks/$id"), p) }
    batch.commit().addOnFailureListener { toast = AppModel.friendly(it) }
}

/** New days for a task. Returns the change (for Undo) and how many later tasks it now holds up that it didn't before. */
fun AppModel.setDays(id: String, start: Int?, due: Int): Pair<List<TaskChange>, Int>? {
    val plan = seasonPlan
    val c = change(id, plan.datePatch(id, start, due)) ?: return null
    val was = plan.heldBehind(id).map { it.item.id }.toSet()
    // The database's own copy can be a moment behind, so work the new plan out from the change itself
    val held = plan.with(listOf(c)).heldBehind(id)
    applyChanges(listOf(c))
    return listOf(c) to if (held.any { it.item.id !in was }) held.size else 0
}

/** Moves everything this task holds up to the days it can really happen. */
fun AppModel.moveHeld(id: String, after: List<TaskChange>): List<TaskChange> {
    val plan = seasonPlan.with(after)
    return plan.heldBehind(id).mapNotNull { change(it.item.id, plan.datePatch(it.item.id, if (it.item.isGoal) null else it.from, it.finish)) }.also { applyChanges(it) }
}

private fun SeasonPlan.with(changes: List<TaskChange>) = SeasonPlan(rows.values.map { r ->
    changes.filter { it.id == r.item.id }.fold(r.item) { i, c ->
        i.copy(dueDate = c.patch["dueDate"] as? String ?: i.dueDate, newDueDate = c.patch["newDueDate"] as? String ?: i.newDueDate, startDate = c.patch["startDate"] as? String ?: i.startDate)
    }
}, today)

/** What it waits on, or a goal's steps. Null if that would go in a circle. */
fun AppModel.setLinks(id: String, field: String, ids: List<String>): List<TaskChange>? {
    val plan = seasonPlan
    val had = plan.rows[id]?.item?.let { if (field == "childIds") it.childIds else it.blockedBy }.orEmpty()
    if (ids.any { it !in had && plan.circles(id, it) }) return null
    return change(id, mapOf(field to ids))?.let { listOf(it) }?.also { applyChanges(it) }
}

private fun AppModel.newTask(fields: Map<String, Any?>): Doc = mapOf<String, Any?>(
    "title" to "", "description" to "", "columnId" to "todo", "subteamId" to "", "assigneeUids" to emptyList<String>(), "backupUids" to emptyList<String>(),
    "dueDate" to "", "startDate" to "", "estHours" to "", "flagged" to false, "dod" to "", "priority" to "med", "subsystem" to "", "checklist" to emptyList<Doc>(),
    "blockedBy" to emptyList<String>(), "childIds" to emptyList<String>(), "isGoal" to false, "reminders" to listOf(90), "seasonId" to currentSeason.id,
    "position" to newTaskPosition("todo"), "createdBy" to uid, "createdAt" to nowMs, "commentCount" to 0,
) + fields

private fun AppModel.addDemo(data: Doc): String {
    val id = "demo-${UUID.randomUUID().toString().take(8)}"
    demoDocs[id] = data
    allTasks = allTasks + TaskItem(id, data)
    return id
}

suspend fun AppModel.addGoal(title: String, due: String, subteamId: String) {
    val data = newTask(mapOf("title" to title, "dueDate" to due, "subteamId" to subteamId, "isGoal" to true, "priority" to "high"))
    if (demo) addDemo(data) else db.collection("tasks").add(data).await()
}

/** The step and its place in the goal, together. */
suspend fun AppModel.addStep(goalId: String, title: String, subteamId: String, start: String, due: String, waitsOn: String, who: List<String>) {
    val data = newTask(mapOf("title" to title, "subteamId" to subteamId, "startDate" to start, "dueDate" to due,
        "blockedBy" to listOf(waitsOn).filter { it.isNotEmpty() }, "assigneeUids" to who))
    val kids = task(goalId)?.childIds ?: emptyList()
    if (demo) { val id = addDemo(data); task(goalId)?.let { update(it, mapOf("childIds" to kids + id)) }; return }
    val ref = db.collection("tasks").document()
    db.batch().set(ref, data).update(db.document("tasks/$goalId"), mapOf("childIds" to kids + ref.id)).commit().await()
}
