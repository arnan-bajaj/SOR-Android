package org.systemoverload.team.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.systemoverload.team.data.*
import org.systemoverload.team.model.*
import org.systemoverload.team.model.SeasonPlan.Kind
import org.systemoverload.team.ui.*

/**
 * Timeline: the season's goals and the milestones to get there (a step, in the code), in date order down the page. The website's Timeline on a phone.
 * The top says what's on now, what's next and how long until the next competition; under it are the things to fix, each with a
 * button that fixes it. Tapping a goal or a milestone opens its card, like everywhere else.
 * Color always means the same thing: green done, blue on now, gray later, orange dates that don't fit, red overdue.
 */
@Composable
fun TimelineScreen() {
    val nav = LocalNav.current
    var show by rememberSaveable { mutableStateOf("all") } // "all", "mine" or a subteam
    var undo by remember { mutableStateOf<ChangeNote?>(null) }
    val plan = M.seasonPlan
    val ops = M.opsSubteams
    val sections = plan.sections(ops, show, M.uid)
    Page("Timeline", tint = Brand.violet, actions = { if (M.canEdit) IconButton(onClick = { nav.push(Screen.NewGoal()) }) { Icon(Icons.Default.Add, "Add a goal") } }) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = if (undo == null) 28.dp else 104.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when {
                    "tasks" !in M.loaded && !M.demo -> SkeletonRows(4)
                    sections.isEmpty() && show == "all" -> Empty()
                    else -> {
                        Summary(plan, sections)
                        Fixes(plan, sections) { undo = it }
                        ShowPicker(plan, ops, show) { show = it }
                        if (sections.isEmpty()) Text(if (show == "mine") "Nothing on the timeline has your name on it." else "This subteam has nothing on the timeline.",
                            Modifier.fillMaxWidth().glass(16.dp).padding(24.dp), style = T.sub, color = P.secondary, textAlign = TextAlign.Center)
                        else PlanList(plan, sections)
                        WebPlan()
                    }
                }
            }
            undo?.let { n -> UndoBar(n, Modifier.align(Alignment.BottomCenter)) { undo = null } }
        }
    }
}

// Words

