# SOR Team Board for Android

**Wrapped is hidden until it's released (1.2.0):** the two owners pick Off, So far or Overall for each season on You › Release Wrapped (`ui/screens/ReleaseWrapped.kt` and `data/WrappedRelease.kt`). It's saved in `settings/wrapped`, which the website and both apps share, so a change reaches everyone without an update. Badges count released seasons only.

**Milestones (2026-12-28):** what the Timeline's goals are made of (a step, in the code) is a milestone: `tasks/{id}.milestone`, or, on older cards, part of a goal with a start and a due date (`AppModel.isMilestone`). Goals and milestones have a project manager instead of an owner (still `assigneeUids`, so Slack and notifications reach them), are kept out of a board's columns, and sit in its first tab, Milestones (`BoardMilestones` in `ui/screens/Timeline.kt`). The website and SOR-iOS follow the same rule; change all three together.

A native Android app (Kotlin, Jetpack Compose) for the FRC 6059 System Overload team board. It reads and writes the same
Firestore database as the website (https://team.systemoverload.org) and the iPhone app, under the same `firestore.rules`.
Every write mirrors the website's document shapes, so the website, the Slack bot and both apps stay in step.

It's a port of the iPhone app (private repo SOR-iOS), screen for screen: Home, Tasks (boards, My Work, task details with
checklist, comments, photos, goals, dependencies, Slack reminders), Create, Meetings (calendar, signups, attendance,
hangar agendas), check-in by QR code or digits, "I'm here", Action Items (with agenda documents and team reminders),
Timeline, Board Room, Analytics, Team approvals, the Gemini helper, push notifications, report and block, a Home Screen
widget, and a demo mode with invented people.

**Distribution: APK download only.** No Play Store. People install `sor-team.apk` directly (Android asks them to allow
installs from their browser or Files app once).

## Layout

- `app/src/main/java/org/systemoverload/team/`
  - `model/`: document types (`Models.kt`) and the ICS reader (`TeamCalendar.kt`, a port of `mod-calendar`)
  - `data/`: `AppModel` (sign-in, live listeners, permissions, every write), `AppModelTeam` (shifts, scores, action items,
    Board Room, analytics), `AppModelDevice` (push, links, check-in, photos, reports, roster), `Helper` (Gemini), `DemoData`
  - `ui/`: theme, shared components, navigation (one back stack per tab), and `screens/`
  - `widget/`: the Glance widget (next meetings, competition countdown)
- `app/google-services.json`: public Firebase client config for `org.systemoverload.team` (not a secret)
- `release.sh`: builds the signed APK into `dist/` on a Mac
- `tools/ci/`: the same on GitHub (see "Release from GitHub")

## Build

Needs JDK 21 and the Android SDK (`platforms;android-37.2`, `build-tools;37.0.0`). With Homebrew:

```sh
brew install --cask android-commandlinetools
sdkmanager --sdk_root=$HOME/Library/Android/sdk "platform-tools" "platforms;android-37.2" "build-tools;37.0.0"
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./release.sh                        # dist/sor-team.apk, signed with the release key
```

Plain builds run against the **live** database. "Look around the demo" on the sign-in screen uses invented data and
never touches it.

## Signing

The release key is **not** in this repo: `~/.sor-android/sor-release.jks` and `~/.sor-android/keystore.properties`
(made 2026-11-25). Back both up somewhere safe. If the key is lost, new APKs can't install over old ones (people would
have to uninstall first), and Google sign-in breaks until the new fingerprint is added in Firebase.

Its fingerprints are registered on the Firebase Android app (Project settings › Your apps › SOR Team (Android)), which is
what lets Google sign-in work:

- SHA-1 `00:11:8A:AA:86:AF:85:66:8E:B9:C3:6A:D5:F3:C4:C8:C4:6C:35:A9`
- SHA-256 `FA:F1:06:99:CB:F8:78:B0:09:14:EC:EA:4A:43:91:27:26:9A:4B:12:D0:FA:EE:0B:4E:CB:65:7E:4B:00:0A:A0`

