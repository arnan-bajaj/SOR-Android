@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package org.systemoverload.team.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.systemoverload.team.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.max
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.border

// Faces

/** A round photo, or initials on a tint when there's no photo. */
@Composable
fun Avatar(name: String, photoURL: String, size: Dp = 32.dp) {
    Box(Modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
        Initials(name, size)
        if (photoURL.isNotEmpty()) AsyncImage(sharpPhoto(photoURL, size), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Google serves profile photos at 96 px unless asked; ask for one sharp enough for this size on this screen. */
@Composable
private fun sharpPhoto(url: String, size: Dp): String {
    if (!url.contains("googleusercontent.com")) return url
    val px = max(96, (size.value * LocalDensity.current.density).toInt())
    val r = Regex("""=s\d+(-c)?$""")
    return if (r.containsMatchIn(url)) url.replace(r, "=s$px-c") else if (!url.contains("=")) "$url=s$px-c" else url
}

@Composable
private fun Initials(name: String, size: Dp) {
    val letters = name.split(" ").filter { it.isNotEmpty() }.take(2).map { it.first() }.joinToString("").uppercase()
    // The same colour for the same name everywhere (and the same as the iPhone app)
    val hue = name.fold(0) { h, c -> (h * 31 + c.code) % 360 }.toFloat()
    Box(Modifier.fillMaxSize().background(Color.hsv(hue, 0.45f, 0.55f)), contentAlignment = Alignment.Center) {
        Text(letters, color = Color.White, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun PersonAvatar(id: String, size: Dp = 24.dp) {
    val p = M.person(id)
    Avatar(p?.name ?: "?", p?.photoURL ?: "", size)
}

/** Overlapping faces for a task's owners. */
@Composable
fun AvatarStack(ids: List<String>, size: Dp = 22.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(-size * 0.3f)) {
        ids.take(4).forEach { id ->
            Box(Modifier.size(size + 4.dp).clip(CircleShape).background(P.card), contentAlignment = Alignment.Center) { PersonAvatar(id, size) }
        }
    }
}

// Small pieces

@Composable
fun Pill(text: String, icon: ImageVector? = null, tint: Color = P.secondary) {
    Row(
        Modifier.clip(CircleShape).background(tint.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(12.dp), tint = tint)
        Text(text, style = T.caption.copy(fontWeight = FontWeight.Medium), color = tint, maxLines = 1)
    }
}

/** Due-date pill coloured by how close it is. */
@Composable
fun DuePill(iso: String, done: Boolean = false) {
    if (iso.isEmpty()) return
    val n = Day.until(iso) ?: 99
    val tint = if (done) P.secondary else if (n < 0) Brand.red else if (n <= 2) Brand.amber else P.secondary
    Pill(if (n < 0 && !done) "Overdue · ${Day.pretty(iso)}" else Day.pretty(iso), Icons.Default.CalendarToday, tint)
}

@Composable
fun SubteamDot(color: Color, size: Dp = 9.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

/** Small, grey, and in line with what's inside the card under it, like a grouped list's header. Sits 32 under the card above (24 on the page and 8 here) and 12 over its own (8 and 4). */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, style = T.headline, color = P.secondary, modifier = modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp).optical(T.headline).semantics { heading() })

/** Placeholder rows shaped like the content while it loads (the website's skeletons). */
@Composable
fun SkeletonRows(count: Int = 4, height: Dp = 64.dp) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) { Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(16.dp)).background(P.card.copy(alpha = 0.7f))) }
    }
}

/** A small coloured square with a symbol (list rows, stat tiles). */
@Composable
fun IconTile(icon: ImageVector, color: Color, size: Dp = 32.dp) {
    if (P.metal) {
        // Liquid metal: a graphite chip with a chrome edge, the colour only in the symbol (like the website's icons)
        val shape = RoundedCornerShape(size * 0.28f)
        Box(Modifier.size(size).clip(shape).background(if (P.dark) Color(0xFF1C1D22) else Color(0xFFE5E5E9)).border(1.dp, chromeEdge(P.dark), shape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(size * 0.52f), tint = color)
        }
        return
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Brand.wash(color)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.52f), tint = Color.White)
    }
}

/** A number that's the point of its card: `figure` type, or moving metal cut to the shape of the digits. */
@Composable
fun Figure(value: String, modifier: Modifier = Modifier) = Text(value, style = T.figure, maxLines = 1, modifier = if (P.metal) modifier.metalText() else modifier)

