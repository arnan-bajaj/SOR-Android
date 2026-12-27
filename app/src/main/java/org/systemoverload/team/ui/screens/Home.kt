package org.systemoverload.team.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.systemoverload.team.data.*
import org.systemoverload.team.model.*
import org.systemoverload.team.ui.*
import java.time.LocalDate
import java.time.LocalTime

/** The date tile (Next up) and the countdown ring (Next competition) share a width, so the titles beside them line up. */
private val LEAD = 64.dp

/** How far the stats float up over the hero */
private val OVERLAP = Space.s4

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // What Home is about right now: the meeting that's on (or open for check-in), else the next one
    val live = M.meetingNow ?: M.openShifts.firstOrNull()?.event
    val hero = live ?: nextMeeting()
    val color = hero?.let { kindColor(it) } ?: Brand.blue
    AppBackground(color) {
        PullToRefreshBox(refreshing, onRefresh = {
            refreshing = true
            scope.launch { M.refreshCalendar(force = true); delay(600); refreshing = false }
        }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Hero(live, hero, color)
                Column(
                    // The stats float up over the hero's lower edge
                    Modifier.layout { m, c ->
                        val up = OVERLAP.roundToPx(); val pl = m.measure(c)
                        layout(pl.width, pl.height - up) { pl.place(0, -up) }
                    }.padding(horizontal = Space.margin).padding(bottom = Space.s4),
                    verticalArrangement = Arrangement.spacedBy(Space.s4),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                        Stats()
                        if (M.demo) DemoBanner()
                    }
                    HomeTimeline()
                    // The hero already shows the next meeting unless one is on now
                    nextMeeting()?.takeIf { it.id != hero?.id }?.let { NextUp(it) }
                    M.nextCompetition?.let { CompetitionCard(it) }
                    ComingUp()
                    MyWork()
                }
            }
        }
    }
}

private fun nextMeeting(): CalEvent? {
    val now = nowMs.toDouble()
    val here = M.meetingNow?.id
    return M.events.firstOrNull { !it.allDay && it.start > now && !M.isCancelled(it) && it.id != here }
}

/**
 * Edge to edge, up behind the status bar, lit in the meeting's colour, which falls away into the page (lit in the same
 * colour, so there's no edge). It holds the screen's one big headline.
 */
@Composable
private fun Hero(live: CalEvent?, m: CalEvent?, color: Color) {
    val nav = LocalNav.current
    val p = P
    val k = if (p.metal) (if (p.dark) 0.2f else 0.12f) else if (p.dark) 0.6f else 0.42f
    Box(Modifier.fillMaxWidth().clipToBounds().drawBehind {
        drawRect(Brush.verticalGradient(0f to color.copy(alpha = k), 0.55f to color.copy(alpha = k * 0.7f), 1f to color.copy(alpha = 0f)))
        // A lamp up in the right corner
        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = if (p.dark) 0.12f else 0.4f), Color.Transparent), Offset(size.width * 0.9f, 0f), size.width * 0.75f))
    }) {
        // Behind the headline, clear of the buttons
        if (m != null) Icon(kindSymbol(m), null, Modifier.align(Alignment.TopEnd).statusBarsPadding().offset(x = 40.dp, y = 48.dp).size(168.dp).rotate(-12f), tint = p.text.copy(alpha = if (p.dark) 0.08f else 0.05f))
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Space.margin).padding(top = Space.s2, bottom = Space.s4 + OVERLAP),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            TopRow(quiet = m != null)
            if (live != null) HeroLive(live)
            else if (m != null) HeroHeadline(m, "Next up · ${relative(m)}", false, Modifier.clip(RoundedCornerShape(Radius.row)).clickable { nav.push(Screen.Meeting(m.id)) })
            else Text(greeting(), style = T.display)
        }
    }
}

private fun greeting(): String {
    val h = LocalTime.now().hour
    return (if (h < 5) "Up late" else if (h < 12) "Good morning" else if (h < 17) "Good afternoon" else "Good evening") + ", ${M.profile?.firstName ?: ""}"
}

