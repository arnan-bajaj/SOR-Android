package org.systemoverload.team.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The top of all five tabs. Home set the look; Tasks, Create, Meetings and You use the same pieces, so a change here
// changes every tab. The iPhone app's Views/Hero.swift is the same; change both together.

/** How far the first card floats up over a hero's lower edge. */
val HERO_OVERLAP = Space.s4

/**
 * Edge to edge, up behind the status bar, lit in the page's colour, which falls away into the page (lit in the same
 * colour, so there's no edge).
 */
@Composable
fun HeroSurface(color: Color, icon: ImageVector?, bottom: Dp = Space.s3 + HERO_OVERLAP, gap: Dp = Space.s3, content: @Composable ColumnScope.() -> Unit) {
    val p = P
    val k = if (p.metal) (if (p.dark) 0.2f else 0.12f) else if (p.dark) 0.5f else 0.36f
    Box(Modifier.fillMaxWidth().clipToBounds().drawBehind {
        drawRect(Brush.verticalGradient(0f to color.copy(alpha = k), 0.55f to color.copy(alpha = k * 0.7f), 1f to color.copy(alpha = 0f)))
        // A lamp up in the right corner
        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = if (p.dark) 0.12f else 0.4f), Color.Transparent), Offset(size.width * 0.9f, 0f), size.width * 0.75f))
    }) {
        // Behind the headline, clear of the buttons. It takes no part in the hero's height.
        if (icon != null) Box(Modifier.matchParentSize()) {
            Icon(icon, null, Modifier.align(Alignment.TopEnd).statusBarsPadding().offset(x = 40.dp, y = 48.dp).requiredSize(168.dp).rotate(-12f), tint = p.text.copy(alpha = if (p.dark) 0.08f else 0.05f))
        }
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Space.margin).padding(top = Space.s2, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(gap), content = content,
        )
    }
}

/** An eyebrow, the page's one headline, and a line under it. */
@Composable
fun HeroTitle(title: String, modifier: Modifier = Modifier, eyebrow: String = "", detail: String = "") {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.half)) {
        if (eyebrow.isNotEmpty()) Text(eyebrow.uppercase(), style = T.tiny, color = P.text.copy(alpha = 0.7f))
        Text(title, style = T.display, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
        if (detail.isNotEmpty()) Text(detail, style = T.sub, color = P.text.copy(alpha = 0.8f))
    }
}

/** A tab that scrolls as one: the hero, then its cards, the first one floating up over the hero's edge. */
@Composable
fun HeroPage(color: Color, hero: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AppBackground(color) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            hero()
            Column(Modifier.layout { m, c ->
                val up = HERO_OVERLAP.roundToPx(); val pl = m.measure(c)
                layout(pl.width, (pl.height - up).coerceAtLeast(0)) { pl.place(0, -up) }
            }.padding(bottom = Space.s3), content = content)
        }
    }
}

class Stat(val value: Int, val label: String, val color: Color, val open: (() -> Unit)? = null)

/** Numbers side by side on the raised card under a hero. */
@Composable
fun StatStrip(stats: List<Stat>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().glass(level = Glass.Raised).clip(RoundedCornerShape(Radius.card)).height(IntrinsicSize.Min)) {
        stats.forEachIndexed { i, s ->
            if (i > 0) VerticalDivider(Modifier.padding(vertical = Space.s2), color = P.hairline)
            Column(Modifier.weight(1f).then(if (s.open != null) Modifier.clickable(onClick = s.open) else Modifier).padding(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.half)) {
                Figure("${s.value}")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.half)) {
                    SubteamDot(s.color, 8.dp)
                    Text(s.label, style = T.caption.copy(fontWeight = FontWeight.Medium), color = P.secondary)
                }
            }
        }
    }
}