/** A number with a label, for the stat rows on Analytics. */
@Composable
fun StatTile(value: String, label: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .glass(16.dp, color).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(17.dp), tint = color)
        Figure(value)
        Text(label, style = T.caption.copy(fontWeight = FontWeight.Medium), color = P.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A round progress ring (goals, countdowns). */
@Composable
fun Ring(progress: Float, color: Color = Brand.blue, width: Dp = 6.dp, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = width.toPx()
        val d = size.minDimension - stroke
        val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
        val s = androidx.compose.ui.geometry.Size(d, d)
        drawArc(color.copy(alpha = 0.18f), 0f, 360f, false, tl, s, style = Stroke(stroke))
        drawArc(color, -90f, 360f * progress.coerceIn(0.001f, 1f), false, tl, s, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/** A rounded card. */
@Composable
fun CardBox(modifier: Modifier = Modifier, tint: Color? = null, padding: Dp = 16.dp, level: Glass = Glass.Base, spacing: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass(tint = tint, level = level).padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
}

@Composable
fun Caption(text: String, color: Color = P.secondary, modifier: Modifier = Modifier) = Text(text, style = T.foot, color = color, modifier = modifier)

// Page scaffolding

/** A page with a top bar: title, back (when pushed), and actions. The page's background shows the colour pools. */
@Composable
fun Page(
    title: String, tint: Color = Brand.dusk, back: Boolean = true, large: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) {
    val nav = LocalNav.current
    AppBackground(tint) {
        Column(Modifier.fillMaxSize()) {
            if (large) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = Space.margin, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = T.display, modifier = Modifier.weight(1f))
                    actions()
                }
            } else {
                TopAppBar(
                    title = { Text(title, style = T.headline, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { if (back) IconButton(onClick = { nav.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                    actions = actions,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                    windowInsets = WindowInsets.statusBars,
                )
            }
            content()
        }
    }
}

/** iOS-style grouped list: sections of rows on plain frosted cards (no outline: a lit edge is for single cards), 24 apart. */
@Composable
fun FormSection(header: String? = null, footer: String? = null, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp)) {
        (title ?: header)?.let { SectionTitle(it, Modifier.padding(bottom = 8.dp)) }
        Column(Modifier.fillMaxWidth().then(if (P.metal) Modifier.glass() else Modifier.background(P.row, RoundedCornerShape(Radius.card))).clip(RoundedCornerShape(Radius.card))) { content() }
        if (footer != null) Text(footer, style = T.foot, color = P.secondary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).optical(T.foot))
    }
}

/** One row in a FormSection. */
@Composable
fun FormRow(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = content,
    )
}

/** From the row's words to 16 short of the edge. [icon]: the rows start with an IconTile (32 and the gap after it). */
@Composable
fun RowDivider(icon: Boolean = false) = HorizontalDivider(Modifier.padding(start = if (icon) 60.dp else 16.dp, end = 16.dp), color = P.hairline) // lines up with the words

/** "Label ........ value ›" */
@Composable
fun ValueRow(label: String, value: String, onClick: (() -> Unit)? = null, enabled: Boolean = true, trailing: @Composable (() -> Unit)? = null) {
    FormRow(onClick = onClick, enabled = enabled) {
        Text(label, style = T.body, modifier = Modifier.weight(1f))
        trailing?.invoke()
        Text(value, style = T.body, color = P.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
    }
}


@Composable
fun ToggleRow(label: String, checked: Boolean, hint: String? = null, enabled: Boolean = true, icon: ImageVector? = null, onChange: (Boolean) -> Unit) {
    FormRow(onClick = { onChange(!checked) }, enabled = enabled) {
        if (icon != null) Icon(icon, null, tint = P.secondary)
        Column(Modifier.weight(1f)) {
            Text(label, style = T.body)
            if (hint != null) Text(hint, style = T.caption, color = P.secondary)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** Segmented control (the iPhone app's segmented pickers). */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    // As tall as it looks: Material pads each button out to 48, which shows up as a bigger gap above and below
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) { SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected, onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size), icon = {},
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = T.sub) },
            )
        }
    } }
}

/** A short message that floats above the tab bar and goes away by itself. With the keyboard up it sits just above
 *  the keyboard (it was hidden under it); the last text stays while it fades out, so the pill doesn't empty first. */
