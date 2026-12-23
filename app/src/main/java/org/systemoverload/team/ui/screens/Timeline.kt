package org.systemoverload.team.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.systemoverload.team.data.*
import org.systemoverload.team.model.*
import org.systemoverload.team.ui.*

/**
 * Timeline: the Schedule (each goal and its steps on a chart, with what's running late) and the Pinboard (the same goals as
 * sticky notes, in date order, with competitions where they fall). The website's Timeline, laid out for a phone.
 */
@Composable
fun TimelineScreen() {
    val nav = LocalNav.current
    var mode by rememberSaveable { mutableStateOf(M.prefs.getString("timelineMode", "schedule")!!) }
    val plan = M.seasonPlan
    Page("Timeline", tint = Brand.violet, actions = { if (M.canEdit) IconButton(onClick = { nav.push(Screen.NewGoal) }) { Icon(Icons.Default.Add, "Add goal") } }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Segmented(listOf("schedule" to "Schedule", "pinboard" to "Pinboard"), mode) { mode = it; M.prefs.edit().putString("timelineMode", it).apply() }
            when {
                "tasks" !in M.loaded && !M.demo -> SkeletonRows(4)
                plan.rows.values.none { it.item.isGoal || !it.undated } -> Empty()
                else -> { Summary(plan); if (mode == "pinboard") Pinboard(plan) else ScheduleChart(plan) }
            }
        }
    }
}

