---v2.2.0
# SONARA 2.2.0

Sonara Sound Enhancer, four visualizer styles, and audio-effect settings that survive every cold start

## Highlights
- New **Sonara Sound Enhancer** processed natively in Rust (`sonara-core`): low-shelf **Bass** (110 Hz, up to +12 dB), high-shelf **Clarity** (5.2 kHz, up to +12 dB), mid/side **Stereo Width** (0–150%), **Balance** (L/C/R), and a feed-forward **Loudness Compressor** for night listening — with a bit-exact Kotlin fallback when the native library is unavailable
- Six one-tap enhancer presets — **Flat, Bass Boost, Vocal Clarity, Live Stage, Night Mode, Wide Stereo** — plus per-slider fine tuning in a new Sound Enhancer card on the Equalizer screen
- The enhancer sits after EQ and Reverb in the ExoPlayer audio chain, so boosts are compressed and clamped cleanly without wrap-around
- **Four Audio Visualizer styles** in Appearance → **Visualizer style**: **Bars**, **Mirror** (low frequencies in the center), **Wave** (smooth oscilloscope line), and **Pulse** (concentric bass/mid/treble rings)
- Fixed **Reverb persistence across cold starts**: the Reverb engine now hydrates from DataStore as soon as `MusicService` starts instead of waiting for the Equalizer screen to be opened
- Reverb changes are now persisted as a single atomic snapshot (enabled state, preset, and all six sliders), preventing a custom tweak made after picking a preset from being mixed with stale values from another preset
- Sound Enhancer state is likewise persisted atomically and restored before the first frame of playback

---v2.1.1
# SONARA 2.1.1

Liquid Glass backdrop fix for Now Playing menus and dialogs, smoother Equalizer transition, and modernized bilingual documentation

## Highlights
- Fixed a Liquid Glass backdrop bleed issue where opening the Now Playing three-dot menu (`PlayerMenu`), Speed/Pitch dialog (`RegaPlaybackSpeedDialog`), and player-launched sheets or dialogs showed the hidden Home screen behind Now Playing
- Hoisted `playerBackdropState` between `MainActivity` and `BottomSheetPlayer` and latched the active modal backdrop during dismiss animations so player modals refract the active Now Playing backdrop cleanly
- Added immediate soft player collapse when navigating to Equalizer from `PlayerMenu`
- Updated `README.md` with animated Liquid Glass SVG headers and Indonesian-first bilingual documentation (`README.md` and `README.en.md`)

---v2.1.0
# SONARA 2.1.0

Zero-copy Rust audio DSP, full OkHttp connection pooling, native Compose square cropper, Liquid Glass real-time spectrum visualizer, and Liquid Glass Share Lyrics cards

## Highlights
- Expanded `sonara-core` Rust with zero-copy Direct `ByteBuffer` native DSP for Biquad Parametric EQ, PCM16/24/32/Float Volume Normalization, Schroeder Stereo Reverb, and a 24-band real-time FFT spectrum engine (~160 KB compressed per ABI)
- Added a zero-permission Liquid Glass Audio Visualizer in the Player powered natively by Rust FFT spectrum frames, with an Appearance settings toggle and automatic pause/collapse shutdown
- Added a new Liquid Glass Share Lyrics card style (`LIQUID_GLASS`) across preview and 2160x2160 PNG export while reusing Coil's shared ImageLoader
- Unified all 8 remaining OkHttpClient instances onto `SharedHttpPool`, eliminated hot `runBlocking` paths in database play counts and lyrics refetch, added lifecycle-aware adaptive player polling, and smoothed Sleep Timer fade-out curves
- Replaced uCrop with a native Compose EXIF-aware square image cropper (`SquareImageCropDialog`) and scoped AppCompat to GMS builds only to keep FOSS builds lean

---v2.0.0
# SONARA 2.0.0

Hybrid Kotlin + Rust native core (`sonara-core`), major APK size reduction, Kuro-inspired runtime performance overhaul, and update changelog dialog fix

## Highlights
- Added `sonara-core`, an ultra-lightweight native Rust JNI engine (~140–150 KB compressed per ABI) handling Shazam FFT audio fingerprinting and lyrics title/credit processing with 100% byte-for-byte parity and seamless Kotlin fallback
- Slashed release APK size from 8.63 MB to 6.58 MB (17.53 MB to 12.67 MB uncompressed) through full R8 obfuscation and class repackaging, optimized resource shrinking, EN/ID locale trimming, 1-bit monochrome QRIS optimization, JPEG Wrapped artwork, and stripped `.proto`/`.kotlin_builtins` metadata
- Overhauled runtime performance with a unified OkHttp `ConnectionPool` (`SharedHttpPool`) across playback, pre-caching, downloads, video, and Coil, increased Coil memory cache to 22%, tuned ExoPlayer `DefaultLoadControl` for 500ms instant audio start, moved startup disk I/O off the main thread, and gated `Timber.DebugTree` to debug builds only
- Fixed the Home screen New Update badge so tapping it opens the release changelog dialog first instead of immediately starting installation
- Updated Android CI and Stable Release workflows to run `sonara-core` Rust tests and cross-compile Android NDK native libraries automatically

