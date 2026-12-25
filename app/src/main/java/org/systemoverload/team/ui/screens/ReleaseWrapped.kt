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

/** You › Release Wrapped (the two owners only): which seasons' Wrapped everyone can see, and whether it's "so far" or overall. */
@Composable
fun ReleaseWrappedScreen() {
    val scope = rememberCoroutineScope()
    // What was picked here and not saved yet, by season ("" is Off)
    var picked by remember { mutableStateOf(mapOf<String, String>()) }
    var preview by remember { mutableStateOf<Season?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun saved(s: Season) = M.wrappedRelease(s)?.key ?: ""
    fun choice(s: Season) = picked[s.id] ?: saved(s)
    val changes = M.begunSeasons.filter { choice(it) != saved(it) }.associate { it.id to WrappedRelease.of(choice(it)) }

    preview?.let { s ->
        WrappedStory(s, WrappedRelease.of(choice(s)) ?: if (M.isStillGoing(s)) WrappedRelease.SoFar else WrappedRelease.Overall) { preview = null }
    }
    Page("Release Wrapped") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            M.begunSeasons.forEach { s ->
                FormSection(s.name) {
                    Segmented(listOf("" to "Off") + WrappedRelease.entries.map { it.key to it.label }, choice(s), Modifier.padding(12.dp)) { picked = picked + (s.id to it) }
                    RowDivider()
                    FormRow(onClick = { preview = s }) { Text("Preview", color = P.accent) }
                }
            }
            Button(onClick = {
                busy = true
                scope.launch {
                    runCatching { M.releaseWrapped(changes) }
                        .onSuccess { picked = emptyMap(); M.toast = "Saved. Everyone sees it now." }.onFailure { M.toast = AppModel.friendly(it) }
                    busy = false
                }
            }, enabled = changes.isNotEmpty() && !busy, modifier = Modifier.padding(16.dp).fillMaxWidth()) { Text("Save") }
            Text("This is what everyone sees on You, on the website and in the apps. So far says the season isn't over yet. Overall reads as the finished season. Badges count only the seasons that are out. Only Arnan and Rishik can do this.",
                style = T.caption, color = P.secondary, modifier = Modifier.padding(horizontal = 20.dp))
        }
    }
}
