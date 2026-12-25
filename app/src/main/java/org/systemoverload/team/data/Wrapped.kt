package org.systemoverload.team.data

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.systemoverload.team.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Your season, wrapped, and the badges you collect: a port of mod-wrapped in index.html and of the iPhone app's
// Model/Wrapped.swift (2026-12-03). One Wrapped for every offseason and every build season. The numbers, badges and
// levels must match the website's gather() and BADGES (change all three together). It only reads. Confidential
// action items never count here, since people screenshot these.

/** What one season adds up to for you (gather() in mod-wrapped). */
data class WrappedStats(
    val season: Season, val name: String,
) {
    data class Named(val name: String, val n: Int)
    data class SubteamCount(val name: String, val color: Color, val n: Int)

    var hasMarks = true
    var score = Score()
    var came = 0; var inPerson = 0; var online = 0; var hours = 0
    var day: Named? = null
    var streak = 0
    var month: Named? = null
    var first = ""
    var onTime = 0; var weekends = 0; var lateNights = 0; var days = 1
    var held = 0
    var dayOne: Int? = null
    var bigDays = 0; var longest = 0; var doubles = 0; var everywhere = 0; var perfectMonths = 0; var showUps = 0; var rate = 0
    var topPct = 0; var place = 0
    var timesAvg = 0.0
    var tasksDone = 0; var tasksStarted = 0; var goals = 0; var teamDone = 0; var sweep = 0; var goalsDone = 0; var subteamsDone = 0
    var subteam: SubteamCount? = null
    var items = 0; var itemsDone = 0
    var signups = 0
    var firstSignup = ""

    val firstName: String get() = name.split(" ").firstOrNull()?.ifEmpty { null } ?: "you"

    /** The badges this season earned, gold first. */
    val badges: List<EarnedBadge> get() =
        Badge.all.map { EarnedBadge(it, it.level(this), this) }.filter { it.level > 0 }.sortedByDescending { it.level }
}

/**
 * Every badge there is, each with bronze, silver and gold (BADGES in mod-wrapped). `levels` are the thresholds;
 * `low` means smaller is better. Never one that reads as a knock. `icon` names a Material icon (see badgeIcon).
 */
