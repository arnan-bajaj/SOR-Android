@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package org.systemoverload.team.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.systemoverload.team.data.*
import org.systemoverload.team.model.*
import org.systemoverload.team.ui.*

private val MarkStatus.short: String get() = when (this) {
    MarkStatus.present -> "✓"; MarkStatus.partial -> "½"; MarkStatus.unproductive -> "U"; MarkStatus.excused -> "E"; MarkStatus.unexcused -> "X"
}

/** Take attendance, the students grid and the roster: the website's Attendance tools for leads, in the app. */
@Composable
fun TakeAttendanceScreen() {
    var tab by rememberSaveable { mutableStateOf("take") }
    var editing by remember { mutableStateOf<RosterPerson?>(null) }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { M.wantTeamAttendance(); M.wantRoster() }
    Page("Attendance", actions = {
        if (tab == "roster") IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, "Add person") }
    }) {
        Segmented(listOf("take" to "Take", "grid" to "Students", "roster" to "Roster"), tab, Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) { tab = it }
        when (tab) {
            "take" -> TakePage()
            "grid" -> StudentsGridPage()
            else -> RosterPage { editing = it }
        }
    }
    if (adding) RosterDialog(null) { adding = false }
    editing?.let { RosterDialog(it) { editing = null } }
}

// Take

@Composable
private fun StatusMenu(shift: Shift, who: Who, content: @Composable (open: () -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val cur = M.markStatus(shift, who)
    Box {
        content { open = true }
        DropdownMenu(open, { open = false }) {
            MarkStatus.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.label) },
                    leadingIcon = { if (cur == s) Icon(Icons.Default.Check, null) else Spacer(Modifier.size(24.dp)) },
                    onClick = { open = false; scope.launch { M.setMarks(shift, listOf(who), s) } },
                )
            }
            DropdownMenuItem(text = { Text("Not present", color = Brand.red) }, onClick = { open = false; scope.launch { M.setMarks(shift, listOf(who), null) } })
        }
    }
}

/** One meeting at a time: the bar at the top switches it (arrows, or tap for every meeting this season, newest first). */
@Composable
private fun TakePage() {
    var filter by rememberSaveable { mutableStateOf("all") }
    var query by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val shifts = M.takeShifts
    val now = nowMs.toDouble()
    val current = shifts.firstOrNull { it.id == picked } ?: shifts.firstOrNull { it.start <= now } ?: shifts.firstOrNull()
    val students = M.attendanceStudents
    val keep: (MarkStatus?) -> Boolean = { st ->
        when (filter) {
            "left" -> st == null
            "here" -> st == MarkStatus.present || st == MarkStatus.partial || st == MarkStatus.unproductive
            "away" -> st == MarkStatus.excused || st == MarkStatus.unexcused
            else -> true
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current != null) MeetingBar(shifts, current, students) { picked = it }
                Segmented(listOf("all" to "All", "left" to "Not marked", "here" to "Here", "away" to "Absent"), filter) { filter = it }
                SearchField(query, { query = it }, Modifier, "Find a student, parent or mentor")
            }
        }
        if ("teamAttendance" !in M.loaded && !M.demo) item { Box(Modifier.padding(16.dp)) { SkeletonRows(4) } }
        else if (current == null) item { EmptyNote("No meetings yet in ${M.currentSeason.name}.") }
        else item(key = current.id) {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(16.dp).padding(top = 12.dp)) { ShiftBody(current, students, query.trim(), keep) }
        }
    }
}

