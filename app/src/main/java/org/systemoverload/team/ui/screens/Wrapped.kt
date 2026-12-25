package org.systemoverload.team.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.isActive
import org.systemoverload.team.data.*
import org.systemoverload.team.model.*
import org.systemoverload.team.ui.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

// Your season, wrapped, and your badges: the iPhone app's WrappedView and BadgesView (and the website's openWrapped,
// openBadges and openBadgeCard), for Android. Tap the right of a card for the next one, the left third to go back.
// Numbers count up once and land with a tick of haptics. With the phone's animations off, everything just appears.

private fun animationsOff(context: Context) =
    runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)

object WrappedLook {
    /** Card tones, in the analytics order (aqua, yellow, blue, red); tone 0 is the team's violet. */
    fun tone(i: Int): Color = listOf(Brand.violet, Color(0xFF1BAF7A), Color(0xFFEDA100), Color(0xFF2A78D6), Color(0xFFE34948))[i.coerceIn(0, 4)]
    fun num(n: Double): String {
        if (n == n.roundToLong().toDouble()) return n.roundToLong().toString()
        var s = String.format(Locale.US, "%.2f", n)
        if (s.endsWith("0")) s = s.dropLast(1)
        return s
    }
    fun longDay(iso: String) = Day.date(iso)?.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)) ?: iso
    fun monthDay(iso: String) = Day.date(iso)?.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)) ?: iso
    /** "43 hours" means more as something you can picture. */
    fun picture(h: Int) = when {
        h >= 48 -> "That's ${(h / 24.0).roundToInt()} whole days of building robots."
        h >= 24 -> "That's more than a full day, start to finish, on the robot."
        h >= 6 -> "That's ${(h / 2.0).roundToInt()} movies' worth of robot."
        else -> ""
    }
}

data class WrappedFact(val bold: String, val text: String, val dot: Color? = null)

sealed class WrappedPage {
    data class Stat(override val tone: Int, val kicker: String, val big: String, val count: Double?, val small: Boolean, val say: String, val facts: List<WrappedFact>, val ghost: String) : WrappedPage()
    data class Badges(val list: List<EarnedBadge>) : WrappedPage()
    data class Summary(val d: WrappedStats, val empty: Boolean, val soFar: Boolean) : WrappedPage()
    data class Failed(val name: String) : WrappedPage()

    open val tone: Int get() = if (this is Badges) 2 else 0

