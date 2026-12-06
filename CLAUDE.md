# Solo Forge — Project Context

A **local-first Android fitness app**. No backend, no auth, no analytics, no cloud telemetry. The only outbound network calls are AI food analysis via the user's own OpenRouter API key (switchable off entirely in Settings) and, only if the user opts in, a barcode lookup on Open Food Facts.

## Features

1. **Intermittent fasting timer** — modes: 12:12, 14:10, 16:8, 18:6, 20:4, 36h, plus a custom target of 1 h–7 days (stored on the session row as `targetSeconds`; a custom fast of 24 h or more has no eating window). The timer keeps running past the target until the user ends it. A Mon–Sun strip shows hours fasted per day, and the streak counts every calendar day a completed or running fast reached into. Smart context-aware reminders (no time-of-day spam):
   - "Almost there" encouragement 1h before fast ends
   - "Eating window closing" 1h before window ends, scheduled when a completed fast ends
   - Cancellation is automatic when the user takes the opposite action
2. **AI calorie counter** — user supplies their OpenRouter key, then either snaps a photo (with optional comment) or types a description ("100 g watermelon"); gets structured macros back, edits if needed, saves locally. Settings offers four tested model configurations plus a custom model id, each labelled with figures from this project's own eval; the default needs no decision from the user. Non-AI paths: manual entry, one-tap meal presets ("Quick add"), and an opt-in barcode scan (ZXing on the CameraX frames, two matching frames required) that prefills the manual sheet with Open Food Facts per-100 g values; the user then scales to the grams eaten. The `ai_features_enabled` setting (default on) hides every AI entry point.
3. **Weight tracking** — manual entries, line chart with goal-weight line, BMI with healthy range (only once a height is set), edit/delete, weekly weigh-in reminder. Food and weight entries have editable date/time (backdating allowed, future dates blocked).
4. **Workout timer** — simple, interval, and exercise/rest timers with local workout logging and dashboard calorie bonus. Active phase, pause state, and accumulated exercise/rest time persist in Room across process or service death.
5. **Body profile + goal calculator** — optional onboarding page after the trust intro, also in Settings → Body profile: height, sex (incl. "prefer not to say" = formula midpoint), birth year, activity, goal weight, pace. Every field is optional and the UI must say so; skipped fields fall back to defaults in `GoalCalculator` (Mifflin–St Jeor, calorie floor, no deficit under 18). Stored in DataStore (`BodyProfile`), backed up with settings.
6. **Home dashboard** — at-a-glance tiles for fasting, today's nutrition vs. goals, weight, workout time, and streak.
7. **FOSS/privacy branding** — first-run intro and Settings/About emphasize GPL-3.0, no backend, no accounts, no analytics, and local-first data ownership without adding persistent dashboard clutter.

## Tech stack

- **Kotlin** + **Jetpack Compose** + **Material 3** (dynamic color)
- **Min SDK 26**, **compile SDK 36**, **target SDK 36**
- **Hilt** for DI; **Room** for SQLite; **DataStore** for prefs; **EncryptedSharedPreferences** for the API key
- **WorkManager** for one-shot reminder workers (including a self-rescheduling weekly weigh-in); **foreground services** for active-fast and active-workout notifications, whose elapsed times are rendered by the system notification chronometer (never by an in-process ticker — see the conventions below)
- **CameraX** for capture; **Ktor + kotlinx.serialization** for OpenRouter; **Coil** for image rendering
- Charts are hand-rolled Compose (`WeightChart`) — no chart library.
- **AGP 9.3.1**, **Gradle 9.5**, **Kotlin 2.3.21** with AGP built-in Kotlin, **KSP 2.3.10** (not kapt)

## Project layout