@Composable
private fun MeetingBar(shifts: List<Shift>, sh: Shift, students: List<Who>, pick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val i = shifts.indexOfFirst { it.id == sh.id }.coerceAtLeast(0)
    var here = 0; var away = 0
    for (w in students) when (M.markStatus(sh, w)) {
        MarkStatus.present, MarkStatus.partial, MarkStatus.unproductive -> here++
        MarkStatus.excused, MarkStatus.unexcused -> away++
        null -> {}
    }
    val detail = listOf(Day.fmt(sh.date, "EEE, MMM d"), if (sh.cancelled) "Canceled" else if (!sh.counted) "Not counted" else "",
        if (sh.online) "Online: a third" else "", if (sh.weight > 1) "×${sh.weight.toInt()}" else "",
        if (here + away == 0) "Not taken" else "$here here" + (if (away > 0) " · $away absent" else "")).filter { it.isNotEmpty() }.joinToString(" · ")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { pick(shifts[i + 1].id) }, enabled = i + 1 < shifts.size) { Icon(Icons.Default.ChevronLeft, "Meeting before") }
        Box(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().glass(14.dp).clip(RoundedCornerShape(14.dp)).clickable { open = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(sh.title, style = T.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(detail, style = T.caption, color = P.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.UnfoldMore, "Pick a meeting", tint = P.secondary)
            }
            DropdownMenu(open, { open = false }, Modifier.heightIn(max = 420.dp)) {
                shifts.forEach { m ->
                    DropdownMenuItem(
                        text = { Text("${m.title} · ${Day.fmt(m.date, "MMM d")}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { if (m.id == sh.id) Icon(Icons.Default.Check, null) else Spacer(Modifier.size(24.dp)) },
                        onClick = { open = false; pick(m.id) },
                    )
                }
            }
        }
        IconButton(onClick = { pick(shifts[i - 1].id) }, enabled = i > 0) { Icon(Icons.Default.ChevronRight, "Meeting after") }
    }
}

@Composable
private fun ShiftBody(sh: Shift, all: List<Who>, q: String, keep: (MarkStatus?) -> Boolean) {
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (sh.date == Day.iso() && !sh.online && sh.start > 0 && sh.start - 30 * 60_000 <= nowMs) CodeCard(sh)
        val students = all.filter { keep(M.markStatus(sh, it)) && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }
        val waiting = all.filter { M.signedUp(sh, it) && M.markStatus(sh, it) == null }
        Text("STUDENTS", style = T.tiny, color = P.secondary)
        if (students.isEmpty()) Text(if (all.isEmpty()) "No students on the roster yet." else "No one here.", color = P.secondary, style = T.sub)
        if (waiting.isNotEmpty()) TextButton(onClick = { scope.launch { M.setMarks(sh, waiting, MarkStatus.present) } }) {
            Icon(Icons.Default.CheckCircle, null); Spacer(Modifier.width(6.dp)); Text("Mark ${if (waiting.size == 1) "them" else "all ${waiting.size}"} present")
        }
        val (up, rest) = students.partition { M.signedUp(sh, it) }
        (up + rest).forEach { PersonRow(sh, it) }
        val adults = M.attendanceAdults.filter { w ->
            keep(M.markStatus(sh, w)) && (if (q.isEmpty()) M.signedUp(sh, w) || M.markStatus(sh, w) != null else w.name.contains(q, ignoreCase = true))
        }
        Text("ADULTS", style = T.tiny, color = P.secondary, modifier = Modifier.padding(top = 6.dp))
        if (adults.isEmpty()) Text(if (q.isEmpty()) "No parents or mentors signed up. Search to mark one." else "No parent or mentor matches that name.", color = P.secondary, style = T.sub)
        adults.forEach { PersonRow(sh, it) }
    }
}

@Composable
private fun CodeCard(sh: Shift) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf<CheckInCode?>(null) }
    LaunchedEffect(sh.id) { if (!M.demo) code = M.checkInCode(sh) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val c = code
        if (c != null) {
            Text(c.code, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.weight(1f)) {
                Text("Check-in code", style = T.bodyMedium)
                Caption("Present until ${Day.fmtMs(sh.start + PARTIAL_AFTER_MIN * 60_000, "h:mm a")}, Partial after.")
            }
            OutlinedButton(onClick = { scope.launch { code = M.startCheckIn(sh) } }) { Text("New code") }
        } else {
            Column(Modifier.weight(1f)) {
                Text("Let everyone check themselves in", style = T.bodyMedium)
                Caption("Students and adults scan or type a code.")
            }
            Button(onClick = { scope.launch { code = M.startCheckIn(sh) } }) { Text("Start") }
        }
    }
}