@Composable
private fun Summary(plan: SeasonPlan) {
    val goals = plan.rows.values.filter { it.item.isGoal && !it.item.done }
    val late = goals.count { it.late }
    val steps = plan.rows.values.filter { it.item.isGoal }.flatMap { plan.stepsOf(it.item.id) }.toSet().map { plan.rows.getValue(it) }.filter { !it.item.isGoal }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        M.upcoming.firstOrNull { it.isCompetition && !it.isNotCompeting }?.let { c ->
            val n = maxOf(0, Day.until(c.dayKey) ?: 0)
            Row(Modifier.fillMaxWidth().glass(18.dp).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.EmojiEvents, null, tint = Brand.amber)
                Text("$n day${if (n == 1) "" else "s"}", style = T.headline)
                Text("to ${c.title}", style = T.sub, color = P.secondary)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${goals.size - late} of ${goals.size}", "goals on track", Icons.Default.TrackChanges, if (late > 0) Brand.red else Brand.green, Modifier.weight(1f))
            StatTile("${steps.count { it.item.done }} of ${steps.size}", "steps done", Icons.Default.Check, Brand.blue, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Empty() {
    val nav = LocalNav.current
    Column(Modifier.fillMaxWidth().glass(22.dp).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Default.Flag, null, Modifier.size(36.dp), tint = Brand.violet)
        Text("Nothing planned yet", style = T.headline)
        Text(if (M.canEdit) "Start with something big the team has to reach, then add the steps to get there. Leads can also start from a ready-made kickoff plan on the website's Timeline."
             else "The season's goals show up here once someone adds them.", style = T.sub, color = P.secondary, textAlign = TextAlign.Center)
        if (M.canEdit) Button(onClick = { nav.push(Screen.NewGoal) }) { Text("Add a goal") }
    }
}

// Words

private fun short(day: Int) = Day.fmt(SeasonPlan.iso(day), "MMM d")
private fun span(a: Int, b: Int): String = if (a == b) short(b) else {
    val same = SeasonPlan.iso(a).take(7) == SeasonPlan.iso(b).take(7)
    "${short(a)} – ${if (same) SeasonPlan.iso(b).takeLast(2).trimStart('0') else short(b)}"
}

/** "5 days late, waiting on Choose the final concept", or null when it's on time. */
private fun SeasonPlan.trouble(r: SeasonPlan.Row): String? {
    if (!r.late) return null
    val by = rows[r.by]
    val late = "${r.slip} day${if (r.slip == 1) "" else "s"} late"
    return if (r.heldBack && by != null) "$late, waiting on ${by.item.title}" else late
}

@Composable
private fun StateIcon(r: SeasonPlan.Row, color: Color, size: Dp = 18.dp) = Icon(
    if (r.item.done) Icons.Default.CheckCircle else if (r.late) Icons.Default.Error else if (r.item.isGoal) Icons.Default.TrackChanges else Icons.Outlined.Circle,
    if (r.item.done) "Done" else if (r.late) "Late" else if (r.item.isGoal) "Goal" else "Open",
    Modifier.size(size), tint = if (r.item.done) Brand.green else if (r.late) Brand.red else color,
)

private fun colorOf(r: SeasonPlan.Row) = if (r.item.isGoal) Brand.blue else M.subteam(r.item.subteamId)?.color ?: Brand.blue
private val byDate = compareBy<SeasonPlan.Row>({ it.start ?: Int.MAX_VALUE }, { it.due ?: Int.MAX_VALUE }, { it.item.id })

// Schedule

private fun weekday(day: Int) = Math.floorMod(day + 3, 7) // Monday is 0

/** One chart that scrolls sideways. Each row's title stays put above its bar, so it can always be read. */
@Composable
private fun ScheduleChart(plan: SeasonPlan) {
    val nav = LocalNav.current
    var folded by remember { mutableStateOf(M.prefs.getStringSet("timelineFolded", emptySet())!!.toSet()) }
    var zoom by remember { mutableStateOf(M.prefs.getString("timelineZoom", "season")!!) }
    val density = LocalDensity.current
    val rowH = 66.dp * maxOf(1f, density.fontScale)
    val headH = 46.dp
    val (goals, rest) = plan.outline(M.opsSubteams, folded)
    val items: List<SeasonPlan.Line?> = goals + (if (goals.isNotEmpty() && rest.isNotEmpty()) listOf(null) else emptyList()) + rest // null: the "Not part of a goal" heading
    val shown = (goals + rest).map { plan.rows.getValue(it.id) }
    val comps = M.events.filter { it.isCompetition && !it.isNotCompeting }.mapNotNull { SeasonPlan.day(it.dayKey) }
    val nextComp = comps.filter { it >= plan.today }.minOrNull()
    val first = minOf(shown.minOfOrNull { it.start!! } ?: plan.today, plan.today) - 7
    val lo = first - weekday(first)
    val hi = listOfNotNull(shown.maxOfOrNull { maxOf(it.due!!, it.finish) }, nextComp, plan.today + 21).max() + 10
    val fit = (LocalConfiguration.current.screenWidthDp - 32f) / (hi - lo) // the whole season, edge to edge
    val scale = when (zoom) { "days" -> 26f; "weeks" -> maxOf(11f, fit); else -> fit }
    val width = ((hi - lo) * scale).dp
    val height = headH + rowH * items.size
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    fun todayAt(s: Float) = with(density) { maxOf(0f, (((plan.today - lo) * s).dp - 90.dp).toPx()).toInt() }
    LaunchedEffect(scale, scroll.maxValue > 0) { scroll.scrollTo(todayAt(scale)) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Segmented(listOf("season" to "Season", "weeks" to "Weeks", "days" to "Days"), zoom, Modifier.weight(1f)) { zoom = it; M.prefs.edit().putString("timelineZoom", it).apply() }
            OutlinedButton(onClick = { scope.launch { scroll.animateScrollTo(todayAt(scale)) } }) { Text("Today") }
        }
        Box(Modifier.fillMaxWidth().height(height).glass(20.dp).clip(RoundedCornerShape(20.dp))) {
            Box(Modifier.horizontalScroll(scroll).size(width, height)) {
                Grid(lo, hi, scale, comps, plan.today, headH, rowH, items.size)
                items.forEachIndexed { i, l ->
                    val r = l?.let { plan.rows[it.id] } ?: return@forEachIndexed
                    Box(Modifier.offset(y = headH + rowH * i).size(width, rowH).clearAndSetSemantics {}.clickable { nav.push(Screen.PlanTask(r.item.id)) }) { Bar(plan, r, lo, scale, rowH) }
                }
            }
            Column(Modifier.padding(top = headH)) {
                items.forEach { l ->
                    if (l == null) Text("Not part of a goal · ${rest.size}", style = T.subStrong, color = P.secondary, modifier = Modifier.height(rowH).wrapContentHeight().padding(start = 14.dp))
                    else RowLabel(plan, l, rowH) {
                        folded = if (l.id in folded) folded - l.id else folded + l.id
                        M.prefs.edit().putStringSet("timelineFolded", folded).apply()
                    }
                }
            }
        }
        Caption("Tap a row to change its dates or what it waits on. Red is how far it slips.")
    }
}

/** The dates at the top, and lines down the bars only: nothing runs through the words. */
@Composable
private fun Grid(lo: Int, hi: Int, scale: Float, comps: List<Int>, today: Int, headH: Dp, rowH: Dp, rows: Int) {
    val measure = rememberTextMeasurer()
    val soft = P.secondary; val strong = P.text
    Canvas(Modifier.fillMaxSize()) {
        fun x(day: Int) = ((day - lo) * scale).dp.toPx()
        fun line(day: Int, color: Color, w: Dp, from: Dp) {
            drawRect(color, Offset(x(day) - w.toPx() / 2, from.toPx()), Size(w.toPx(), (headH - from).toPx()))
            for (r in 1..rows) drawRect(color, Offset(x(day) - w.toPx() / 2, (headH + rowH * r - 26.dp).toPx()), Size(w.toPx(), 24.dp.toPx()))
        }
        fun words(s: String, style: androidx.compose.ui.text.TextStyle, color: Color, at: Float, y: Dp, center: Boolean = true) {
            val m = measure.measure(s, style)
            val left = if (center) at - m.size.width / 2 else at
            if (left >= 0 && left + m.size.width <= size.width) drawText(m, color, Offset(left, y.toPx() - m.size.height / 2))
        }
        var lastTick = -1000f; var lastMonth = -1000f
        for (d in lo until hi) {
            val iso = SeasonPlan.iso(d)
            if (weekday(d) == 0) {
                line(d, soft.copy(alpha = 0.16f), 1.dp, headH - 6.dp)
                if (x(d) - lastTick >= 46.dp.toPx() && d != lo && kotlin.math.abs(x(d) - x(today)) > 34.dp.toPx()) { // not under the word Today
                     words(iso.takeLast(2).trimStart('0'), T.tiny, soft, x(d), 32.dp); lastTick = x(d) }
            }
            if ((d == lo || iso.endsWith("-01")) && x(d) - lastMonth > 82.dp.toPx()) { words(Day.fmt(iso, "MMMM"), T.captionStrong, strong, x(d) + 6.dp.toPx(), 13.dp, center = false); lastMonth = x(d) }
        }
        comps.filter { it in lo until hi }.forEach { line(it, Brand.amber.copy(alpha = 0.55f), 1.5.dp, headH - 4.dp); words("🏆", T.tiny, Brand.amber, x(it), headH - 14.dp) }
        line(today, Brand.red.copy(alpha = 0.55f), 1.5.dp, headH - 4.dp)
        words("Today", T.tiny, Brand.red, x(today), headH - 14.dp)
    }
}

/** The bar under the title: what's planned, and in red how far it's really pushed. */
@Composable
private fun Bar(plan: SeasonPlan, r: SeasonPlan.Row, lo: Int, scale: Float, rowH: Dp) {
    val color = colorOf(r)
    val x = ((r.start!! - lo) * scale).dp
    val w = maxOf(10f, (r.due!! - r.start + 1) * scale).dp
    val y = rowH - 20.dp
    val goal = r.item.isGoal
    if (r.late && r.finish > r.due) Box(Modifier.offset(x, if (goal) y + 3.dp else y).size(((r.finish - r.start + 1) * scale).dp, if (goal) 6.dp else 12.dp)
        .clip(CircleShape).background(Brand.red.copy(alpha = 0.28f)).border(1.dp, Brand.red.copy(alpha = 0.7f), CircleShape))
    if (goal) {
        val kids = r.item.childIds.mapNotNull { plan.rows[it] }
        val part = if (r.item.done) 1f else if (kids.isEmpty()) 0f else kids.count { it.item.done } / kids.size.toFloat()
        Box(Modifier.offset(x, y + 3.dp).size(w, 6.dp).clip(CircleShape).background(color.copy(alpha = 0.3f)))
        Box(Modifier.offset(x, y + 3.dp).size(w * part, 6.dp).clip(CircleShape).background(color))
        Box(Modifier.offset(x + w - 7.dp, y - 0.5.dp).size(13.dp).rotate(45f).clip(RoundedCornerShape(3.dp)).background(if (r.item.done) Brand.green else if (r.late) Brand.red else color))
    } else Box(Modifier.offset(x, y).size(w, 12.dp).clip(CircleShape).background(color.copy(alpha = if (r.item.done) 0.3f else if ((M.task(r.item.id)?.columnId ?: "todo") != "todo") 1f else 0.55f)))
}

@Composable
private fun RowLabel(plan: SeasonPlan, l: SeasonPlan.Line, rowH: Dp, onFold: () -> Unit) {
    val nav = LocalNav.current
    val r = plan.rows.getValue(l.id)
    val kids = r.item.childIds.mapNotNull { plan.rows[it] }
    val sub = if (r.item.isGoal) "Due ${short(r.due!!)}" + if (kids.isEmpty()) "" else " · ${kids.count { it.item.done }} of ${kids.size} done"
        else listOf(span(r.start!!, r.due!!), M.subteam(r.item.subteamId)?.name ?: "").filter { it.isNotEmpty() }.joinToString(" · ")
    Column(Modifier.fillMaxWidth().height(rowH)) {
        HorizontalDivider(color = P.secondary.copy(alpha = if (l.depth == 0) 0.22f else 0.1f))
        Row(Modifier.fillMaxWidth().padding(start = if (l.kids > 0) 2.dp else (14 + l.depth * 16).dp, end = 6.dp)) {
            if (l.kids > 0) Box(Modifier.size(34.dp, 40.dp).clickable(onClickLabel = if (l.folded) "Show steps" else "Hide steps", onClick = onFold), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.ExpandMore, if (l.folded) "Show steps" else "Hide steps", Modifier.size(20.dp).rotate(if (l.folded) -90f else 0f), tint = P.secondary)
            }
            Column(Modifier.weight(1f).padding(top = 7.dp).semantics(mergeDescendants = true) { role = Role.Button; onClick { nav.push(Screen.PlanTask(l.id)); true } }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StateIcon(r, colorOf(r), 16.dp)
                    Text(r.item.title, style = if (r.item.isGoal) T.subStrong.copy(fontWeight = FontWeight.Bold) else T.sub.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (r.item.done) P.secondary else P.text, textDecoration = if (r.item.done) TextDecoration.LineThrough else null)
                }
                Text(plan.trouble(r) ?: sub, style = T.caption, color = if (r.late) Brand.red else P.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (r.item.isGoal && M.canEdit) IconButton(onClick = { nav.push(Screen.NewStep(l.id)) }, Modifier.size(44.dp)) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(P.secondary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, "Add a step to ${r.item.title}", Modifier.size(17.dp)) }
            }
        }
    }
}