```
app/src/main/java/com/kbul/spicycrab/
├── MainActivity.kt                 // Single activity, hosts AppNav
├── SpicyCrabApp.kt                 // @HiltAndroidApp, creates notification channels
├── ui/
│   ├── theme/                      // Material 3 theme (Color, Type, Theme.kt)
│   ├── nav/AppNav.kt               // Bottom nav: Home, Fast, Food, Weight, Workout, Settings (tab visibility toggles in Settings)
│   ├── onboarding/                 // First-run intro
│   ├── home/                       // Dashboard tiles + month calendar with per-day summaries
│   ├── fasting/                    // FastingScreen + ProgressRing + ViewModel
│   ├── food/                       // List ↔ Capture ↔ Analyze (photo or text); manual/edit sheets, presets
│   ├── weight/                     // Log/edit sheet, custom chart, range chips
│   ├── workout/                    // Timer modes + logging
│   ├── settings/                   // SettingsScreen + ViewModel
│   └── common/                     // Shared composables (DateTimeField)
├── data/
│   ├── db/                         // Room AppDatabase, entities, DAOs, Migrations
│   ├── prefs/SettingsRepo.kt       // DataStore: goals, export URI, units, AI toggle, tab visibility…
│   ├── prefs/SecureKeyStore.kt     // EncryptedSharedPreferences for API key
│   └── backup/BackupManager.kt     // Versioned JSON backup: export/import (merge or replace) + auto-backup
├── domain/
│   ├── fasting/                    // FastingMode, FastingRepository, StreakCalculator
│   ├── nutrition/                  // FoodRepository (analysis chain), NutritionEstimate, ImageUtils
│   ├── weight/                     // WeightRepository (kg/lb conversion)
│   └── workout/                    // WorkoutRepository, modes, state holder
├── notifications/                  // Channels, fasting/workout foreground services, ReminderScheduler, reminder + weigh-in workers
├── network/
│   ├── OpenRouterClient.kt         // One chat-completions call; image part optional (text-only mode)
│   ├── OpenRouterDtos.kt
│   └── VisionPrompts.kt            // System prompt + JSON schema (covers photo and text)
└── di/DatabaseModule.kt            // Hilt module for Room
```

## Conventions

- **Room migrations are mandatory.** `fallbackToDestructiveMigration()` is gone. To make a schema change:
  1. Edit the `@Entity`.
  2. Bump `version` in `AppDatabase.kt`.
  3. Add a `Migration(oldVersion, newVersion)` to `Migrations.kt` and append it to `ALL_MIGRATIONS`.
  4. Build once — KSP exports the new schema to `app/schemas/<n>.json` (commit it).
  5. Add a `MigrationTestHelper` test under `app/src/androidTest/...` that walks data through the new migration.
  6. **Notes**: SQLite ALTER TABLE ADD COLUMN with `NOT NULL DEFAULT x` produces a column with a recorded default that Room's schema check rejects unless the entity declares the same default. Use the rename-recreate-copy-drop pattern instead (see `MIGRATION_2_3` for a reference).
- **Single-activity** Compose architecture with bottom nav. Sub-flows (Capture → Analyze) live in a sealed `UiMode` inside the feature ViewModel, **not** as nav routes.
- **ViewModels** use `StateFlow` (not LiveData), exposed as `stateIn(viewModelScope, WhileSubscribed(5_000), initial)`.
- **DI**: every repository / DAO / network client is `@Singleton` and constructor-injected via Hilt.
- **Source of truth for active fasts and workouts = their rows in Room.** UI ticks from persisted timestamps, and `MainActivity` reconciles their foreground services on start so force-stop plus relaunch restores live notifications.
- **At most one fast may be active.** All fast mutations are serialized and reject future timestamps or restoring a historical fast while another is active; backup merge and replace enforce the same invariant.
- **Source of truth for the active workout = the row in Room**, including current phase, phase start, and accumulated exercise/rest seconds. `WorkoutStateHolder` is only the live in-process mirror.
- **AI off is a hard privacy boundary.** Disabling it closes and cancels active analysis flows, deletes owned capture-cache files, and the repository checks the setting before every OpenRouter request.
- **Nothing in this app may keep time with a `delay()` loop.** A foreground service keeps the
  process alive, not the CPU awake, so an in-process ticker silently stops in Doze — that was
  issue #13, where the fasting notification froze at the last moment the app was on screen.
  Ongoing timers use `setUsesChronometer` and let SystemUI render them; a boot receiver restores
  the services after a reboot. The one exception is interval workout beeps, which need audio at an
  exact instant and therefore hold a `PARTIAL_WAKE_LOCK` — only while an interval is actually
  running, released on pause/stop/destroy, and capped with a timeout.