/** Quiet on purpose: the headline below is what should be read first. */
@Composable
private fun TopRow(quiet: Boolean) {
    val nav = LocalNav.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.half)) {
            Text(Day.fmt(LocalDate.now(), "EEEE, MMMM d").uppercase(), style = T.tiny, color = P.text.copy(alpha = 0.7f))
            if (quiet) Text(greeting(), style = T.headline, maxLines = 2)
        }
        HelperButton()
        Spacer(Modifier.width(Space.tight))
        Box(Modifier.clip(CircleShape).clickable { nav.select(Tab.You) }.then(if (P.metal) Modifier.metalRing(3.dp) else Modifier.border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape))) {
            Avatar(M.profile?.name ?: "", M.authPhoto, 44.dp)
        }
    }
}

@Composable
private fun HeroHeadline(m: CalEvent, eyebrow: String, live: Boolean, modifier: Modifier = Modifier) {
    val soft = P.text.copy(alpha = 0.8f)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s1)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s1)) {
            if (live) Box(Modifier.size(8.dp).clip(CircleShape).background(Brand.green))
            Text(eyebrow.uppercase(), style = T.tiny, color = soft)
        }
        Text(m.title, style = T.display, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s1)) {
            Icon(if (m.place.isEmpty()) Icons.Default.Videocam else Icons.Default.Place, null, Modifier.size(16.dp), tint = soft)
            Text(if (m.place.isEmpty()) (if (m.service.isEmpty()) m.whenLabel else "${m.whenLabel} · ${m.service}") else "${m.whenLabel} · ${m.shortPlace}",
                style = T.sub, color = soft, modifier = Modifier.weight(1f, fill = false))
            if (!live && M.amGoing(m.id)) Icon(Icons.Default.CheckCircle, "Going", Modifier.size(16.dp), tint = soft)
        }
    }
}

/** What kind of meeting it is, as a symbol for the hero. */
private fun kindSymbol(e: CalEvent) = when {
    e.isCompetition -> Icons.Default.EmojiEvents
    e.isHangar -> Icons.Default.Handyman
    e.track == "board" -> Icons.Default.Groups
    e.track == "build" -> Icons.Default.Construction
    e.track == "ops" -> Icons.Default.Work
    else -> Icons.Default.CalendarMonth
}

/** The small sparkle button that opens the helper. */
@Composable
fun HelperButton() {
    val nav = LocalNav.current
    if (P.metal) {
        // Liquid metal: the website's round metal button, a black face in a moving ring
        Box(Modifier.size(42.dp).clip(CircleShape).clickable { nav.push(Screen.Helper) }.metalCircle(2.5.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.AutoAwesome, "Helper", Modifier.size(19.dp), tint = MetalText)
        }
        return
    }
    Box(Modifier.size(40.dp).clip(CircleShape).clickable { nav.push(Screen.Helper) }.glass(24.dp, Brand.violet), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.AutoAwesome, "Helper", Modifier.size(19.dp), tint = Brand.violet)
    }
}

@Composable
private fun DemoBanner() {
    Row(Modifier.fillMaxWidth().glass(16.dp, Brand.amber).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(Icons.Default.TheaterComedy, Brand.amber, 34.dp)
        Column(Modifier.weight(1f)) {
            Text("This is a demo", style = T.subStrong)
            Text("Made-up people and tasks. Nothing you change is saved.", style = T.caption, color = P.secondary)
        }
        OutlinedButton(onClick = { M.leaveDemo() }) { Text("Sign in") }
    }
}

@Composable
private fun Stats() {
    val nav = LocalNav.current
    val mine = M.myOpenTasks
    val soon = mine.count { (Day.until(it.dueDate) ?: 99) <= 3 }
    Row(Modifier.fillMaxWidth().glass(level = Glass.Raised).clip(RoundedCornerShape(Radius.card)).height(IntrinsicSize.Min)) {
        Stat("${mine.size}", "My tasks", Brand.blue) { nav.select(Tab.Tasks); nav.push(Screen.Board("mine")) }
        VerticalDivider(Modifier.padding(vertical = Space.s2), color = P.hairline)
        Stat("$soon", "Due soon", if (soon > 0) Brand.amber else P.secondary)
        VerticalDivider(Modifier.padding(vertical = Space.s2), color = P.hairline)
        Stat("${M.myOpenActionItems.size}", "Action items", Brand.teal) { nav.push(Screen.ActionItems()) }
    }
}