class Badge(
    val id: String, val icon: String, val name: String, val levels: List<Int>,
    val value: (WrappedStats) -> Int?, val need: (Int) -> String, val says: (WrappedStats) -> String, val low: Boolean = false,
) {
    /** levelOf in mod-wrapped: 0 not yet, 1 bronze, 2 silver, 3 gold. */
    fun level(d: WrappedStats?): Int {
        val v = d?.let(value) ?: return 0
        if (!low && v <= 0 && levels[0] > 0) return 0
        var lv = 0
        levels.forEachIndexed { i, t -> if (if (low) v <= t else v >= t) lv = i + 1 }
        return lv
    }

    companion object {
        val levelNames = listOf("", "Bronze", "Silver", "Gold")
        fun plural(n: Int, one: String, many: String? = null) = if (n == 1) one else many ?: "${one}s"

        val all: List<Badge> = listOf(
            Badge("top", "trophy", "Top of the team", listOf(50, 25, 10),
                { if (it.topPct > 0) it.topPct else null }, { "Finish in the top $it% of students for shifts" }, { "Top ${it.topPct}% for shifts" }, low = true),
            Badge("there", "hand", "Always there", listOf(70, 85, 95),
                { if (it.came >= 5) it.rate else 0 }, { "Make it to $it% of meetings (at least 5)" }, { "At ${it.rate}% of meetings" }),
            Badge("streak", "flag", "Iron streak", listOf(4, 8, 12),
                { it.streak }, { "Come to a meeting $it weeks in a row" }, { "${it.streak} weeks in a row" }),
            Badge("showup", "people", "Showing up", listOf(1, 10, 30),
                { it.came }, { if (it == 1) "Come to your first meeting" else "Come to $it meetings in a season" }, { "${it.came} ${plural(it.came, "meeting")}" }),
            Badge("dayone", "sparkles", "Day one", listOf(14, 7, 0),
                { it.dayOne }, { if (it == 0) "Be at the season's very first meeting" else "Come to a meeting in the season's first ${if (it == 7) "week" else "2 weeks"}" },
                { if (it.dayOne == 0) "At the very first meeting" else "In by day ${it.dayOne ?: 0}" }, low = true),
            Badge("hangar", "wrench", "Hangar regular", listOf(24, 60, 120),
                { it.hours }, { "Put in $it hours at meetings" }, { "${it.hours} hours on the robot" }),
            Badge("ontime", "clock", "Never late", listOf(80, 90, 100),
                { if (it.came >= 5) it.onTime else 0 },
                { if (it == 100) "Be there at the start every time (at least 5)" else "Be there at the start $it% of the time (at least 5)" },
                { "${it.onTime}% right on time" }),
            Badge("perfect", "calendar", "Perfect month", listOf(1, 2, 4),
                { it.perfectMonths }, { if (it == 1) "Make every meeting in a month (3 or more held)" else "Have $it perfect months in a season" },
                { "${it.perfectMonths} perfect ${plural(it.perfectMonths, "month")}" }),
            Badge("weekend", "sun", "Weekend warrior", listOf(3, 6, 10),
                { it.weekends }, { "Come to $it weekend meetings" }, { "${it.weekends} weekend meetings" }),
            Badge("night", "moon", "Night shift", listOf(5, 10, 20),
                { it.lateNights }, { "Be at $it meetings that run till 8:30 or later" }, { "${it.lateNights} meetings that ran late" }),
            Badge("marathon", "hourglass", "Marathon", listOf(4, 6, 8),
                { it.longest }, { "Be at a meeting that runs $it hours or more" }, { "A ${it.longest}-hour meeting" }),
            Badge("double", "double", "Double shift", listOf(1, 3, 6),
                { it.doubles }, { if (it == 1) "Come to two meetings on the same day" else "Pull a double shift $it times" },
                { "${it.doubles} double ${plural(it.doubles, "day")}" }),
            Badge("bigday", "scope", "Big day", listOf(1, 3, 5),
                { it.bigDays }, { if (it == 1) "Be at a competition, scrimmage or extra-weight shift" else "Be at $it competitions, scrimmages or extra-weight shifts" },
                { "${it.bigDays} big ${plural(it.bigDays, "day")}" }),
            Badge("everywhere", "globe", "Everywhere", listOf(2, 4, 8),
                { it.everywhere }, { "Come to $it meetings online and $it in person" }, { "${it.inPerson} in person, ${it.online} online" }),
            Badge("closer", "check", "The closer", listOf(5, 15, 30),
                { it.tasksDone }, { "Finish $it tasks in a season" }, { "${it.tasksDone} tasks done" }),
            Badge("sweep", "seal", "Clean sweep", listOf(70, 85, 100),
                { it.sweep }, { if (it == 100) "Finish every task you're on (at least 3)" else "Finish $it% of the tasks you're on (at least 3)" },
                { "${it.sweep}% of your tasks done" }),
            Badge("ideas", "bulb", "Idea machine", listOf(10, 25, 50),
                { it.tasksStarted }, { "Put $it tasks on a board" }, { "${it.tasksStarted} tasks put on a board" }),
            Badge("allround", "grid", "All-rounder", listOf(2, 3, 5),
                { it.subteamsDone }, { "Finish tasks for $it different subteams" }, { "Tasks done for ${it.subteamsDone} subteams" }),
            Badge("goals", "pin", "Goal getter", listOf(1, 2, 4),
                { it.goalsDone }, { if (it == 1) "Be on a team goal that gets done" else "Be on $it team goals that get done" },
                { "${it.goalsDone} team ${plural(it.goalsDone, "goal")} done" }),
            Badge("items", "clipboard", "Gets it done", listOf(3, 8, 15),
                { it.itemsDone }, { "Close $it action items from meetings" }, { "${it.itemsDone} action items closed" }),
            Badge("planner", "plan", "Planner", listOf(8, 15, 25),
                { it.signups }, { "Sign up for $it meetings" }, { "${it.signups} meetings signed up for" }),
        )
    }
}

