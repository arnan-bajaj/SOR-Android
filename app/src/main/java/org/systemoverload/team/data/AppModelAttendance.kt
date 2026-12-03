package org.systemoverload.team.data

import kotlinx.coroutines.tasks.await
import org.systemoverload.team.model.*

// Leads taking attendance in the app (the website's Take Attendance, students grid and roster), like AppModel+Attendance in the
// iPhone app. One attendance doc per person per shift; no doc means Not present. Leads write any of them (firestore.rules).

const val PARTIAL_AFTER_MIN = 25.0
const val CODE_HOURS = 3.0

/** seasonShifts in mod-shifts: the open season's meetings so far, newest first, without Board meetings and all-day events. */
val AppModel.takeShifts: List<Shift> get() {
    val today = Day.iso(); val from = seasonFrom; val to = minOf(currentSeason.end, today)
    val ids = events.filter { !it.allDay && it.dayKey >= from && it.dayKey <= to }.map { it.id }.toMutableList()
    for ((id, d) in meetingExtras) if (d.str("date") in from..to && d.str("calendarEventId").isEmpty() && id !in ids) ids.add(id)
    return ids.mapNotNull { shift(it) }.filter { !it.isBoardMeeting }.sortedWith(compareByDescending<Shift> { it.date }.thenByDescending { it.start })
}

/** Students for the grid: the active roster's students; with no roster yet, every student with an account. */
val AppModel.attendanceStudents: List<Who> get() {
    val fromRoster = rosterPeople.filter { it.kind !in listOf("parent", "mentor") }
    if (roster.isNotEmpty()) return fromRoster
    return users.filter { it.role in listOf(Role.member, Role.lead, Role.admin) && it.memberType !in listOf("parent", "mentor") }
        .sortedBy { it.name.lowercase() }.map { Who(it.id, it.id, "", it.name, "student", false) }
}

/** Parents and mentors, for marking them at a shift. They never reach a student's grid or score. */
val AppModel.attendanceAdults: List<Who> get() {
    val rows = rosterPeople.filter { it.kind in listOf("parent", "mentor") }.toMutableList()
    val seen = rows.map { it.uid }.filter { it.isNotEmpty() }.toSet()
    for (u in users) if (u.id !in seen && u.role != Role.pending && u.memberType in listOf("parent", "mentor") && roster.none { it.uid == u.id })
        rows.add(Who(u.id, u.id, "", u.name, u.memberType, false))
    return rows.sortedBy { it.name.lowercase() }
}

private fun isMark(m: Mark, sh: Shift, w: Who) =
    m.meetingId == sh.id && ((w.uid.isNotEmpty() && m.uid == w.uid) || (w.rosterId.isNotEmpty() && m.rosterId == w.rosterId))

fun AppModel.markRecord(sh: Shift, w: Who): Mark? = teamMarks.firstOrNull { isMark(it, sh, w) }
fun AppModel.markStatus(sh: Shift, w: Who): MarkStatus? = markRecord(sh, w)?.let { MarkStatus.of(it.status) }

/** The person's marks (meetingId → status) and their score, under their account and their roster entry. */
fun AppModel.marksOf(w: Who): Map<String, MarkStatus> {
    val out = mutableMapOf<String, MarkStatus>()
    for (m in teamMarks) {
        if (!((w.uid.isNotEmpty() && m.uid == w.uid) || (w.rosterId.isNotEmpty() && m.rosterId == w.rosterId))) continue
        val st = MarkStatus.of(m.status) ?: continue
        if (m.meetingId !in out) out[m.meetingId] = st
    }
    return out
}
fun AppModel.scoreOf(w: Who): Score =
    score(teamMarks.filter { m -> (w.uid.isNotEmpty() && m.uid == w.uid) || (w.rosterId.isNotEmpty() && m.rosterId == w.rosterId) }, skipBoard = true)

fun AppModel.signedUp(sh: Shift, w: Who): Boolean =
    signups.any { it.meetingId == sh.id && ((w.uid.isNotEmpty() && it.uid == w.uid) || it.uid == w.key || (w.rosterId.isNotEmpty() && it.rosterId == w.rosterId)) }

/** Mark these people (null = take the mark away, back to Not present), like setMark and setMarks on the website. */
suspend fun AppModel.setMarks(sh: Shift, people: List<Who>, status: MarkStatus?) {
    val batch = db.batch()
    val local = mutableListOf<Mark>()
    for (w in people) {
        val id = "${sh.id}__${w.key}"
        for (old in teamMarks) if (isMark(old, sh, w) && old.id != id) batch.delete(db.document("attendance/${old.id}"))
        if (status != null) {
            val doc = mapOf(
                "meetingId" to sh.id, "seasonId" to currentSeason.id, "date" to sh.date, "title" to sh.title, "online" to sh.online,
                "uid" to w.uid, "rosterId" to w.rosterId, "name" to w.name, "kind" to w.kind, "status" to status.name,
                "source" to "lead", "at" to nowMs, "by" to uid,
            )
            batch.set(db.document("attendance/$id"), doc)
            local.add(Mark(id, doc))
        } else batch.delete(db.document("attendance/$id"))
    }
    if (demo) { teamMarks = teamMarks.filter { m -> people.none { isMark(m, sh, it) } } + local; return }
    try { batch.commit().await() } catch (e: Exception) { toast = AppModel.friendly(e) }
}

// Check-in codes (startCheckIn)

data class CheckInCode(val code: String, val until: Double)

suspend fun AppModel.checkInCode(sh: Shift): CheckInCode? {
    val d = runCatching { db.document("attendanceCodes/${sh.id}").get().await().data }.getOrNull() ?: return null
    return if (d.num("expiresAt") > nowMs) CheckInCode(d.str("code"), d.num("expiresAt")) else null
}

suspend fun AppModel.startCheckIn(sh: Shift): CheckInCode? {
    val code = (1000..9999).random().toString()
    val until = maxOf(nowMs + CODE_HOURS * 3600_000, sh.end)
    if (demo) return CheckInCode(code, until)
    return try {
        db.document("attendanceCodes/${sh.id}").set(mapOf("code" to code, "expiresAt" to until, "onTimeUntil" to sh.start + PARTIAL_AFTER_MIN * 60_000, "by" to uid)).await()
        CheckInCode(code, until)
    } catch (e: Exception) { toast = AppModel.friendly(e); null }
}

// Roster (leads keep it)

suspend fun AppModel.saveRoster(r: RosterPerson?, name: String, kind: String, linked: String, female: Boolean, active: Boolean) {
    val data = mutableMapOf<String, Any?>("name" to name.trim(), "kind" to kind, "uid" to linked, "female" to female, "active" to active)
    if (demo) return
    try {
        if (r != null) db.document("roster/${r.id}").update(data).await()
        else { data["aliases"] = emptyList<String>(); data["parentIds"] = emptyList<String>(); db.collection("roster").add(data).await() }
        toast = if (r == null) "Added $name" else "Saved $name"
    } catch (e: Exception) { toast = AppModel.friendly(e) }
}
