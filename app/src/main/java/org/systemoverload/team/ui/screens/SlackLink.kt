package org.systemoverload.team.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.systemoverload.team.R
import org.systemoverload.team.data.SLACK_LINK_CODE_MS
import org.systemoverload.team.data.newSlackLinkCode
import org.systemoverload.team.data.saveSlackLinkCode
import org.systemoverload.team.ui.*

/** The website's Link your Slack screen: shown instead of the app until the bot links your Slack account. */
@Composable
fun SlackLinkScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var exp by remember { mutableLongStateOf(0L) }
    var failed by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val command = if (code.isEmpty()) "" else "/tasks link ${code.take(4)}-${code.takeLast(4)}"
    val expired = code.isNotEmpty() && now > exp

    // Shown right away; Firestore answers the write once the server has it, which can be slow just after sign-in.
    fun makeCode() {
        val c = newSlackLinkCode()
        val at = System.currentTimeMillis()
        code = c; exp = at + SLACK_LINK_CODE_MS; failed = false; now = at
        scope.launch {
            runCatching { M.saveSlackLinkCode(c, at) }.onFailure { if (code == c) failed = true }
        }
    }

    LaunchedEffect(Unit) {
        M.slackLinkShown = true
        if (code.isEmpty()) makeCode()
        // the code expires while the screen is open: offer a new one
        while (true) { delay(15_000); now = System.currentTimeMillis() }
    }

    AppBackground {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(24.dp).widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(painterResource(R.drawable.logo), null, Modifier.padding(top = 32.dp).size(72.dp).clip(CircleShape))
            Text("Link your Slack account", style = T.title, textAlign = TextAlign.Center)
            Text(
                "Students sign up for meetings in Slack: react to the week's post in #meeting-signups with a meeting's emoji and it shows up here. For Slack to work, the board needs to know which Slack account is yours.",
                style = T.body, color = P.secondary, textAlign = TextAlign.Center,
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(buildAnnotatedString {
                    append("1. Open Slack and go to any channel, or a message to ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("@Team Board") }
                    append(".")
                }, style = T.body, color = P.secondary)
                Text("2. Send this:", style = T.body, color = P.secondary)
            }
            when {
                failed -> {
                    Text("Couldn't make a code. The board's database rules may not be published yet. Try again in a minute.",
                        style = T.foot, color = Brand.red, textAlign = TextAlign.Center)
                    OutlinedButton(onClick = { makeCode() }) { Text("Try again") }
                }
                expired -> {
                    Text("That code expired.", style = T.body, color = P.secondary)
                    Button(onClick = { makeCode() }) { Text("New code") }
                }
                code.isNotEmpty() -> {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 54.dp).glass(14.dp).clickable {
                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Slack command", command))
                            M.toast = "Copied. Paste it in Slack and send."
                        }.padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(command, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.Default.ContentCopy, "Copy", Modifier.size(18.dp), tint = P.accent)
                    }
                    TextButton(onClick = {
                        val open = context.packageManager.getLaunchIntentForPackage("com.Slack")
                        runCatching { context.startActivity(open ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://slack.com/app"))) }
                    }) { Text("Open Slack") }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text("Waiting for Slack… This closes by itself.", style = T.foot, color = P.secondary)
                    }
                }
                else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text("Making your code…", style = T.foot, color = P.secondary)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Codes last 15 minutes.", style = T.foot, color = P.secondary)
                if (code.isNotEmpty() && !expired && !failed) TextButton(onClick = { makeCode() }) { Text("New code", style = T.foot) }
            }
            Text("Not in the team Slack? Ask a lead to add you.", style = T.foot, color = P.secondary)
            if (M.profile?.memberType == "parent") TextButton(onClick = { M.slackLinkShown = false; M.slackLinkSkipped = true }) { Text("Skip for now") }
            TextButton(onClick = { M.slackLinkShown = false; M.signOut() }) { Text("Sign out", color = P.secondary) }
        }
    }
}