/** A badge one season earned (badgesOf in mod-wrapped). */
data class EarnedBadge(val badge: Badge, val level: Int, val stats: WrappedStats) {
    val says: String get() = badge.says(stats)
}

/** One badge across every season: your best level, and every season that earned it (for the collection and the card). */
data class BadgeProgress(val badge: Badge, val by: List<EarnedBadge>) {
    val best: EarnedBadge? get() = by.firstOrNull()
    val level: Int get() = best?.level ?: 0
    /** What the next level takes, or that it's maxed out. */
    val next: String get() = when (level) {
        0 -> "Bronze: ${badge.need(badge.levels[0])}"
        3 -> "Maxed out. Gold."
        else -> "${Badge.levelNames[level + 1]}: ${badge.need(badge.levels[level])}"
    }
}

// Reading a season

/** Each season's numbers, remembered for this visit. The open season's are read again after 5 minutes. */
private val wrappedCache = mutableMapOf<String, Pair<Long, WrappedStats>>()

/** The team's attendance, roster and your signups, from seasonCache/attendance: one document the server makes once a day
 *  (site-server/lib/season-cache.mjs), so Wrapped and Badges cost one read instead of the whole attendance collection. */
class TeamAttendance(val marks: List<Mark>, val roster: List<RosterPerson>, val signups: List<Signup>)

/** Today's copy: the day and account it was read for. */
private var teamCache: Pair<String, TeamAttendance>? = null

fun unpackAttendance(json: String, uid: String): TeamAttendance {
    val d = JSONObject(json)
    val meetings = d.getJSONArray("meetings"); val people = d.getJSONArray("people")
    val statuses = d.getJSONArray("statuses"); val packed = d.getJSONArray("marks")
    fun meeting(i: Int): Map<String, Any> = meetings.getJSONArray(i).let {
        mapOf("meetingId" to it.getString(0), "date" to it.getString(1), "title" to it.getString(2), "online" to (it.getInt(3) == 1))
    }
    val marks = (0 until packed.length()).map { i ->
        val m = packed.getJSONArray(i); val who = people.getJSONArray(m.getInt(1))
        Mark("$i", meeting(m.getInt(0)) + mapOf("uid" to who.getString(0), "rosterId" to who.getString(1), "status" to statuses.getString(m.getInt(2))))
    }
    val list = d.getJSONArray("roster")
    val roster = (0 until list.length()).map { i ->
        val r = list.getJSONObject(i); val a = r.getJSONArray("aliases")
        RosterPerson(r.getString("id"), mapOf("name" to r.getString("name"), "kind" to r.getString("kind"), "uid" to r.getString("uid"),
            "aliases" to (0 until a.length()).map { a.getString(it) }))
    }
    val mine = d.getJSONObject("signups").optJSONArray(uid)
    val signups = (0 until (mine?.length() ?: 0)).map { i -> Signup("$i", meeting(mine!!.getInt(i)) + ("uid" to uid)) }
    return TeamAttendance(marks, roster, signups)
}

private suspend fun AppModel.teamAttendance(): TeamAttendance? {
    val key = "${Day.iso()} $uid"
    teamCache?.let { if (it.first == key) return it.second }
    val me = uid
    return runCatching {
        val json = db.document("seasonCache/attendance").get().await().getString("json")!!
        withContext(Dispatchers.Default) { unpackAttendance(json, me) }
    }.getOrNull()?.also { teamCache = key to it }
}

/** seasonFrom in mod-state for any season: the team's switch day if it opened this one early. */
fun AppModel.seasonFrom(s: Season): String {
    val team = settings["season"]
    if (team != null && team.str("activeId") == s.id && team.str("since").isNotEmpty() && team.str("since") < s.start) return team.str("since")
    return s.start
}

/** seasonForDay in mod-state. */
fun AppModel.seasonForDay(day: String): Season? {
    val list = seasons
    val team = settings["season"]
    val on = team?.let { t -> list.firstOrNull { it.id == t.str("activeId") } }
    if (team != null && on != null && day >= team.str("since") && (day <= on.end || day <= Day.iso())) return on
    return list.firstOrNull { it.start <= day && day <= it.end }
}