- **Foreground services are always started through `tryStartForegroundService` / `tryStartForeground`**
  (`notifications/ServiceStart.kt`). Android 12+ rejects background service starts, and the app can
  reach the background between the request and the service running; losing the notification is
  recoverable (`MainActivity.onStart` reconciles), crashing mid-backup-import is not.
- **Notification permission is requested centrally after onboarding.** Feature screens must not own their own notification-permission prompt.
- **Reminders** are *state-driven*, not time-of-day-driven. Settings changes resynchronize scheduled work, and workers re-check current Room/settings state before notifying or rescheduling.
- **Backup** is one versioned JSON file (`BackupFile`, kotlinx.serialization) holding all Room tables + settings, never the API key or saved food photos. Imported photo paths are cleared; deleting a food entry deletes its owned photo. Manual export/import lives in Settings; import offers **merge** (union deduped on natural keys — timestamps, preset name, journal date; local wins on conflict, journal concatenates, one active fast survives; importing the same file twice is a no-op) or **replace**. When an auto-backup folder is set (`ACTION_OPEN_DOCUMENT_TREE`, persisted URI permission), `BackupManager` stages and rotates `SoloForge-backup.json` on every data change so an interrupted write cannot destroy the last good copy; writes are debounced and report the latest success/failure in Settings — that folder synced to Drive/Dropbox is the continuous off-device backup. CSV export was removed in 0.3.0.
- **Health Connect initial import anchors a change token before reading history**, then consumes changes from that token so records changed during the initial read cannot be missed.
- **Android system backup is disabled** (`allowBackup=false`). Device migration should use explicit export/import flows, not silent Android cloud backup.
- **API key** is the only secret; it's in EncryptedSharedPreferences and excluded from auto-backup (`backup_rules.xml` / `data_extraction_rules.xml`).
- **All user-visible strings live in `res/values/strings.xml`** (`screen_element` naming, e.g. `fasting_start`). Compose uses `stringResource`/`pluralStringResource`; services, workers, and repositories use `context.getString`. Shipped locales: en, de, es, fr, pt-rBR, ru, tr, zh-Hans, zh-Hant (Chinese uses script-qualified folders, `values-b+zh+Hans`/`values-b+zh+Hant`, so Hong Kong, Macau and Singapore resolve to the right script; `locales_config.xml` + `localeFilters` in `app/build.gradle.kts` must list the same set). OpenRouter prompts (`VisionPrompts.kt`) stay English — they're model input, not UI.
- **Every new string ships translated into all eight locales in the same commit.** There is no translation platform: Weblate was never set up and is parked until there's demand for more languages, so translations are machine-produced and reviewed by eye. Product names (e.g. "Health Connect") stay untranslated. This is enforced, not remembered — lint's `MissingTranslation` is an error and CI runs `lintDebug`, so a half-translated string set fails the build. Don't downgrade that rule to get a build through; add the translations.
- **Analysis errors are shown raw, on purpose.** A parse or HTTP failure surfaces the real
  exception text ("trailing comma before the end of JSON object at path $.items[1].fiber_g"),
  not a friendly paraphrase. There is no crash reporter and no telemetry by design, so a user's
  bug report is the only diagnostic channel there is — a polished message would delete the only
  evidence. Do not wrap these in a generic string.
- **No comments unless the *why* is non-obvious.** Prefer well-named functions to docstrings.
- **No barebones fallbacks or "in case X fails" code paths** unless the failure is at a real boundary (network, file I/O, missing key).

## Food analysis models

The user picks one of four **tested configurations** in Settings, or supplies their own model id.
A configuration is a pair — the model that answers, and the model the explicit retry button
escalates to — because escalation is a property of the row, not a global constant:

