# Candy for Android

Copyright © 2026 Candy Android contributors

Candy's original source code is free software under the GNU General Public
License, version 3 only (SPDX-License-Identifier: GPL-3.0-only). You may
redistribute it and modify it under the terms of version 3 of the GNU GPL
as published by the Free Software Foundation. It comes without any warranty,
including implied warranties of merchantability or fitness for a particular
purpose. See LICENSE. Source: https://github.com/baboribo/candy-android

## Third-party material

The following components retain their own terms and attribution.

- Pretendard and Pretendard JP variable fonts by Kil Hyung-jin. Unmodified,
  SIL OFL 1.1. See third_party/pretendard for both notices and reserved names.
- Lucide 0.544.0 paths and Feather-derived icons. ISC and MIT notices are
  preserved in third_party/lucide/NOTICE.
- AmbientShader and AmbientTexture adapt Kawarp from Better Lyrics under
  MIT. See third_party/kawarp/LICENSE. The audio analysis is independently
  implemented. The sleep timer references BitChord behavior.
- MaterialKolor 5.0.1 by Jordon de Hoog, MIT. See third_party/MaterialKolor.txt.
- The Gradle wrapper, AndroidX (including Media3 and Compose), Kotlin,
  kotlinx.coroutines, Coil and OkHttp use Apache 2.0. The license is in
  third_party/Apache-2.0.txt. Dependency coordinates are in gradle/libs.versions.toml.
- The playback module fetches yt-dlp/ejs 0.8.0 at runtime and checks pinned
  hashes. The upstream project license is in third_party/ejs.txt. Its
  release bundles may include other dependencies with their own terms.

Before redistributing binaries, review the actual release dependency graph,
include required upstream notices and make the corresponding source and
build scripts available for the exact version distributed. Music, lyrics,
artwork, account data and third-party services are outside this code license.
Candy is independent of Google and YouTube.