---v1.6.0
# SONARA 1.6.0

Liquid Glass clarity presets, global glass switches and seekbar, fullscreen landscape music video with Picture-in-Picture, and smart next-track pre-caching.

## Highlights
- Added Liquid Glass clarity presets (Crystal, Balanced, Frosted) under Appearance settings alongside floating Liquid Glass TopAppBars across sub-screens, upgraded crystal glass switches across all settings and menus, an animated sliding Audio/Video mode capsule, and a new Liquid Glass player seekbar style
- Added fullscreen landscape music video mode with live Liquid Glass HUD controls, +/-10s double-tap seek gestures, quick inline PiP and Fullscreen frame actions, and native Android Picture-in-Picture (PiP) with single-decoder handoff and seamless auto-enter
- Added smart background pre-caching for upcoming queue tracks with a Wi-Fi only safeguard, plus live cached song/video item counts and a quick Cached songs browser shortcut in Storage settings
- Cleaned up residual debug logging, resolved deprecated Material 3 slider calls, and refined in-app changelog actions with Liquid Glass styling

---v1.5.3
# SONARA 1.5.3

Live Liquid Glass backdrop refraction on floating FABs and enhanced crystal specular highlights across inline glass surfaces.

## Highlights
- Enabled live screen backdrop recording across Home, Search, History, Stats, Artist, Library, and Auto Playlist screens so Recognize Music, Shuffle, Play All, and Create Playlist floating buttons render real-time AGSL optical refraction
- Upgraded RegaGlassFab into circular crystal glass orbs with brighter specular rim highlights, and added Liquid Glass styling to the Home guest notice card
- Enhanced RegaLiquidGlass and regaGlassSpecular with diagonal specular border rims and crisp vertical crystal sheen gradients so both live and inline glass components read clearly over dark and light backgrounds

---v1.5.2
# SONARA 1.5.2

Liquid Glass bottom navigation dock fix and clean Home SONARA logo header.

## Highlights
- Removed Liquid Glass styling from the Home TopAppBar where the SONARA logo is displayed while keeping Liquid Glass TopAppBar active on other top-level screens
- Replaced the faulty bottom tab wrapper with a crystal-clear Liquid Glass dock that properly syncs active tab state, slides smoothly between Home, Search, and all destinations, restores scroll-to-top, and keeps long-press actions working reliably

---v1.5.1
# SONARA 1.5.1

Crystal-clear transparent Liquid Glass tuning and complete app-wide Liquid Glass coverage across every surface.

## Highlights
- Re-tuned Liquid Glass clarity with ultra-light micro-blur (1.5dp-3.5dp), crystal-transparent glass tinting, sharp edge lens refraction, and luminous specular rims so background content stays crisp and clearly visible
- Extended Liquid Glass across the entire app when enabled: TopAppBar and status badges, floating bottom dock with zero-blur chromatic droplet, navigation rail, mini-player, all player controls and dock buttons, live lyrics strip, lyrics/queue panels, search bar, filter/choice chips, settings groups, integration cards, release notes, modal bottom sheets, action grids, menus, FABs, switches, and all dialogs
- Improved contrast on Liquid Glass Play button, primary buttons, and selected chips while preserving full monochrome flat UI whenever Liquid Glass is toggled off

---v1.5.0
# SONARA 1.5.0

Real-time Liquid Glass UI powered by AndroidLiquidGlass and PrismalAGSL with an instant Appearance toggle.

## Highlights
- Added live Liquid Glass optical refraction, blur, chromatic dispersion, and specular highlights powered by Kyant0/AndroidLiquidGlass and styropyr0/PrismalAGSL across the bottom navigation dock, mini-player, player buttons, audio/video pill, lyrics/queue panels, switches, FABs, and dialogs
- Upgraded the floating bottom navigation bar with an interactive draggable Liquid Glass droplet using PrismalGlassBottomTabs
- Added a Liquid Glass on/off toggle under Appearance settings (enabled by default) with instant live switching and automatic frosted fallback on older Android versions

---v1.4.2
# SONARA 1.4.2

Smart 7-day automatic cache cleanup and dedicated music video disk caching for zero-buffering replays.

## Highlights
- Added automatic cache expiration (default: 7 days, configurable to Off / 3 / 7 / 14 / 30 days) under Storage settings that removes unused cached songs, videos, and images while keeping frequently played tracks and offline downloads untouched
- Added a dedicated Music Video disk cache (512 MB default, configurable up to 4 GB) so replayed music videos start immediately without re-buffering
- Added one-tap Clear all cache and Clear video cache actions in Storage settings alongside existing song and image cache controls

---v1.4.1
# SONARA 1.4.1

Native in-player music video playback for YouTube Music video tracks with instant Audio/Video switching and adaptive quality control.