// Pinboard

private val noteTints = listOf(Brand.amber, Brand.blue, Brand.violet, Brand.green, Brand.pink)

private sealed class Entry { class G(val g: SeasonPlan.Row, val n: Int) : Entry(); class C(val c: CalEvent) : Entry() }

@Composable
private fun Pinboard(plan: SeasonPlan) {
    // Team goals, plus subteam priorities that aren't part of one, in date order. Done ones stay up for two weeks.
    val all = plan.rows.values.filter { it.item.isGoal }
    val inTeamGoal = all.filter { it.item.subteamId == "goals" }.flatMap { it.item.childIds }.toSet()
    val fortnight = nowMs - 14 * 86_400_000.0
    val goals = all.filter { (it.item.subteamId == "goals" || it.item.id !in inTeamGoal) && (!it.item.done || (M.task(it.item.id)?.updatedAt ?: 0.0) > fortnight) }
        .sortedWith(compareBy({ it.due ?: Int.MAX_VALUE }, { it.item.id }))
    if (goals.isEmpty()) {
        Text("No goals yet. Add one to pin it up here.", Modifier.fillMaxWidth().glass(22.dp).padding(28.dp), style = T.sub, color = P.secondary, textAlign = TextAlign.Center)
        return
    }
    val comps = M.upcoming.filter { it.isCompetition && !it.isNotCompeting }
    // Competitions sit in the line where they fall.
    val out = mutableListOf<Entry>()
    var ci = 0
    goals.forEachIndexed { n, g ->
        while (ci < comps.size && g.due != null && comps[ci].dayKey <= SeasonPlan.iso(g.due)) { out.add(Entry.C(comps[ci])); ci++ }
        out.add(Entry.G(g, n))
    }
    if (ci < comps.size && goals.last().due != null) out.add(Entry.C(comps[ci]))
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        out.forEachIndexed { i, e -> when (e) { is Entry.G -> Note(plan, e.g, e.n, i % 2 == 0); is Entry.C -> CompBand(e.c) } }
    }
}

