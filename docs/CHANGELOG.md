# Changelog

## 2026-12-28 — Pure-Kotlin Video-to-MP3 Converter, Share Sheet Integration & WhatsApp Business Sub-Option

### Summary
Replaced the top-level **WA Business** tab with a **pure-Kotlin MP4/video-to-MP3 converter** (`MP3` tab), moved WhatsApp Business to an optional toggle under WhatsApp in Settings, and wired both inbound and outbound Android Share Sheet integration.

### Files Added
- `app/src/main/java/com/stat_resharer/audio/Mp3Models.kt`: Bitrate presets (`128 / 192 / 320 kbps`), `ConvertedMp3Item`, `ConversionJobState`, and `NoAudioTrackException`.
- `app/src/main/java/com/stat_resharer/audio/Mp3Tables.kt`: ISO/IEC 11172-3 MPEG-1 Layer III polyphase, MDCT, scalefactor band, and Huffman lookup tables.
- `app/src/main/java/com/stat_resharer/audio/Mp3Encoder.kt`: Pure-Kotlin MPEG-1 Layer III CBR encoder (no native libraries or external dependencies).
- `app/src/main/java/com/stat_resharer/audio/VideoToMp3Converter.kt`: `MediaExtractor` + `MediaCodec` PCM decoder feeding `Mp3Encoder` with progress and cancellation support.
- `app/src/main/java/com/stat_resharer/audio/Mp3Repository.kt`: Saves converted `.mp3` files to public `Music/StatResharer` via `MediaStore.Audio.Media` (API 29+) or public `Music/StatResharer` directory (API < 29) and lists/deletes them.
- `app/src/main/java/com/stat_resharer/ui/components/Mp3ConverterScreen.kt`: MP3 tab UI with quality selector chips, conversion progress card, inline `MediaPlayer` playback, share, and delete actions.
- `app/src/test/java/com/stat_resharer/audio/Mp3EncoderTest.kt`: Unit test verifying MPEG-1 Layer III frame sync and encoding output.

### Files Modified
- `app/src/main/java/com/stat_resharer/data/StatusModels.kt`: Replaced `MediaSource.WHATSAPP_BUSINESS` with `MediaSource.MP3_CONVERTER`.
- `app/src/main/java/com/stat_resharer/data/SourcePreferences.kt`: Added `includeWhatsAppBusiness` (default `false`), `mp3BitrateKbps` (default `192`), and WA Business SAF tree URI helpers.
- `app/src/main/java/com/stat_resharer/data/StatusRepository.kt`: Merged WhatsApp Business statuses into `MediaSource.WHATSAPP` when `includeWhatsAppBusiness` is enabled.
- `app/src/main/java/com/stat_resharer/share/ShareHelper.kt`: Added `shareAudio` (`audio/mpeg`) with `FileProvider` fallback for outbound sharing to external apps.
- `app/src/main/java/com/stat_resharer/ui/components/AppIcons.kt`: Added `AppIcons.Mp3`.
- `app/src/main/java/com/stat_resharer/ui/StatusViewModel.kt`: Added MP3 conversion queue, cancellation, bitrate selection, deletion, WA Business sub-option state, and inbound video choice state (`Convert to MP3` vs `Reshare Video`).
- `app/src/main/java/com/stat_resharer/ui/MainScreen.kt`: Added bottom-right `FloatingActionButton` on the `MP3` tab, `Mp3ConverterContent`, multi-select `MP3` action, and inbound shared video action dialog.
- `app/src/main/java/com/stat_resharer/ui/FullScreenViewer.kt`: Added inline `MP3` convert button for videos.
- `app/src/main/java/com/stat_resharer/ui/SettingsScreen.kt`: Replaced the top-level WA Business source row with a nested "Include WhatsApp Business" toggle and folder picker under WhatsApp.

### Follow-Up Fixes (Audit Remediation)
- `app/src/main/java/com/stat_resharer/audio/Mp3Repository.kt`: Replaced always-on timestamp suffix with collision-only naming (`song.mp3`, then `song (1).mp3` if already present in `Music/StatResharer`).
- `app/src/main/AndroidManifest.xml`, `StatusViewModel.kt`, `MainScreen.kt`: Added `READ_MEDIA_AUDIO`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, and `POST_NOTIFICATIONS`, plus an optional "Allow" audio access banner on the MP3 tab for listing pre-existing MP3s across reinstalls.
- `app/src/main/java/com/stat_resharer/audio/Mp3PlaybackService.kt` & `Mp3ConverterScreen.kt`: Added a foreground media playback service with notification Play/Pause/Stop controls so MP3 playback continues in the background.