/** Every season that has begun, newest first. Each offseason and each build season is its own season. */
val AppModel.begunSeasons: List<Season> get() = seasons.filter { seasonFrom(it) <= Day.iso() }.reversed()

/** The ones whose Wrapped is out (WrappedRelease.kt). */
val AppModel.wrappedSeasons: List<Season> get() = begunSeasons.filter { wrappedRelease(it) != null }

/** Its numbers still change, so they're read again now and then. */
fun AppModel.isStillGoing(s: Season): Boolean = s.id == currentSeason.id || s.end >= Day.iso()

suspend fun AppModel.wrapped(season: Season): WrappedStats {
    val hit = wrappedCache[season.id]
    if (hit != null && !(isStillGoing(season) && System.currentTimeMillis() - hit.first > 300_000)) return hit.second
    val d = gatherWrapped(season)
    wrappedCache[season.id] = System.currentTimeMillis() to d
    return d
}

/** Every season read the way its Wrapped is, then every badge's best level across them (You › Badges). */
suspend fun AppModel.badgeProgress(): List<BadgeProgress> {
    val seen = wrappedSeasons.mapNotNull { runCatching { wrapped(it) }.getOrNull() }
    val all = Badge.all.map { b ->
        BadgeProgress(b, seen.map { EarnedBadge(b, b.level(it), it) }.filter { it.level > 0 }.sortedByDescending { it.level })
    }
    // Earned first, gold to bronze; the rest after, still to get
    return all.filter { it.level > 0 }.sortedByDescending { it.level } + all.filter { it.level == 0 }
}

