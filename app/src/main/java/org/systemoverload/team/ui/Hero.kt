package org.systemoverload.team.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// The top of all five tabs. Home set the look; Tasks, Create, Meetings and You use the same pieces, so a change here
// changes every tab. The vertical rhythm is the same everywhere: 24 between the hero, cards and groups · 32 above a section
// title, 12 under it · 8 between rows that are their own cards · 16 inside a card · 16 between a headline's lines · list rows
// 56, so their icons are 24 apart. These are measured to what you see: a capital's top or a baseline, not the font's empty
// space ([optical]). Nothing inside a card sits further apart than the cards themselves do. The iPhone app's
// Views/Hero.swift is the same; change both together.

/**
 * Trims text, or a stack of it, to what you can see: from the top of the first line's capitals to the last line's
 * baseline. [first] is the first line's style. Headings, numbers and the words in cards use it, so "16 to the edge" is
 * 16 on screen.
 */
fun Modifier.optical(first: TextStyle) = layout { m, c ->
    val p = m.measure(c)
    val base = p[FirstBaseline]; val last = p[LastBaseline]
    if (base == AlignmentLine.Unspecified || last == AlignmentLine.Unspecified) return@layout layout(p.width, p.height) { p.place(0, 0) }
    val top = (base - first.fontSize.toPx() * 0.711f).roundToInt() // Roboto's capitals are 0.711 of its size
    layout(p.width, (last - top).coerceAtLeast(0)) { p.place(0, -top) }
}

/** How far the first card floats up over a hero's lower edge. */
val HERO_OVERLAP = Space.s4

/**
 * Edge to edge, up behind the status bar, in the same quiet blue light on every tab, which falls away into the page.
 */
@Composable
fun HeroSurface(bottom: Dp = Space.s3 + HERO_OVERLAP, gap: Dp = Space.s3, content: @Composable ColumnScope.() -> Unit) {
    val p = P
    val k = if (p.metal) (if (p.dark) 0.2f else 0.12f) else if (p.dark) 0.3f else 0.2f
    Box(Modifier.fillMaxWidth().clipToBounds().drawBehind {
        drawRect(Brush.verticalGradient(0f to Brand.dusk.copy(alpha = k), 0.55f to Brand.dusk.copy(alpha = k * 0.7f), 1f to Brand.dusk.copy(alpha = 0f)))
        // A lamp up in the right corner
        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = if (p.dark) 0.06f else 0.4f), Color.Transparent), Offset(size.width * 0.9f, 0f), size.width * 0.75f))
    }) {
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Space.margin).padding(top = Space.s2, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(gap), content = content,
        )
    }
}

/** Once a tab is scrolled, the page's colour fades in behind the status bar, so the clock stays readable over the cards. */
@Composable
fun Modifier.underClock(scroll: ScrollState, page: Color): Modifier {
    val bar = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    return drawWithContent {
        drawContent()
        val k = ((scroll.value - bar) / (bar * 2)).coerceIn(0f, 1f) * 0.9f
        if (k > 0f) drawRect(Brush.verticalGradient(0f to page.copy(alpha = k), 0.75f to page.copy(alpha = k), 1f to page.copy(alpha = 0f), endY = bar * 1.3f), size = Size(size.width, bar * 1.3f))
    }
}

/**
 * A hero's words with its buttons beside them. The eyebrow and the buttons sit exactly where Home has the date and its
 * buttons, so nothing moves when you change tabs: Home centres the date and the greeting, 12 apart, on its avatar.
 */
@Composable
fun HeroTop(title: String, eyebrow: String = "", detail: String = "", buttons: @Composable RowScope.() -> Unit) {
    val avatar = if (P.metal) 50.dp else 44.dp // the metal ring adds 3 all round
    val words = with(LocalDensity.current) { ((T.tiny.fontSize.toPx() + T.headline.fontSize.toPx()) * 0.711f).toDp() } + Space.tight // capitals, as in [optical]
    val row = maxOf(avatar, words)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s1)) {
        HeroTitle(title, Modifier.weight(1f).padding(top = (row - words) / 2), eyebrow, detail)
        // Material's buttons ask for 48 to tap; they're centred on the row all the same
        Row(Modifier.height(row).wrapContentHeight(unbounded = true), Arrangement.spacedBy(Space.s1), Alignment.CenterVertically, content = buttons)
    }
}

/** An eyebrow, the page's one headline, and a line under it. */
@Composable
fun HeroTitle(title: String, modifier: Modifier = Modifier, eyebrow: String = "", detail: String = "") {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        if (eyebrow.isNotEmpty()) Text(eyebrow.uppercase(), style = T.tiny, color = P.text.copy(alpha = 0.7f), modifier = Modifier.optical(T.tiny))
        Text(title, style = T.display, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.optical(T.display).semantics { heading() })
        if (detail.isNotEmpty()) Text(detail, style = T.sub, color = P.text.copy(alpha = 0.8f), modifier = Modifier.optical(T.sub))
    }
}

/** A tab that scrolls as one: the hero, then its cards, the first one floating up over the hero's edge. */
@Composable
fun HeroPage(hero: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AppBackground {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().underClock(scroll, P.page).verticalScroll(scroll)) {
            hero()
            Column(Modifier.layout { m, c ->
                val up = HERO_OVERLAP.roundToPx(); val pl = m.measure(c)
                layout(pl.width, (pl.height - up).coerceAtLeast(0)) { pl.place(0, -up) }
            }.padding(bottom = Space.s3), content = content)
        }
    }
}

/** Beside a section title, on its baseline. The tap area is bigger than the words but takes no room, so the card below keeps its distance. */
@Composable
fun SeeAll(onClick: () -> Unit) = Text("See all", style = T.sub.copy(fontWeight = FontWeight.Medium), color = P.accent,
    modifier = Modifier.padding(end = Space.s2, bottom = Space.half).optical(T.sub).clip(RoundedCornerShape(Radius.inner)).clickable(onClick = onClick).padding(start = Space.s1, top = Space.tight, bottom = Space.tight))

class Stat(val value: Int, val label: String, val color: Color, val open: (() -> Unit)? = null)

/** Numbers side by side on the raised card under a hero. */
@Composable
fun StatStrip(stats: List<Stat>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().glass(level = Glass.Raised).clip(RoundedCornerShape(Radius.card))) {
        val line = P.hairline
        stats.forEachIndexed { i, s ->
            Column(Modifier.weight(1f).drawBehind { if (i > 0) drawLine(line, Offset(0f, Space.s2.toPx()), Offset(0f, size.height - Space.s2.toPx()), 1.dp.toPx()) }.then(if (s.open != null) Modifier.clickable(onClick = s.open) else Modifier).padding(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.tight)) {
                Figure("${s.value}", Modifier.optical(T.figure))
                Row(Modifier.optical(T.caption), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.half)) {
                    SubteamDot(s.color, 8.dp)
                    Text(s.label, style = T.caption.copy(fontWeight = FontWeight.Medium), color = P.secondary)
                }
            }
        }
    }
}