@Composable
private fun Note(plan: SeasonPlan, g: SeasonPlan.Row, n: Int, left: Boolean) {
    val nav = LocalNav.current
    val team = g.item.subteamId == "goals"
    val tint = if (team) noteTints[n % noteTints.size] else M.subteam(g.item.subteamId)?.color ?: Brand.blue
    val parts = g.item.childIds.mapNotNull { plan.rows[it] }.sortedWith(byDate)
    val shape = RoundedCornerShape(18.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            Modifier.fillMaxWidth().rotate(if (left) -1.2f else 1.2f).shadow(10.dp, shape).clip(shape).background(P.card)
                .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.34f), tint.copy(alpha = 0.14f)))).border(1.dp, tint.copy(alpha = 0.35f), shape)
                .clickable { nav.push(Screen.PlanTask(g.item.id)) }.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("%02d".format(n + 1), fontSize = 30.sp, fontWeight = FontWeight.Black, color = tint.copy(alpha = 0.9f), modifier = Modifier.weight(1f))
                Icon(Icons.Default.PushPin, null, Modifier.rotate(30f), tint = Brand.red)
            }
            Text(g.item.title, style = T.title3.copy(fontWeight = FontWeight.Bold), textDecoration = if (g.item.done) TextDecoration.LineThrough else null)
            Text((if (team) "Team goal" else "${M.subteam(g.item.subteamId)?.name ?: "Subteam"} priority") + " · " + if (g.item.done) "done" else g.due?.let { "due ${short(it)}" } ?: "no date yet",
                style = T.caption, color = P.secondary)
            plan.trouble(g)?.let { Text(it, style = T.captionStrong, color = Brand.red) }
            if (parts.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val done = parts.count { it.item.done }
                LinearProgressIndicator(progress = { done / parts.size.toFloat() }, Modifier.weight(1f), color = tint)
                Text("$done of ${parts.size}", style = T.captionStrong, color = P.secondary)
            }
        }
        Column(Modifier.padding(start = 22.dp)) {
            parts.forEach { p -> PlanRow(plan, p) { nav.push(Screen.PlanTask(p.item.id)) } }
            if (M.canEdit && !g.item.done) TextButton(onClick = { nav.push(Screen.NewStep(g.item.id)) }) { Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add a step") }
        }
    }
}