## Highlights
- Video tracks now play smoothly inside a rounded 16:9 widescreen frame in the player instead of staying frozen on the thumbnail
- Added a quick Audio / Video segmented toggle right inside the player so you can switch between video and album art anytime without interrupting audio playback
- Added Play music videos toggle and Video quality selector (Auto 720p Wi-Fi / 480p cellular, 360p, 480p, 720p, 1080p) under Player settings
- Automatically pauses and releases video decoding when minimized, in Lyrics/Queue view, or when the screen turns off while keeping background audio uninterrupted

---v1.4.0
# SONARA 1.4.0

Full SONARA rebrand across the codebase, instant history tracking for every play, and two-way YouTube Music personalization.

## Highlights
- Completed full internal rebrand from legacy Metrolist packages, styles, widgets, resources, and shortcuts to SONARA
- Every played song now enters History immediately even when skipped or not finished, while still updating actual listening duration when playback completes
- Added automatic two-way listen history sync with YouTube Music when signed in to a Google account
- Upgraded Home personalization across Quick Picks, Daily Discover, Keep Listening, Similar Recommendations, and Community Playlists so recommendations adapt directly from recent plays both locally and with Google login

---v1.3.4
# SONARA 1.3.4

Updates now explain themselves, and going offline is no longer a mystery.

## Highlights
- Opening SONARA without a connection shows a notice, plus a quiet Offline chip until the network is back
- The update chip asks for the install permission first, with instructions and a shortcut to the setting
- The download now shows real progress, checksum verification, and clear failures with a retry
- Songs already downloaded keep playing while offline

---v1.3.3
# SONARA 1.3.3

The player's home on the web now lives at sonara.my.id.

## Highlights
- About opens the official site at https://sonara.my.id
- The site is now available in Indonesian and English
- Version bump only; no playback, library, or layout changes

---v1.3.2
# SONARA 1.3.2

The website moved, so the in-app links follow it.

## Highlights
- About now opens the new site on Vercel
- The update sheet keeps downloading and installing inside the app
- Version bump only; no playback, library, or layout changes

---v1.3.1
# SONARA 1.3.1

Bahasa Indonesia, from the first launch screen to the update prompt.

## Highlights
- Full Indonesian translation: onboarding, Profile, Mood & genres, About and support, Reverb, playback speed, and the new update flow all speak Bahasa Indonesia now
- Pick it in Settings -> Content -> App language, or let the app follow an Indonesian system language
- Version bump only; no playback, library, or layout changes

---v1.3.0
# SONARA 1.3.0

Updates now find you inside the app, once a day, and install without a detour.

## Highlights
- New **New Update** chip in the top right of Home appears as soon as a newer release exists; tap it to see what changed
- The update prompt shows at most **once a day**, so a dismissal is respected until tomorrow
- Updates download and install straight from the app: the APK is verified against its SHA-256 checksum, then the system installer opens — no browser, no GitHub page
- Tapping the update notification opens the same in-app sheet instead of a web link
- Download problems are reported in-app with a clear message instead of silently bouncing to a browser

---v1.2.0
# SONARA 1.2.0

Support the project straight from the app, with a simpler About page behind it.

## Highlights
- About now offers **Support the developer**: a QRIS code you can scan with any bank or e-wallet app (GoPay, OVO, DANA, ShopeePay, BCA, Mandiri, and more)
- About carries a single credit — the Discord server and Telegram channel links are gone, along with the old coffee link
- No playback, library or playback-UI changes in this release

---v1.1.1
# SONARA 1.1.1

Maintenance release that turns the Last.fm integration on.

## Highlights
- Last.fm scrobbling, now playing and love/unlove are wired to the app credentials, so the integration works out of the box
- Version bump only: no UI or playback changes since 1.1.0

---v1.1.0
# SONARA 1.1.0

Polish release for the SONARA identity: a cleaner launch, a redesigned Mood & genres wall, and account actions moved into a dedicated Profile tab.

## Highlights
- Intro shortened from 5.5s to 3.2s and the Home screen no longer flashes before it starts
- Mood & genres rebuilt as artwork cards with generated visuals instead of plain colour boxes
- New Profile tab in the navigation dock; the top bar on Home is now just the wordmark
- Opening Search no longer pops the keyboard up automatically
- Simpler account sheet: the duplicate Settings entry is gone (Settings lives in Profile)
- Home keeps its Mood & genres section even when the explore feed omits it
- Quieter first launch: SQLite PRAGMA settings no longer log an error on every cold start

---v1.0.0
# Welcome to SONARA 1.0.0

Initial stable release of SONARA — an independently branded, high-performance Android music player.

## Highlights
- Independent application identity (`com.arkrega.sonara`)
- Clean, stable YouTube Music playback engine powered by AndroidX Media3
- Full synchronized lyrics support
- Offline music caching and downloads
- Equalizer and advanced audio processing
- Dedicated update channel with SHA-256 integrity verification
- Modern Material 3 user interface
