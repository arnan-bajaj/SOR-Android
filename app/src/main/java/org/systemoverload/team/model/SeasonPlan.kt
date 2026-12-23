package org.systemoverload.team.model

import java.time.LocalDate

/**
 * The Timeline's forecast: a port of `buildModel` in `mod-timeline` (index.html). Same answers as the website and the iPhone
 * app's `SeasonPlan.swift`; change all three together. Days are whole numbers since 1970, so there are no time zones in here.
 */
class SeasonPlan(items: List<Item>, val today: Int) {
    data class Item(
        val id: String, val title: String = "", val subteamId: String = "",
        val startDate: String = "", val dueDate: String = "", val newDueDate: String = "",
        val blockedBy: List<String> = emptyList(), val childIds: List<String> = emptyList(),
        val isGoal: Boolean = false, val done: Boolean = false,
    )

    /**
     * start/due: the plan, what people typed in. A second deadline replaces the due date and moves the start with it; `orig` is
     * the first one. from/finish: when it really starts and finishes, given what it waits on. by: what holds it back.
     */
    data class Row(
        val item: Item, val start: Int?, val due: Int?, val orig: Int?, val hasStart: Boolean,
        val from: Int, val finish: Int, val slip: Int, val by: String, val heldBack: Boolean,
        val deps: List<String>, val dependents: List<String>,
    ) {
        val undated: Boolean get() = due == null
        val late: Boolean get() = !item.done && due != null && slip > 0
    }

    private data class Plan(val start: Int? = null, val due: Int? = null, val hasStart: Boolean = false, val orig: Int? = null)
    private data class Cast(val from: Int, val finish: Int, val slip: Int = 0, val by: String = "", val heldBack: Boolean = false)

    private val byId = items.associateBy { it.id }
    private val order = items.map { it.id }
    val rows: Map<String, Row>

    private fun parts(t: Item) = if (t.isGoal) t.childIds.filter { it in byId && it != t.id } else emptyList()
    private fun depsOf(t: Item) = (t.blockedBy.filter { it in byId && it != t.id } + parts(t)).distinct()

    init {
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

        val casts = mutableMapOf<String, Cast>()
        fun forecast(id: String, stack: MutableSet<String> = mutableSetOf()): Cast? {
            casts[id]?.let { return it }
            val t = byId.getValue(id)
            val p = planOf(id)
            val due = p.due ?: return null
            val planned = p.start ?: return null
            if (id in stack) return Cast(planned, due) // a loop: don't push
            stack.add(id)
            val f = if (t.done) Cast(planned, minOf(due, today)) else {
                var depFinish: Int? = null
                var by = ""
                for (d in depsOf(t)) { val c = forecast(d, stack) ?: continue; if (depFinish == null || c.finish > depFinish) { depFinish = c.finish; by = d } }
                var from = planned
                var finish: Int
                var held = false
                if (t.isGoal && parts(t).isNotEmpty()) {
                    finish = maxOf(due, depFinish ?: due)
                    held = depFinish != null && depFinish > due
                } else {
                    if (depFinish != null) {
                        val earliest = depFinish + if (p.hasStart) 1 else 0
                        if (earliest > from) { from = earliest; held = true }
                    }
                    finish = from + due - planned
                }
                if (finish < today) finish = today
                Cast(from, finish, maxOf(0, finish - due), if (held) by else "", held && finish > due)
            }
            stack.remove(id)
            casts[id] = f
            return f
        }

        rows = items.associate { t ->
            val p = planOf(t.id)
            val f = forecast(t.id)
            t.id to Row(t, p.start, p.due, p.orig, p.hasStart, f?.from ?: 0, f?.finish ?: 0, f?.slip ?: 0, f?.by ?: "", f?.heldBack ?: false, depsOf(t), dependents[t.id] ?: emptyList())
        }
    }

    /** Everything late that waits on this one, directly or not. */
    fun heldBehind(id: String): List<Row> = walk(id) { it.dependents }.mapNotNull { rows[it] }.filter { it.late }
    /** Would `id` waiting on `other` go in a circle? */
    fun circles(id: String, waitingOn: String) = id == waitingOn || id in walk(waitingOn) { it.deps }

    private fun walk(id: String, key: (Row) -> List<String>): Set<String> {
        val seen = linkedSetOf<String>()
        val queue = ArrayDeque(listOf(id))
        while (queue.isNotEmpty()) rows[queue.removeFirst()]?.let(key)?.forEach { if (seen.add(it)) queue.add(it) }
        return seen
    }

    /** Everything a goal is made of, through the priorities inside it. */
    fun stepsOf(id: String): Set<String> {
        val out = linkedSetOf<String>()
        fun add(g: String) { rows[g]?.item?.childIds?.forEach { c -> if (c != g && c in rows && out.add(c) && rows.getValue(c).item.isGoal) add(c) } }
        add(id)
        return out
    }

    data class Line(val id: String, val depth: Int = 0, val kids: Int = 0, val folded: Boolean = false)

    /**
     * The Schedule's rows: each goal in date order with its steps under it, then what isn't part of a goal.
     * ops: Business and Outreach, which only show inside a goal that has technical steps.
     */
    fun outline(ops: Set<String>, folded: Set<String>): Pair<List<Line>, List<Line>> {
        fun onTimeline(r: Row): Boolean {
            if (!r.item.isGoal) return r.item.subteamId !in ops
            val parts = r.item.childIds.mapNotNull { rows[it] }
            return parts.isEmpty() || parts.any { it.item.subteamId !in ops }
        }
        val all = order.mapNotNull { rows[it] }
        val inGoal = all.filter { it.item.isGoal && onTimeline(it) && !(it.item.done && (it.due ?: 0) < today - 21) }.flatMap { stepsOf(it.item.id) }.toSet()
        val shown = all.filter { r -> r.due != null && (onTimeline(r) || r.item.id in inGoal) && (!(r.item.done && r.due < today - 7) || r.item.id in inGoal) }
        val here = shown.map { it.item.id }.toSet()
        val placed = mutableSetOf<String>()
        val out = mutableListOf<Line>()
        fun place(r: Row, depth: Int, hide: Boolean) {
            if (!placed.add(r.item.id)) return
            val kids = if (r.item.isGoal) r.item.childIds.filter { it in here && it !in placed }.mapNotNull { rows[it] }
                .sortedWith(compareBy({ it.start }, { it.due }, { it.item.id })) else emptyList()
            val fold = r.item.id in folded
            if (!hide) out.add(Line(r.item.id, depth, kids.size, fold))
            kids.forEach { place(it, depth + 1, hide || fold) }
        }
        val goals = shown.filter { it.item.isGoal }.sortedWith(compareBy({ it.due }, { it.start }, { it.item.id }))
        val nested = goals.flatMap { it.item.childIds }.toSet()
        goals.filter { it.item.id !in nested }.forEach { place(it, 0, false) }
        goals.forEach { place(it, 0, false) }
        val rest = shown.filter { it.item.id !in placed }.sortedWith(compareBy({ it.item.done }, { it.due }, { it.start }, { it.item.title }))
        return out to rest.map { Line(it.item.id) }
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
        } else if (start != null && (r.item.startDate.isNotEmpty() || start != due)) patch["startDate"] = iso(if (second) start - (due - r.orig!!) else start)
        return patch
    }

    companion object {
        fun day(iso: String): Int? = runCatching { LocalDate.parse(iso).toEpochDay().toInt() }.getOrNull()
        fun iso(day: Int): String = LocalDate.ofEpochDay(day.toLong()).toString()
    }
}
