package org.systemoverload.team.data

import kotlinx.coroutines.tasks.await
import org.systemoverload.team.model.*
import java.util.UUID

// The Timeline's plan and the changes people make to it. Every write is the website's (`mod-timeline` in index.html).

/** This season's tasks as a plan: what's on now, what's next and what has to be fixed. */
val AppModel.seasonPlan: SeasonPlan get() = SeasonPlan(tasks.map {
    SeasonPlan.Item(it.id, it.title, it.subteamId, it.startDate, it.dueDate, it.newDueDate, it.blockedBy, it.childIds, it.isGoal, isDone(it),
        it.columnId.isNotEmpty() && it.columnId != "todo", it.position, it.assigneeUids)
}, SeasonPlan.day(Day.iso())!!)

/**
 * Milestones are what the Timeline's goals are made of. Each has a project manager instead of owners (saved in assigneeUids all the
 * same, so My Work, Slack and notifications reach them), and sits in the Milestones section of its board, not in the columns.
 * Cards without the field count when they look like the Timeline made them: part of a goal, with a start and a due date.
 * isMilestone in index.html; change it, this and SOR-iOS together.
 */
fun AppModel.isMilestone(t: TaskItem): Boolean = !t.isGoal &&
    (t.milestone ?: (t.startDate.isNotEmpty() && t.effectiveDue.isNotEmpty() && tasks.any { it.isGoal && t.id in it.childIds }))

/** Everything on the plan: goals and milestones. */
fun AppModel.onPlan(t: TaskItem): Boolean = t.isGoal || isMilestone(t)

/** The Milestones section of a board ("mine": the ones you're a project manager or backup of). */
fun AppModel.boardMilestones(boardId: String, onlyMine: Boolean, plan: SeasonPlan): List<SeasonPlan.Section> = plan.milestones { r ->
    val t = task(r.id)
    t != null && onPlan(t) && if (boardId == "mine") uid in t.assigneeUids || uid in t.backupUids
        else t.subteamId == boardId && (!onlyMine || uid in t.assigneeUids)
}

/** How a milestone sits against the competition it's for: "12 days before Silicon Valley Regional". */
fun AppModel.leadTime(iso: String): String {
    val due = SeasonPlan.day(iso) ?: return ""
    val (day, title) = events.filter { it.isCompetition && !it.isNotCompeting }.mapNotNull { e -> SeasonPlan.day(e.dayKey)?.let { it to e.title } }
        .filter { it.first >= due }.minByOrNull { it.first } ?: return ""
    return if (day == due) "The day $title starts." else "${SeasonPlan.days(day - due)} before $title."
}

/** Business and Outreach, the subteams the Operations VP covers: on the Timeline only inside a goal with technical milestones. */
val AppModel.opsSubteams: Set<String> get() =
    settings["leadership"]?.docs("positions")?.firstOrNull { it.str("id") == "ovp" }?.strs("subteamIds").orEmpty().ifEmpty { listOf("biz", "media") }.toSet()

/** One change to one task, and what it was before. */
data class TaskChange(val id: String, val patch: Map<String, Any?>, val before: Map<String, Any?>)

private fun AppModel.change(id: String, patch: Map<String, Any?>): TaskChange? {
    val t = task(id) ?: return null
    val was = mapOf("dueDate" to t.dueDate, "newDueDate" to t.newDueDate, "startDate" to t.startDate, "columnId" to t.columnId, "blockedBy" to t.blockedBy, "childIds" to t.childIds)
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

/**
 * New days for a task, and for the milestones after it that couldn't start on time any more. Returns the changes (for Undo) and how many
 * later ones moved with it.
 */
fun AppModel.setDays(id: String, start: Int?, due: Int): Pair<List<TaskChange>, Int>? {
    val plan = seasonPlan
    val r = plan.rows[id] ?: return null
    val c = change(id, plan.datePatch(id, start, due)) ?: return null
    val later = if (r.item.isGoal) emptyList() else plan.later(id, start ?: due, due).mapNotNull { change(it.id, plan.datePatch(it.id, it.start, it.due)) }
    applyChanges(listOf(c) + later)
    return listOf(c) + later to later.size
}

/** Into Done, from the Timeline's things to fix. */
fun AppModel.markDone(id: String): List<TaskChange> {
    val t = task(id) ?: return emptyList()
    return listOfNotNull(change(id, mapOf("columnId" to doneColumnId, "prevColumnId" to t.columnId))).also { applyChanges(it) }
}

/** What it waits on, or what a goal is made of. Null if that would go in a circle. */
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

/** who: the project manager. */
suspend fun AppModel.addGoal(title: String, due: String, subteamId: String, who: List<String>) {
    val data = newTask(mapOf("title" to title, "dueDate" to due, "subteamId" to subteamId, "isGoal" to true, "priority" to "high", "assigneeUids" to who))
    if (demo) addDemo(data) else db.collection("tasks").add(data).await()
}

/** The milestone and its place in the goal, together. who: its project manager. dod: when it counts as done. */
suspend fun AppModel.addMilestone(goalId: String, title: String, subteamId: String, start: String, due: String, waitsOn: String, who: List<String>, dod: String) {
    val data = newTask(mapOf("title" to title, "subteamId" to subteamId, "startDate" to start, "dueDate" to due,
        "blockedBy" to listOf(waitsOn).filter { it.isNotEmpty() }, "assigneeUids" to who, "dod" to dod, "milestone" to true))
    val kids = task(goalId)?.childIds ?: emptyList()
    if (demo) { val id = addDemo(data); task(goalId)?.let { update(it, mapOf("childIds" to kids + id)) }; return }
    val ref = db.collection("tasks").document()
    db.batch().set(ref, data).update(db.document("tasks/$goalId"), mapOf("childIds" to kids + ref.id)).commit().await()
}