private fun short(day: Int) = Day.fmt(SeasonPlan.iso(day), "MMM d")
private fun span(a: Int, b: Int): String = if (a == b) short(b) else {
    val same = SeasonPlan.iso(a).take(7) == SeasonPlan.iso(b).take(7)
    "${short(a)} – ${if (same) SeasonPlan.iso(b).takeLast(2).trimStart('0') else short(b)}"
}
private fun count(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"
private fun words(vararg s: String?) = s.filter { !it.isNullOrEmpty() }.joinToString(" · ")
private val SeasonPlan.Row.quoted get() = "“${item.title}”"

/** "Sam, You +1" */
private fun whoOf(r: SeasonPlan.Row): String {
    val names = r.item.who.mapNotNull { if (it == M.uid) "You" else M.person(it)?.firstName }
    return names.take(2).joinToString(", ") + if (names.size > 2) " +${names.size - 2}" else ""
}
private fun nobody(r: SeasonPlan.Row) = if (M.task(r.id)?.let { M.onPlan(it) } != false) "No project manager yet" else "No one yet"
private fun subOf(r: SeasonPlan.Row) = if (r.item.subteamId == "goals") null else M.subteam(r.item.subteamId)?.name

@Composable
private fun colorOf(k: Kind): Color = when (k) {
    Kind.done -> Brand.green
    Kind.late -> if (P.dark) Color(0xFFFF6961) else Brand.red
    Kind.clash -> if (P.dark) Brand.amber else Color(0xFFB25000) // dark enough to read on white
    Kind.doing, Kind.ready -> P.accent
    Kind.next -> P.secondary
}

@Composable
private fun Glyph(k: Kind, goal: Boolean = false, size: Dp = 20.dp) = Icon(
    when {
        k == Kind.done -> Icons.Default.CheckCircle
        k == Kind.late || k == Kind.clash -> Icons.Default.Error
        goal -> Icons.Outlined.Flag
        k == Kind.doing -> Icons.Default.Contrast
        else -> Icons.Outlined.Circle
    }, null, Modifier.size(size), tint = colorOf(k),
)

// The top: what's on now, what's next, and the next competition

@Composable
private fun Summary(plan: SeasonPlan, sections: List<SeasonPlan.Section>) {
    val nav = LocalNav.current
    val all = sections.flatMap { it.lines }.map { plan.rows.getValue(it.id) }.filter { !it.item.isGoal }
    val doneText = "${all.count { it.item.done }} of ${count(all.size, "milestone")} done"
    Column(Modifier.fillMaxWidth().glass(16.dp).clip(RoundedCornerShape(16.dp))) {
        NowAndNext(plan, sections)
        HorizontalDivider(color = P.hairline)
        val c = M.nextCompetition
        if (c != null) {
            val n = (SeasonPlan.day(c.dayKey) ?: plan.today) - plan.today
            SummaryRow("Competition", P.secondary, if (n <= 0) "Happening now" else SeasonPlan.days(n), "${c.title} · ${Day.fmt(c.dayKey, "MMM d")}", doneText, { nav.push(Screen.Meeting(c.id)) })
        } else SummaryRow("So far", P.secondary, doneText, "No competition on the calendar yet", null, null)
    }
}

/** The milestone to work on now and the one after it. On the Timeline and on Home. */
@Composable
private fun NowAndNext(plan: SeasonPlan, sections: List<SeasonPlan.Section>, labelWidth: Dp = 88.dp) {
    val nav = LocalNav.current
    val open = sections.flatMap { it.lines }.map { plan.rows.getValue(it.id) }.filter { !it.item.isGoal && !it.item.done && it.due != null }.map { it to plan.status(it).kind }
    val now = open.filter { it.second == Kind.doing || it.second == Kind.ready }.map { it.first }.sortedBy { it.due }
    val next = open.filter { (r, k) -> (k == Kind.next || k == Kind.clash) && r.start!! > plan.today }.map { it.first }.sortedBy { it.start }
    SummaryRow("Now", P.accent, now.firstOrNull()?.item?.title, now.firstOrNull()?.let { words("due ${short(it.due!!)}", whoOf(it).ifEmpty { nobody(it).replaceFirstChar(Char::lowercase) }) } ?: "Nothing has to be going right now.",
        if (now.size > 1) "and ${now.size - 1} more" else null, now.firstOrNull()?.let { r -> { nav.push(Screen.Task(r.id)) } }, labelWidth)
    HorizontalDivider(color = P.hairline)
    SummaryRow("Next", P.secondary, next.firstOrNull()?.item?.title,
        next.firstOrNull()?.let { words("${if (it.hasStart) "starts" else "due"} ${short(it.start!!)}", whoOf(it).ifEmpty { nobody(it).replaceFirstChar(Char::lowercase) }) } ?: "Nothing else is planned.",
        null, next.firstOrNull()?.let { r -> { nav.push(Screen.Task(r.id)) } }, labelWidth)
}

@Composable
private fun SummaryRow(label: String, color: Color, title: String?, sub: String, more: String?, onClick: (() -> Unit)?, labelWidth: Dp = 88.dp) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = T.foot.copy(fontWeight = FontWeight.SemiBold), color = color, modifier = Modifier.width(labelWidth).padding(top = 1.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (title != null) Text(title, style = T.subStrong)
            Text(sub, style = T.foot, color = P.secondary)
            if (more != null) Text(more, style = T.foot, color = P.secondary)
        }
    }
}

/** A piece for each step, colored by how it's doing. */
@Composable
private fun StepBar(plan: SeasonPlan, steps: List<SeasonPlan.Row>, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().height(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    steps.forEach { x -> plan.status(x).kind.let { k -> Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(if (k == Kind.next) P.secondary.copy(alpha = 0.3f) else colorOf(k))) } }
}

// On Home: the next goal, what's on now, what's next, and whether something has to be fixed

