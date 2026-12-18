# PopTube (`v1.0.0`)

PopTube is a native Java Android TV / Google TV YouTube client built to combine the visual polish and fluidity of the official YouTube TV + YouTube Music TV experience with advanced playback, customization, casting, and music features.

## Features

- **YouTube TV Interface:** Collapsible left navigation rail with account switcher, category chips bar, 16:9 video shelves with rounded focus borders, skeleton loading placeholders, voice search, and compact centered keyboard (`ABC` / `123` / symbols).
- **Accounts & Library:** Google OAuth 2.0 TV Device Flow sign-in (with QR code & user code), multi-account profiles + Guest mode, personalized Home, Subscriptions, Watch History, Liked Videos, Watch Later, Playlists, and Comments drawer.
- **YouTube Music TV & Infinite Mixes:** Dedicated `Music` tab with mood chips and square `1:1` covers, automatic `RD` / `RDAMVM` / `RDAO` Radio Mix queue with continuation prefetching, non-repeating Shuffle, Repeat (`Off` / `All` / `One`), Play Next / Queue drawer, true **Song ↔ Video** (`ATV`/`OMV`) synced switching with audio-only fallback, dynamic blurred-art stage, synced Lyrics, OLED Screen-Off audio mode, and Sleep Timer.
- **Advanced Player & Remote Control:** Media3 ExoPlayer adaptive `MergingMediaSource` (up to 4K AV1/VP9/H.264), configurable silent `OK` pause, 4-corner movable Mini Player (PiP), Auto Frame Rate (AFR) display mode matching, Return YouTube Dislike vote stats, SponsorBlock timeline markers & per-category skip actions (all disabled by default), subtitle styling, YouTube Lounge API TV Link casting, Home cleanup filters, and remote key behavior options.
- **Bilingual UI (i18n):** Full English (`values/strings.xml`) and Spanish (`values-es/strings.xml`) localization verified by automated UI/i18n audits.

## Architecture

- `core-model` — Pure Java domain models (`MediaItem`, `PlaybackInfo`, `PlayerSettings`, `AccountProfile`, `SponsorSegment`, `VoteStats`, `LyricLine`, `MixQueueResult`)
- `core-innertube` — YouTube InnerTube (`WEB` / `WEB_REMIX`), Google OAuth Device Flow (`GoogleDeviceAuthClient`), and YouTube Lounge casting (`LoungeCastClient`)
- `core-extractor` — Stream extraction (`NewPipeExtractor` + `ANDROID_VR` client fallback + codec/resolution/audio selection)
- `core-player` — Media3 ExoPlayer controller, `MixQueueManager`, `SponsorBlockClient`, `SponsorBarOverlayView`, and `ReturnYouTubeDislikeClient`
- `core-storage` — Persistent settings, multi-account profiles, watch/search history, and local Liked/Watch Later lists
- `app-tv` — Android TV / Google TV D-Pad UI (`com.nitsutech.poptube`) organized with modular coordinators (`SettingsCoordinator`, `SponsorBlockCoordinator`, `AutoFrameRateCoordinator`, `LoungeCastCoordinator`)

## Build & Verification

```powershell
# Verify UI layouts and English/Spanish string parity
node scripts/test-ui-audit.js

# Run unit tests across all modules
.\gradlew.bat :core-innertube:test :core-extractor:test :core-player:testDebugUnitTest :app-tv:testDebugUnitTest

# Build debug TV APK
.\gradlew.bat :app-tv:assembleDebug
```

## License

MIT
