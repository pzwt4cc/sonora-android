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
        <img src="./.github/screenshots/android/search.png" width="245" alt="Search filtered by Tracks, Albums, Artists, and Playlists" />
      </td>
      <td align="center" width="33%">
        <img src="./.github/screenshots/android/album.png" width="245" alt="Album view with play, shuffle, and pin to Home" />
      </td>
      <td align="center" width="33%">
        <img src="./.github/screenshots/android/now-playing.png" width="245" alt="Fullscreen player with ambient cover backdrop" />
      </td>
    </tr>
  </table>
  <p align="center">
    <sub>
      Search across services, album &amp; artist pages, pinned Home collections, synced lyrics, and dynamic cover accents.
    </sub>
  </p>
</div>

> [!IMPORTANT]
> **Sonora is not a piracy tool.**
>
> Sonora is not a platform for obtaining or sharing copyrighted material. We will not implement any functions that can be used to export decrypted streams, DRM licenses, content keys, or to convert protected streams into media files.
>
> Sonora is not designed to circumvent subscriptions or other restrictions put in place by music streaming platforms. If the service demands that you have a valid subscription in order to play back their tracks, so will Sonora.
>
> Features aimed at ripping, downloading, distributing, or gaining access to protected streaming content are out of scope for the project.

## Features

- **Local & Streaming Sources**: Play local device audio (`MediaStore`) or connect **YouTube Music**, **TIDAL**, **Subsonic**, **Jellyfin**, and **Plex** through the shared Rust core ([`crates/sonora-ffi`](crates/sonora-ffi)).
- **Filtered Search & Pinning**: Search and filter by **Tracks**, **Albums**, **Artists**, and **Playlists**, jump straight to artist/album pages, and pin albums or playlists to Home.
- **Fullscreen Player & Synced Lyrics**: Ambient blurred backdrop, dynamic accent colors extracted from cover art, smooth expand/collapse cover transition into the mini-player, queue management, shuffle/repeat, and word/line-synced lyrics via LRCLIB.
- **Native Android Playback**: Foreground `Media3` / `ExoPlayer` service with lockscreen/notification media controls, pause-on-disconnect, and 21 UI languages (including RTL support).

## Download & Compatibility

Download the `.apk` file (`sonora-android-v*-arm64-v8a.apk`) from [Releases](https://github.com/pzwt4cc/sonora-android/releases) — skip the `.apk.sha256` file unless you want to verify the checksum.

- **Supported Android versions**: **Android 8.0 Oreo through Android 15+** (API 26–35+). A single APK covers all of these versions; Android 7.1 and older are not supported.
- **CPU architecture**: `arm64-v8a` (64-bit ARM — most smartphones from ~2017–2018 onward; 32-bit `armeabi-v7a` and `x86_64` emulators are not supported).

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

## Upstream & Credits

This repository is an unofficial Android port of **[Sonora](https://github.com/sonorahq/sonora)** by [@nolight132](https://github.com/nolight132) and the Sonora Contributors. The streaming providers, metadata parsing, lyrics engine, and storage layer come directly from the upstream Rust workspace crates.

What Sonora sends over the network, and to whom, is described in the [privacy policy](docs/PRIVACY.md).

## License

Copyright (C) 2026 Sonora Contributors.
Android port © 2026 pzwt4cc.

Sonora is free software, released under the [GNU General Public License version 3 or later](COPYING).

Sonora is an unofficial client. [`docs/THIRD-PARTY.md`](docs/THIRD-PARTY.md) lists bundled third-party dependencies.
