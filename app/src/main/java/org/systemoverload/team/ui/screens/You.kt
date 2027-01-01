@file:OptIn(ExperimentalLayoutApi::class)

package org.systemoverload.team.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.systemoverload.team.data.*
import org.systemoverload.team.model.*
import org.systemoverload.team.ui.*
import org.systemoverload.team.widget.WidgetSnapshot

@Composable
fun YouScreen(appearance: String, setAppearance: (String) -> Unit) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var wrappedOpen by remember { mutableStateOf<Season?>(null) }
    LaunchedEffect(Unit) { M.wantReports() }
    wrappedOpen?.let { s -> WrappedStory(s) { wrappedOpen = null } }
    val teams = (M.profile?.subteamIds ?: emptyList()).mapNotNull { M.subteam(it) }
    HeroPage(hero = {
        HeroSurface(bottom = Space.s1 + HERO_OVERLAP, gap = Space.s2) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
                Box(Modifier.metalRing(3.dp)) { Avatar(M.profile?.name ?: "", M.authPhoto, 64.dp) }
                HeroTitle(M.profile?.name ?: "", Modifier.weight(1f), detail = M.authEmail)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s1), verticalArrangement = Arrangement.spacedBy(Space.s1)) {
                HeroChip(M.role.label)
                M.profile?.takeIf { it.memberType.isNotEmpty() }?.let { HeroChip(it.memberTypeLabel) }
                teams.forEach { HeroChip(it.name, it.color) }
            }
        }
    }) {
            FormSection {
                NavRow("Ask the Helper", Icons.Default.AutoAwesome, Brand.violet) { nav.push(Screen.Helper) }
                RowDivider(icon = true)
                NavRow("Notifications", Icons.Default.NotificationsActive, Brand.red) { nav.push(Screen.Notifications) }
            }
            FormSection(title = "Appearance") {
                Segmented(listOf("system" to "Match phone", "dark" to "Dark", "light" to "Light"), appearance, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)) { setAppearance(it) }
                Segmented(listOf("glass" to "Glass", "metal" to "Liquid Metal"), LookPref.coming ?: LookPref.current, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { LookPref.change(it) }
            }
            if (M.profile?.memberType != "parent" && M.wrappedSeasons.isNotEmpty()) FormSection(title = "Wrapped", footer = "Your season in a few cards, and every badge you've collected.") {
                NavRow("Badges", Icons.Default.EmojiEvents, Brand.amber) { nav.push(Screen.Badges) }
                M.wrappedSeasons.forEach { s ->
                    RowDivider(icon = true)
                    NavRow(s.name, Icons.Default.AutoAwesome, Brand.violet, badge = if (M.wrappedRelease(s) == WrappedRelease.SoFar) "So far" to Brand.violet else null) { wrappedOpen = s }
                }
            }
            FormSection(title = "Team") {
                NavRow("Team", Icons.Default.Groups, Brand.blue, badge = if (M.isAdmin && M.pendingPeople.isNotEmpty()) "${M.pendingPeople.size} waiting" to Brand.red else null) { nav.push(Screen.Team) }
                if (M.canSeeBoardRoom) { RowDivider(icon = true); NavRow("Board Room", Icons.Default.Lock, Brand.red) { nav.push(Screen.BoardRoom) } }
                RowDivider(icon = true); NavRow("Analytics", Icons.Default.BarChart, Brand.teal) { nav.push(Screen.Analytics) }
                RowDivider(icon = true); NavRow("Archive", Icons.Default.Archive, Brand.gray) { nav.push(Screen.Archive) }
                if (M.isHelperReviewer) { RowDivider(icon = true); NavRow("Helper Chats", Icons.Default.AutoAwesome, Brand.violet) { nav.push(Screen.HelperChats) } }
                if (M.isAdmin) { RowDivider(icon = true); NavRow("Reports", Icons.Default.Report, Brand.orange, badge = if (M.openReports.isNotEmpty()) "${M.openReports.size} open" to Brand.orange else null) { nav.push(Screen.Reports) } }
                if (M.isOwner) { RowDivider(icon = true); NavRow("Send a Notification", Icons.AutoMirrored.Filled.Send, Brand.blue) { nav.push(Screen.SendNotification) } }
                if (M.isOwner) { RowDivider(icon = true); NavRow("People's Notifications", Icons.Default.NotificationsActive, Brand.red) { nav.push(Screen.PeopleNotifications) } }
                if (M.isOwner) { RowDivider(icon = true); NavRow("Require an Update", Icons.Default.SystemUpdate, Brand.violet) { nav.push(Screen.RequireUpdate) } }
                if (M.isOwner) { RowDivider(icon = true); NavRow("Release Wrapped", Icons.Default.EmojiEvents, Brand.amber) { nav.push(Screen.ReleaseWrapped) } }
                if (M.isLead) { RowDivider(icon = true); NavRow("Signup Records", Icons.Default.Description, Brand.amber) { nav.push(Screen.SignupRecords) } }
            }
            FormSection(title = "Safety", footer = "Long-press a comment, photo or message to report it or block its author. The Board reviews every report.") {
                NavRow("Blocked People", Icons.Default.Block, Brand.gray) { nav.push(Screen.Blocked) }
            }
            FormSection(title = "About") {
                NavRow("Privacy Policy", Icons.Default.PrivacyTip, Brand.blue) { openInCustomTab(context, "${AppModel.SITE}/privacy") }
                RowDivider(icon = true)
                NavRow("Help and Support", Icons.AutoMirrored.Filled.HelpOutline, Brand.teal) { openInCustomTab(context, "${AppModel.SITE}/support") }
                RowDivider()
                ValueRow("Version", M.version)
            }
            FormSection(footer = if (M.demo) null else "Deleting removes your profile, your private answers and your sign-in. Tasks, comments and attendance you were part of stay with the team's records.") {
                FormRow(onClick = { WidgetSnapshot.clear(context); M.signOut() }) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null, tint = P.accent); Text(if (M.demo) "Leave the Demo" else "Sign Out", color = P.accent)
                }
                if (!M.demo) {
                    RowDivider()
                    FormRow(onClick = { confirmDelete = true }, enabled = !deleting) {
                        Icon(Icons.Default.DeleteForever, null, tint = Brand.red); Text("Delete My Account", color = Brand.red, modifier = Modifier.weight(1f))
                        if (deleting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
            }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete Your Account?") },
        text = { Text("Google will ask you to sign in once more to confirm. You can join again later, but a Board member will need to approve you again.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                val a = context.findActivity() ?: return@TextButton
                deleting = true
                scope.launch {
                    try { M.deleteAccount(a); WidgetSnapshot.clear(context) } catch (e: Exception) { M.toast = "Couldn't delete your account: ${AppModel.friendly(e)}" }
                    deleting = false
                }
            }) { Text("Delete My Account", color = Brand.red) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

/** Readable on any hero colour, where a tinted pill isn't. */
@Composable
private fun HeroChip(text: String, dot: Color? = null) {
    Row(Modifier.clip(CircleShape).background(P.text.copy(alpha = 0.12f)).padding(horizontal = Space.tight, vertical = Space.half), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.half)) {
        if (dot != null) SubteamDot(dot, 8.dp)
        Text(text, style = T.captionStrong)
    }
}

@Composable
fun NavRow(title: String, icon: ImageVector, color: Color, badge: Pair<String, Color>? = null, onClick: () -> Unit) {
    FormRow(onClick = onClick) {
        IconTile(icon, color)
        Text(title, style = T.body, modifier = Modifier.weight(1f))
        if (badge != null) Text(badge.first, style = T.captionStrong, color = Color.White,
            modifier = Modifier.clip(CircleShape).background(badge.second).padding(horizontal = 8.dp, vertical = 4.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = P.tertiary)
    }
}

@Composable
fun NotificationSettingsScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { M.setUpPush() }
    Page("Notifications") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (!M.pushAllowed) FormSection {
                Text("Notifications are off for this app.", modifier = Modifier.padding(16.dp))
                FormRow(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }) { Text("Turn them on in Settings", color = P.accent) }
            }
            FormSection(footer = "Nothing is sent between 9 pm and 8 am except quietly. Slack keeps sending what it sends now.") {
                PushKind.entries.filter { it != PushKind.team || M.isAdmin || M.role == Role.pending }.forEachIndexed { i, k ->
                    if (i > 0) RowDivider()
                    ToggleRow(k.label, M.pushOn(k), k.hint) { M.setPush(k, it) }
                }
            }
        }
    }
}