@Composable
fun HomeTimeline() {
    val nav = LocalNav.current
    val open = { nav.push(Screen.Timeline) }
    val plan = M.seasonPlan
    val sections = plan.sections(M.opsSubteams)
    val loading = "tasks" !in M.loaded
    if (!loading && sections.isEmpty() && !M.canEdit) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Timeline", Modifier.weight(1f))
            TextButton(onClick = open) { Text("See all") }
        }
        if (loading) SkeletonRows(2)
        else if (sections.isEmpty()) Row(Modifier.fillMaxWidth().glass(16.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = open).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(Icons.Default.Flag, Brand.violet, 36.dp)
            Text("No plan for ${M.currentSeason.name} yet. Add the first goal.", Modifier.weight(1f), color = P.secondary)
            Chevron()
        } else Column(Modifier.fillMaxWidth().glass(24.dp, Brand.violet).clip(RoundedCornerShape(24.dp))) {
            sections.firstNotNullOfOrNull { s -> s.goal?.takeIf { !it.item.done && it.due != null } }?.let { g ->
                val n = g.due!! - plan.today
                val steps = plan.steps(g.id)
                Column(Modifier.fillMaxWidth().clickable(onClick = open).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("NEXT GOAL · ${(if (n < 0) "${SeasonPlan.days(-n)} overdue" else SeasonPlan.away(n)).uppercase()}", style = T.tiny, color = if (n < 0) colorOf(Kind.late) else Brand.violet)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.item.title, Modifier.weight(1f), style = T.headline)
                        Chevron()
                    }
                    Text(words("Due ${short(g.due)}", if (steps.isEmpty()) "no milestones yet" else "${steps.count { it.item.done }} of ${count(steps.size, "milestone")} done"), style = T.sub, color = P.secondary)
                    if (steps.isNotEmpty()) StepBar(plan, steps, Modifier.padding(top = 4.dp))
                }
                HorizontalDivider(color = P.hairline)
            }
            NowAndNext(plan, sections, 44.dp)
            val problems = plan.problems(sections)
            if (problems.isNotEmpty()) {
                HorizontalDivider(color = P.hairline)
                Row(Modifier.fillMaxWidth().clickable(onClick = open).heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Glyph(plan.status(problems.first()).kind)
                    Text("${count(problems.size, "thing")} to fix", Modifier.weight(1f), style = T.subStrong)
                    Chevron()
                }
            }
        }
    }
}

@Composable
private fun Chevron() = Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = P.secondary)

// Things to fix: said in a sentence, with the button that fixes it

@Composable
private fun Fixes(plan: SeasonPlan, sections: List<SeasonPlan.Section>, onChange: (ChangeNote) -> Unit) {
    val list = plan.problems(sections)
    if (list.isEmpty()) return
    val nav = LocalNav.current
    var all by rememberSaveable { mutableStateOf(false) }
    var moving by remember { mutableStateOf<SeasonPlan.Row?>(null) }
    fun move(r: SeasonPlan.Row, start: Int?, due: Int) {
        val (changes, later) = M.setDays(r.id, start, due) ?: return
        val says = "${r.quoted} is now ${if (start == null || start == due) "due ${short(due)}" else span(start, due)}"
        onChange(ChangeNote(says + if (later > 0) ", and ${count(later, "later milestone")} moved with it" else "", changes))
    }
    Column(Modifier.fillMaxWidth().glass(16.dp).clip(RoundedCornerShape(16.dp)).padding(vertical = 12.dp)) {
        Text("${count(list.size, "thing")} to fix", style = T.foot.copy(fontWeight = FontWeight.SemiBold), color = P.secondary, modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() })
        (if (all) list else list.take(1)).forEach { r -> // one, so the plan itself is in sight
            val s = plan.status(r)
            val goal = r.item.isGoal
            val say: String
            val why: String
            if (s.clash == null) {
                val n = plan.waiting(r.id)
                say = "${r.quoted} was due ${short(r.due!!)}"
                why = words("${SeasonPlan.days(plan.today - r.due)} ago", whoOf(r).ifEmpty { nobody(r).replaceFirstChar(Char::lowercase) }, if (n > 0) "${count(n, "milestone")} waiting for it" else "")
            } else {
                val dep = plan.rows.getValue(s.clash.dep)
                val comp = if (goal) M.events.filter { it.isCompetition && !it.isNotCompeting }.mapNotNull { c -> SeasonPlan.day(c.dayKey)?.let { it to c.title } }.filter { it.first >= r.due!! }.minByOrNull { it.first } else null
                say = if (goal) "${r.quoted} is due before its last milestone" else "${r.quoted} ${if (r.hasStart) "starts" else "is due"} too early"
                why = if (goal) "It's due ${short(r.due!!)}, but ${dep.quoted} isn't due until ${short(dep.due!!)}." + if (comp != null && s.clash.to >= comp.first) " That's after ${comp.second} starts." else ""
                    else "It ${if (r.hasStart) "starts" else "is due"} ${short(r.start!!)}, but it has to wait for ${dep.quoted}, due ${short(dep.due!!)}."
            }
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().clickable { nav.push(Screen.Task(r.id)) }.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Glyph(s.kind)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(say, style = T.subStrong)
                        Text(why, style = T.foot, color = P.secondary)
                    }
                }
                if (M.canEdit) FlowRow(Modifier.padding(start = 44.dp, end = 16.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.clash == null) {
                        FixButton("It's done") { onChange(ChangeNote("${r.quoted} is done", M.markDone(r.id))) }
                        FixButton("New date") { moving = r }
                    } else FixButton("Move it to ${short(s.clash.to)}") {
                        if (goal) move(r, null, s.clash.to) else move(r, s.clash.to, s.clash.to + r.due!! - r.start!!)
                    }
                }
            }
        }
        if (list.size > 1) TextButton(onClick = { all = !all }, Modifier.padding(start = 32.dp)) { Text(if (all) "Show fewer" else "Show all ${list.size}") }
    }
    moving?.let { r ->
        DayPickerDialog(SeasonPlan.iso(plan.today + 3), { moving = null }) { iso ->
            val to = SeasonPlan.day(iso)
            if (to == null || to < plan.today) M.toast = "Pick today or later."
            else move(r, if (r.item.isGoal) null else minOf(r.start!!, to), to)
        }
    }
}