    companion object {
        /** cards() in mod-wrapped. */
        fun pages(d: WrappedStats, soFar: Boolean): List<WrappedPage> {
            fun p(n: Int, one: String) = Badge.plural(n, one)
            val s = d.season
            val out = mutableListOf<WrappedPage>()
            out += Stat(0, s.name + (if (soFar) " · so far" else ""), "${d.firstName}, this was your season.", null, true,
                "${WrappedLook.monthDay(s.start)} – ${WrappedLook.monthDay(s.end)}. Let's look at what you did.", emptyList(), "")
            if (d.score.score > 0 || d.came > 0) {
                val facts = mutableListOf<WrappedFact>()
                if (d.timesAvg > 0) facts += WrappedFact("${WrappedLook.num(d.timesAvg)}×", "the average student")
                if (d.topPct > 0) facts += WrappedFact("Top ${d.topPct}%", "of the whole team")
                if (d.inPerson > 0) facts += WrappedFact("${d.inPerson}", "in the hangar" + (if (d.online > 0) ", plus ${d.online} online" else ""))
                else if (d.online > 0) facts += WrappedFact("${d.online}", "online")
                val kicker = if (d.rate >= 95 && d.came >= 5) "You did not miss." else if (d.score.score >= 10) "You showed up. Big time." else "You showed up."
                out += Stat(1, kicker, WrappedLook.num(d.score.score), d.score.score, false,
                    "${if (d.score.score == 1.0) "shift" else "shifts"} on the books.", facts, "SHIFTS")
            }
            if (d.hours >= 3) {
                val facts = mutableListOf<WrappedFact>()
                if (d.onTime > 0 && d.came >= 3) facts += WrappedFact("${d.onTime}%", "of the time you were there right at the start")
                if (d.lateNights >= 3) facts += WrappedFact("${d.lateNights}", "late-night ${p(d.lateNights, "meeting")} you were at")
                val pic = WrappedLook.picture(d.hours)
                out += Stat(2, "Hours you put in", "${d.hours}", d.hours.toDouble(), false,
                    pic.ifEmpty { "${p(d.hours, "hour")} at meetings." }, facts, "HOURS")
            }
            if (d.day != null || d.streak > 1 || d.month != null) {
                val facts = mutableListOf<WrappedFact>()
                val day = d.day
                if (day != null && d.streak > 1) facts += WrappedFact(day.name, "were your day: ${day.n} ${p(day.n, "meeting")}")
                d.month?.let { facts += WrappedFact(it.name, "was your peak, with ${it.n} meetings") }
                if (d.weekends >= 2) facts += WrappedFact("${d.weekends}", "weekends you gave to the team")
                if (d.first.isNotEmpty()) facts += WrappedFact("It started", WrappedLook.longDay(d.first))
                val streaky = d.streak > 1
                out += Stat(4, if (d.streak >= 4) "You were unstoppable." else "You had a rhythm.", if (streaky) "${d.streak}" else day?.name ?: "",
                    if (streaky) d.streak.toDouble() else null, !streaky,
                    if (streaky) "weeks in a row, every single week." else "were your day.", facts, if (streaky) "STREAK" else "")
            }
            if (d.tasksDone > 0 || d.tasksStarted > 0) {
                val every = if (d.tasksDone >= 3) max(1, (d.days.toDouble() / d.tasksDone).roundToInt()) else 0
                val brag = every in 1..14 // only when it sounds like a lot
                val facts = mutableListOf<WrappedFact>()
                d.subteam?.let { facts += WrappedFact(it.name, "owes you ${it.n} of them", it.color) }
                if (d.tasksStarted > 0) facts += WrappedFact("${d.tasksStarted}", "${p(d.tasksStarted, "task")} you put on a board")
                if (d.goals > 0) facts += WrappedFact("${d.goals}", "team ${p(d.goals, "goal")} with your name on ${if (d.goals == 1) "it" else "them"}")
                if (d.itemsDone > 0) facts += WrappedFact("${d.itemsDone}", "action ${p(d.itemsDone, "item")} from meetings, done")
                out += Stat(3, if (d.tasksDone >= 5) "You closed things out." else "You got things done.", "${d.tasksDone}", d.tasksDone.toDouble(), false,
                    "${p(d.tasksDone, "task")} finished" + (if (brag) ". That's one every ${if (every == 1) "single day" else "$every days"}." else "."), facts, "DONE")
            }
            if (d.signups >= 2) {
                out += Stat(1, "You planned ahead.", "${d.signups}", d.signups.toDouble(), false,
                    "${p(d.signups, "meeting")} you signed up for before anyone had to ask.",
                    if (d.firstSignup.isEmpty()) emptyList() else listOf(WrappedFact("The first:", WrappedLook.longDay(d.firstSignup))), "")
            }
            if (d.showUps > 0 || d.teamDone > 0) {
                val facts = mutableListOf<WrappedFact>()
                if (d.showUps > 0 && d.held > 0) facts += WrappedFact("${d.held}", "${p(d.held, "meeting")} held")
                if (d.showUps > 0 && d.teamDone > 0) facts += WrappedFact("${d.teamDone}", "${p(d.teamDone, "task")} finished")
                if (d.came > 0 && d.held > 0) facts += WrappedFact("${d.rate}%", "of them had you in the room")
                val n = if (d.showUps > 0) d.showUps else d.teamDone
                out += Stat(3, "And you weren't alone.", "$n", n.toDouble(), false,
                    if (d.showUps > 0) "times someone on System Overload walked in to build." else "${p(d.teamDone, "task")} finished by the team.", facts, "6059")
            }
            val badges = d.badges
            if (badges.isNotEmpty()) out += Badges(badges)
            out += Summary(d, out.size == 1, soFar)
            return out
        }
    }
}

// The story

/**
 * Wrapped for one season, full screen and always dark, like the iPhone app's story. `release` is how to show it: the way
 * it was released, or what an owner is previewing.
 */
@Composable
fun WrappedStory(season: Season, release: WrappedRelease? = M.wrappedRelease(season), onClose: () -> Unit) {
    var pages by remember { mutableStateOf<List<WrappedPage>>(emptyList()) }
    var at by remember { mutableIntStateOf(0) }
    var forward by remember { mutableStateOf(true) }
    LaunchedEffect(season.id) {
        pages = try { WrappedPage.pages(M.wrapped(season), release == WrappedRelease.SoFar) } catch (e: Exception) { listOf(WrappedPage.Failed(season.name)) }
    }
    fun step(by: Int) {
        val to = (at + by).coerceIn(0, max(0, pages.size - 1))
        if (to == at) { if (by > 0 && at == pages.size - 1) onClose(); return }
        forward = by > 0; at = to
    }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pages.indices.forEach { i -> Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i <= at) 0.9f else 0.22f))) }
                }
                CloseButton(onClose)
            }
            var width by remember { mutableIntStateOf(1) }
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)
                    .onSizeChanged { width = it.width }
                    .pointerInput(pages.size) { detectTapGestures { step(if (it.x < width / 3f) -1 else 1) } }
                    .pointerInput(pages.size) {
                        var dx = 0f; var dy = 0f
                        detectDragGestures(onDragStart = { dx = 0f; dy = 0f }, onDragEnd = {
                            if (dy > 300 && abs(dx) < 200) onClose() else if (abs(dx) > 120) step(if (dx < 0) 1 else -1)
                        }) { _, d -> dx += d.x; dy += d.y }
                    },
            ) {
                if (pages.isEmpty()) LoadingCard()
                else AnimatedContent(at, transitionSpec = {
                    (slideInHorizontally(spring(0.9f, 400f)) { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith fadeOut()
                }, label = "wrapped") { i -> WrappedCard(pages[i]) }
            }
            if (pages.isNotEmpty()) Text("${at + 1} of ${pages.size}", style = T.foot.copy(fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit) {
    IconButton(onClose, Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
        Icon(Icons.Default.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

private val cardShape = RoundedCornerShape(30.dp)

/** A placeholder shaped like a card while the season is read. */
@Composable
private fun LoadingCard() {
    Column(Modifier.fillMaxSize().clip(cardShape).background(Color(0xFF141414)).padding(28.dp).semantics { contentDescription = "Loading your season" },
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(140.dp, 16.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.12f)))
        Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.12f)))
        Box(Modifier.size(220.dp, 16.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.12f)))
    }
}

