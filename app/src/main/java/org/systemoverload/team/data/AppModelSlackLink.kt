package org.systemoverload.team.data

import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

/**
 * Link your Slack (the website's openSlackLink): meeting signups happen in Slack, so the bot has to know whose Slack
 * account is whose. The bot links everyone whose Slack email is their board email by itself and sets
 * users/{uid}.slackId (slack-bot lib/slack-link.mjs). Anyone still without one is held on this screen once they're
 * approved: the app makes a one-time code (slackLinkCodes/{CODE}, 15 minutes), they send `/tasks link CODE` in Slack,
 * and the screen closes by itself when the bot sets slackId. Everyone links, parents too (no skipping, 2026-12-06). An admin can set
 * settings/slackLink { required: false } on the website and nobody is held.
 */
const val SLACK_LINK_CODE_MS = 15 * 60 * 1000L
private const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // no 0/O or 1/I
private val random = SecureRandom()

val AppModel.needsSlackLink: Boolean
    get() {
        val p = profile ?: return false
        if (demo || phase != AppModel.Phase.Ready || "settings" !in loaded || p.onboardedAt <= 0.0 || slackLinkSkipped) return false
        if (settings["slackLink"]?.get("required") == false) return false
        return p.slackId.isEmpty()
    }

fun newSlackLinkCode(): String = (1..8).map { CODE_CHARS[random.nextInt(CODE_CHARS.length)] }.joinToString("")

/** Saves the code for the bot to find. The rules want whole-number milliseconds and at most 16 minutes out. */
suspend fun AppModel.saveSlackLinkCode(code: String, at: Long) {
    db.document("slackLinkCodes/$code").set(mapOf("uid" to uid, "createdAt" to at, "exp" to at + SLACK_LINK_CODE_MS)).await()
}
