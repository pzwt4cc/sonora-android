<div align="center">

<p align="center">
  <img src="./.github/readme-icon-android.svg" alt="Sonora Android" width="64" height="64" />
</p>

<h1 align="center">Sonora Android</h1>

<p align="center">
  Unofficial Android port of <a href="https://github.com/sonorahq/sonora">Sonora</a>
  ·
  <a href="https://github.com/pzwt4cc/sonora-android/releases">Releases</a>
  ·
  <a href="https://sonorahq.org/docs">Upstream Docs</a>
</p>

<p align="center">
  <a href="./COPYING"><img src="https://img.shields.io/badge/license-GPL--3.0--or--later-blue?style=flat-square" alt="License" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Platform" />
  <img src="https://img.shields.io/badge/ABI-arm64--v8a-555555?style=flat-square" alt="ABI" />
  <a href="https://github.com/sonorahq/sonora"><img src="https://img.shields.io/badge/upstream-sonorahq%2Fsonora-181717?style=flat-square&logo=github" alt="Upstream" /></a>
</p>

<h3 align="center">A native, familiar music streaming client — on Android</h3>

<p align="center">
  Stream from your favorite services and play local files — powered by <strong>Sonora's Rust core</strong> (<code>UniFFI</code>), <strong>Jetpack Compose</strong>, and <strong>AndroidX Media3</strong>.
</p>

</div>

<div align="center">
  <table align="center">
    <tr>
      <td align="center" width="33%">
        <img src="./.github/screenshots/android/home.png" width="245" alt="Home with Quick picks, synced playlists, and mini-player" />
      </td>
      <td align="center" width="33%">
        <img src="./.github/screenshots/android/library.png" width="245" alt="Library with recently played history and liked tracks" />
      </td>
      <td align="center" width="33%">
        <img src="./.github/screenshots/android/now-playing.png" width="245" alt="Fullscreen player with ambient cover backdrop and dynamic accents" />
      </td>
    </tr>
  </table>
  <p align="center">
    <sub>
      Home quick picks &amp; synced playlists, library history, album &amp; artist pages, synced lyrics, and dynamic cover accents.
    </sub>
  </p>
</div>

<details>
  <summary>More screenshots</summary>
  <br />
  <div align="center">
    <table align="center">
      <tr>
        <td align="center" width="33%">
          <img src="./.github/screenshots/android/lyrics.png" width="245" alt="Word-by-word synced lyrics" />
        </td>
        <td align="center" width="33%">
          <img src="./.github/screenshots/android/equalizer.png" width="245" alt="20-band equalizer with live spectrum analyzer and limiter" />
        </td>
        <td align="center" width="33%">
          <img src="./.github/screenshots/android/album.png" width="245" alt="Album page with tracklist and mini-player" />
        </td>
      </tr>
    </table>
    <p align="center">
      <sub>
        Word-by-word synced lyrics, 20-band equalizer with live spectrum &amp; DSP readout, and album page.
      </sub>
    </p>
  </div>
</details>

> [!IMPORTANT]
> **Sonora is not a piracy tool.**
>
> Sonora is not a platform for obtaining or sharing copyrighted material. We will not implement any functions that can be used to export decrypted streams, DRM licenses, content keys, or to convert protected streams into media files.
>
> Sonora is not designed to circumvent subscriptions or other restrictions put in place by music streaming platforms. If the service demands that you have a valid subscription in order to play back their tracks, so will Sonora.
>
> Features aimed at ripping, downloading, distributing, or gaining access to protected streaming content are out of scope for the project.

## Features

- **Local & Streaming Sources**: Play local audio (`MediaStore`) or connect **YouTube Music**, **Spotify**, **TIDAL**, **Deezer**, **SoundCloud**, **Subsonic**, **Jellyfin**, and **Plex** via [`crates/sonora-ffi`](crates/sonora-ffi).
- **Search & Pinning**: Filter by **Tracks**, **Albums**, **Artists**, and **Playlists**, open artist/album pages, and pin favorites to Home.
- **Fullscreen Player & Lyrics**: Ambient cover backdrop, dynamic cover accents, smooth mini-player transitions (with swipe-down to close), queue controls, and synced LRCLIB lyrics.
- **Native Playback**: Foreground `Media3` / `ExoPlayer` service, media notification controls, pause-on-disconnect, in-app GitHub updates, and 20 languages (including RTL).

## Download & Compatibility