@Composable
private fun WrappedCard(page: WrappedPage) {
    val tone = WrappedLook.tone(page.tone)
    Box(
        Modifier.fillMaxSize().clip(cardShape).background(Color(0xFF121212))
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(tone.copy(alpha = 0.55f), tone.copy(alpha = 0.12f), Color.Transparent), Offset.Zero, 520.dp.toPx()))
                drawRect(Brush.radialGradient(listOf(tone.copy(alpha = 0.22f), Color.Transparent), Offset(size.width, size.height), 360.dp.toPx()))
            }
            .border(1.dp, Color.White.copy(alpha = 0.1f), cardShape),
    ) {
        // The big faded word, kept inside the card and clear of its edges
        if (page is WrappedPage.Stat && page.ghost.isNotEmpty()) BoxWithConstraints(Modifier.align(Alignment.BottomEnd).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
            val size = min(110f, maxWidth.value / (page.ghost.length * 0.72f))
            Text(page.ghost, color = Color.White.copy(alpha = 0.05f), fontSize = size.sp, lineHeight = size.sp,
                fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 1, softWrap = false, modifier = Modifier.align(Alignment.BottomEnd))
        }
        FitToHeight(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 28.dp, bottom = 40.dp)) {
          Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (page) {
                is WrappedPage.Stat -> StatCard(page, tone)
                is WrappedPage.Badges -> BadgesCard(page.list, tone)
                is WrappedPage.Summary -> SummaryCard(page.d, page.empty, page.soFar)
                is WrappedPage.Failed -> {
                    Text(page.name, style = T.headline, color = Color.White.copy(alpha = 0.75f))
                    Text("Couldn't load it", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 44.sp)
                    Text("Check your connection and try again.", style = T.title3, color = Color.White.copy(alpha = 0.85f))
                }
            }
          }
        }
    }
}

/** Lays its content out at full size, and shrinks it to fit when a card has more than a short phone can show. */
@Composable
private fun FitToHeight(modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier) { ms, c ->
        val p = ms.first().measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
        val s = if (c.hasBoundedHeight && p.height > c.maxHeight) c.maxHeight.toFloat() / p.height else 1f
        layout(c.maxWidth, if (c.hasBoundedHeight) c.maxHeight else p.height) {
            p.placeWithLayer(0, 0) { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 0f) }
        }
    }
}

@Composable
private fun StatCard(s: WrappedPage.Stat, tone: Color) {
    Text(s.kicker, style = T.headline, color = if (tone == Brand.violet) Color.White.copy(alpha = 0.75f) else tone)
    if (s.count != null) CountUp(s.count, s.big)
    else Text(s.big, color = Color.White, fontSize = if (s.small) 40.sp else 64.sp, fontWeight = FontWeight.ExtraBold, lineHeight = if (s.small) 44.sp else 66.sp)
    if (s.say.isNotEmpty()) Text(s.say, style = T.title3, color = Color.White.copy(alpha = 0.85f))
    if (s.facts.isNotEmpty()) Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        s.facts.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (f.dot != null) Box(Modifier.size(9.dp).clip(CircleShape).background(f.dot))
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) { append(f.bold) }
                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.78f))) { append(" " + f.text) }
                }, style = T.body)
            }
        }
    }
}

/** A number that counts up from zero (ease-out cubic), then shows exactly, with a light tick when it lands. */
@Composable
private fun CountUp(to: Double, label: String) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val still = remember { animationsOff(context) }
    val shown = remember { Animatable(if (still) to.toFloat() else 0f) }
    LaunchedEffect(to) {
        if (still || to <= 0) { shown.snapTo(to.toFloat()); return@LaunchedEffect }
        val ms = (min(1.5, 0.65 + to * 0.022) * 1000).toInt()
        shown.animateTo(to.toFloat(), tween(ms, easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)))
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    val whole = to == to.roundToLong().toDouble()
    val v = shown.value.toDouble()
    val text = if (shown.value >= to.toFloat()) label else if (whole) v.roundToLong().toString() else WrappedLook.num((v * 100).roundToLong() / 100.0)
    Text(text, color = Color.White, fontSize = if (label.length >= 4) 84.sp else 112.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
        lineHeight = 112.sp, modifier = Modifier.semantics { contentDescription = label })
}

@Composable
private fun BadgesCard(list: List<EarnedBadge>, tone: Color) {
    val gold = list.count { it.level == 3 }
    Text("You earned ${if (list.size == 1) "a badge" else "${list.size} badges"}" + (if (gold > 0) ", $gold gold" else ""), style = T.headline, color = tone)
    list.take(6).forEachIndexed { i, b ->
        RiseIn(i) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Medal(b.badge.icon, b.level, 46.dp, dark = true)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(b.badge.name, style = T.headline, color = Color.White)
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(color = Medals.metal(b.level, true), fontWeight = FontWeight.SemiBold)) { append(Badge.levelNames[b.level]) }
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.72f))) { append(" · " + b.says) }
                    }, style = T.sub)
                }
            }
        }
    }
    if (list.size > 6) Text("+${list.size - 6} more. See them all in You › Badges.", style = T.sub.copy(fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.7f))
}

