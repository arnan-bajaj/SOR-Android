package org.systemoverload.team.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.systemoverload.team.R
import kotlin.math.roundToInt

// Home opens on a render of the team's robot, with glass floating over it, like the iPhone app's RobotHero.swift (which
// says how the picture is made). It's a still picture, so it costs no more to draw than a photo.

/** How far the phone is tipped from how it's being held, -1..1 each way. Only runs while Home is on screen. */
private class Tilt : SensorEventListener {
    var x by mutableFloatStateOf(0f); private set
    var y by mutableFloatStateOf(0f); private set
    private var rest: Offset? = null
    override fun onSensorChanged(e: SensorEvent) {
        val g = Offset(-e.values[0], -e.values[1]) / SensorManager.GRAVITY_EARTH
        // "Level" drifts to however the phone is held, so the picture always settles back to centre
        val r = (rest ?: g).let { it + (g - it) * 0.02f }
        rest = r
        x += (((g.x - r.x) * 3).coerceIn(-1f, 1f) - x) * 0.15f
        y += (((g.y - r.y) * 3).coerceIn(-1f, 1f) - y) * 0.15f
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    fun forget() { rest = null }
}

@Composable
private fun rememberTilt(still: Boolean): Tilt {
    val tilt = remember { Tilt() }
    val owner = LocalLifecycleOwner.current
    val sensors = LocalContext.current.getSystemService(SensorManager::class.java)
    DisposableEffect(owner, still) {
        val gravity = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val watch = LifecycleEventObserver { _, e ->
            if (gravity == null || still) return@LifecycleEventObserver
            if (e == Lifecycle.Event.ON_RESUME) sensors.registerListener(tilt, gravity, 33_000)
            if (e == Lifecycle.Event.ON_PAUSE) { sensors.unregisterListener(tilt); tilt.forget() }
        }
        owner.lifecycle.addObserver(watch) // also replays ON_RESUME when the page is already on screen
        onDispose { owner.lifecycle.removeObserver(watch); sensors?.unregisterListener(tilt) }
    }
    return tilt
}

/** Moves with the phone: the deeper the layer, the less it travels. */
private fun Modifier.floats(tilt: Tilt, travel: Dp) = graphicsLayer { translationX = tilt.x * travel.toPx(); translationY = -tilt.y * travel.toPx() }

private val STAGE = 344.dp
private const val ART = 1.42f // the picture's width, in screen widths

/** [panel]: the glass with the headline. [tile]: a smaller piece of glass over its corner. */
@Composable
fun RobotHero(scroll: ScrollState, top: @Composable () -> Unit, tile: (@Composable () -> Unit)?, panel: @Composable ColumnScope.() -> Unit) {
    val p = P
    val context = LocalContext.current
    val still = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val tilt = rememberTilt(still)
    // 0 dark, 1 lit: the lights come up once, when Home first opens
    val lights = remember { Animatable(if (still || lit) 1f else 0f) }
    LaunchedEffect(art != null) { if (art != null) { lit = true; lights.animateTo(1f, tween(1400, easing = LinearOutSlowInEasing)) } }
    val bar = WindowInsets.statusBars.getTop(LocalDensity.current)
    // Read once, off the main thread, and kept: coming back to Home shouldn't wait for it. The lights come up once it's here
    LaunchedEffect(Unit) { if (art == null) art = withContext(Dispatchers.IO) { Art(context.picture(R.drawable.robot), context.picture(R.drawable.robot_blur)) } }
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(Modifier.fillMaxWidth().onPlaced { root = it }) {
        // The scene, melting into the page at the bottom
        BoxWithConstraints(
            Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            // The room: the team's red from behind, and a white lamp up in the corner, as in the render
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = lights.value; translationX = -tilt.x * 12.dp.toPx(); translationY = tilt.y * 12.dp.toPx() }.drawBehind {
                fun lamp(c: Color, k: Float, x: Float, y: Float, r: Float) = drawRect(Brush.radialGradient(
                    0f to c.copy(alpha = k), 0.5f to c.copy(alpha = k * 0.35f), 1f to c.copy(alpha = 0f), center = Offset(size.width * x, size.height * y), radius = size.width * r))
                lamp(Brand.red, if (p.dark) 0.3f else 0.18f, 0.12f, 0.2f, 0.95f)
                lamp(Color.White, if (p.dark) 0.12f else 0.6f, 0.9f, 0.08f, 0.85f)
                lamp(Brand.red, if (p.dark) 0.22f else 0.1f, 1f, 0.66f, 0.8f)
            })
            val wide = maxWidth * ART
            art?.let { Image(
                it.robot, null,
                Modifier.requiredSize(wide, wide * 0.8f).graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = 0.25f + 0.75f * lights.value
                    translationX = -size.width / ART * 0.02f - tilt.x * 6.dp.toPx()
                    // Scrolls slower than the glass in front of it
                    translationY = bar + 8.dp.toPx() + tilt.y * 6.dp.toPx() + if (still) 0f else scroll.value * 0.3f
                }.drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0.78f to Color.Black, 0.99f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
                filterQuality = FilterQuality.High,
            ) }
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Space.margin).padding(top = Space.s2, bottom = Space.s3 + HERO_OVERLAP)) {
            top()
            Spacer(Modifier.height(STAGE))
            Box(Modifier.fillMaxWidth().floats(tilt, 4.dp)) {
                Column(Modifier.fillMaxWidth().glass().padding(Space.s2), content = panel)
                if (tile != null) {
                    // Frosted for real: a blurred copy of the robot, drawn where the robot is behind it
                    var at by remember { mutableStateOf(Offset.Zero) }
                    Box(Modifier.align(Alignment.TopEnd).padding(end = Space.s2).layout { m, c ->
                            // Its bottom edge laps 8 over the panel, however tall its text makes it, so it never covers the words
                            val t = m.measure(c); layout(t.width, 0) { t.place(0, Space.s1.roundToPx() - t.height) }
                        }.floats(tilt, 4.dp)
                        .onPlaced { c -> root?.let { at = it.localPositionOf(c, Offset.Zero) } }
                        .drawBehind {
                            val r = CornerRadius(Radius.row.toPx())
                            clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), r)) }) {
                                drawRect(p.page)
                                val w = (root?.size?.width ?: 0) * ART; val h = w * 0.8f
                                art?.let { a -> drawImage(a.blurred, dstOffset = IntOffset(((w / ART - w) / 2 - w / ART * 0.02f - at.x).roundToInt(), (bar + 8.dp.toPx() - at.y).roundToInt()),
                                    dstSize = IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.High) }
                                drawRect(p.sheet.copy(alpha = 0.6f))
                            }
                        }.glassEdge(Radius.row)) { tile() }
                }
            }
        }
    }
}

private class Art(val robot: ImageBitmap, val blurred: ImageBitmap)
private var art by mutableStateOf<Art?>(null)
private fun Context.picture(id: Int) = BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap()

/** The lights come up once per start of the app, not each time you come back to Home. */
private var lit = false