Download `sonora-android-v*-arm64-v8a.apk` from [Releases](https://github.com/pzwt4cc/sonora-android/releases) (skip `.apk.sha256` unless verifying checksums).

| Requirement      | Supported                                                                                       |
| ---------------- | ----------------------------------------------------------------------------------------------- |
| **Android**      | **8.0 Oreo – 16+** (API 26+, single APK; 7.1 and older unsupported)                             |
| **Architecture** | **`arm64-v8a`** (64-bit ARM, 16 KB page-aligned; 32-bit `armeabi-v7a` and `x86_64` unsupported) |

## Building from source

### Requirements

- Android SDK (`compileSdk 35`, `minSdk 26`) & NDK (`27.2.12479018`)
- JDK 21
- Rust toolchain with the `aarch64-linux-android` target (`rustup target add aarch64-linux-android`)

### Build Debug APK

`preBuild` automatically compiles `libsonora_ffi.so` via Cargo and regenerates UniFFI Kotlin bindings:

```sh
source ./env.sh
./android/gradlew -p android assembleDebug
```

The generated APK will be at `android/app/build/outputs/apk/debug/app-debug.apk`.

## Streaming Services & Sign-In

Sonora Android supports 8 online/self-hosted providers plus local device playback:

| Service                     | Sign-In Method                                           | Requirements & Notes                                                                                                                    |
| --------------------------- | -------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------- |
| **YouTube Music**           | In-app WebView (+ channel switcher) or **Guest mode**    | Works in guest mode without signing in; Google account enables your library and playlists.                                              |
| **Spotify**                 | Browser OAuth (`127.0.0.1:8989/login` callback)          | **Spotify Premium is required** for streaming. Streams Ogg Vorbis decrypted locally on the fly.                                         |
| **TIDAL**                   | Device authorization code                                | Active TIDAL account/subscription required by TIDAL for full playback. Supports up to `HI_RES_LOSSLESS` / `LOSSLESS` depending on plan. |
| **Deezer**                  | In-app WebView or manual `arl` cookie                    | Account/subscription required by Deezer for full tracks and quality tiers (`FLAC_24` / `FLAC` / `MP3_320` / `MP3_128`).                 |
| **SoundCloud**              | In-app WebView or manual `oauth_token` / `Cookie` header | SoundCloud account required. Full playback depends on your account's SoundCloud plan and region.                                        |
| **Subsonic**                | Server URL, username, and password                       | Works with Subsonic/Navidrome-compatible servers (token + salt auth). Supports music folder filtering.                                  |
| **Jellyfin**                | Server URL, username, and password                       | Connects directly to your Jellyfin server.                                                                                              |
| **Plex**                    | Browser PIN authorization                                | Links your Plex account to access your music libraries.                                                                                 |
| **Local audio (`Offline`)** | None (`MediaStore`)                                      | Plays files stored on your device without network access.                                                                               |

> [!NOTE]
> Playback quality and catalog access follow each service's own plan and regional rules. Saved provider sessions, scrobbling tokens (`state.sqlite`), and Spotify OAuth credentials (`spotify_oauth.json`) are stored locally and encrypted with AES-256-GCM using a key wrapped in **Android Keystore**.

## Translations

Core UI, streaming, appearance, scrobbling, equalizer, and widget strings (512 keys: `AppStrings.kt` 211, `StreamingStrings.kt` 56, `AppearanceStrings.kt` 63, `ScrobbleAndLibraryStrings.kt` 92, `EqStrings.kt` 77, `res/values*/strings.xml` 13) are translated for all 20 shipped locales. Android-specific extra feature strings (`ExtraFeaturesStrings.kt`, 120 keys) are currently available in English and Russian only and fall back to English for other locales.

| Language                       | Translated | Coverage |
| ------------------------------ | ---------- | -------- |
| English (`en-US`)              | 632/632    | 100%     |
| Deutsch (`de`)                 | 512/632    | 81%      |
| Español (`es`)                 | 512/632    | 81%      |
| Català (`ca`)                  | 512/632    | 81%      |
| Français (`fr`)                | 512/632    | 81%      |
| Italiano (`it`)                | 512/632    | 81%      |
| Bahasa Indonesia (`id`)        | 512/632    | 81%      |
| 日本語 (`ja`)                  | 512/632    | 81%      |
| 한국어 (`ko`)                  | 512/632    | 81%      |
| Русский (`ru`)                 | 632/632    | 100%     |
| Українська (`uk`)              | 512/632    | 81%      |
| Polski (`pl`)                  | 512/632    | 81%      |
| Čeština (`cs`)                 | 512/632    | 81%      |
| Português (Brasil) (`pt-BR`)   | 512/632    | 81%      |
| Português (Portugal) (`pt-PT`) | 512/632    | 81%      |
| 简体中文 (`zh-CN`)             | 512/632    | 81%      |
| Türkçe (`tr`)                  | 512/632    | 81%      |
| Shqip (`sq`)                   | 512/632    | 81%      |
| Tiếng Việt (`vi`)              | 512/632    | 81%      |
| فارسی (`fa`)                   | 512/632    | 81%      |

## Upstream & Credits

This repository is an unofficial Android port of **[Sonora](https://github.com/sonorahq/sonora)** by [@nolight132](https://github.com/nolight132) and the Sonora Contributors. The streaming providers, metadata parsing, lyrics engine, and storage layer come directly from the upstream Rust workspace crates.

What Sonora sends over the network, and to whom, is described in the [privacy policy](docs/PRIVACY.md).

## License

Copyright (C) 2026 Sonora Contributors.
Android port © 2026 pzwt4cc.

Sonora is free software, released under the [GNU General Public License version 3 or later](COPYING).

Sonora is an unofficial client. [`docs/THIRD-PARTY.md`](docs/THIRD-PARTY.md) lists bundled third-party dependencies.