/** Rows that rise into place one after another, once. */
@Composable
private fun RiseIn(index: Int, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val still = remember { animationsOff(context) }
    val on = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) { kotlinx.coroutines.delay(index * 70L); on.animateTo(1f, spring(0.85f, 300f)) } }
    Box(Modifier.graphicsLayer { alpha = on.value.coerceIn(0f, 1f); translationY = (1 - on.value) * 12.dp.toPx() }) { content() }
}

@Composable
private fun SummaryCard(d: WrappedStats, empty: Boolean, soFar: Boolean) {
    val badges = d.badges
    val tiles = listOf(
        WrappedLook.num(d.score.score) to (if (d.score.score == 1.0) "shift" else "shifts"),
        (if (d.hours > 0) "${d.hours}" else "${d.tasksDone}") to (if (d.hours > 0) "hours" else Badge.plural(d.tasksDone, "task") + " done"),
        (if (d.hours > 0) "${d.tasksDone}" else "${d.signups}") to (if (d.hours > 0) Badge.plural(d.tasksDone, "task") + " done" else Badge.plural(d.signups, "signup")),
        (if (d.streak > 1) "${d.streak}" else if (d.topPct > 0) "${d.topPct}%" else "${d.itemsDone}") to
            (if (d.streak > 1) "week streak" else if (d.topPct > 0) "top of the team" else "action items"),
    )
    Text(if (empty) d.season.name else d.season.name + (if (soFar) ", so far" else ""), style = T.headline, color = Color.White.copy(alpha = 0.75f))
    Text(if (empty) "Not much here yet" else d.firstName, color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 56.sp, maxLines = 2)
    if (empty) {
        Text("Once you've been to a meeting or finished a task this season, it shows up here.", style = T.title3, color = Color.White.copy(alpha = 0.85f))
    } else {
        badges.firstOrNull()?.let { top ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Medal(top.badge.icon, top.level, 30.dp, dark = true)
                Text(top.badge.name, style = T.title3.copy(fontWeight = FontWeight.Bold), color = Medals.metal(top.level, true))
            }
        }
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (big, label) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.07f)).padding(14.dp)) {
                        Text(big, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        Text(label, style = T.sub.copy(fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }
        }
        Text(if (soFar) "And the season isn't over yet." else "That's a season to be proud of.", style = T.title3, color = Color.White.copy(alpha = 0.85f))
        Text("SYSTEM OVERLOAD · FRC 6059", style = T.foot.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp), color = Color.White.copy(alpha = 0.5f))
    }
    if (!d.hasMarks) Text("Attendance couldn't be read, so shifts aren't counted here.", style = T.foot, color = Color.White.copy(alpha = 0.6f))
}

// Medals

object Medals {
    /** The level's colour for text and pips: bright on dark, deeper on light so silver and gold stay readable. */
    fun metal(level: Int, dark: Boolean): Color = when (level) {
        1 -> Color(if (dark) 0xFFD9A06C else 0xFFA4622E)
        2 -> Color(if (dark) 0xFFC9CCD4 else 0xFF6E7380)
        3 -> Color(if (dark) 0xFFF2C94C else 0xFFA97A06)
        else -> Color(0xFF8B8F98)
    }
    fun stops(level: Int): Array<Pair<Float, Color>> = when (level) {
        1 -> arrayOf(0f to Color(0xFFF4C59A), 0.38f to Color(0xFFC98A52), 0.62f to Color(0xFF7D4A22), 1f to Color(0xFFE0A776))
        2 -> arrayOf(0f to Color.White, 0.35f to Color(0xFFD9DBE0), 0.6f to Color(0xFF8E919A), 1f to Color(0xFFF1F1F3))
        else -> arrayOf(0f to Color(0xFFFFF4C2), 0.35f to Color(0xFFF2C94C), 0.62f to Color(0xFFA87711), 1f to Color(0xFFFFE08A))
    }
    fun icon(key: String): ImageVector = when (key) {
        "trophy" -> Icons.Default.EmojiEvents
        "hand" -> Icons.Default.PanTool
        "flag" -> Icons.Default.Flag
        "people" -> Icons.Default.Groups
        "sparkles" -> Icons.Default.AutoAwesome
        "wrench" -> Icons.Default.Build
        "clock" -> Icons.Default.Schedule
        "calendar" -> Icons.Default.CalendarMonth
        "sun" -> Icons.Default.WbSunny
        "moon" -> Icons.Default.NightsStay
        "hourglass" -> Icons.Default.HourglassBottom
        "double" -> Icons.Default.ContentCopy
        "scope" -> Icons.Default.GpsFixed
        "globe" -> Icons.Default.Public
        "check" -> Icons.Default.CheckBox
        "seal" -> Icons.Default.Verified
        "bulb" -> Icons.Default.Lightbulb
        "grid" -> Icons.Default.GridView
        "pin" -> Icons.Default.PushPin
        "clipboard" -> Icons.AutoMirrored.Filled.Assignment
        "plan" -> Icons.Default.EventAvailable
        else -> Icons.Default.Star
    }
}