Debug builds use the same key when it's present, so sign-in works in them too.

## Release from GitHub

`.github/workflows/android.yml` tests and builds every push. On `main`, when `versionName` is a version that isn't
released yet, it also signs the APK and publishes it as the latest GitHub release, which is what the app's own Update
button downloads. So to release: raise `versionName`, rewrite `release-notes.md`, and merge to `main`. No Mac needed.

For a new build of a version that's already out, keep `versionName`, merge, then run the workflow on `main` with **new build** ticked. It becomes
the latest release, `v1.2.1-<version code>`, and installs over the old one. Require an Update compares versions only, so it can't ask people to
move from one build of 1.2.1 to another.

Once, on github.com: Settings › Environments › New environment, named `release`. Limit deployment branches to `main` and
add two environment secrets, copied on the Mac that has the key (never commit them, this repo is public):

- `ANDROID_KEYSTORE`: `base64 -i ~/.sor-android/sor-release.jks | pbcopy`
- `ANDROID_KEY_PROPERTIES`: `pbcopy < ~/.sor-android/keystore.properties`

## How it ties into the rest

- **Sign-in:** Google through Credential Manager (the web client id from `google-services.json`), or "Other sign-in"
  (email and password accounts made in Firebase). New people answer the same questions and wait for a Board member.
- **Push:** the app saves its FCM token to `pushTokens/{token}` with `platform: "android"`. The Slack bot's
  `lib/push.mjs` sends to every token the same way for both platforms. Turned-off kinds live in `users/{uid}.push`.
- **Links:** `team.systemoverload.org/task/…`, `/action/…`, `/signups/…`, `/checkin/…` open in the app once the site
  server serves `/.well-known/assetlinks.json` for `org.systemoverload.team` with the SHA-256 above.
- **Website pages inside the app** (Take Attendance, Team settings) get `SORTeamApp` in the user agent (so the site adds
  `html.in-app`) and `window.sorAppToken` with a fresh Google ID token.
- **Calendar ids** must match the website, the bot and the iPhone app. `CalendarParityTest` checks the Kotlin parser
  against the bot's `lib/calendar.mjs` output for `app/src/test/resources/fixture.ics` (regenerate `fixture.expected`
  with the bot's `parseICS` + `expand` when the parser changes there).

## Design system

`ui/Theme.kt`: an 8-point grid (`Space`), one type scale (`T`), corner radii (`Radius`) and three glass depths (`Glass.Sunken` inside a card, `Base`, and at most one `Raised` per screen). All five tabs open the same way (1.3.0, `ui/Hero.kt`): a full-bleed hero with the page's one headline, all in the same quiet blue light (`Brand.dusk`); Home's is a render of the robot (`ui/RobotHero.kt`; how the picture is made is in the iPhone app's `tools/robot-render`). Gaps are 24 between cards, 32 above a section title and 12 below it, cards in a list 8 apart, 16 inside a card, list rows 56 high, measured to what you see (`Modifier.optical` takes off the empty space a font keeps above and below its letters). Nothing inside a card sits further apart than the cards do. `python3 tools/design-audit.py` lists any gap off the grid and any text off the scale; run it after changing a screen. Use `HeroSurface`, `HeroTop`, `HeroTitle`, `HeroPage` and `StatStrip` rather than a new header on one page. Same as the iPhone app's `Views/Theme.swift` and `Views/Hero.swift`; change both together.

## Rules carried over from the iPhone app

- Native screens don't change when the website does. A website feature change needs the matching change here.
- Nothing animates or blurs behind the page.
- The grant tracker is gone (Business is a normal board).
- Report and block stay: comments, photos, Board channel messages and tasks can be reported; admins handle them in
  You › Reports.
- This repo is public: no emails, names of real people, keys or team data in it. Demo data uses invented people.