@Composable
private fun FixButton(label: String, onClick: () -> Unit) =
    OutlinedButton(onClick, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) { Text(label, style = T.subStrong, color = P.text) }

/** What just changed, and the way back. It goes away by itself. */
private class ChangeNote(val text: String, val changes: List<TaskChange>)

@Composable
private fun UndoBar(n: ChangeNote, modifier: Modifier, onGone: () -> Unit) {
    LaunchedEffect(n) { delay(10_000); onGone() }
    Row(modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(P.sheet).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(n.text, style = T.sub, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        TextButton(onClick = { M.applyChanges(n.changes, undo = true); onGone() }) { Text("Undo", fontWeight = FontWeight.SemiBold) }
    }
}

// Whose milestones

@Composable
private fun ShowPicker(plan: SeasonPlan, ops: Set<String>, show: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val here = plan.sections(ops).flatMap { s -> listOfNotNull(s.goal) + s.lines.map { plan.rows.getValue(it.id) } }.map { it.item.subteamId }.toSet()
    val options = listOf("all" to "Everyone's milestones", "mine" to "My milestones") + M.boards.filter { it.id in here || it.id == show }.map { it.id to it.name }
    Box {
        Row(Modifier.fillMaxWidth().glass(16.dp).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Choose whose milestones to show") { open = true }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(options.firstOrNull { it.first == show }?.second ?: "", style = T.subStrong, modifier = Modifier.weight(1f))
            Icon(Icons.Default.UnfoldMore, null, Modifier.size(18.dp), tint = P.secondary)
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { (v, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { onPick(v); open = false }, trailingIcon = { if (v == show) Icon(Icons.Default.Check, null) }) }
        }
    }
}

// The plan: a line down the page, from what's overdue to the last goal

private sealed class Stop {
    data object Today : Stop()
    class Goal(val s: SeasonPlan.Section) : Stop()
    class Comp(val c: CalEvent, val day: Int) : Stop()
}

@Composable
private fun PlanList(plan: SeasonPlan, sections: List<SeasonPlan.Section>) {
    val nav = LocalNav.current
    // Folded: finished goals and undated tasks start that way. What each person flips is remembered.
    var flipped by remember { mutableStateOf(M.prefs.getStringSet("timelineFlipped", emptySet())!!.toSet()) }
    fun folded(s: SeasonPlan.Section) = (s.id == "undated" || s.goal?.item?.done == true) != (s.id in flipped)
    fun flip(id: String) { flipped = if (id in flipped) flipped - id else flipped + id; M.prefs.edit().putStringSet("timelineFlipped", flipped).apply() }

    val (dated, loose) = sections.partition { it.goal?.due != null }
    val comps = M.upcoming.filter { it.isCompetition && !it.isNotCompeting }.mapNotNull { c -> SeasonPlan.day(c.dayKey)?.let { Stop.Comp(c, it) } }.toMutableList()
    val stops = buildList {
        var todayUp = false
        fun upTo(due: Int) {
            if (!todayUp && due >= plan.today) { todayUp = true; add(Stop.Today) }
            while (comps.isNotEmpty() && comps[0].day <= due) add(comps.removeAt(0))
        }
        for (s in dated) { upTo(s.goal!!.due!!); add(Stop.Goal(s)) }
        upTo(if (dated.isEmpty()) plan.today else Int.MAX_VALUE)
    }
    Column {
        stops.forEachIndexed { i, stop ->
            val first = i == 0; val last = i == stops.lastIndex
            when (stop) {
                Stop.Today -> StopRow(first, last, P.accent, true, "Today", short(plan.today), P.accent)
                is Stop.Comp -> StopRow(first, last, P.text, true, short(stop.day), if (stop.day <= plan.today) "now" else SeasonPlan.away(stop.day - plan.today)) {
                    Row(Modifier.padding(top = 8.dp).glass(16.dp).clip(RoundedCornerShape(16.dp)).clickable { nav.push(Screen.Meeting(stop.c.id)) }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.EmojiEvents, null, Modifier.size(18.dp), tint = P.secondary)
                        Text(stop.c.title, style = T.subStrong)
                    }
                }
                is Stop.Goal -> {
                    val g = stop.s.goal!!
                    val k = plan.status(g).kind
                    val due = g.due!!
                    StopRow(first, last, if (k == Kind.next) P.secondary else colorOf(k), k != Kind.next, short(due),
                        if (g.item.done) "done" else if (due < plan.today) "${SeasonPlan.days(plan.today - due)} overdue" else SeasonPlan.away(due - plan.today)) {
                        SectionCard(plan, stop.s, folded(stop.s), Modifier.padding(top = 8.dp)) { flip(stop.s.id) }
                    }
                }
            }
        }
    }
    loose.forEach { s -> SectionCard(plan, s, folded(s)) { flip(s.id) } }
}