@Composable
private fun RowScope.Stat(value: String, label: String, color: Color, onClick: (() -> Unit)? = null) {
    Column(Modifier.weight(1f).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.half)) {
        Figure(value)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.half)) {
            SubteamDot(color, 8.dp)
            Text(label, style = T.caption.copy(fontWeight = FontWeight.Medium), color = P.secondary)
        }
    }
}

// At a meeting: check in, and "I'm here"

/** The meeting that's on: one main action (check in when it's open, else I'm here); the other is the quiet button. */
@Composable
private fun HeroLive(m: CalEvent) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    // Ticks each minute, so "Check-in opens at …" turns into the check-in button when the half hour before arrives
    val tick by produceState(System.currentTimeMillis()) { while (true) { delay(60_000 - System.currentTimeMillis() % 60_000 + 50); value = System.currentTimeMillis() } }
    val canCheckIn = tick > 0 && M.openShifts.any { it.id == m.id }
    val st = M.myMarks.firstOrNull { it.meetingId == m.id }?.let { MarkStatus.of(it.status) }
    val opensAt = if (canCheckIn) null else M.checkInOpens(m)?.let { android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(java.util.Date(it.toLong())) }
    val checkInMain = st == null && canCheckIn
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        HeroHeadline(m, if (m.start > tick) "Starting soon" else "Happening now", true)
        Column(verticalArrangement = Arrangement.spacedBy(Space.s1)) {
            if (st != null) HeroNote("Checked in · ${st.label}", Icons.Default.Verified)
            else if (canCheckIn) HeroAction("Scan to check in", Icons.Default.QrCodeScanner, main = true) { nav.push(Screen.CheckIn) }
            else if (opensAt != null) HeroNote("Check-in opens at $opensAt", Icons.Default.Schedule)
            if (M.imHere) HeroNote("The team knows you're here", Icons.Default.WavingHand)
            else HeroAction("I'm here, open the door", Icons.Default.WavingHand, main = !checkInMain, busy = sending) { sending = true; scope.launch { M.announceArrival(); sending = false } }
        }
    }
}

@Composable
private fun HeroNote(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s1)) {
        Icon(icon, null, Modifier.size(16.dp), tint = P.text.copy(alpha = 0.85f))
        Text(text, style = T.subStrong, color = P.text.copy(alpha = 0.85f))
    }
}

@Composable
private fun HeroAction(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, main: Boolean, busy: Boolean = false, onClick: () -> Unit) {
    val p = P
    val shape = if (p.metal) CircleShape else RoundedCornerShape(Radius.row)
    val face = if (p.metal) (if (main) Modifier.liquidMetalPill() else Modifier.metalPlainPill()) else Modifier.background(if (main) p.text else p.text.copy(alpha = 0.12f), shape)
    val fg = if (!main) p.text else if (p.metal) MetalText else p.page
    Row(Modifier.fillMaxWidth().heightIn(min = if (main) 56.dp else 48.dp).then(face).clip(shape).clickable(enabled = !busy, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(Space.s1, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = fg, strokeWidth = 2.dp)
        else Icon(icon, null, Modifier.size(20.dp), tint = fg)
        Text(text, style = if (main) T.headline else T.subStrong, color = fg)
    }
}

// Next up

@Composable
private fun NextUp(e: CalEvent) {
    val nav = LocalNav.current
    val c = kindColor(e)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable { nav.push(Screen.Meeting(e.id)) }.glass(24.dp, c).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.width(LEAD).height(72.dp).glass(Radius.inner, c, Glass.Sunken),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(Day.fmt(e.day, "EEE").uppercase(), style = T.tiny, color = c)
            Text(Day.fmt(e.day, "d"), style = T.figure)
            Text(Day.fmt(e.day, "MMM"), style = T.caption, color = P.secondary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Next up · ${relative(e)}".uppercase(), style = T.tiny, color = c)
            Text(e.title, style = T.headline, maxLines = 2)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (e.place.isEmpty()) Icons.Default.Videocam else Icons.Default.Place, null, Modifier.size(15.dp), tint = P.secondary)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (e.place.isEmpty()) (if (e.service.isEmpty()) e.whenLabel else "${e.whenLabel} · ${e.service}") else "${e.whenLabel} · ${e.shortPlace}",
                    style = T.sub, color = P.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (M.amGoing(e.id)) Icon(Icons.Default.CheckCircle, "Going", tint = Brand.green, modifier = Modifier.size(26.dp))
    }
}

