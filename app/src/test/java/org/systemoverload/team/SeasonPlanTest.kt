package org.systemoverload.team

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.systemoverload.team.model.SeasonPlan

/**
 * The Timeline's plan must match the website's (mod-timeline) and the iPhone app's. plan.expected is the website's own code run on
 * made-up task lists, loops included: one task a line, then the page's sections and things to fix for everyone (=all), one
 * person (=mine) and one subteam (=cad), and a blank line between lists.
 */
class SeasonPlanTest {
    @Test fun matchesTheWebsite() {
        fun ids(s: String) = s.split(",").filter { it.isNotEmpty() }
        fun num(s: String) = s.toIntOrNull()
        var n = 0
        javaClass.classLoader!!.getResource("plan.expected").readText().trim().split("\n\n").forEachIndexed { c, block ->
            val (pages, tasks) = block.lines().partition { it.startsWith("=") }
            val lines = tasks.map { it.split("|") }
            val plan = SeasonPlan(lines.map { f ->
                SeasonPlan.Item(f[0], f[0], f[1], f[2], f[3], f[4], ids(f[5]), ids(f[6]), f[7] == "1", f[8] == "1", f[9] == "1", f[10].toDouble(), ids(f[11]))
            }, 20810)
            for (f in lines) {
                val at = "list $c, ${f[0]}"
                val r = plan.rows.getValue(f[0])
                assertEquals(at, f.subList(12, 16).map(::num), listOf(r.start, r.due, r.orig, if (r.hasStart) 1 else 0))
                val s = plan.status(r)
                assertEquals(at, f.subList(16, 21), listOf(s.kind.name, s.text, s.waitsFor?.let { "Waiting for “$it”" } ?: "", s.clash?.dep ?: "", s.clash?.to?.toString() ?: ""))
                assertEquals("$at waiting", f[21].toInt(), plan.waiting(f[0]))
                if (r.undated) continue
                val start = num(f[22]); val due = f[23].toInt()
                assertEquals("$at moved", f[24], plan.datePatch(f[0], start, due).toSortedMap().entries.joinToString(",") { "${it.key}=${it.value}" })
                if (!r.item.isGoal) assertEquals("$at later", f[25], plan.later(f[0], start ?: due, due).joinToString(",") { "${it.id}:${it.start}:${it.due}" })
                n++
            }
            for (p in pages) {
                val (show, want, fix) = p.drop(1).split("|")
                val secs = plan.sections(setOf("biz", "media"), show, "me")
                assertEquals("list $c, $show", want, secs.joinToString(";") { s -> "${s.id}/${if (s.goal == null) s.title else ""}/${s.lines.joinToString(",") { "${it.id}.${it.depth}" }}" })
                assertEquals("list $c, $show to fix", fix, plan.problems(secs).joinToString(",") { it.id })
            }
        }
        assertTrue(n > 500)
    }

    /** A board's Milestones: only what's asked for, by goal, one level in for each goal that's there too. */
    @Test fun milestonesOfABoard() {
        val plan = SeasonPlan(listOf(
            SeasonPlan.Item("team", subteamId = "goals", dueDate = "2027-02-20", childIds = listOf("mech goal", "cad"), isGoal = true),
            SeasonPlan.Item("mech goal", subteamId = "mech", dueDate = "2027-02-10", childIds = listOf("mech", "elec"), isGoal = true),
            SeasonPlan.Item("mech", subteamId = "mech", startDate = "2027-01-10", dueDate = "2027-01-20"), SeasonPlan.Item("elec", subteamId = "elec", startDate = "2027-01-21", dueDate = "2027-01-25"),
            SeasonPlan.Item("cad", subteamId = "cad", startDate = "2027-01-10", dueDate = "2027-01-20"), SeasonPlan.Item("loose", subteamId = "mech", dueDate = "2027-01-15"),
            SeasonPlan.Item("biz goal", subteamId = "goals", dueDate = "2027-01-30", childIds = listOf("biz"), isGoal = true), SeasonPlan.Item("biz", subteamId = "biz", dueDate = "2027-01-29"),
        ), 20810)
        fun on(sub: String) = plan.milestones { it.item.subteamId == sub }.joinToString(";") { s -> "${s.goal?.id ?: s.title}: " + s.lines.joinToString(",") { "${it.id}.${it.depth}" } }
        assertEquals("team: mech goal.0,mech.1;Not part of a goal: loose.0", on("mech"))
        assertEquals("team: elec.0", on("elec"))
        assertEquals("biz goal: biz.0", on("biz"))
        assertEquals("", on("vision"))
    }

    /** Two goals inside each other, waiting on each other: odd, but it can't hang or crash. */
    @Test fun survivesCircles() {
        val plan = SeasonPlan(listOf(
            SeasonPlan.Item("a", childIds = listOf("b", "a", "c"), isGoal = true), SeasonPlan.Item("b", childIds = listOf("a"), blockedBy = listOf("a"), isGoal = true),
            SeasonPlan.Item("c", startDate = "2026-12-24", dueDate = "2026-12-28", blockedBy = listOf("d")), SeasonPlan.Item("d", startDate = "2026-12-24", dueDate = "2026-12-29", blockedBy = listOf("c")),
        ), 20810)
        val secs = plan.sections(emptySet())
        assertEquals(listOf("a", "other"), secs.map { it.id })
        assertEquals(setOf("b", "c"), secs[0].lines.map { it.id }.toSet())
        plan.problems(secs); plan.later("c", 20811, 20830); plan.waiting("a")
        assertTrue(plan.circles("a", "b"))
    }
}