/** One date on the line: its dot, the day, and what's due then. */
@Composable
private fun StopRow(first: Boolean, last: Boolean, dot: Color, filled: Boolean, day: String, away: String, dayColor: Color = P.text, content: (@Composable ColumnScope.() -> Unit)? = null) {
    val line = P.secondary.copy(alpha = 0.35f)
    Column(Modifier.fillMaxWidth().drawBehind {
        val x = 6.dp.toPx(); val y = 10.dp.toPx(); val r = 5.dp.toPx(); val gap = 9.dp.toPx(); val w = 2.dp.toPx()
        if (!first) drawLine(line, Offset(x, 0f), Offset(x, y - gap), w)
        if (!last) drawLine(line, Offset(x, y + gap), Offset(x, size.height), w)
        if (filled) drawCircle(dot, r + 1.dp.toPx(), Offset(x, y)) else drawCircle(dot, r, Offset(x, y), style = Stroke(w))
    }.padding(start = 24.dp, bottom = if (last) 0.dp else 18.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(day, style = T.subStrong, color = dayColor)
            Text(away, style = T.foot, color = P.secondary)
        }
        content?.invoke(this)
    }
}

/** A goal with its milestones, or the tasks that aren't part of one. */
@Composable
private fun SectionCard(plan: SeasonPlan, s: SeasonPlan.Section, folded: Boolean, modifier: Modifier = Modifier, onFold: () -> Unit) {
    val nav = LocalNav.current
    val g = s.goal
    val steps = if (g != null) plan.steps(g.id) else emptyList()
    val toFix = s.lines.count { l -> plan.status(plan.rows.getValue(l.id)).kind.let { it == Kind.late || it == Kind.clash } }
    val meta = if (g != null) words(subOf(g)?.let { "$it goal" }, if (steps.isEmpty()) "No milestones yet" else "${steps.count { it.item.done }} of ${count(steps.size, "milestone")} done", whoOf(g), if (folded && toFix > 0) "$toFix to fix" else "")
        else if (s.id == "undated") "Give these a due date to put them on the timeline" else count(s.lines.size, "task")
    Column(modifier.fillMaxWidth().glass(16.dp).clip(RoundedCornerShape(16.dp)).padding(bottom = if (folded || s.lines.isEmpty()) 0.dp else 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable { if (g != null) nav.push(Screen.Task(g.id)) else onFold() }.padding(start = 16.dp, top = 12.dp, bottom = 8.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(s.title, style = T.headline, color = if (g?.item?.done == true) P.secondary else P.text)
                Text(meta, style = T.foot, color = P.secondary)
            }
            if (s.lines.isNotEmpty()) IconButton(onClick = onFold) { Icon(Icons.Default.ExpandMore, "${if (folded) "Show" else "Hide"} the milestones of ${s.title}", Modifier.rotate(if (folded) -90f else 0f), tint = P.secondary) }
        }
        if (steps.isNotEmpty()) StepBar(plan, steps, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
        if (g != null) plan.status(g).takeIf { it.kind == Kind.clash }?.let { Text(it.text, style = T.captionStrong, color = colorOf(Kind.clash), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) }
        if (!folded) s.lines.forEach { l -> StepRow(plan, plan.rows.getValue(l.id), l.depth) }
        if (g != null && !g.item.done && !folded && M.canEdit) Row(Modifier.fillMaxWidth().clickable { nav.push(Screen.NewMilestone(g.id)) }.heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Add, null, Modifier.size(20.dp), tint = P.secondary)
            Text(if (s.lines.isEmpty()) "Add its first milestone" else "Add a milestone", style = T.subStrong, color = P.secondary)
        }
    }
}