@Composable
fun ToastHost(modifier: Modifier = Modifier) {
    val t = M.toast
    var shown by remember { mutableStateOf("") }
    if (t != null) shown = t
    LaunchedEffect(t) { if (t != null) { delay(3200); if (M.toast == t) M.toast = null } }
    val density = LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density)
    val nav = WindowInsets.navigationBars.getBottom(density)
    val lift by androidx.compose.animation.core.animateDpAsState(
        with(density) { if (ime > 0) ime.toDp() + 12.dp else nav.toDp() + 90.dp }, label = "toastLift",
    )
    AnimatedVisibility(
        t != null, modifier.padding(bottom = lift),
        enter = slideInVertically { it / 2 } + fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.96f),
        exit = fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.96f),
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Text(
                shown, style = T.sub.copy(fontWeight = FontWeight.Medium), textAlign = TextAlign.Center, color = P.text,
                modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(P.sheet).clickable { M.toast = null }
                    .animateContentSize().padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

// Colours by kind

fun kindColor(e: CalEvent): Color = when {
    e.isCompetition -> Brand.red
    e.isHangar -> Brand.orange
    e.track == "board" -> Brand.cyan
    e.track == "build" -> Brand.teal
    e.track == "ops" -> Brand.purple
    else -> Brand.blue
}

/** Column headings take the status colour (the website's hover.dev-style boards). */
fun statusColor(columnId: String): Color = when (columnId) {
    "todo" -> Brand.blue; "doing" -> Brand.orange; "done" -> Brand.green; "grants" -> Brand.purple; else -> Brand.teal
}

/** A symbol for each subteam's board. */
fun boardIcon(id: String): ImageVector = when (id) {
    "prog" -> Icons.Default.Code
    "elec" -> Icons.Default.Bolt
    "vision" -> Icons.Default.Visibility
    "cad" -> Icons.Default.ViewInAr
    "mech" -> Icons.Default.Build
    "biz" -> Icons.Default.Work
    "media" -> Icons.Default.Campaign
    "strat" -> Icons.Default.ShowChart
    "drive" -> Icons.Default.SportsEsports
    else -> Icons.Default.GridView
}

// Outside the app

fun openUrl(context: Context, url: String) {
    val uri = Uri.parse(url)
    // Slack, Zoom, Maps and Google Docs open in their apps when installed; everything else in a Custom Tab
    val native = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
    try { context.startActivity(native); return } catch (_: ActivityNotFoundException) {} catch (_: Exception) {}
    try { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri) }
    catch (_: Exception) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } }
}

fun openInCustomTab(context: Context, url: String) {
    try { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, Uri.parse(url)) }
    catch (_: Exception) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
}

fun shareText(context: Context, text: String) {
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
}

// Pickers

/** Full-screen picker shell: title, Cancel and Done, a search field, then the list. */
@Composable
fun PickerDialog(title: String, onCancel: () -> Unit, onDone: () -> Unit, query: String, onQuery: (String) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        AppBackground {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onCancel) { Text("Cancel") }
                    Text(title, style = T.headline, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    TextButton(onClick = onDone) { Text("Done", fontWeight = FontWeight.SemiBold) }
                }
                SearchField(query, onQuery, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                content()
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "Search") {
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), placeholder = { Text(placeholder) }, singleLine = true,
        leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(16.dp),
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Close, "Clear") } },
    )
}

/** Pick the people on a task, searchable (works with a 40-person team). */
@Composable
fun PeoplePicker(title: String = "Owner", selected: List<String>, onDismiss: () -> Unit, people: List<Person> = M.teammates, onDone: (List<String>) -> Unit) {
    var picked by remember { mutableStateOf(selected) }
    var query by remember { mutableStateOf("") }
    PickerDialog(title, onDismiss, { onDone(picked); onDismiss() }, query, { query = it }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            items(people.filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }, key = { it.id }) { p ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { picked = if (p.id in picked) picked - p.id else picked + p.id }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Avatar(p.name, p.photoURL, 34.dp)
                    Text(p.name, style = T.body, modifier = Modifier.weight(1f))
                    if (p.id in picked) Icon(Icons.Default.Check, null, tint = P.accent)
                }
            }
        }
    }
}