```
fast (default)  google/gemini-3.1-flash-lite    -> retry: gemini-3.1-pro-preview
balanced        google/gemini-3.7-flash         -> retry: gemini-3.1-pro-preview
open            deepseek/deepseek-v4.1-flash    -> no retry (nothing open-weight measures better)
accurate        google/gemini-3.1-pro-preview   -> no retry (it is the ceiling)
custom          <user-supplied id>              -> no retry, no measured labels
                (+ optional endpoint: any OpenAI-compatible base URL, e.g. a local Ollama;
                 blank = OpenRouter; the API key becomes optional)
```

**There is still no automatic escalation.** One request per analysis; a second model is reached
only by an explicit user tap, and the button is hidden entirely for rows with no escalation
target rather than offering a sideways move. Stored preferences use stable tokens
(`fast`/`balanced`/`open`/`accurate`/`custom`), never raw model ids, so swapping a model does not
invalidate saved settings or older backups.

**Every label in Settings comes from this project's own eval.** Wait, answer-without-asking rate,
calorie error and cost are 44-case measurements in `FoodAnalysisModels` — one place, so a
release-time re-eval updates them once. The custom row shows a warning where the others show
numbers: the app never prints an accuracy figure it did not measure.

**`temperature` must always be sent.** `ChatRequest.temperature` is deliberately non-defaulted:
`encodeDefaults` is false, so a default meant the field was silently dropped and every provider
ran at its own — measured at 6.5 pp worse calorie error than the 0.2 the eval assumes. A golden
test asserts it is in the encoded body.

**Routing never reads model prose.** The response carries `items[]`, enumerated
`uncertainty_reasons` (`image_quality`, `identity_ambiguous`, `portion_unknown`,
`preparation_unknown`, `hidden_ingredients`), and a `recommended_action`. `AnalysisPolicy`
turns those into `accept` / `ask_user` / `retry_image` — plus its own coherence checks, since a
response whose items don't sum to the meal, or whose calories contradict its macros, is treated
as uncertain no matter what it claims. Each reason maps to a specific hint; when the reason is
`portion_unknown` or `hidden_ingredients` the UI says outright that a stronger model can't see
what the photo doesn't show.

Before changing any model id, prompt, temperature, image preprocessing, or schema, run
`tools/food_eval/` (see its README) — it replays the app's exact request against a local case
set, and **every offered row plus every escalation must be re-run**, not just the default.
`AnalysisPolicy.closeEnough` and the script's copy of it must be changed together. Two findings
worth knowing before trusting a number from it: the 5-photo screen is a latency/schema gate only
(its truthed cases measure portion mass and are biased in opposite directions), and
`retry_image` rests on a single borderline photo — the shipped default raises `image_quality` on
it about 1 time in 9.

## Build & run

- **From Android Studio**: open `C:\Users\kiril\mobile`, sync Gradle, run `app` on an emulator (AVD `Pixel_7_Pro`, API 34+).
- **From CLI**: set `JAVA_HOME` first — the system JVM is 8 and Gradle needs 17+:
  `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug`
- SDK tools (adb, apksigner, aapt2) live under `%LOCALAPPDATA%\Android\Sdk`.

## License

Solo Forge is licensed under the **GNU General Public License v3.0**. The full license text is in `LICENSE`. Keep the GPL/local-first/no-analytics trust message visible in first-run onboarding and Settings/About, but avoid overcrowding core task screens.

## Release process

Three distribution channels with different signing keys (builds are not cross-installable):

1. **Translations**: nothing to do at release time — strings are translated as they're added
   (see the strings convention above), so `main` is always release-ready on that front.