### Refactor, Permissions & Unit Tests
- Split `MainScreen.kt` (1,161 → ~708 lines) by extracting `ui/components/MainMediaComponents.kt` and `ui/components/OnboardingComponents.kt`.
- Extracted `MainUiState` and `classifyInboundTypes` into `ui/MainUiState.kt`.
- Extracted pure `Mp3Repository.resolveUniqueFileName` for collision-only naming unit tests.
- Added runtime `POST_NOTIFICATIONS` request (Android 13+) when starting MP3 playback and legacy `WRITE_EXTERNAL_STORAGE` check (Android 7–9) before converting videos from the MP3 tab.
- Added unit tests: `Mp3RepositoryTest.kt` and `InboundShareRoutingTest.kt`.

### Breakage Audit Fix
- `app/src/main/java/com/stat_resharer/audio/Mp3PlaybackService.kt`: Called `startForegroundWithNotification` immediately on `ACTION_PLAY` and switched `MediaPlayer.prepare()` to `prepareAsync()` to prevent Android 8+ `ForegroundServiceDidNotStartInTimeException` and main-thread ANRs; guarded `Mp3PlaybackService.stop(context)` when inactive.

## 2026-12-31 — Rename to Resharer, Inbound Share "Save" Sheet, and Middle "Reshare" Queue Tab

### Full Rename (`com.stat_resharer` → `com.resharer`)
- Moved package directories from `com/stat_resharer` to `com/resharer` across `main`, `aidl`, `test`, and `androidTest`.
- Updated `settings.gradle.kts` (`rootProject.name = "Resharer"`), `app/build.gradle.kts` (`namespace` & `applicationId = "com.resharer"`), `app/proguard-rules.pro`, `strings.xml` (`app_name = Resharer`), `themes.xml` (`Theme.Resharer`), `Theme.kt` (`ResharerTheme`), `Mp3PlaybackService.kt` intent actions, `SourcePreferences.kt` (`PREFS_NAME = "resharer_prefs"`, `DEFAULT_GALLERY_SUBFOLDER = "Resharer"`), `Mp3Repository.kt` (`OUTPUT_SUBFOLDER = "Resharer"`), UI copy, `ExampleInstrumentedTest.kt`, and `build_android.ps1`.
- **Reasoning**: Aligns the codebase, app bundle, UI copy, and default output folders under the **Resharer** brand.

### Inbound Android Share Sheet (`*/*` + `InboundShareSheet`)
- `app/src/main/AndroidManifest.xml`: Expanded `ACTION_SEND` and `ACTION_SEND_MULTIPLE` intent filters to `*/*` so general files can be shared in alongside photos and videos.
- `app/src/main/java/com/resharer/ui/components/InboundShareSheet.kt`: New Material 3 `ModalBottomSheet` replacing the video-only `AlertDialog`, offering **Save** (all items, switches to `Saved` tab), **Reshare** (adds items to the Reshare queue and opens the `Reshare` tab), and **Convert to MP3** (when any video is in the batch).
- `app/src/main/java/com/resharer/ui/MainUiState.kt` & `StatusViewModel.kt`: Updated `InboundShareAction` to `NONE` / `SHOW_ACTION_SHEET`, renamed `inboundVideoChoiceItems` to `inboundChoiceItems`, and wired `chooseInboundSave()`, `chooseInboundReshare()`, and `chooseInboundConvertToMp3()`.