private fun relative(e: CalEvent): String {
    val n = Day.until(e.dayKey) ?: 0
    if (n == 0) {
        val mins = ((e.start - nowMs) / 60_000).toInt()
        return if (mins < 60) "in ${maxOf(1, mins)} min" else "today"
    }
    return if (n == 1) "tomorrow" else "in $n days"
}

// Competition

@Composable
private fun CompetitionCard(c: CalEvent) {
    val nav = LocalNav.current
    val days = maxOf(0, Day.until(c.dayKey) ?: 0)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable { nav.push(Screen.Meeting(c.id)) }.glass(24.dp, Brand.red).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(LEAD), contentAlignment = Alignment.Center) {
            Ring(1f - minOf(days, 120) / 120f, Brand.red, 7.dp, Modifier.fillMaxSize())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$days", style = T.title)
                Text(if (days == 1) "day" else "days", style = T.caption, color = P.secondary)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EmojiEvents, null, Modifier.size(14.dp), tint = Brand.red)
                Spacer(Modifier.width(4.dp))
                Text("NEXT COMPETITION", style = T.tiny, color = Brand.red)
            }
            Text(c.title, style = T.headline)
            Text(Day.fmt(c.day, "EEEE, MMM d"), style = T.sub, color = P.secondary)
        }
    }
}

// Coming up

@Composable
private fun ComingUp() {
    val nav = LocalNav.current
    val next = nextMeeting()?.id
    val here = M.meetingNow?.id
    val list = M.upcoming.filter { !it.allDay && it.id != next && it.id != here }.take(8)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Coming up", Modifier.weight(1f))
            TextButton(onClick = { nav.select(Tab.Meetings) }) { Text("See all") }
        }
        when {
            "calendar" !in M.loaded -> SkeletonRows(1, 116.dp)
            list.isEmpty() -> Text("Nothing else on the calendar.", color = P.secondary)
            else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.id }) { e -> MiniMeeting(e) { nav.push(Screen.Meeting(e.id)) } }
            }
        }
    }
}

@Composable
private fun MiniMeeting(e: CalEvent, onClick: () -> Unit) {
    val c = kindColor(e)
    val cancelled = M.isCancelled(e)
    Column(Modifier.width(160.dp).height(120.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).glass(16.dp, c).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Day.fmt(e.day, "EEE d"), style = T.captionStrong, color = c, modifier = Modifier.weight(1f))
            if (M.amGoing(e.id)) Icon(Icons.Default.CheckCircle, null, Modifier.size(14.dp), tint = Brand.green)
            if (cancelled) Text("Cancelled", style = T.tiny, color = Brand.red)
        }
        Text(e.title, style = T.subStrong, maxLines = 2, textDecoration = if (cancelled) TextDecoration.LineThrough else null)
        Spacer(Modifier.weight(1f))
        Text(e.whenLabel, style = T.caption, color = P.secondary, maxLines = 1)
    }
}

// My work

@Composable
private fun MyWork() {
    val nav = LocalNav.current
    val mine = M.myOpenTasks
    val items = M.myOpenActionItems
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("My work")
        when {
            "tasks" !in M.loaded -> SkeletonRows(3)
            mine.isEmpty() -> Row(Modifier.fillMaxWidth().glass(16.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(Icons.Default.AutoAwesome, Brand.teal, 36.dp)
                Text("Nothing assigned to you right now.", color = P.secondary)
            }
            else -> mine.forEach { t -> TaskRow(t, showBoard = true) { nav.push(Screen.Task(t.id)) } }
        }
        if (items.isNotEmpty()) {
            SectionTitle("My action items")
            Column(Modifier.fillMaxWidth().glass(16.dp, Brand.teal).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEach { a -> ActionItemRow(a) { nav.push(Screen.ActionItem(a.id, a.confidential)) } }
            }
        }
    }
}