private fun normName(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

/** Marks outlive the calendar's window, so a shift can come from its mark alone (as in mod-shifts). */
private fun shiftFromMark(a: Mark) = Shift(a.meetingId, null, a.title.ifEmpty { "Meeting" }, a.date, 0.0, 0.0, "", a.online, false, false, true, 1.0)

/** scoreOf in mod-shifts, for one person's statuses by meeting id. */
fun scoreOfStatuses(marks: Map<String, String>, shifts: List<Shift>): Score {
    val out = Score()
    var online = 0.0; var complete = 0.0
    for (sh in shifts) {
        val st = MarkStatus.of(marks[sh.id] ?: continue) ?: continue
        if (st == MarkStatus.excused) out.excused++
        if (st == MarkStatus.unexcused) out.unexcused++
        if (!sh.counted) continue
        out.counted++
        if (st == MarkStatus.partial) out.partial++
        if (st == MarkStatus.unproductive) out.unproductive++
        if (st == MarkStatus.present) out.present++
        val worth = st.value * sh.weight
        if (sh.online) online += worth else complete += worth
    }
    out.score = kotlin.math.floor(((online / 3) + complete) * 100) / 100
    return out
}

/** gather() in mod-wrapped. */
private suspend fun AppModel.gatherWrapped(season: Season): WrappedStats = coroutineScope {
    val me = uid
    fun inIt(day: String) = day.isNotEmpty() && seasonForDay(day)?.id == season.id
    val from = seasonFrom(season)

    // The season's marks for everyone (for "held" and where you stand), the roster, and your signups
    var marks: List<Mark>?
    var people = roster
    val mySignups: List<Signup>
    if (demo) {
        marks = teamMarks
        mySignups = signups.filter { it.uid == me }
    } else {
        val team = teamAttendance()
        marks = team?.marks ?: myMarks.ifEmpty { null } // not made yet: just your own
        team?.let { people = it.roster }
        mySignups = team?.signups ?: signups.filter { it.uid == me }
    }
    val name = profile?.name ?: authName
    val mine = people.firstOrNull { it.uid == me } ?: people.firstOrNull { r ->
        r.uid.isEmpty() && normName(name).isNotEmpty() && (listOf(r.name) + r.aliases).any { normName(it) == normName(name) }
    }
    fun isMe(a: Mark) = a.uid == me || (mine != null && a.rosterId == mine.id)
    val out = WrappedStats(season, name)
    out.hasMarks = marks != null

    // ── Shifts, the way the sheet scores them
    val all = (marks ?: emptyList()).filter { inIt(it.date) }
    val shifts = linkedMapOf<String, Shift>()
    for (a in all) if (a.meetingId !in shifts) shifts[a.meetingId] = shift(a.meetingId) ?: shiftFromMark(a)
    shifts.entries.removeAll { it.value.isBoardMeeting }
    val list = shifts.values.toList()
    val myStatus = mutableMapOf<String, String>()
    for (a in all) if (isMe(a) && a.meetingId in shifts) myStatus[a.meetingId] = a.status
    out.score = scoreOfStatuses(myStatus, list)
    val cameShifts = list.filter { it.counted && myStatus[it.id] in listOf("present", "partial") }.sortedBy { it.date }
    out.came = cameShifts.size
    out.inPerson = cameShifts.count { !it.online }
    out.online = out.came - out.inPerson
    val hrs = cameShifts.sumOf { sh -> if (sh.end > sh.start) (sh.end - sh.start) / 3_600_000 * (MarkStatus.of(myStatus[sh.id] ?: "")?.value ?: 0.0) else 0.0 }
    out.hours = hrs.roundToInt()

    // ── Your usual day, longest run of weeks, busiest month
    fun weekday(iso: String) = (Day.date(iso)?.dayOfWeek?.value ?: 7) % 7 // 0 = Sunday, like getDay()
    val byDay = IntArray(7)
    cameShifts.forEach { byDay[weekday(it.date)]++ }
    val topDay = byDay.indices.maxByOrNull { byDay[it] } ?: 0
    val weekdays = listOf("Sundays", "Mondays", "Tuesdays", "Wednesdays", "Thursdays", "Fridays", "Saturdays")
    out.day = if (cameShifts.size >= 3) WrappedStats.Named(weekdays[topDay], byDay[topDay]) else null
    val weeks = cameShifts.mapNotNull { Day.date(it.date) }.map { it.minusDays((it.dayOfWeek.value - 1).toLong()) }.toSortedSet()
    var run = 0; var best = 0; var prev: LocalDate? = null
    for (w in weeks) {
        run = if (prev != null && ChronoUnit.DAYS.between(prev, w) == 7L) run + 1 else 1
        best = max(best, run); prev = w
    }
    out.streak = best
    val months = cameShifts.groupingBy { it.date.take(7) }.eachCount()
    months.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).firstOrNull()?.let { (busy, n) ->
        val d = Day.date("$busy-15")
        if (n > 1 && d != null) out.month = WrappedStats.Named(d.month.getDisplayName(TextStyle.FULL, Locale.getDefault()), n)
    }
    out.first = cameShifts.firstOrNull()?.date ?: ""
    val present = cameShifts.count { myStatus[it.id] == "present" }
    out.onTime = if (out.came > 0) (present.toDouble() / out.came * 100).roundToInt() else 0
    out.weekends = cameShifts.count { weekday(it.date) in listOf(0, 6) }
    out.lateNights = cameShifts.count { sh ->
        if (sh.end <= 0) false else Instant.ofEpochMilli(sh.end.toLong()).atZone(Day.zone).let { it.hour * 60 + it.minute >= 20 * 60 + 30 }
    }
    val fromDay = Day.date(from) ?: LocalDate.now()
    val endDay = minOf(LocalDate.now(), Day.date(season.end) ?: LocalDate.now())
    out.days = max(1, ChronoUnit.DAYS.between(fromDay, endDay).toInt())

    // ── The team, and where you stand among the students (only said when it's something to be proud of)
    val held = list.filter { sh -> sh.counted && all.any { it.meetingId == sh.id && it.status in listOf("present", "partial") } }
    out.held = held.size
    val cameIds = cameShifts.map { it.id }.toSet()
    val heldByDate = held.sortedWith(compareBy<Shift> { it.date }.thenBy { it.start })
    cameShifts.firstOrNull()?.let { firstCame ->
        out.dayOne = if (heldByDate.firstOrNull()?.id in cameIds) 0
            else ChronoUnit.DAYS.between(fromDay, Day.date(firstCame.date) ?: fromDay).toInt()
    }
    out.bigDays = cameShifts.count { it.weight > 1 || CalEvent.isCompetition(it.title) || it.title.contains("scrimmage", ignoreCase = true) }
    out.longest = (cameShifts.maxOfOrNull { if (it.end > it.start) (it.end - it.start) / 3_600_000 else 0.0 } ?: 0.0).toInt()
    out.doubles = cameShifts.groupingBy { it.date }.eachCount().values.count { it >= 2 }
    out.everywhere = min(out.inPerson, out.online)
    out.perfectMonths = held.groupBy { it.date.take(7) }.values.count { m -> m.size >= 3 && m.all { it.id in cameIds } }
    out.showUps = all.count { shifts[it.meetingId]?.counted == true && it.status in listOf("present", "partial") }
    out.rate = if (held.isEmpty()) 0 else (out.came.toDouble() / held.size * 100).roundToInt()
    val kindOf = people.associate { it.id to it.kind }
    val others = mutableMapOf<String, MutableMap<String, String>>()
    for (a in all) {
        if (isMe(a) || a.meetingId !in shifts) continue
        val key = if (a.rosterId.isEmpty()) "u:${a.uid}" else "r:${a.rosterId}"
        val kind = if (a.rosterId.isNotEmpty()) kindOf[a.rosterId] else if (person(a.uid)?.memberType in listOf("parent", "mentor")) "adult" else "student"
        if (kind != "student") continue
        others.getOrPut(key) { mutableMapOf() }[a.meetingId] = a.status
    }
    val amStudent = profile?.memberType !in listOf("parent", "mentor") && (mine == null || mine.kind == "student")
    if (amStudent && out.score.score > 0 && others.size >= 4) {
        val scores = others.values.map { scoreOfStatuses(it, list).score }
        val above = scores.count { it > out.score.score }
        val pct = max(1, ceil((above + 1).toDouble() / (others.size + 1) * 100).toInt())
        out.topPct = if (pct <= 50) pct else 0
        out.place = above + 1
        val avg = scores.sum() / scores.size
        out.timesAvg = if (avg > 0 && out.score.score >= avg * 1.2) (out.score.score / avg * 10).roundToInt() / 10.0 else 0.0
    }

    // ── Tasks and action items
    val tasks = allTasks.filter { it.seasonId == season.id }
    val done = tasks.filter { !it.isGoal && isDone(it) && me in it.assigneeUids }
    out.tasksDone = done.size
    out.tasksStarted = tasks.count { !it.isGoal && it.createdBy == me }
    out.goals = tasks.count { it.isGoal && me in it.assigneeUids }
    out.teamDone = tasks.count { !it.isGoal && isDone(it) }
    val assigned = tasks.filter { !it.isGoal && me in it.assigneeUids }
    out.sweep = if (assigned.size >= 3) (done.size.toDouble() / assigned.size * 100).roundToInt() else 0
    out.goalsDone = tasks.count { it.isGoal && isDone(it) && me in it.assigneeUids }
    out.subteamsDone = done.map { it.subteamId }.toSet().size
    done.groupingBy { it.subteamId }.eachCount().maxByOrNull { it.value }?.let { (sid, n) ->
        subteam(sid)?.let { out.subteam = WrappedStats.SubteamCount(it.name, it.color, n) }
    }
    val items = actionItems.filter { it.seasonId == season.id && me in it.ownerUids }
    out.items = items.size
    out.itemsDone = items.count { it.done }

    // ── Signups
    val signed = mySignups.map { it to it.date.ifEmpty { shift(it.meetingId)?.date ?: "" } }.filter { inIt(it.second) }.sortedBy { it.second }
    out.signups = signed.map { it.first.meetingId }.toSet().size
    out.firstSignup = signed.firstOrNull()?.second ?: ""
    out
}