/** Pick tasks (dependencies, a goal's parts), searchable, from this season's open board. */
@Composable
fun TaskPicker(title: String, selected: List<String>, exclude: String, onDismiss: () -> Unit, onDone: (List<String>) -> Unit) {
    var picked by remember { mutableStateOf(selected) }
    var query by remember { mutableStateOf("") }
    PickerDialog(title, onDismiss, { onDone(picked); onDismiss() }, query, { query = it }) {
        val list = M.tasks.filter { it.id != exclude && (query.isEmpty() || it.title.contains(query, ignoreCase = true)) }
            .sortedWith(compareBy<TaskItem> { if (it.id in selected) 0 else 1 }.thenBy { it.title })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            items(list, key = { it.id }) { t ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { picked = if (t.id in picked) picked - t.id else picked + t.id }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SubteamDot(M.subteam(t.subteamId)?.color ?: Brand.gray)
                    Column(Modifier.weight(1f)) {
                        Text(t.title, style = T.body)
                        Text(listOf(M.subteam(t.subteamId)?.name ?: "", M.columnName(t.columnId)).joinToString(" · "), style = T.caption, color = P.secondary)
                    }
                    if (t.id in picked) Icon(Icons.Default.Check, null, tint = P.accent)
                }
            }
        }
    }
}

/** Material date picker for a "YYYY-MM-DD" day. */
@Composable
fun DayPickerDialog(initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val start = (Day.date(initial) ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = start)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

/** A day row: "Label  Tue, Dec 2  ✕", or "Label  Add". */
@Composable
fun DayRow(label: String, iso: String, enabled: Boolean = true, addLabel: String = "Add", addDefault: () -> String = { Day.iso() }, onChange: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    FormRow(onClick = { if (iso.isEmpty()) onChange(addDefault()) else picking = true }, enabled = enabled) {
        Text(label, style = T.body, modifier = Modifier.weight(1f))
        if (iso.isEmpty()) Text(addLabel, color = if (enabled) P.accent else P.secondary, style = T.body)
        else {
            Text(Day.fmt(iso, "EEE, MMM d"), color = P.accent, style = T.body)
            if (enabled) Icon(Icons.Default.Cancel, "Clear", Modifier.size(20.dp).clip(CircleShape).clickable { onChange("") }, tint = P.tertiary)
        }
    }
    if (picking) DayPickerDialog(iso, { picking = false }, onChange)
}

/** A menu of choices shown from a row. */
@Composable
fun <T> ChoiceRow(label: String, value: T, options: List<Pair<T, String>>, enabled: Boolean = true, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ValueRow(label, options.firstOrNull { it.first == value }?.second ?: "", onClick = { open = true }, enabled = enabled)
        DropdownMenu(open, { open = false }, Modifier.align(Alignment.TopEnd)) {
            options.forEach { (v, l) ->
                DropdownMenuItem(text = { Text(l) }, onClick = { onPick(v); open = false },
                    trailingIcon = { if (v == value) Icon(Icons.Default.Check, null) })
            }
        }
    }
}

/** 25 / 50 / 75 / 90% Slack reminder chips (REMINDER_STEPS in index.html and the bot). */
@Composable
fun ReminderChips(on: List<Int>, enabled: Boolean, set: (List<Int>) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(25, 50, 75, 90).forEach { p ->
            val active = p in on
            Box(
                Modifier.weight(1f).clip(CircleShape)
                    .then(if (active) Modifier.background(Brand.wash(Brand.blue)) else Modifier.background(P.secondary.copy(alpha = 0.15f)))
                    .clickable(enabled = enabled) { set(if (active) on - p else (on + p).sorted()) }.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text("$p%", style = T.subStrong, color = if (active) Color.White else if (enabled) P.text else P.secondary) }
        }
    }
}

/** Big single-line text field without a box, for titles in forms. */
@Composable
fun PlainField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = T.body,
               enabled: Boolean = true, singleLine: Boolean = false, minLines: Int = 1, keyboard: KeyboardOptions = KeyboardOptions.Default) {
    TextField(
        value, onChange, modifier.fillMaxWidth(), enabled = enabled, textStyle = style, placeholder = { Text(placeholder, style = style) },
        singleLine = singleLine, minLines = minLines, keyboardOptions = keyboard,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
            disabledTextColor = P.text,
        ),
    )
}

@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier) =
    Text(text, style = T.body, color = P.secondary, modifier = modifier.fillMaxWidth().padding(vertical = 24.dp), textAlign = TextAlign.Center)

@Composable
fun CheckCircle(done: Boolean, tint: Color, size: Dp = 26.dp, goal: Boolean = false) {
    Icon(
        if (done) Icons.Default.CheckCircle else if (goal) Icons.Default.Flag else Icons.Outlined.Circle, null,
        Modifier.size(size), tint = if (done) Brand.green else tint,
    )
}