/** ticks: on a board, its circle ticks it off, like a task's. */
@Composable
private fun StepRow(plan: SeasonPlan, r: SeasonPlan.Row, depth: Int, ticks: Boolean = false) {
    val nav = LocalNav.current
    val s = plan.status(r)
    val goal = r.item.isGoal
    val inner = if (goal) plan.steps(r.id) else emptyList()
    val info = if (goal) words(subOf(r)?.let { "$it goal" } ?: "Goal", if (inner.isEmpty()) "" else "${inner.count { it.item.done }} of ${inner.size} done")
        else words(whoOf(r).ifEmpty { if (r.item.done) "" else nobody(r) }, subOf(r))
    Row(Modifier.fillMaxWidth().clickable { nav.push(Screen.Task(r.id)) }.heightIn(min = 48.dp).padding(start = (14 + depth * 22).dp, end = 14.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ticks && M.canEdit) {
            val haptics = LocalHapticFeedback.current
            Box(Modifier.clip(CircleShape).clickable(onClickLabel = if (r.item.done) "Mark not done" else "Mark done") {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                M.task(r.id)?.let { M.move(it, if (r.item.done) "todo" else M.doneColumnId) }
            }) { Glyph(s.kind, goal, 26.dp) }
        } else Glyph(s.kind, goal)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(r.item.title, style = T.subStrong, color = if (r.item.done) P.secondary else P.text)
            Text(info, style = T.foot, color = P.secondary)
            s.waitsFor?.let { Text("Waiting for ${plan.rows.getValue(it).quoted}", style = T.foot, color = P.secondary) }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (r.due != null) Text(if (goal || !r.hasStart) short(r.due) else span(r.start!!, r.due), style = T.foot, maxLines = 1)
            if (s.text.isNotEmpty() && s.kind != Kind.done || r.item.done) Text(s.text, style = T.captionStrong, color = if (s.kind == Kind.done) P.secondary else colorOf(s.kind), maxLines = 1)
        }
    }
}

// On a board: its milestones, by the goal they're for

