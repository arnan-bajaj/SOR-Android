package org.systemoverload.team.model

import java.time.LocalDate

/**
 * The Timeline's plan: a port of `mod-timeline` (index.html). Same answers as the website and the iPhone app's
 * `SeasonPlan.swift`; change all three together. Days are whole numbers since 1970, so there are no time zones in here.
 */
class SeasonPlan(items: List<Item>, val today: Int) {
    data class Item(
        val id: String, val title: String = "", val subteamId: String = "",
        val startDate: String = "", val dueDate: String = "", val newDueDate: String = "",
        val blockedBy: List<String> = emptyList(), val childIds: List<String> = emptyList(),
        val isGoal: Boolean = false, val done: Boolean = false,
        /** Out of To Do: someone's on it. */
        val active: Boolean = false,
        val position: Double = 0.0, val who: List<String> = emptyList(),
    )

    /**
     * start/due: what people typed in. A second deadline replaces the due date and moves the start with it; `orig` is the first
     * one. A goal without dates takes them from its steps. deps: what it waits on, and a goal's own steps.
     */
    data class Row(val item: Item, val start: Int?, val due: Int?, val orig: Int?, val hasStart: Boolean, val deps: List<String>, val dependents: List<String>) {
        val id: String get() = item.id
        val undated: Boolean get() = due == null
    }

    private data class Plan(val start: Int? = null, val due: Int? = null, val hasStart: Boolean = false, val orig: Int? = null)

    /** In the order the tasks came. */
    val rows: Map<String, Row>

    init {
        val byId = items.associateBy { it.id }
        fun parts(t: Item) = if (t.isGoal) t.childIds.filter { it in byId && it != t.id } else emptyList()
        fun depsOf(t: Item) = (t.blockedBy.filter { it in byId && it != t.id } + parts(t)).distinct()
        val dependents = mutableMapOf<String, MutableList<String>>()
        for (t in items) for (d in depsOf(t)) dependents.getOrPut(d) { mutableListOf() }.add(t.id)

        val plans = mutableMapOf<String, Plan>()
        fun planOf(id: String, seen: MutableSet<String> = mutableSetOf()): Plan {
            plans[id]?.let { return it }
            val t = byId.getValue(id)
            if (!seen.add(id)) return Plan()
            val orig = if (t.newDueDate.isEmpty()) null else day(t.dueDate)
            var due = day(t.newDueDate) ?: day(t.dueDate)
            var start = day(t.startDate)
            if (start != null && orig != null && due != null) start += due - orig
            if (t.isGoal && (due == null || start == null)) {
                val ps = parts(t).map { planOf(it, seen) }.filter { it.due != null }
                if (ps.isNotEmpty()) {
                    if (due == null) due = ps.maxOf { it.due!! }
                    if (start == null) start = minOf(due, ps.minOf { it.start!! })
                }
            }
            if (due == null) due = start
            val ok = start != null && due != null && start <= due
            return Plan(if (ok) start else due, due, ok && !t.isGoal, orig).also { plans[id] = it }
        }
        rows = items.associate { t -> planOf(t.id).let { p -> t.id to Row(t, p.start, p.due, p.orig, p.hasStart, depsOf(t), dependents[t.id].orEmpty()) } }
    }

    private fun rowsOf(ids: List<String>) = ids.mapNotNull { rows[it] }
    private fun walk(id: String, key: (Row) -> List<String>): Set<String> {
        val seen = linkedSetOf<String>()
        val queue = ArrayDeque(listOf(id))
        while (queue.isNotEmpty()) rows[queue.removeFirst()]?.let(key)?.forEach { if (seen.add(it)) queue.add(it) }
        return seen
    }

    /** Would `id` waiting on `other` go in a circle? */
    fun circles(id: String, waitingOn: String) = id == waitingOn || id in walk(waitingOn) { it.deps }

    /** How many open steps wait for this one, directly or not. */
    fun waiting(id: String): Int = walk(id) { it.dependents }.count { d -> rows.getValue(d).let { !it.item.done && !it.item.isGoal } }

    // How each step is doing, in words

    /** One meaning each, everywhere: green done, red overdue, orange dates that don't fit, blue on now, gray later. */
    enum class Kind { done, late, clash, doing, ready, next }
    /** The dates don't fit: it has to wait for `dep`, and `to` is the first day that works. */
    data class Clash(val dep: String, val to: Int)
    /** text: said next to its dates. waitsFor: the step it's really waiting for, though its start has come. */
    data class Status(val kind: Kind, val text: String = "", val waitsFor: String? = null, val clash: Clash? = null)

    private fun openDeps(r: Row) = rowsOf(r.deps).filter { !it.item.done }

