# PSPPro

PSPPro plays the PSP game files you own on Android phones (Android 10 or later, 64-bit), with the PPSSPP engine.
Website: https://customgpter.github.io/psppro/

No games or console software come with it.

## Licence

PSPPro is free software: you can redistribute it and/or modify it under the terms of the GNU General Public
License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any
later version. See [LICENSE](LICENSE). PSPPro is distributed in the hope that it will be useful, but WITHOUT ANY
WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.

The PPSSPP engine is © 2012 onwards Henrik Rydgård and the PPSSPP contributors (GPL 2.0 or later). The Outfit
typeface is under the SIL Open Font License 1.1 ([OFL-Outfit.txt](OFL-Outfit.txt)). Notices for every other
part are in `app/src/main/assets/psppro/LICENCES.txt`.

## Layout

| Folder | What it holds |
|---|---|
| `app/src/main/kotlin` | The app: library, game screen overlay, controls, saves, two phones, app lock |
| `app/src/main/java/org/ppsspp` | PPSSPP's Android shell, lightly changed (privacy) |
| `app/src/main/jniLibs/arm64-v8a` | The engine, built from PPSSPP 1.20.4 with `engine/` (prebuilt, stripped) |
| `engine/` | The bridge and network guard sources, the patch to PPSSPP 1.20.4 and `build-engine.sh` |
| `app/src/test` | Robolectric tests and screen renders |

## Building

Needs JDK 17 and the Android SDK (platform 36, build-tools 36).

    ./gradlew assembleRelease          # signed if keystore/psppro-release.jks and the two
                                       # PSPPRO_STORE_PASS / PSPPRO_KEY_PASS variables are present
    ./gradlew testDebugUnitTest        # tests and screen pictures (app/build/shots)

To rebuild the engine itself (about 40 minutes on two cores), install NDK 29.0.14206865 and CMake 3.31.6, then
run `engine/build-engine.sh`. It fetches PPSSPP 1.20.4, applies `engine/ppsspp-psppro.patch`, copies in the bridge
and network guard, builds `libppsspp_jni.so` for arm64 and puts the stripped library in `app/src/main/jniLibs`.