/** The Milestones tab of a board, or of My Work: what the Timeline asks of it, apart from the everyday tasks. */
@Composable
fun BoardMilestones(boardId: String, onlyMine: Boolean, plan: SeasonPlan, sections: List<SeasonPlan.Section>) {
    val nav = LocalNav.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if ("tasks" !in M.loaded && !M.demo) { item { SkeletonRows() }; return@LazyColumn }
        M.nextCompetition?.let { c ->
            val n = (SeasonPlan.day(c.dayKey) ?: plan.today) - plan.today
            item(key = "comp") {
                Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.EmojiEvents, null, Modifier.size(16.dp), tint = P.secondary)
                    Text("${c.title} is ${if (n <= 0) "on now" else SeasonPlan.away(n)}", style = T.foot.copy(fontWeight = FontWeight.SemiBold), color = P.secondary)
                }
            }
        }
        if (sections.isEmpty()) item(key = "none") {
            Column(Modifier.fillMaxWidth().glass(16.dp).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Flag, null, Modifier.size(36.dp), tint = P.secondary)
                Text(if (onlyMine) "None of these have you as project manager" else "No milestones yet", style = T.headline, textAlign = TextAlign.Center)
                Text("Milestones come from the Timeline: what this board has to reach for each of the team's goals, and who's managing it.", style = T.sub, color = P.secondary, textAlign = TextAlign.Center)
            }
        }
        items(sections, key = { it.id }) { s ->
            val g = s.goal
            Column(Modifier.fillMaxWidth().glass(16.dp).clip(RoundedCornerShape(16.dp))) {
                if (g != null) Row(Modifier.fillMaxWidth().clickable { nav.push(Screen.Task(g.id)) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(if (g.item.subteamId == "goals") "TEAM GOAL" else "GOAL", style = T.tiny, color = Brand.indigo)
                        Text(s.title, style = T.headline, color = if (g.item.done) P.secondary else P.text)
                        Text(words(g.due?.let { "Due ${short(it)}" }, g.due?.let { if (g.item.done) "done" else SeasonPlan.away(it - plan.today) }, whoOf(g)), style = T.foot, color = P.secondary)
                    }
                    Chevron()
                } else Text(s.title, style = T.headline, modifier = Modifier.padding(16.dp))
                s.lines.forEach { l -> StepRow(plan, plan.rows.getValue(l.id), l.depth, ticks = true) }
                if (g != null && !g.item.done && boardId != "mine" && M.canEdit) Row(Modifier.fillMaxWidth().clickable { nav.push(Screen.NewMilestone(g.id, boardId)) }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Add, null, Modifier.size(20.dp), tint = P.secondary)
                    Text("Add a milestone", style = T.subStrong, color = P.secondary)
                }
            }
        }
    }
}

// Nothing planned yet, and planning the whole season at once

@Composable
private fun Empty() {
    val nav = LocalNav.current
    Column(Modifier.fillMaxWidth().glass(24.dp).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.Flag, null, Modifier.size(36.dp), tint = P.secondary)
        Text("No plan for ${M.currentSeason.name} yet", style = T.headline, textAlign = TextAlign.Center)
        Text(if (M.canEdit) "A plan is a few goals, each with the milestones to get there. Add the first goal." else "The team's goals show up here once they're added.", style = T.sub, color = P.secondary, textAlign = TextAlign.Center)
        if (M.canEdit) Button(onClick = { nav.push(Screen.NewGoal()) }) { Text("Add a goal") }
        WebPlan()
    }
}

/** The kickoff plan and pasting a whole plan are on the website, for leads and the Board. */
@Composable
private fun WebPlan() {
    if (M.demo || !(M.isLead || M.isBoardMember)) return
    val nav = LocalNav.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("The kickoff plan and Replace plan are at the bottom of the website's Timeline.", style = T.foot, color = P.secondary, textAlign = TextAlign.Center)
        TextButton(onClick = { nav.push(Screen.Web("Timeline", "timeline")) }) { Text("Open the website's Timeline") }
    }
}

// Adding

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

@Composable
private fun AddButton(saving: Boolean, ready: Boolean, onClick: () -> Unit) = TextButton(onClick = onClick, enabled = ready && !saving) { Text(if (saving) "Adding" else "Add", fontWeight = FontWeight.SemiBold) }

@Composable
private fun ManagerRow(who: List<String>, pick: () -> Unit) =
    ValueRow("Project manager", if (who.isEmpty()) "Decide later" else who.mapNotNull { M.person(it)?.firstName }.joinToString(", "), onClick = pick)

@Composable
fun NewGoalScreen(boardId: String = "goals") {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val comp = M.upcoming.firstOrNull { it.isCompetition && !it.isNotCompeting }
    var title by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf(comp?.dayKey ?: Day.inDays(21)) }
    var board by rememberSaveable { mutableStateOf(boardId) }
    var who by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var people by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    Page("Add a goal", tint = Brand.violet, actions = {
        AddButton(saving, title.isNotBlank()) {
            saving = true
            scope.launch { runCatching { M.addGoal(title.trim(), due, board, who) }.onSuccess { nav.pop() }.onFailure { M.toast = AppModel.friendly(it); saving = false } }
        }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
            FormSection(footer = "Something big the team has to reach. Add the milestones to get there next.") { PlainField(title, { title = it }, "Robot designed", style = T.title3) }
            FormSection(footer = comp?.let { "${it.title} is ${Day.pretty(it.dayKey)}." }) {
                PlanDay("Due", SeasonPlan.day(due)) { due = SeasonPlan.iso(it) }
                ChoiceRow("Whose goal", board, listOf("goals" to "The whole team") + M.boards.map { it.id to it.name }) { board = it }
                ManagerRow(who) { people = true }
            }
        }
        if (people) PeoplePicker("Project manager", who, { people = false }) { who = it }
    }
}

