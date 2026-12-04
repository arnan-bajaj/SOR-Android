package org.systemoverload.team.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.systemoverload.team.data.*
import org.systemoverload.team.model.*
import org.systemoverload.team.ui.*

/** You › Send a Notification (the two owners only). */
@Composable
fun SendNotificationScreen() {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { M.wantBroadcasts() }
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var everyone by remember { mutableStateOf(true) }
    var picked by remember { mutableStateOf(listOf<String>()) }
    var picking by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val t = title.trim(); val m = message.trim()
    val valid = t.isNotEmpty() && m.isNotEmpty() && t.length <= 100 && m.length <= 500 && (everyone || picked.isNotEmpty())

    Page("Send a Notification") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            FormSection("Notification", "Long messages are cut off on the lock screen. Between 9 pm and 8 am it arrives without a sound on iPhones.") {
                PlainField(title, { title = it }, "Title")
                RowDivider()
                PlainField(message, { message = it }, "Message", minLines = 3)
            }
            FormSection("Who gets it", "People who turned off Team Announcements, or notifications for the app, won't get it.") {
                Segmented(listOf(true to "Everyone", false to "Choose People"), everyone, Modifier.padding(12.dp)) { everyone = it }
                if (!everyone) ValueRow("People", if (picked.isEmpty()) "None" else "${picked.size}", onClick = { picking = true })
            }
            Button(onClick = { confirm = true }, enabled = valid && !busy, modifier = Modifier.padding(16.dp).fillMaxWidth()) { Text("Send") }
            if (M.broadcasts.isNotEmpty()) FormSection("Sent") {
                M.broadcasts.forEachIndexed { i, b ->
                    if (i > 0) RowDivider()
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(b.title, style = T.bodyMedium)
                        Text(b.body, style = T.sub, color = P.secondary, maxLines = 3)
                        Text("${b.statusLabel} · ${b.byName} · ${Day.relative(b.at)}", style = T.caption, color = P.secondary)
                    }
                }
            }
        }
    }
    if (picking) PeoplePicker("Choose People", picked, { picking = false }, people = M.notifiablePeople) { picked = it }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(if (everyone) "Send this to everyone on the team?" else "Send this to ${picked.size} ${if (picked.size == 1) "person" else "people"}?") },
        confirmButton = {
            TextButton(onClick = {
                confirm = false; busy = true
                scope.launch {
                    runCatching { M.sendBroadcast(t, m, if (everyone) emptyList() else picked) }
                        .onSuccess { title = ""; message = ""; M.toast = "On its way." }.onFailure { M.toast = AppModel.friendly(it) }
                    busy = false
                }
            }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

/** You › People's Notifications (the two owners only): what each person gets, and switches to change it. */
@Composable
fun PeopleNotificationsScreen() {
    LaunchedEffect(Unit) { M.wantPresence() }
    var query by remember { mutableStateOf("") }
    val nav = LocalNav.current
    Page("People's Notifications") {
        SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            FormSection {
                M.notifiablePeople.filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }.forEachIndexed { i, p ->
                    if (i > 0) RowDivider()
                    FormRow(onClick = { nav.push(Screen.PersonNotifications(p.id)) }) {
                        Avatar(p.name, p.photoURL, 34.dp)
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = T.body)
                            Text(pushSummary(p), style = T.caption, color = P.secondary)
                        }
                    }
                }
            }
        }
    }
}

private fun pushSummary(p: Person): String {
    val off = PushKind.entries.count { !p.wantsPush(it) }
    val kinds = if (off == 0) "All kinds on" else "$off of ${PushKind.entries.size} kinds off"
    val phone = M.presence.firstOrNull { it.id == p.id } ?: return "$kinds · App not seen yet"
    return if (phone.push) kinds else "Off on their phone · $kinds"
}

@Composable
fun PersonNotificationsScreen(id: String) {
    val p = M.person(id) ?: return
    val phone = M.presence.firstOrNull { it.id == p.id }
    Page(p.name) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            FormSection(footer = "Only they can change this one, in their phone's Settings. If it's off, nothing below arrives.") {
                ValueRow("Allowed on their phone", phone?.let { if (it.push) "Yes" else "No" } ?: "Not known")
            }
            FormSection("What they get") {
                PushKind.entries.forEachIndexed { i, k ->
                    if (i > 0) RowDivider()
                    ToggleRow(k.label, p.wantsPush(k)) { M.setPush(k, it, p) }
                }
            }
        }
    }
}