2. **Version bump**: `versionCode` + `versionName` in `app/build.gradle.kts`, and add
   `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (plain prose, ~1 short paragraph).
3. **Commit + tag** `vX.Y.Z` and push. **The tag push IS the F-Droid release** — fdroiddata uses
   `UpdateCheckMode: Tags` + `AutoUpdateMode: Version`; their bot picks it up and publishes in ~2–7 days.
4. **GitHub release**: `gh release create vX.Y.Z` with notes and a **debug-signed APK** named
   `SoloForge-X.Y.Z-debug.apk`. GitHub releases have always been debug-key-signed; switching keys would
   break in-place updates (and lose local data) for existing GitHub users, so keep the debug key.
5. **Google Play**: live at https://play.google.com/store/apps/details?id=com.kbul.spicycrab.
   Separate track, signed AAB via the upload key (`.\gradlew.bat bundleRelease`,
   reads `keystore.properties` at repo root, gitignored). Never upload a new AAB while a Play review
   is pending. Publish with `python tools/play_release.py` (`--dry-run` first) rather than the
   Console UI — it uploads the AAB, sets the release notes from `changelogs/<versionCode>.txt`, and
   starts a full rollout via the Play Developer API. Needs `GOOGLE_PLAY_SERVICE_ACCOUNT` pointing at
   a service-account JSON with "Release manager"; keep that file out of the repo, like the keystore.
   Store listings come from `fastlane/metadata/android/<locale>/` too: `--listings` publishes every
   locale's title and descriptions, so run it whenever that text changes. Hand-edited, the Play
   en-US listing went stale — it still advertised CSV export in 0.7.2.
   Policy declarations and App content forms still have to be done in the Console by hand.

### Website

The project site is **https://soloforge.dimitroff.work** — a two-page static site (landing + privacy
policy) in a separate repo, `kirilan/soloforge-site` (local checkout: `C:\Users\kiril\soloforge-site`),
auto-deployed by Cloudflare Pages on push to `main`. The landing page mirrors the fastlane store
listing (copy, screenshots, badges), so when a release changes features, screenshots, or the store
description, update the site too. Website edits happen in that repo, never in this one.

**`https://soloforge.dimitroff.work/privacy` is the one and only privacy policy.** It is the URL
registered in Play Console, so anything it claims is what Google reviews against — keep it in sync
with the privacy guarantees below, and with Health Connect and any other data the app touches.
`PRIVACY.md` in this repo is only a pointer to it; do not grow it back into a second copy. Play
rejected the 0.4.0 update on 25 Jul 2026 because the then-registered policy (`PRIVACY.md`) had gone
stale — no data-deletion section, no Health Connect, and still documenting the CSV export removed in
0.3.0. A policy must state how users delete their data, explicitly, using that word, even when the
answer is "there is no request process because nothing is held".

### F-Droid metadata

F-Droid listing content is pulled from `fastlane/metadata/android/en-US/`. The OpenRouter food feature is disclosed as `NonFreeNet` per-build in the repo's `.fdroid.yml`, but the official fdroiddata recipe deliberately has **no** `AntiFeatures:` — the F-Droid reviewer removed it during inclusion review (fdroiddata MR !38080, "Remove the AF") because the feature is off by default, opt-in, and needs the user's own key. Do not re-add it to fdroiddata.

## Privacy guarantees (don't break these)

- **Only outbound host:** `openrouter.ai` — or, if the user picks the custom model and types an endpoint, that OpenAI-compatible server instead (https, or http only for localhost/private-network addresses; `AnalysisEndpoint` enforces it, since `network_security_config.xml` has to allow cleartext app-wide). Attribution headers and `json_object` mode go to OpenRouter only. Only when the user explicitly analyzes a food photo or text description. With the AI toggle off, zero network calls, whatever the endpoint. Verify with `adb shell` + a network monitor before any release.
- **Second host, opt-in only:** `world.openfoodfacts.org`, behind `barcode_lookup_enabled` (default **off**, independent of the AI toggle). Only the barcode digits are sent, with a `SoloForge/<version>` User-Agent and no contact details; `FoodRepository` re-checks the setting before every request. With it off, zero requests.
- No analytics SDKs. No crash reporters. No Firebase. No Google Play Services dependency.
- No `READ_CONTACTS`, no `READ_LOGS`, no broad media permissions.
- `INTERNET` is declared because Ktor needs it; nothing else should use it.

## Useful pointers

- The active fast persists across process death — verify by force-stopping the app mid-fast.
- To shorten reminder delays for testing, edit the constants in `ReminderScheduler.kt` (use minutes instead of hours), then revert.