    /**
     * A step that starts before one it waits on is due, or a goal due before its last step. Only the first one in a chain has it;
     * what comes after moves along when it's fixed (see `later`).
     */
    private fun clashOf(r: Row): Clash? {
        if (r.item.done || r.due == null || r.due < today || (!r.item.isGoal && r.item.active)) return null
        val at = if (r.item.isGoal) r.due else r.start!!
        val dep = openDeps(r).filter { it.due != null && it.due >= today && it.due > at }.maxByOrNull { it.due!! } ?: return null
        return Clash(dep.id, dep.due!! + if (r.hasStart) 1 else 0)
    }

    fun status(r: Row): Status {
        if (r.item.done) return Status(Kind.done, "Done")
        if (r.due == null) return Status(if (r.item.active) Kind.doing else Kind.next, "No date yet")
        if (r.due < today) return Status(Kind.late, "${days(today - r.due)} overdue")
        clashOf(r)?.let { return Status(Kind.clash, if (r.hasStart) "Starts too early" else "Due too early", clash = it) }
        val soon = if (r.due - today < 2) "Due ${away(r.due - today)}" else ""
        if (r.item.isGoal) return Status(Kind.next, soon)
        if (r.item.active) return Status(Kind.doing, soon.ifEmpty { "In progress" })
        if (r.hasStart && r.start!! <= today) {
            val dep = openDeps(r).firstOrNull() ?: return Status(Kind.ready, soon.ifEmpty { "Time to start" })
            return Status(Kind.next, soon, waitsFor = dep.id)
        }
        return Status(Kind.next, soon)
    }

    // What's on the page

    /** Everything a goal is made of, through the goals inside it. */
    fun stepsOf(id: String): Set<String> {
        val out = linkedSetOf<String>()
        fun add(g: String) { rows[g]?.item?.childIds?.forEach { c -> if (c != g && c in rows && out.add(c) && rows.getValue(c).item.isGoal) add(c) } }
        add(id)
        return out
    }
    /** The steps themselves, without the priorities they're in, in the order they happen. */
    fun steps(id: String): List<Row> = stepsOf(id).map { rows.getValue(it) }.filter { !it.item.isGoal }.sortedWith(byStart)

    data class Line(val id: String, val depth: Int = 0)
    /** id: the goal's, "other" (not part of a goal) or "undated". */
    data class Section(val id: String, val goal: Row?, val title: String, val lines: List<Line>)

    /**
     * The goals in date order, each with its steps in the order they happen (a subteam's own goal inside a team goal is one level
     * in, with its own steps), then what isn't part of a goal, then what has no date.
     * ops: Business and Outreach, which only show inside a goal that has technical steps. show: "all", "mine" or a subteam.
     */
    fun sections(ops: Set<String>, show: String = "all", me: String = ""): List<Section> {
        fun onTimeline(r: Row): Boolean {
            if (!r.item.isGoal) return r.item.subteamId !in ops
            val parts = rowsOf(r.item.childIds)
            return parts.isEmpty() || parts.any { it.item.subteamId !in ops }
        }
        fun theirs(r: Row) = show == "all" || if (show == "mine") me in r.item.who else r.item.subteamId == show
        val goals = rows.values.filter { it.item.isGoal && onTimeline(it) && !(it.item.done && (it.due ?: 0) < today - 21) }
            .sortedWith(compareBy({ it.due ?: Int.MAX_VALUE }, { it.item.position }))
        val nested = goals.flatMap { it.item.childIds }.toSet()
        val placed = mutableSetOf<String>()
        val out = mutableListOf<Section>()
        fun collect(g: Row, depth: Int): List<Line> {
            val lines = mutableListOf<Line>()
            for (k in rowsOf(g.item.childIds).sortedWith(byStart)) {
                if (!placed.add(k.id)) continue
                if (!k.item.isGoal) { if (theirs(k)) lines.add(Line(k.id, depth)); continue }
                val inner = collect(k, depth + 1)
                if (inner.isNotEmpty() || theirs(k)) { lines.add(Line(k.id, depth)); lines.addAll(inner) }
            }
            return lines
        }
        for (g in goals.filter { it.id !in nested } + goals) {
            if (!placed.add(g.id)) continue
            val lines = collect(g, 0)
            if (lines.isNotEmpty() || theirs(g)) out.add(Section(g.id, g, g.item.title, lines))
        }
        val rest = rows.values.filter { it.id !in placed && !it.item.isGoal && onTimeline(it) && theirs(it) }
        val dated = rest.filter { it.due != null && !(it.item.done && it.due < today - 7) }.sortedWith(byStart) // week-old finished work is noise
        val undated = rest.filter { it.due == null && !it.item.done }
        if (dated.isNotEmpty()) out.add(Section("other", null, if (goals.isEmpty()) "Tasks" else "Not part of a goal", dated.map { Line(it.id) }))
        if (undated.isNotEmpty()) out.add(Section("undated", null, "No date yet", undated.map { Line(it.id) }))
        return out
    }

