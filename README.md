# PopTube

PopTube is a native Java Android TV / Google TV YouTube client built to combine the visual polish and fluidity of the official YouTube TV + YouTube Music TV experience with advanced playback, customization, and remote-control power features.

## Features (Milestone Roadmap)

- **Milestone 1 (Current):** YouTube TV-faithful shell (collapsible left navigation rail, category chips, 16:9 shelves, voice & on-screen search), local stream extraction + InnerTube browse/search, Media3 adaptive playback (`MergingMediaSource`), YouTube TV OSD, configurable silent `OK` pause, quality/speed drawer, and in-app corner PiP.
- **Milestone 2:** Google TV OAuth 2.0 Device Flow login, multi-account switcher, subscriptions, history, and playlists.
- **Milestone 3:** Hybrid YouTube Music TV hub, infinite `RD`/`RDAMVM` Mix queues, true Song vs. Video (`ATV`/`OMV`) switching with audio-only fallback, synced lyrics, and sleep timer.
- **Milestone 4:** Configurable per-category SponsorBlock, Return YouTube Dislike, Auto Frame Rate (AFR), YouTube Lounge API casting, advanced subtitle styling, and full remote key remapping.

## Architecture

- `core-model` — Pure Java domain models (`MediaItem`, `StreamFormats`, `ShelfSection`, `PlayerSettings`, `PlaybackQuality`)
- `core-innertube` — YouTube InnerTube (`WEB` / `TVHTML5` / `WEB_REMIX`) JSON client & shelf parsers
- `core-extractor` — Stream extraction and signature/n-param deciphering powered by `NewPipeExtractor` + OkHttp
- `core-player` — Media3 ExoPlayer controller, adaptive `MergingMediaSource` builder, quality/speed selection, and PiP state
- `core-storage` — Persistent settings, watch history, and search history storage
- `app-tv` — Android TV / Google TV D-Pad UI (`com.nitsutech.poptube`)

## Build & Run

```powershell
# Compile debug APK
.\gradlew.bat :app-tv:assembleDebug

# Run JVM unit tests
.\gradlew.bat :core-model:test :core-innertube:test :core-extractor:test
```

## License

MIT