/** A milestone, for a goal you can change. Its dates and what it waits on start over with the goal; what you typed stays. */
@Composable
fun NewMilestoneScreen(startGoal: String, boardId: String) {
    val plan = M.seasonPlan
    val goals = plan.rows.values.filter { it.item.isGoal && !it.item.done }.sortedWith(compareBy({ it.due ?: Int.MAX_VALUE }, { it.item.position }))
    var goalId by rememberSaveable { mutableStateOf(startGoal.ifEmpty { goals.firstOrNull()?.id ?: "" }) }
    val title = rememberSaveable { mutableStateOf("") }
    val dod = rememberSaveable { mutableStateOf("") }
    val who = rememberSaveable { mutableStateOf(emptyList<String>()) }
    key(goalId) { MilestoneForm(plan, goalId, boardId, goals.map { it.id to it.item.title }, title, dod, who) { goalId = it } }
}

/** It starts out right after the goal's last one, waiting on it: usually only the name needs typing. */
@Composable
private fun MilestoneForm(plan: SeasonPlan, goalId: String, boardId: String, goals: List<Pair<String, String>>, titleState: MutableState<String>, dodState: MutableState<String>, whoState: MutableState<List<String>>, onGoal: (String) -> Unit) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val g = plan.rows[goalId]
    val steps = plan.stepsOf(goalId).map { plan.rows.getValue(it) }
    val last = remember { steps.filter { it.due != null && !it.item.isGoal }.maxWithOrNull(compareBy({ it.due }, { it.item.id })) }
    val first = remember {
        var s = maxOf(plan.today, last?.let { it.due!! + 1 } ?: plan.today)
        var d = s + 6
        if (g?.due != null && g.due >= plan.today) { d = minOf(d, g.due); s = minOf(s, d) }
        s to d
    }
    var title by titleState
    var dod by dodState
    var who by whoState
    var start by rememberSaveable { mutableStateOf(first.first) }
    var due by rememberSaveable { mutableStateOf(first.second) }
    var waits by rememberSaveable { mutableStateOf(if (last != null && !last.item.done && last.due!! < first.first) last.item.id else "") }
    var board by rememberSaveable { mutableStateOf(listOf(boardId, g?.item?.subteamId, last?.item?.subteamId, M.profile?.subteamIds?.firstOrNull()).firstOrNull { id -> M.boards.any { it.id == id } } ?: M.boards.firstOrNull()?.id ?: "") }
    var people by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    Page("Add a milestone", tint = Brand.violet, actions = {
        AddButton(saving, title.isNotBlank() && board.isNotEmpty()) {
            saving = true
            scope.launch {
                runCatching { M.addMilestone(goalId, title.trim(), board, SeasonPlan.iso(start), SeasonPlan.iso(due), waits, who, dod.trim()) }
                    .onSuccess { nav.pop() }.onFailure { M.toast = AppModel.friendly(it); saving = false }
            }
        }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
            FormSection(footer = g?.let { "For “${it.item.title}”${it.due?.let { d -> ", due ${short(d)}" } ?: ""}." }) { PlainField(title, { title = it }, "Drivetrain drives", style = T.title3) }
            FormSection {
                ChoiceRow("Goal", goalId, goals, onPick = onGoal)
                ChoiceRow("Subteam", board, M.boards.map { it.id to it.name }) { board = it }
                PlanDay("Starts", start) { start = it; due = maxOf(due, it) }
                PlanDay("Due", due) { due = it; start = minOf(start, it) }
                ChoiceRow("Can't start until", waits, listOf("" to "Any time") + steps.filter { !it.item.done }.map { it.item.id to "${it.item.title} is done" }) { waits = it }
                ManagerRow(who) { people = true }
            }
            FormSection("Done when", "It goes in the Milestones section of the subteam's board.") { PlainField(dod, { dod = it }, "Like: drives a full match without a fault") }
        }
        if (people) PeoplePicker("Project manager", who, { people = false }) { who = it }
    }
}