    /**
     * A board's Milestones section: every goal, with the lines `keep` wants under it, one level in for each kept goal above them. A
     * goal nobody has a line in shows only if it's wanted itself. What isn't part of a goal comes last.
     */
    fun milestones(keep: (Row) -> Boolean): List<Section> = sections(emptySet()).mapNotNull { s ->
        val above = mutableListOf<Pair<Int, Boolean>>() // depth, kept
        val lines = mutableListOf<Line>()
        for (l in s.lines) {
            above.removeAll { it.first >= l.depth }
            val kept = keep(rows.getValue(l.id))
            if (kept) lines.add(Line(l.id, above.count { it.second }))
            above.add(l.depth to kept)
        }
        if (lines.isEmpty() && (s.goal == null || !keep(s.goal))) null
        else s.copy(title = if (s.id == "other") "Not part of a goal" else s.title, lines = lines)
    }

    /** Things to fix: what's overdue, then dates that don't fit. An overdue goal with an overdue step is one thing: the step. */
    fun problems(sections: List<Section>): List<Row> {
        val all = sections.flatMap { s -> listOfNotNull(s.goal) + s.lines.map { rows.getValue(it.id) } }.map { it to status(it).kind }
        val late = all.filter { it.second == Kind.late }.map { it.first.id }.toSet()
        return all.filter { (r, k) -> k == Kind.clash || (k == Kind.late && !(r.item.isGoal && stepsOf(r.id).any { it in late })) }
            .sortedWith(compareBy({ if (it.second == Kind.late) 0 else 1 }, { it.first.due })).map { it.first }
    }

    // Changing dates

    data class Move(val id: String, val start: Int, val due: Int)

    /**
     * Steps after this one that can't start on time once it's on these days, moved just far enough that they can. Goals never
     * move by themselves, and neither does work that's already going.
     */
    fun later(id: String, start: Int, due: Int): List<Move> {
        val at = linkedMapOf(id to Move(id, start, due))
        val queue = ArrayDeque(listOf(id))
        var left = 5000
        while (queue.isNotEmpty() && left-- > 0) {
            val cur = queue.removeFirst()
            val c = at.getValue(cur)
            for (d in rows.getValue(cur).dependents) {
                val r = rows.getValue(d)
                if (d == id || r.item.done || r.item.isGoal || r.due == null || r.item.active) continue
                val p = at[d] ?: Move(d, r.start!!, r.due)
                if (c.due <= p.start) continue
                val by = c.due + (if (r.hasStart) 1 else 0) - p.start
                at[d] = Move(d, p.start + by, p.due + by)
                queue.add(d)
            }
        }
        return at.values.filter { it.id != id }
    }

    /**
     * The fields that put a task on these days, as the website writes them (`datePatch`): one with a second deadline moves that
     * and keeps the original.
     */
    fun datePatch(id: String, start: Int?, due: Int): Map<String, String> {
        val r = rows[id] ?: return emptyMap()
        val second = r.item.newDueDate.isNotEmpty() && r.orig != null
        val patch = mutableMapOf((if (second) "newDueDate" else "dueDate") to iso(due))
        if (r.item.isGoal) {
            if ((day(r.item.startDate) ?: due) > due) patch["startDate"] = ""
        } else if (start != null && (r.item.startDate.isNotEmpty() || start != due)) patch["startDate"] = iso(if (second) start - (due - r.orig) else start)
        return patch
    }

    companion object {
        /** The order steps happen in: by start, then due, then their place on the board. */
        private val byStart = compareBy<Row>({ it.start ?: Int.MAX_VALUE }, { it.due ?: Int.MAX_VALUE }, { it.item.position })
        fun day(iso: String): Int? = runCatching { LocalDate.parse(iso).toEpochDay().toInt() }.getOrNull()
        fun iso(day: Int): String = LocalDate.ofEpochDay(day.toLong()).toString()
        fun days(n: Int) = "$n day${if (n == 1) "" else "s"}"
        /** "today", "tomorrow", "in 12 days", "3 days ago" */
        fun away(n: Int) = when { n == 0 -> "today"; n == 1 -> "tomorrow"; n == -1 -> "yesterday"; n > 0 -> "in $n days"; else -> "${-n} days ago" }
    }
}
