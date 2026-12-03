package org.systemoverload.team.ui

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Liquid metal, the website's main-action look (Paper Shaders there), drawn from gradients here: chrome bands that
// turn slowly one way, a cooler set turning the other way mixed in like liquid, and bright streaks of light sliding
// across. It only fills small things (rings, pills, a card edge, numbers), animates only while on screen, and holds
// still when the phone's animations are off. Never a full-screen layer. Same as Theme.swift's LiquidMetalFill on iPhone.

private val chrome = listOf(0xFFF4F4F6, 0xFF54575E, 0xFFD6D7DC, 0xFF2D2F35, 0xFFB1B3BA, 0xFF44474E, 0xFFF4F4F6, 0xFF5A5D64, 0xFFE2E3E7, 0xFF34363C, 0xFFF4F4F6).map { Color(it) }
private val chromeCool = listOf(0xFFDCE3F2, 0xFF2A2E38, 0xFFF7F8FB, 0xFF4B5163, 0xFFBFC6D6, 0xFF1F2229, 0xFFDCE3F2).map { Color(it) }
/** Glass or Liquid Metal (You › Appearance), kept on this phone like the appearance. */
object LookPref {
    var current by mutableStateOf("glass")
    /** The look the curtain is bringing in (null when it isn't moving). */
    var coming by mutableStateOf<String?>(null)
    fun load() { current = org.systemoverload.team.SorApp.model.prefs.getString("look", "glass") ?: "glass" }
    fun set(v: String) { current = v; org.systemoverload.team.SorApp.model.prefs.edit().putString("look", v).apply() }
    /** Switch with the curtain (LookCurtain): it rises over the screen, the look changes under it, and it slides away. */
    fun change(v: String) { if (v != current && coming == null) coming = v }
}

/**
 * The curtain for a change of look: a sheet in the new look rises from the bottom and covers the screen, the look
 * changes underneath it, then it slides back down to show the page in its new look (still where you were). With the
 * phone's animations off it just switches. Put it over everything, inside SorTheme.
 */
@Composable
fun LookCurtain() {
    val context = LocalContext.current
    val target = LookPref.coming
    val cover = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(target) {
        val v = target ?: return@LaunchedEffect
        val still = runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
        if (still) { LookPref.set(v); LookPref.coming = null; return@LaunchedEffect }
        cover.animateTo(1f, androidx.compose.animation.core.tween(520, easing = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)))
        LookPref.set(v)
        repeat(3) { withFrameNanos { } } // let the new look draw under the curtain
        kotlinx.coroutines.delay(140)
        cover.animateTo(0f, androidx.compose.animation.core.tween(560, easing = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)))
        LookPref.coming = null
    }
    if (cover.value <= 0f && target == null) return
    val metal = (target ?: LookPref.current) == "metal"
    val dark = P.dark
    val t by metalClock(0.7f)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = constraints.maxHeight.toFloat()
        val r = 36.dp
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize()
                .graphicsLayer { translationY = (1f - cover.value) * (h + 40.dp.toPx()) }
                .shadow(30.dp, androidx.compose.foundation.shape.RoundedCornerShape(topStart = r, topEnd = r))
                .drawBehind {
                    val w = size.width; val hh = size.height
                    val shape = Path().apply { addRoundRect(RoundRect(0f, 0f, w, hh + r.toPx(), CornerRadius(r.toPx()))) }
                    clipPath(shape) {
                        if (metal) {
                            drawRect(if (dark) Color(0xFF060607) else Color(0xFFE8E8EB))
                            val sheen = if (dark) Color(0xFF1D1E23) else Color.White
                            drawRect(Brush.radialGradient(listOf(sheen, sheen.copy(alpha = 0f)), Offset(w / 2, -hh * 0.05f), w * 1.2f))
                        } else {
                            drawRect(if (dark) Color(0xFF0B0D14) else Color(0xFFF2F2F7))
                            val a = if (dark) 0.34f else 0.2f
                            drawRect(Brush.radialGradient(listOf(Brand.blue.copy(alpha = a), Color.Transparent), Offset(w * 0.15f, hh * 0.1f), w))
                            drawRect(Brush.radialGradient(listOf(Brand.violet.copy(alpha = a), Color.Transparent), Offset(w * 0.9f, hh * 0.55f), w))
                            drawRect(Brush.radialGradient(listOf(Brand.red.copy(alpha = a * 0.7f), Color.Transparent), Offset(w * 0.2f, hh * 0.95f), w))
                        }
                    }
                    // The leading edge: moving liquid metal for Liquid Metal, a bright hairline for Glass
                    val edge = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRoundRect(RoundRect(0f, 0f, w, hh + r.toPx(), CornerRadius(r.toPx())))
                        val k = if (metal) 3.dp.toPx() else 1.dp.toPx()
                        addRoundRect(RoundRect(0f, k, w, hh + r.toPx(), CornerRadius(r.toPx())))
                    }
                    clipPath(edge) { if (metal) drawLiquidMetal(t) else drawRect(Color.White.copy(alpha = if (dark) 0.35f else 0.9f)) }
                },
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                val ink = if (dark) Color(0xFFF3F3F5) else Color(0xFF0B0C0F)
                androidx.compose.material3.Text(
                    if (metal) "Liquid Metal" else "Glass", fontSize = 34.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                    color = ink, modifier = if (metal) Modifier.metalText() else Modifier,
                )
                androidx.compose.material3.Text(if (metal) "The website's look" else "Soft colour behind frosted cards", fontSize = 15.sp, color = ink.copy(alpha = 0.6f))
            }
        }
    }
}

