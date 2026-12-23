package org.systemoverload.team

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.systemoverload.team.model.SeasonPlan

/**
 * The Timeline's forecast must match the website's (`buildModel` in mod-timeline) and the iPhone app's. plan.expected is the
 * website's own code run on made-up task lists, loops included: one task a line, a blank line between lists.
 */
class SeasonPlanTest {
    @Test fun matchesTheWebsite() {
        fun ids(s: String) = s.split(",").filter { it.isNotEmpty() }
        fun num(s: String) = s.toIntOrNull()
        var n = 0
        javaClass.classLoader!!.getResource("plan.expected").readText().trim().split("\n\n").forEachIndexed { c, block ->
            val lines = block.lines().map { it.split("|") }
            val plan = SeasonPlan(lines.map { f -> SeasonPlan.Item(f[0], f[0], f[1], f[2], f[3], f[4], ids(f[5]), ids(f[6]), f[7] == "1", f[8] == "1") }, 20810)
            for (f in lines) {
                val r = plan.rows.getValue(f[0])
                val got = listOf(r.start, r.due, r.orig, if (r.undated) null else r.finish, if (r.undated) null else r.from, r.slip, if (r.late) 1 else 0, if (r.late && r.heldBack) 1 else 0)
                assertEquals("list $c, ${f[0]}", f.subList(9, 17).map(::num), got)
                assertEquals("list $c, ${f[0]} holds up", ids(f[17]), plan.heldBehind(f[0]).map { it.item.id }.sorted())
                if (!r.undated) assertEquals("list $c, ${f[0]} moved", f[20], plan.datePatch(f[0], if (r.item.isGoal) null else num(f[18]), num(f[19])!!).toSortedMap().entries.joinToString(",") { "${it.key}=${it.value}" })
                n++
            }
            val rows = plan.outline(setOf("biz", "media"), emptySet()).let { it.first + it.second }.map { it.id }
            assertEquals("list $c has a row twice", rows.distinct(), rows)
        }
        assertTrue(n > 500)
    }
}