/** A badge's medal in its level's metal (.medal.lv0-3 on the website). Not earned: a dashed ring. */
@Composable
fun Medal(icon: String, level: Int, size: androidx.compose.ui.unit.Dp = 52.dp, dark: Boolean = P.dark) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (level == 0) {
            val c = if (dark) Color(0xFF8B8F98) else Color(0xFF656973)
            Canvas(Modifier.fillMaxSize()) {
                val w = 1.5.dp.toPx()
                drawCircle(c.copy(alpha = 0.6f), radius = this.size.minDimension / 2 - w / 2, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
            }
            Icon(Medals.icon(icon), null, Modifier.size(size * 0.42f), tint = c)
        } else {
            Box(Modifier.fillMaxSize()
                .shadow(size * 0.16f, CircleShape, ambientColor = Medals.metal(level, true), spotColor = Medals.metal(level, true))
                .drawBehind { drawCircle(Brush.linearGradient(*Medals.stops(level), start = Offset(this.size.width * 0.3f, 0f), end = Offset(this.size.width * 0.7f, this.size.height))) }
                .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape))
            Icon(Medals.icon(icon), null, Modifier.size(size * 0.42f), tint = if (level == 2) Color(0xFF0A0D0F) else Color(0xFF1A1205))
        }
    }
}

// Badges, collected

/** Every badge, lit if you've earned it in any season, with how far you got; dimmed with how to earn it if not. */
@Composable
fun BadgesScreen() {
    var progress by remember { mutableStateOf<List<BadgeProgress>?>(null) }
    var open by remember { mutableStateOf<BadgeProgress?>(null) }
    LaunchedEffect(Unit) {
        val all = M.badgeProgress()
        progress = all.filter { it.level > 0 }.sortedByDescending { it.level } + all.filter { it.level == 0 }
    }
    Page("Badges", tint = Brand.violet) {
        val list = progress
        LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (list == null) {
                items(8) {
                    Column(Modifier.fillMaxWidth().heightIn(min = 170.dp).glass(20.dp).padding(14.dp).semantics { contentDescription = "Loading your badges" },
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(P.secondary.copy(alpha = 0.15f)))
                        Box(Modifier.size(100.dp, 14.dp).clip(RoundedCornerShape(5.dp)).background(P.secondary.copy(alpha = 0.15f)))
                        Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(5.dp)).background(P.secondary.copy(alpha = 0.15f)))
                    }
                }
            } else {
                val got = list.filter { it.level > 0 }
                val gold = got.count { it.level == 3 }
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    Text("${got.size} of ${Badge.all.size} collected" + (if (gold > 0) " · $gold gold" else ""),
                        style = T.sub.copy(fontWeight = FontWeight.Medium), color = P.secondary, modifier = Modifier.padding(start = 4.dp))
                }
                items(list, key = { it.badge.id }) { g -> BadgeCell(g) { open = g } }
            }
        }
    }
    open?.let { g -> BadgeCardDialog(g) { open = null } }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BadgeCell(g: BadgeProgress, onClick: () -> Unit) {
    val dark = P.dark
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 170.dp).clip(shape).clickable(onClick = onClick)
            .glass(20.dp, if (g.level > 0) Medals.metal(g.level, dark) else null).padding(14.dp).alpha(if (g.level == 0) 0.72f else 1f)
            .semantics { contentDescription = if (g.level > 0) "${g.badge.name}, ${Badge.levelNames[g.level]}" else "${g.badge.name}, not earned yet" },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            Medal(g.badge.icon, g.level, 52.dp)
            if (g.by.size > 1) Text("×${g.by.size}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-4).dp).clip(CircleShape).background(Brand.violet).padding(horizontal = 5.dp, vertical = 1.dp))
            else if (g.level == 0) Icon(Icons.Default.Lock, null, tint = P.secondary,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).size(18.dp).clip(CircleShape).background(P.sheet).padding(4.dp))
        }
        Text(g.badge.name, style = T.headline)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..3).forEach { k -> Box(Modifier.size(16.dp, 4.dp).clip(CircleShape).background(if (k <= g.level) Medals.metal(k, dark) else P.secondary.copy(alpha = 0.2f))) }
        }
        val best = g.best
        if (best != null) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(color = Medals.metal(best.level, dark), fontWeight = FontWeight.SemiBold)) { append(Badge.levelNames[best.level]) }
                withStyle(SpanStyle(color = P.secondary)) { append(" · " + best.says) }
            }, style = T.caption)
            Text(if (g.level == 3) "Maxed out" else g.next, style = T.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium), color = P.tertiary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                g.by.forEach { e ->
                    val c = Medals.metal(e.level, dark)
                    Text(e.stats.season.name, color = c, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape).background(c.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        } else Text(g.badge.need(g.badge.levels[0]), style = T.caption, color = P.secondary)
    }
}

// One badge, as a trading card

/**
 * The badge as a trading card (the website's openBadgeCard): a notched card in its level's metal, the medal in a big
 * ring, the season up the side, what you did along the bottom. Tilting the phone tilts the card (rotation vector,
 * relative to how you held it when it opened, about ±30° to the edge), and so does a finger. Held still it floats a
 * little. With the phone's animations off it sits still.
 */