/** The black face inside a metal button */
val MetalFace = Brush.verticalGradient(listOf(Color(0xFF202020), Color.Black))
val MetalText = Color(0xFFE9E9EC)

/** Seconds, ticking every frame while on screen; stands still when the phone's animations are turned off. */
@Composable
fun metalClock(speed: Float = 1f): State<Float> {
    val context = LocalContext.current
    val still = remember { runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
    return produceState(2f) {
        if (still) return@produceState
        val start = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - start) / 1_000_000_000f * speed + 2f }
    }
}

/** Draws the moving metal over the whole of this draw scope (clip it first). */
fun DrawScope.drawLiquidMetal(t: Float) {
    val w = size.width; val h = size.height
    val side = max(w, h) * 1.25f
    val squash = max(0.2f, h / side * 2.2f)
    val c = center
    withTransform({ rotate(t * 28f, c); scale(1f, squash, c) }) {
        drawRect(Brush.sweepGradient(chrome, c), Offset(c.x - side / 2, c.y - side / 2), Size(side, side))
    }
    // The liquid: a second chrome turning the other way, mixed in with overlay, so the bands pool and split
    val c2 = Offset(c.x + w * 0.18f * sin(t * 0.7f), c.y + h * 0.12f * cos(t * 0.9f))
    withTransform({ rotate(-t * 41f, c2); scale(1f, squash, c2) }) {
        drawRect(Brush.sweepGradient(chromeCool, c2), Offset(c2.x - side / 2, c2.y - side / 2), Size(side, side), alpha = 0.85f, blendMode = BlendMode.Overlay)
    }
    // Bright streaks that slide along, like light running over the metal
    val x0 = sin(t * 0.55f) * w * 0.6f
    withTransform({ rotate(18f, c) }) {
        drawRect(
            Brush.horizontalGradient(
                0.3f to Color.Transparent, 0.45f to Color.White.copy(alpha = 0.95f), 0.51f to Color.Transparent,
                0.59f to Color.White.copy(alpha = 0.6f), 0.68f to Color.Transparent,
                startX = -w * 0.3f + x0, endX = w * 1.3f + x0,
            ),
            Offset(-w * 0.3f, -h * 0.3f), Size(w * 1.6f, h * 1.6f), alpha = 0.8f, blendMode = BlendMode.Screen,
        )
    }
}

/** The website's main-action button: liquid metal round a black face, light text. Put it on the button's Row/Box. */
@Composable
fun Modifier.liquidMetalPill(radius: Dp? = null, ring: Dp = 3.dp): Modifier {
    val t by metalClock()
    return this
        .shadow(6.dp, RoundedCornerShape(radius), clip = false, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
        .drawBehind {
            val r = radius?.toPx() ?: (size.height / 2)
            val outer = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
            clipPath(outer) { drawLiquidMetal(t) }
            val k = ring.toPx()
            drawRoundRect(MetalFace, Offset(k, k), Size(size.width - 2 * k, size.height - 2 * k), CornerRadius(max(0f, r - k)))
            drawRoundRect(Color.Black.copy(alpha = 0.3f), cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
        }
}

private fun RoundedCornerShape(radius: Dp?) = if (radius == null) CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(radius)

/** A moving metal ring round a circle (avatars, round buttons); nothing in the Glass look. */
@Composable
fun Modifier.metalRing(width: Dp = 2.5.dp): Modifier {
    if (!P.metal) return this
    val t by metalClock()
    return this
        .drawBehind { clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset.Zero, size)) }) { drawLiquidMetal(t) } }
        .padding(width)
}

/** A slow-moving metal edge round a rounded rectangle (the meeting that's on right now). */
@Composable
fun Modifier.metalEdge(radius: Dp, width: Dp = 2.5.dp): Modifier {
    if (!P.metal) return this
    val t by metalClock(0.6f)
    return this.drawWithContent {
        drawContent()
        val r = radius.toPx(); val k = width.toPx()
        val ring = Path().apply {
            fillType = PathFillType.EvenOdd
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r)))
            addRoundRect(RoundRect(k, k, size.width - k, size.height - k, CornerRadius(max(0f, r - k))))
        }
        clipPath(ring) { drawLiquidMetal(t) }
    }
}

/** Liquid metal numbers: the moving metal, cut to the shape of the text it's put on. Darker in light mode to stay readable. */
@Composable
fun Modifier.metalText(): Modifier {
    val t by metalClock(0.8f)
    val dark = P.dark
    return this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            drawIntoCanvas { canvas ->
                canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), Paint().apply { blendMode = BlendMode.SrcIn })
                drawLiquidMetal(t)
                if (!dark) drawRect(Color.Black.copy(alpha = 0.5f), blendMode = BlendMode.SrcAtop)
                canvas.restore()
            }
        }
}

/** A round black metal button (helper, +): the face and the ring. */
@Composable
fun Modifier.metalCircle(ring: Dp = 2.5.dp): Modifier = this.metalRing(ring).background(MetalFace, CircleShape)

/** The website's everyday button (.btn): a pill with a thin line, on a raised surface. */
@Composable
fun Modifier.metalPlainPill(): Modifier {
    val p = P
    return this.background(p.sheet, CircleShape).border(1.dp, if (p.dark) Color(0xFF34373E) else Color(0xFFC2C4CB), CircleShape)
}