@Composable
private fun CompBand(c: CalEvent) {
    val days = maxOf(0, Day.until(c.dayKey) ?: 0)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.wash(Brand.red)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Default.EmojiEvents, null, tint = Color.White)
        Column {
            Text(c.title, style = T.subStrong, color = Color.White)
            Text("${Day.fmt(c.day, "EEE, MMM d")} · in $days days", style = T.caption, color = Color.White)
        }
    }
}

/** A task in a list: its state, name, subteam, who's on it and when it's due. */
@Composable
private fun PlanRow(plan: SeasonPlan, r: SeasonPlan.Row, pad: Dp = 0.dp, onClick: () -> Unit) {
    val who = M.task(r.item.id)?.assigneeUids.orEmpty().mapNotNull { M.person(it)?.firstName }.take(2).joinToString(", ")
    val at = if (r.item.done) "done" else if (r.undated) "no date yet" else span(r.start!!, r.due!!)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = pad, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StateIcon(r, M.subteam(r.item.subteamId)?.color ?: P.secondary, 20.dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(r.item.title, style = T.sub.copy(fontWeight = FontWeight.Medium), color = if (r.item.done) P.secondary else P.text, textDecoration = if (r.item.done) TextDecoration.LineThrough else null)
            Text(plan.trouble(r) ?: listOf(M.subteam(r.item.subteamId)?.name ?: "", who, at).filter { it.isNotEmpty() }.joinToString(" · "), style = T.caption, color = if (r.late) Brand.red else P.secondary)
        }
    }
}

// One task on the plan: its dates, what it waits on and what waits for it

private data class ChangeNote(val text: String, val changes: List<TaskChange>, val held: Int = 0)

