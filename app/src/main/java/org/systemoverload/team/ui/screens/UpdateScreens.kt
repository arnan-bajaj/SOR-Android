package org.systemoverload.team.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import org.systemoverload.team.model.*
import org.systemoverload.team.data.*
import org.systemoverload.team.ui.*

/** Shown instead of the app when an owner has required a newer version than this one. */
@Composable
fun UpdateRequiredScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val r = M.updateRequest
    AppBackground {
        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.SystemUpdate, null, Modifier.size(52.dp), tint = Brand.blue)
            Text("Update required", style = T.title)
            Text(r.message.ifEmpty { "Please update the SOR Team Board to keep using it." }, style = T.body, color = P.secondary, textAlign = TextAlign.Center)
            Text("You have ${M.version}. You need ${r.minAndroid} or newer.", style = T.caption, color = P.secondary)
            Button(onClick = {
                val uri = runCatching { Uri.parse(r.androidUrl.ifEmpty { APK_URL }) }.getOrNull() ?: Uri.parse(AppModel.SITE)
                ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("Update") }
            if (M.isOwner) {
                TextButton(onClick = { scope.launch { M.clearUpdateRequest() } }) { Text("Cancel this request", color = Brand.red) }
                Text("Only you two see this button.", style = T.caption, color = P.secondary)
            }
        }
    }
}