### Center "Reshare" Navbar Tab (Queue & Multi-Share Hub)
- `app/src/main/java/com/resharer/data/StatusModels.kt`: Inserted `MediaSource.RESHARE` in the middle (`WhatsApp | MP3 | Reshare | Telegram | Saved`).
- `app/src/main/java/com/resharer/data/ReshareModels.kt` & `ReshareQueueStore.kt`: Added queue/history models, pure reordering/dedup/history-cap helpers, and `SharedPreferences` JSON persistence (capped at 20 history items, zero new dependencies).
- `app/src/main/java/com/resharer/share/ShareHelper.kt`: Added optional `caption` (`Intent.EXTRA_TEXT`) to `shareSingle`/`shareMultiple` and `analyzeMultiShareCompatibility()` for smart batch vs. guided 1-by-1 sharing (e.g., Instagram Stories, Snapchat, mixed media).
- `app/src/main/java/com/resharer/ui/components/ReshareQueueScreen.kt`: New modular screen with drag-to-reorder grip handle (`AppIcons.DragHandle`), accessible up/down reorder controls, preview tap, optional caption, target app bar, guided step-by-step dialog, **Save All**, **Convert Videos to MP3**, and **Recent Reshares** history.
- `app/src/main/java/com/resharer/ui/components/MainMediaComponents.kt`, `AppIcons.kt`, `MainScreen.kt`: Added `AppIcons.Reshare`, multi-select `Queue` action chip, `BadgedBox` count badge on the center `Reshare` navbar item, and compatibility prompt dialog.
- `app/src/main/java/com/resharer/data/StatusRepository.kt`: Guarded `loadItems(MediaSource.RESHARE)` to return `emptyList()`.

### Tests
- Updated `app/src/test/java/com/resharer/ui/InboundShareRoutingTest.kt`.
- Added `app/src/test/java/com/resharer/data/ReshareQueueLogicTest.kt`.

## 2027-01-02 — Ported Local MP3 Fixes onto `Resharer` (`9ed106f`) & Post-Change Audit
- Pulled `origin/main` commit `9ed106f` (*Rename to Resharer, add inbound Save sheet & center Reshare queue tab*).
- Ported all local work cleanly onto the `com.resharer` package structure:
  - `gradle.properties`: Removed hardcoded `org.gradle.java.home` pointing to missing Android Studio JBR so Gradle uses system `JAVA_HOME` (JDK 21).
  - `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/java/com/resharer/audio/Mp3Encoder.kt`, `VideoToMp3Converter.kt`: Replaced hand-rolled MP3 encoder with `de.sciss:jump3r:1.0.5` (LAME 3.98.4, zero NDK/`.so`) and removed obsolete `Mp3Tables.kt`.
  - `app/src/main/java/com/resharer/audio/Id3TagEditor.kt`, `Mp3Repository.kt`, `ui/components/Mp3EditTagDialog.kt`, `ui/components/Mp3ConverterScreen.kt`, `ui/MainUiState.kt`, `ui/StatusViewModel.kt`, `ui/MainScreen.kt`, `test/.../Id3TagEditorTest.kt`: Ported bundled MP3 rename + ID3v2.3 tag/cover art editor with MediaStore `TITLE`/`ARTIST`/`ALBUM` sync.
  - `app/src/main/java/com/resharer/ui/MainScreen.kt`: Ported native Android `PickMultipleVisualMedia(VideoOnly)` picker for the MP3 tab FAB.
- Post-change audit:
  - `git grep -n -E "stat_resharer|Stat Resharer|Mp3Tables" -- app/ gradle/ build.gradle.kts settings.gradle.kts build_android.ps1` → `NO_STRAY_REFS`.
  - `.\gradlew.bat testDebugUnitTest --console=plain` → `BUILD SUCCESSFUL in 1m 38s`.

### WhatsApp Full Media Browser (Top Chip Bar)
- Added `WhatsAppFolder` (`Statuses`, `Docs`, `Images`, `Video`, `Audio`, `Voice Notes`) in `app/src/main/java/com/resharer/data/StatusModels.kt` and `isEphemeral` flag on `StatusItem` / `StatusMediaUtils.computeExpiry` so 24h expiry badges only appear on Statuses.
- Updated `MediaSource.WHATSAPP.safRelativePath` and `SourcePreferences.WA_BUSINESS_SAF_PATH` to target the parent `Media` directory (keeping backwards compatibility for existing `.Statuses`-only grants).
- Added `hasWhatsAppMediaFolderAccess()` and `loadWhatsAppFolderItems(folder)` in `app/src/main/java/com/resharer/data/StatusRepository.kt`, skipping `Sent/` and `Private/` subfolders and scanning `Voice Notes` recursively.
- Added in-memory `activeWhatsAppFolder` (defaults to `STATUSES` on cold start/restart, remembers last chip across tab switches) in `MainUiState.kt` / `StatusViewModel.kt`.
- Added modular `app/src/main/java/com/resharer/ui/components/WhatsAppFolderBar.kt` and wired it into `MainScreen.kt` (showing `FileListRow` for Docs/Audio/Voice Notes and grid/viewer for Statuses/Images/Video).