@Composable
fun PlanTaskScreen(id: String) {
    val nav = LocalNav.current
    val plan = M.seasonPlan
    val r = plan.rows[id]
    val goal = r?.item?.isGoal == true
    var picking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<ChangeNote?>(null) }
    Page(if (goal) "Goal" else "Step", tint = Brand.violet) {
        if (r == null) { EmptyNote("This task is gone."); return@Page }
        fun save(start: Int?, due: Int) {
            val s = if (goal) null else minOf(start ?: due, due)
            val (changes, held) = M.setDays(id, s, due) ?: return
            note = ChangeNote(if (s == null || s == due) "Now due ${short(due)}" else "Now ${span(s, due)}", changes, held)
        }
        val links = (if (goal) r.item.childIds else r.item.blockedBy).mapNotNull { plan.rows[it] }.sortedWith(byDate)
        val after = r.dependents.mapNotNull { plan.rows[it] }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
            FormSection {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(r.item.title, style = T.title3)
                    val team = M.subteam(r.item.subteamId)?.name ?: ""
                    Text(if (!goal) team else if (r.item.subteamId == "goals") "Team goal" else "$team priority", style = T.sub, color = P.secondary)
                    plan.trouble(r)?.let { Text(it, style = T.subStrong, color = Brand.red) }
                }
                RowDivider()
                ValueRow("Open the full task", "›", onClick = { nav.push(Screen.Task(id)) })
            }
            FormSection("Dates") {
                PlanDay(if (goal) null else "Starts", r.start) { d -> save(d, maxOf(d, r.due ?: d)) }
                PlanDay("Due", r.due) { d -> save(r.start, d) }
                if (r.orig != null && r.orig != r.due) ValueRow("First deadline", short(r.orig))
                note?.let { n ->
                    RowDivider()
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (n.held == 0) n.text else "${n.text}. ${n.held} later one${if (n.held == 1) "" else "s"} can't start on time.", style = T.sub)
                        if (n.changes.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (n.held > 0) Button(onClick = {
                                val moves = M.moveHeld(id, n.changes)
                                note = ChangeNote("Moved ${moves.size} later one${if (moves.size == 1) "" else "s"}", moves + n.changes)
                            }) { Text(if (n.held == 1) "Move it too" else "Move them too") }
                            OutlinedButton(onClick = { M.applyChanges(n.changes, undo = true); note = null }) { Text("Undo") }
                        }
                    }
                }
            }
            FormSection(if (goal) "Its steps" else "Waits on") {
                links.forEach { l -> PlanRow(plan, l, 14.dp) { nav.push(Screen.PlanTask(l.item.id)) } }
                if (links.isEmpty()) Text(if (goal) "No steps yet" else "Nothing. It can start any time.", Modifier.padding(14.dp), color = P.secondary, style = T.body)
                if (M.canEdit) {
                    RowDivider()
                    if (goal) FormRow(onClick = { nav.push(Screen.NewStep(id)) }) { Text("Add a step", color = P.accent, style = T.body) }
                    FormRow(onClick = { picking = true }) { Text(if (goal) "Choose from existing tasks" else "Change what it waits on", color = P.accent, style = T.body) }
                }
            }
            if (after.isNotEmpty()) FormSection("Needed by") { after.forEach { l -> PlanRow(plan, l, 14.dp) { nav.push(Screen.PlanTask(l.item.id)) } } }
        }
        if (picking) TaskPicker(if (goal) "Its steps" else "Waits on", if (goal) r.item.childIds else r.item.blockedBy, id, { picking = false }) { ids ->
            val c = M.setLinks(id, if (goal) "childIds" else "blockedBy", ids)
            note = if (c != null) ChangeNote("Saved", c) else ChangeNote("Not saved: one of those already waits on this one, so it would go in a circle.", emptyList())
        }
    }
}

@Composable
private fun PlanDay(label: String?, day: Int?, onPick: (Int) -> Unit) {
    if (label == null) return
    var picking by remember { mutableStateOf(false) }
    FormRow(onClick = { picking = true }, enabled = M.canEdit) {
        Text(label, style = T.body, modifier = Modifier.weight(1f))
        Text(day?.let { Day.fmt(SeasonPlan.iso(it), "EEE, MMM d") } ?: "Pick a day", color = if (M.canEdit) P.accent else P.secondary, style = T.body)
    }
    if (picking) DayPickerDialog(day?.let { SeasonPlan.iso(it) } ?: "", { picking = false }) { iso -> SeasonPlan.day(iso)?.let(onPick) }
}