@Composable
private fun PersonRow(sh: Shift, who: Who) {
    val scope = rememberCoroutineScope()
    val st = M.markStatus(sh, who)
    val rec = M.markRecord(sh, who)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (who.uid.isEmpty()) Avatar(who.name, "", 32.dp) else PersonAvatar(who.uid, 32.dp)
        Column(Modifier.weight(1f)) {
            Text(who.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val note = listOf(
                if (who.kind == "parent") "Parent" else if (who.kind == "mentor") "Mentor" else "",
                if (rec?.source == "self") "Checked in at ${Day.fmtMs(rec.at, "h:mm a")}" else if (rec?.source == "noshow") "Signed up but didn't come" else "",
            ).filter { it.isNotEmpty() }.joinToString(" · ")
            if (note.isNotEmpty()) Text(note, style = T.caption, color = P.secondary)
        }
        if (st != null) StatusMenu(sh, who) { open -> Box(Modifier.clickable(onClick = open)) { Pill(st.label, tint = st.tint) } }
        else {
            FilledTonalButton(onClick = { scope.launch { M.setMarks(sh, listOf(who), MarkStatus.present) } }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Present") }
            StatusMenu(sh, who) { open -> IconButton(onClick = open) { Icon(Icons.Default.MoreVert, "Other options for ${who.name}") } }
        }
    }
}

// Students grid

@Composable
private fun StudentsGridPage() {
    val scope = rememberCoroutineScope()
    val shifts = M.takeShifts
    val rows = M.attendanceStudents
    var cell by remember { mutableStateOf<Pair<Shift, Who>?>(null) }
    if (rows.isEmpty()) { EmptyNote("No students yet. Add them on the Roster tab."); return }
    // Rows are lazy and each cell is a plain tap target sharing one dialog: a menu per cell, students × meetings of
    // them, is what made this page crawl
    Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
        LazyColumn(Modifier.width(240.dp + 46.dp * shifts.size).fillMaxHeight(), contentPadding = PaddingValues(bottom = 24.dp)) {
            stickyHeader {
                Column(Modifier.background(P.page)) {
                    Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Student", style = T.caption, color = P.secondary, modifier = Modifier.width(140.dp).padding(start = 16.dp))
                        Text("Score", style = T.caption, color = P.secondary, modifier = Modifier.width(56.dp))
                        Text("Unex.", style = T.caption, color = P.secondary, modifier = Modifier.width(44.dp))
                        shifts.forEach { sh ->
                            Column(Modifier.width(46.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(Day.fmt(sh.date, "M/d"), style = T.caption, fontWeight = FontWeight.SemiBold, color = if (sh.counted) P.text else P.secondary)
                                Text(if (sh.online) "⅓" else if (sh.weight > 1) "×${sh.weight.toInt()}" else " ", style = T.tiny, color = P.secondary)
                            }
                        }
                    }
                    HorizontalDivider(color = P.hairline)
                }
            }
            items(rows, key = { it.key }) { w ->
                val marks = M.marksOf(w)
                val s = M.scoreOf(w)
                Row(Modifier.height(42.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(w.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(140.dp).padding(start = 16.dp))
                    Text(fmtScore(s.score), fontWeight = FontWeight.SemiBold, modifier = Modifier.width(56.dp))
                    Text("${s.unexcused}", color = if (s.unexcused > 0) Brand.red else P.secondary, modifier = Modifier.width(44.dp))
                    shifts.forEach { sh ->
                        val st = marks[sh.id]
                        Box(Modifier.width(46.dp).height(42.dp).clickable { cell = sh to w }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background((st?.tint ?: P.secondary).copy(alpha = if (st != null) 0.25f else 0.1f)), contentAlignment = Alignment.Center) {
                                if (st != null) Text(st.short, color = st.tint, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
                HorizontalDivider(color = P.hairline)
            }
        }
    }
    cell?.let { (sh, w) ->
        val cur = M.markStatus(sh, w)
        AlertDialog(
            onDismissRequest = { cell = null },
            title = { Text("${w.name} · ${sh.title}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    MarkStatus.entries.forEach { s ->
                        Row(Modifier.fillMaxWidth().clickable { cell = null; scope.launch { M.setMarks(sh, listOf(w), s) } }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (cur == s) Icon(Icons.Default.Check, null) else Spacer(Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(s.label)
                        }
                    }
                    Row(Modifier.fillMaxWidth().clickable { cell = null; scope.launch { M.setMarks(sh, listOf(w), null) } }.padding(vertical = 12.dp)) {
                        Spacer(Modifier.width(36.dp)); Text("Not present", color = Brand.red)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { cell = null }) { Text("Cancel") } },
        )
    }
}

// Roster

@Composable
private fun RosterPage(edit: (RosterPerson) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if ("roster" !in M.loaded && !M.demo) item { Box(Modifier.padding(16.dp)) { SkeletonRows(5, 48.dp) } }
        listOf("student" to "Students", "parent" to "Parents", "mentor" to "Mentors").forEach { (kind, title) ->
            val rows = M.roster.filter { it.active && it.kind == kind }.sortedBy { it.name.lowercase() }
            item(key = kind) {
                FormSection("$title · ${rows.size}") {
                    if (rows.isEmpty()) FormRow { Text("No one yet.", color = P.secondary) }
                    rows.forEachIndexed { i, r ->
                        if (i > 0) RowDivider()
                        FormRow(onClick = { edit(r) }) {
                            Column(Modifier.weight(1f)) {
                                Text(r.name)
                                Text(M.person(r.uid)?.let { "Board account: ${it.name}" } ?: "No board account", style = T.caption, color = P.secondary)
                            }
                            if (r.female && kind != "student") Pill("Female adult")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RosterDialog(person: RosterPerson?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(person?.name ?: "") }
    var kind by remember { mutableStateOf(person?.kind ?: "student") }
    var linked by remember { mutableStateOf(person?.uid ?: "") }
    var female by remember { mutableStateOf(person?.female ?: false) }
    var active by remember { mutableStateOf(person?.active ?: true) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(person?.name ?: "Add to the roster") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Segmented(listOf("student" to "Student", "parent" to "Parent", "mentor" to "Mentor"), kind) { kind = it }
                Box {
                    OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth()) { Text("Board account: " + (M.person(linked)?.name ?: "Not linked"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    DropdownMenu(picking, { picking = false }) {
                        DropdownMenuItem(text = { Text("Not linked") }, onClick = { linked = ""; picking = false })
                        M.users.filter { it.role != Role.pending }.sortedBy { it.name.lowercase() }.forEach { u ->
                            DropdownMenuItem(text = { Text(u.name) }, onClick = { linked = u.id; picking = false })
                        }
                    }
                }
                ToggleRow("Female adult (for shift coverage)", female) { female = it }
                if (person != null) ToggleRow("On the team", active) { active = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { scope.launch { M.saveRoster(person, name, kind, linked, female, active) }; onClose() }) { Text(if (person == null) "Add" else "Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