/** You › Require an update (the two owners only). */
@Composable
fun RequireUpdateScreen() {
    val scope = rememberCoroutineScope()
    val r = M.updateRequest
    var ios by remember { mutableStateOf(r.minIos.ifEmpty { M.version }) }
    var android by remember { mutableStateOf(r.minAndroid.ifEmpty { M.version }) }
    var message by remember { mutableStateOf(r.message) }
    var iosUrl by remember { mutableStateOf(r.iosUrl.ifEmpty { APP_STORE_URL }) }
    var androidUrl by remember { mutableStateOf(r.androidUrl.ifEmpty { APK_URL }) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    fun ok(s: String) = s.trim().isNotEmpty() && s.trim().split(".").all { it.toIntOrNull() != null }
    val valid = ok(ios) && ok(android)

    Page("Require an Update") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            FormSection(if (r.active) "Active" else null, if (r.active && r.byName.isNotEmpty()) "Requested by ${r.byName}" else null) {
                if (r.active) {
                    ValueRow("iPhone", r.minIos); RowDivider(); ValueRow("Android", r.minAndroid); RowDivider()
                    ValueRow("Cancel the Request", "", onClick = { scope.launch { M.clearUpdateRequest() } })
                } else Text("No update is required right now.", style = T.body, color = P.secondary, modifier = Modifier.padding(14.dp))
            }
            FormSection("Oldest version allowed", "This copy is ${M.version}. Anyone on an older version sees an Update screen and can't use the app until they update.") {
                OutlinedTextField(ios, { ios = it }, Modifier.fillMaxWidth().padding(10.dp), label = { Text("iPhone") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(android, { android = it }, Modifier.fillMaxWidth().padding(10.dp), label = { Text("Android") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            FormSection("Where the Update button goes") {
                OutlinedTextField(iosUrl, { iosUrl = it }, Modifier.fillMaxWidth().padding(10.dp), label = { Text("iPhone link (App Store)") }, singleLine = true)
                OutlinedTextField(androidUrl, { androidUrl = it }, Modifier.fillMaxWidth().padding(10.dp), label = { Text("Android link (APK download)") }, singleLine = true)
            }
            FormSection("Message (optional)") {
                PlainField(message, { message = it }, "What's new, or why", minLines = 2)
            }
            Button(onClick = { confirm = true }, enabled = valid && !busy, modifier = Modifier.padding(16.dp).fillMaxWidth()) { Text("Require This Update") }
            Text("Make sure the new version is already available to download first. Only you and Rishik can do this.", style = T.caption, color = P.secondary, modifier = Modifier.padding(horizontal = 20.dp))
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Lock everyone below these versions out until they update?") },
        confirmButton = {
            TextButton(onClick = {
                confirm = false; busy = true
                scope.launch {
                    runCatching { M.requestUpdate(ios.trim(), android.trim(), message, iosUrl.trim(), androidUrl.trim()) }
                        .onSuccess { M.toast = "Update required." }.onFailure { M.toast = AppModel.friendly(it) }
                    busy = false
                }
            }) { Text("Require update", color = Brand.red) }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

/** You › Who's Online (the two owners only): who has the app open now, who was here and when, which phone, and who hasn't got it. */
@Composable
fun OnlineNowScreen() {
    LaunchedEffect(Unit) { M.wantPresence() }
    var now by remember { mutableStateOf(System.currentTimeMillis().toDouble()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(20_000); now = System.currentTimeMillis().toDouble() } }
    var open by remember { mutableStateOf<String?>(null) }
    val all = M.presence
    val on = all.filter { it.isOnNow(now) }
    val earlier = all.filter { !it.isOnNow(now) }
    val seen = all.map { it.id }.toSet()
    val missing = M.users.filter { it.role.rank >= Role.viewer.rank && it.id !in seen }.sortedBy { it.name }
    val today = Day.iso()
    val detail = open?.let { id -> all.firstOrNull { it.id == id } }
    if (detail != null) { BackHandler { open = null }; PresenceDetail(detail, now) { open = null }; return }

    @Composable fun PresenceRow(p: PresenceEntry, live: Boolean) {
        Row(Modifier.fillMaxWidth().clickable { open = p.id }.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (live) Brand.green else P.secondary.copy(alpha = 0.4f)))
            Column(Modifier.weight(1f)) {
                Text(p.name.ifEmpty { "Someone" }, style = T.body)
                Text("${p.platformLabel} ${p.version}", style = T.caption, color = P.secondary)
            }
            if (!live) Text(Day.relative(p.lastSeen), style = T.caption, color = P.secondary)
        }
    }
    Page("Who's Online") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            FormSection("Summary") {
                ValueRow("On now", "${on.size}"); RowDivider()
                ValueRow("Opened today", "${all.count { (it.days[today] ?: 0) > 0 }}"); RowDivider()
                ValueRow("Have the app", "${all.size}"); RowDivider()
                ValueRow("iPhone / Android", "${all.count { it.platform == "ios" }} / ${all.count { it.platform != "ios" }}"); RowDivider()
                ValueRow("Notifications on", "${all.count { it.push }}"); RowDivider()
                ValueRow("Not seen yet", "${missing.size}")
            }
            FormSection("On Now (${on.size})") {
                if ("presence" !in M.loaded) SkeletonRows(3)
                else if (on.isEmpty()) Text("Nobody right now.", style = T.body, color = P.secondary, modifier = Modifier.padding(14.dp))
                on.forEachIndexed { i, p -> if (i > 0) RowDivider(); PresenceRow(p, true) }
            }
            if (earlier.isNotEmpty()) FormSection("Last Online") { earlier.forEachIndexed { i, p -> if (i > 0) RowDivider(); PresenceRow(p, false) } }
            if (missing.isNotEmpty()) FormSection("Haven't Opened This Version (${missing.size})",
                "Approved people with no activity from the app. They may not have it installed, or may be on a build before 1.0.3, which doesn't report.") {
                missing.forEachIndexed { i, p -> if (i > 0) RowDivider(); Text(p.name, style = T.body, color = P.secondary, modifier = Modifier.fillMaxWidth().padding(14.dp)) }
            }
        }
    }
}

@Composable
private fun PresenceDetail(p: PresenceEntry, now: Double, back: () -> Unit) {
    val recent = (0 until 14).map { i -> val d = Day.iso(java.time.LocalDate.now().minusDays(i.toLong())); d to (p.days[d] ?: 0) }
    Page(p.name) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            FormSection {
                ValueRow("Status", if (p.isOnNow(now)) "Online now" else "Offline"); RowDivider()
                ValueRow("Last seen", java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(p.lastSeen.toLong()))); RowDivider()
                ValueRow("Platform", p.platformLabel); RowDivider()
                ValueRow("App version", if (p.build.isEmpty()) p.version else "${p.version} (${p.build})"); RowDivider()
                ValueRow("Device", p.device.ifEmpty { "—" }); RowDivider()
                ValueRow("System", p.os.ifEmpty { "—" }); RowDivider()
                ValueRow("Notifications", if (p.push) "On" else "Off")
            }
            FormSection("Activity") {
                ValueRow("Times opened", "${p.opens}"); RowDivider()
                ValueRow("Days active", "${p.daysActive}"); RowDivider()
                ValueRow("Total time", "${p.totalMinutes / 60} h ${p.totalMinutes % 60} min")
            }
            FormSection("Last 14 Days (minutes open)") {
                recent.forEachIndexed { i, (d, m) -> if (i > 0) RowDivider(); ValueRow(d, if (m == 0) "—" else "$m") }
            }
        }
    }
}