@Composable
private fun BadgeCardDialog(g: BadgeProgress, onClose: () -> Unit) {
    val context = LocalContext.current
    val still = remember { animationsOff(context) }
    var touch by remember { mutableStateOf<Offset?>(null) }
    var tx by remember { mutableFloatStateOf(0f) }
    var ty by remember { mutableFloatStateOf(0f) }
    val phone = remember { mutableStateOf<Offset?>(null) }

    // The phone's tilt
    DisposableEffect(still) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        var ref: FloatArray? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val r = FloatArray(9); SensorManager.getRotationMatrixFromVector(r, e.values)
                val o = FloatArray(3); SensorManager.getOrientation(r, o) // azimuth, pitch, roll
                val base = ref ?: o.copyOf().also { ref = it }
                val span = (PI / 6).toFloat()
                phone.value = Offset(((o[2] - base[2]) / span).coerceIn(-1f, 1f), (-(o[1] - base[1]) / span).coerceIn(-1f, 1f))
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (!still && sensor != null) sm?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }
    // A spring toward the target (the website's: response 0.45 s, damping 0.72); velocity carries, so a flick overshoots a little
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        val k = (2 * PI / 0.45).pow(2).toFloat(); val c = (4 * PI * 0.72 / 0.45).toFloat()
        var vx = 0f; var vy = 0f
        val start = withFrameNanos { it }; var last = start
        while (isActive) withFrameNanos { now ->
            val dt = min(0.032f, (now - last) / 1e9f); last = now
            val t = (now - start) / 1e9f
            val fx = sin(t / 1.9f) * 0.22f; val fy = cos(t / 2.6f) * 0.16f
            val want = touch ?: phone.value?.let { Offset(it.x + fx * 0.4f, it.y + fy * 0.4f) } ?: Offset(fx, fy)
            vx += (k * (want.x - tx) - c * vx) * dt; vy += (k * (want.y - ty) - c * vy) * dt
            tx += vx * dt; ty += vy * dt
        }
    }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.95f)).clickable(interactionSource = null, indication = null, onClick = onClose)) {
            val k = min(1.25f, min((maxWidth.value - 40) / 320f, (maxHeight.value - 170) / 448f)).coerceAtLeast(0.6f)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val density = LocalDensity.current
                Box(Modifier.size((320 * k).dp, (448 * k).dp)
                    .pointerInput(Unit) {
                        detectDragGestures(onDragEnd = { touch = null }, onDragCancel = { touch = null }, onDragStart = { p ->
                            touch = Offset((p.x / size.width * 2 - 1).coerceIn(-1f, 1f), (p.y / size.height * 2 - 1).coerceIn(-1f, 1f))
                        }) { ch, _ ->
                            touch = Offset((ch.position.x / size.width * 2 - 1).coerceIn(-1f, 1f), (ch.position.y / size.height * 2 - 1).coerceIn(-1f, 1f))
                        }
                    }
                    .clickable(interactionSource = null, indication = null) {},
                    contentAlignment = Alignment.Center,
                ) {
                    BadgeCard(g, tx, ty, Modifier.requiredSize(320.dp, 448.dp).graphicsLayer {
                        scaleX = k; scaleY = k
                        rotationX = -ty * 16f; rotationY = tx * 16f
                        cameraDistance = 12f * density.density
                    })
                }
                Spacer(Modifier.height(22.dp))
                Text(g.next, style = T.sub.copy(fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.75f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(max = 340.dp).padding(horizontal = 24.dp))
            }
            Box(Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(16.dp)) { CloseButton(onClose) }
        }
    }
}

/** The notched outline, drawn for 320 × 448: a tab cut out of the top-left for the medal's ring. */
private val NotchedCard = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val sx = size.width / 320f; val sy = size.height / 448f
    fun x(v: Float) = v * sx
    fun y(v: Float) = v * sy
    moveTo(x(24f), y(52f)); lineTo(x(122f), y(52f))
    quadraticTo(x(148f), y(52f), x(148f), y(26f)); quadraticTo(x(148f), y(0f), x(174f), y(0f))
    lineTo(x(296f), y(0f)); quadraticTo(x(320f), y(0f), x(320f), y(24f))
    lineTo(x(320f), y(424f)); quadraticTo(x(320f), y(448f), x(296f), y(448f))
    lineTo(x(24f), y(448f)); quadraticTo(x(0f), y(448f), x(0f), y(424f))
    lineTo(x(0f), y(76f)); quadraticTo(x(0f), y(52f), x(24f), y(52f)); close()
}

private val foil = listOf(0xFFFF7EB3, 0xFFFFD36E, 0xFF7DFFB1, 0xFF6ECBFF, 0xFFB18CFF, 0xFFFF7EB3, 0xFFFFD36E, 0xFF7DFFB1, 0xFF6ECBFF, 0xFFB18CFF, 0xFFFF7EB3).map { Color(it) }
private val sparkles = List(90) { Triple(Math.random().toFloat(), Math.random().toFloat(), 0.6f + Math.random().toFloat() * 0.6f) }