// Adding

@Composable
private fun AddButton(saving: Boolean, ready: Boolean, onClick: () -> Unit) = TextButton(onClick = onClick, enabled = ready && !saving) { Text(if (saving) "Adding" else "Add", fontWeight = FontWeight.SemiBold) }

@Composable
fun NewGoalScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val comp = M.upcoming.firstOrNull { it.isCompetition && !it.isNotCompeting }
    var title by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf(comp?.dayKey ?: Day.inDays(21)) }
    var board by rememberSaveable { mutableStateOf("goals") }
    var saving by remember { mutableStateOf(false) }
    Page("Add a goal", tint = Brand.violet, actions = {
        AddButton(saving, title.isNotBlank()) {
            saving = true
            scope.launch { runCatching { M.addGoal(title.trim(), due, board) }.onSuccess { nav.pop() }.onFailure { M.toast = AppModel.friendly(it); saving = false } }
        }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
            FormSection(footer = "Something big the team has to reach. Add the steps to get there next.") { PlainField(title, { title = it }, "Robot designed", style = T.title3) }
            FormSection(footer = comp?.let { "${it.title} is ${Day.pretty(it.dayKey)}." }) {
                PlanDay("Due", SeasonPlan.day(due)) { due = SeasonPlan.iso(it) }
                ChoiceRow("Whose goal", board, listOf("goals" to "The whole team") + M.boards.map { it.id to it.name }) { board = it }
            }
        }
    }
}

/** A step starts out right after the goal's last one, waiting on it: usually only the name needs typing. */
@Composable
fun NewStepScreen(goalId: String) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val plan = M.seasonPlan
    val g = plan.rows[goalId]
    val steps = plan.stepsOf(goalId).map { plan.rows.getValue(it) }
    val last = remember { steps.filter { it.due != null && !it.item.isGoal }.maxWithOrNull(compareBy({ it.due }, { it.item.id })) }
    val first = remember {
        var s = maxOf(plan.today, last?.let { it.due!! + 1 } ?: plan.today)
        var d = s + 6
        if (g?.due != null && g.due >= plan.today) { d = minOf(d, g.due); s = minOf(s, d) }
        s to d
    }
    var title by rememberSaveable { mutableStateOf("") }
    var start by rememberSaveable { mutableStateOf(first.first) }
    var due by rememberSaveable { mutableStateOf(first.second) }
    var waits by rememberSaveable { mutableStateOf(if (last != null && !last.item.done && last.due!! < first.first) last.item.id else "") }
    var board by rememberSaveable { mutableStateOf(listOf(g?.item?.subteamId, last?.item?.subteamId, M.profile?.subteamIds?.firstOrNull()).firstOrNull { id -> M.boards.any { it.id == id } } ?: M.boards.firstOrNull()?.id ?: "") }
    var who by remember { mutableStateOf(emptyList<String>()) }
    var people by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    Page("Add a step", tint = Brand.violet, actions = {
        AddButton(saving, title.isNotBlank() && board.isNotEmpty()) {
            saving = true
            scope.launch {
                runCatching { M.addStep(goalId, title.trim(), board, SeasonPlan.iso(start), SeasonPlan.iso(due), waits, who) }
                    .onSuccess { nav.pop() }.onFailure { M.toast = AppModel.friendly(it); saving = false }
            }
        }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
            FormSection(footer = g?.let { "For “${it.item.title}”${it.due?.let { d -> ", due ${short(d)}" } ?: ""}." }) { PlainField(title, { title = it }, "What has to get done", style = T.title3) }
            FormSection {
                ChoiceRow("Subteam", board, M.boards.map { it.id to it.name }) { board = it }
                PlanDay("Starts", start) { start = it; due = maxOf(due, it) }
                PlanDay("Due", due) { due = it; start = minOf(start, it) }
                ChoiceRow("Can't start until", waits, listOf("" to "Any time") + steps.filter { !it.item.done }.map { it.item.id to "${it.item.title} is done" }) { waits = it }
                ValueRow("Who", if (who.isEmpty()) "Decide later" else who.mapNotNull { M.person(it)?.firstName }.joinToString(", "), onClick = { people = true })
            }
        }
        if (people) PeoplePicker("Who", who, { people = false }) { who = it }
    }
}
