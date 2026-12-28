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