@Composable
private fun BadgeCard(g: BadgeProgress, x: Float, y: Float, modifier: Modifier) {
    val level = g.level
    val face = when (level) {
        // Each rank its own metal, and showier as it goes up (the user, 2026-12-03)
        1 -> arrayOf(0f to Color(0xFFF3C08F), 0.3f to Color(0xFFC27A43), 0.66f to Color(0xFF7A4220), 1f to Color(0xFF3B2014))
        2 -> arrayOf(0f to Color(0xFFF6F8FC), 0.28f to Color(0xFFC3C9D4), 0.62f to Color(0xFF7B8494), 1f to Color(0xFF2E3440))
        3 -> arrayOf(0f to Color(0xFFFFF4B8), 0.3f to Color(0xFFF7CC4A), 0.62f to Color(0xFFC98A17), 1f to Color(0xFF4D3205))
        else -> arrayOf(0f to Color(0xFF2A2C33), 0.55f to Color(0xFF17181C), 1f to Color(0xFF2F3138))
    }
    val seasonName = g.best?.stats?.season?.name ?: "Not earned yet"
    val m = Regex("""\s*(\d{4})$""").find(seasonName)
    val label = if (m != null) seasonName.substring(0, m.range.first) else seasonName
    val year = m?.groupValues?.get(1) ?: ""
    val d = min(1f, hypot(x, y))
    // Gold's twinkle and sweep of light run on a clock (still with the phone's animations off)
    val t by if (level == 3) metalClock() else remember { mutableFloatStateOf(0f) }
    val gold = listOf(0xFFFFF4B8, 0xFFC98A17, 0xFFFFE27A, 0xFF8A5A08, 0xFFFFF4B8, 0xFFD9A12A, 0xFFFFF4B8).map { Color(it) }
    val chrome = listOf(Color.White, Color(0xFF8E96A6), Color.White, Color(0xFF5D6576), Color.White)
    Box(modifier.semantics {
        contentDescription = "${g.badge.name}, ${if (level > 0) Badge.levelNames[level] else "not earned yet"}. ${g.best?.says ?: g.badge.need(g.badge.levels[0])}."
    }) {
        if (level == 3) Box(Modifier.fillMaxSize().shadow(40.dp, NotchedCard, ambientColor = Color(0xFFF7CC4A), spotColor = Color(0xFFF7CC4A)))
        Box(Modifier.fillMaxSize().shadow(25.dp, NotchedCard, ambientColor = Color.Black, spotColor = Color.Black).clip(NotchedCard)
            .drawBehind {
                val w = size.width; val h = size.height
                drawRect(Brush.linearGradient(*face, start = Offset.Zero, end = Offset(w, h)))
                // A texture that says the rank at a glance: brushed copper, a silver holo crosshatch, a gold sunburst
                when (level) {
                    1 -> { var yy = 0f; while (yy < h) { drawRect(Color.White.copy(alpha = 0.07f), Offset(0f, yy), androidx.compose.ui.geometry.Size(w, 0.7f * density)); yy += 3 * density } }
                    2 -> {
                        val off = (x * 18 + y * 10) * density; val step = 16 * density
                        var k = -h
                        while (k < w + h) {
                            drawLine(Color.White.copy(alpha = 0.09f), Offset(k + off, 0f), Offset(k + off + h, h), density)
                            drawLine(Color.White.copy(alpha = 0.09f), Offset(k + off, 0f), Offset(k + off - h, h), density)
                            k += step
                        }
                    }
                    3 -> {
                        val c = Offset((110 + x * 6) * density, (96 + y * 6) * density); val reach = 900 * density; val rays = 40
                        for (i in 0 until rays step 2) {
                            val a0 = i / rays.toFloat() * 2 * PI.toFloat() + x * 0.12f; val a1 = a0 + 2 * PI.toFloat() / rays
                            drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x + cos(a0) * reach, c.y + sin(a0) * reach); lineTo(c.x + cos(a1) * reach, c.y + sin(a1) * reach); close() },
                                Color.White.copy(alpha = 0.10f), blendMode = BlendMode.Overlay)
                        }
                    }
                }
                // Rainbow foil that slides with the light
                drawRect(Brush.linearGradient(foil, start = Offset(w * (-0.6f + x * 0.35f), h * (-0.2f + y * 0.35f)), end = Offset(w * (1.6f + x * 0.35f), h * (1.2f + y * 0.35f))),
                    alpha = listOf(0.06f, 0.08f + d * 0.14f, 0.18f + d * 0.32f, 0.3f + d * 0.45f)[level], blendMode = BlendMode.ColorDodge)
                if (level >= 2) sparkles.take(if (level == 3) 90 else 40).forEachIndexed { i, (sx, sy, r) ->
                    val shift = if (i % 2 == 0) 8f else -12f
                    val k = if (level == 3) 0.35f + 0.65f * abs(sin(t * 1.7f + i * 1.3f)) else 1f
                    val rr = r * (if (level == 3 && i % 7 == 0) 1.8f else 1f)
                    drawCircle(Color.White, rr.dp.toPx(), Offset(sx * w + x * shift * density, sy * h + y * shift * density), alpha = (if (level == 3) 0.85f else 0.5f) * k, blendMode = BlendMode.Overlay)
                }
                if (level == 3) { // a band of light sweeping across every few seconds
                    val p = (t % 3.4f) / 3.4f
                    if (p < 0.62f) {
                        val cx = -160 * density + (w + 320 * density) * min(1f, p * 1.6f)
                        withTransform({ rotate(20f, Offset(cx, h / 2)) }) {
                            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent), cx - 45 * density, cx + 45 * density),
                                Offset(cx - 45 * density, -h * 0.3f), androidx.compose.ui.geometry.Size(90 * density, h * 1.6f), blendMode = BlendMode.Softlight)
                        }
                    }
                }
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0A081E).copy(alpha = if (level >= 2) 0.55f else 0.42f)), startY = h * 0.45f, endY = h))
                drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f), Color.Transparent),
                    Offset(w * (0.5f + x * 0.5f), h * (0.5f + y * 0.5f)), 270.dp.toPx()), alpha = 0.5f + d * 0.5f, blendMode = BlendMode.Softlight)
            }) {
            // 6059 and the season, up the right side
            Column(Modifier.align(Alignment.TopEnd).padding(top = 14.dp).width(64.dp).height((448 - 124).dp)
                .drawBehind { drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx()) },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("6059", color = Color(0xFF15161A), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 6.dp, vertical = 4.dp))
                Spacer(Modifier.height(14.dp))
                Box(Modifier.size(40.dp, 262.dp).clip(RectangleShape)) {
                    Row(Modifier.requiredSize(262.dp, 40.dp).graphicsLayer { rotationZ = 90f }, verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text((if (year.isEmpty()) "" else "$year ") + "WRAPPED", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black,
                            fontStyle = FontStyle.Italic, maxLines = 1, softWrap = false)
                        Text(label.uppercase(), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.8.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
            // What you did, along the bottom
            Column(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 22.dp).width((320 - 22 - 80).dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (level > 0) Badge.levelNames[level].uppercase() else "LOCKED", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = 2.3.sp)
                    if (level > 0) Text("★".repeat(level), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                        color = if (level == 3) Color(0xFFFFF4B8) else Color.White.copy(alpha = 0.85f))
                }
                Text(g.badge.name.uppercase(), color = Color.White, fontSize = 34.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.55f)))
                Spacer(Modifier.height(6.dp))
                listOf((g.best?.says ?: g.badge.need(g.badge.levels[0])).uppercase(),
                    if (g.by.size > 1) "EARNED IN ${g.by.size} SEASONS" else if (g.best != null) "EARNED IN ${seasonName.uppercase()}" else "STILL TO COLLECT",
                ).forEach { Text(it, color = Color.White.copy(alpha = 0.92f), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.75.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(bottom = 22.dp).size(64.dp, 70.dp), contentAlignment = Alignment.Center) {
                Text("FRC 6059", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.requiredWidth(70.dp).graphicsLayer { rotationZ = 90f })
            }
        }
        // The card's edge: a thin line for bronze, a chrome frame for silver, a thick gold one for gold
        if (level > 0) Box(Modifier.fillMaxSize().clip(NotchedCard).drawBehind {
            val outline = NotchedCard.createOutline(size, layoutDirection, this) as androidx.compose.ui.graphics.Outline.Generic
            fun inner(sx: Float, sy: Float) = Path().apply { addPath(outline.path) }.also { it.transform(androidx.compose.ui.graphics.Matrix().apply {
                translate(size.width * (1 - sx) / 2, size.height * (1 - sy) / 2); scale(sx, sy) }) }
            when (level) {
                1 -> drawPath(outline.path, Color.White.copy(alpha = 0.3f), style = Stroke(4.dp.toPx()))
                2 -> {
                    drawPath(outline.path, Brush.linearGradient(chrome, Offset(size.width * x * 0.5f, 0f), Offset(size.width * (1 + x * 0.5f), size.height)), style = Stroke(16.dp.toPx()))
                    drawPath(inner(0.955f, 0.968f), Color.White.copy(alpha = 0.75f), style = Stroke(1.dp.toPx()))
                }
                3 -> {
                    drawPath(outline.path, Brush.sweepGradient(gold, center), style = Stroke(24.dp.toPx()))
                    drawPath(inner(0.94f, 0.957f), Color(0xFFFFF4B8).copy(alpha = 0.85f), style = Stroke(1.2.dp.toPx()))
                }
            }
        })
        // The medal in a big ring that breaks over the notch, with a little parallax: it sits above the card
        Box(Modifier.offset((22 + x * 6).dp, (8 + y * 6).dp).size(176.dp).shadow(17.dp, CircleShape)
            .background(Color(0xFF0A0A0E).copy(alpha = 0.35f), CircleShape)
            .drawBehind { drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.06f)), Offset(size.width * 0.35f, size.height * 0.3f), 106.dp.toPx())) }
            .then(when (level) {
                3 -> Modifier.border(5.dp, Brush.sweepGradient(gold), CircleShape)
                2 -> Modifier.border(4.dp, Brush.linearGradient(chrome), CircleShape)
                else -> Modifier.border(3.dp, Color.White.copy(alpha = 0.85f), CircleShape)
            }),
            contentAlignment = Alignment.Center) {
            Medal(g.badge.icon, level, 112.dp, dark = true)
        }
    }
}