/**
 * Team: everyone on the board, new people waiting for approval (admins approve them), and roles.
 * Leadership positions, subteams and seasons are edited on the website (linked at the bottom).
 */
@Composable
fun TeamScreen() {
    val nav = LocalNav.current
    var query by remember { mutableStateOf("") }
    val people = M.users.filter { it.role != Role.pending }
        .filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }
        .sortedWith(compareByDescending<Person> { it.role.rank }.thenBy { it.name })
    Page("Team") {
        SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (M.isAdmin && M.pendingPeople.isNotEmpty()) item {
                FormSection("Waiting for approval") {
                    M.pendingPeople.forEachIndexed { i, p ->
                        if (i > 0) RowDivider()
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Avatar(p.name, p.photoURL, 40.dp)
                                Column {
                                    Text(p.name, style = T.bodyMedium)
                                    Text("${p.memberTypeLabel} · ${p.email}", style = T.caption, color = P.secondary)
                                }
                            }
                            Row {
                                OutlinedButton(onClick = { M.decline(p) }) { Text("Decline", color = Brand.red) }
                                Spacer(Modifier.weight(1f))
                                Button(onClick = { M.setRole(p, approveRole(p)) }) { Text("Approve as ${approveRole(p).label}") }
                            }
                        }
                    }
                }
            }
            item {
                FormSection("${people.size} people") {
                    people.forEachIndexed { i, p ->
                        if (i > 0) RowDivider()
                        PersonRow(p)
                    }
                }
            }
            item {
                FormSection { NavRow("Leadership, subteams and seasons", Icons.Default.Groups, Brand.blue) { nav.push(Screen.Web("Team", "team")) } }
            }
        }
    }
}

@Composable
private fun PersonRow(p: Person) {
    var menu by remember { mutableStateOf(false) }
    FormRow {
        Avatar(p.name, p.photoURL, 36.dp)
        Column(Modifier.weight(1f)) {
            Text(p.name)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                p.subteamIds.mapNotNull { M.subteam(it) }.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) { SubteamDot(s.color, 7.dp); Spacer(Modifier.width(4.dp)); Text(s.name, style = T.caption, color = P.secondary) }
                }
            }
        }
        Box {
            val tint = if (p.role == Role.admin) P.accent else P.secondary
            if (M.isAdmin && p.id != M.uid) {
                TextButton(onClick = { menu = true }) { Pill(p.role.label, tint = tint) }
                DropdownMenu(menu, { menu = false }) {
                    listOf(Role.admin, Role.lead, Role.member, Role.viewer).forEach { r ->
                        DropdownMenuItem(text = { Text(r.label) }, onClick = { menu = false; M.setRole(p, r) },
                            trailingIcon = { if (r == p.role) Icon(Icons.Default.Check, null) })
                    }
                }
            } else Pill(p.role.label, tint = tint)
        }
    }
}

