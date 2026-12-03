# Third-party notices

Cheessey Loader includes or depends on the following third-party software. Each project keeps its own license and copyright.

## Stockfish 12

- Project: https://github.com/official-stockfish/Stockfish
- License: GNU General Public License v3.0
- License text: https://www.gnu.org/licenses/gpl-3.0.html
- Included as: `app/src/main/jniLibs/arm64-v8a/libstockfish.so`
- Build script reference: `tools/build-stockfish.sh`

Stockfish is distributed under GPL-3.0. A copy of the license is included in the root `LICENSE` file.

Cheessey Loader does not include the Stockfish source tree. If you redistribute builds that contain the Stockfish binary, you must provide the corresponding Stockfish source or a written offer to provide it, as required by GPL-3.0.

## ShadowHook

- Project: https://github.com/bytedance/android-inline-hook
- License: Apache License 2.0
- License text: https://www.apache.org/licenses/LICENSE-2.0
- Used for: native inline hooking

## AndroidX AppCompat

- Project: https://developer.android.com/jetpack/androidx/releases/appcompat
- License: Apache License 2.0
- License text: https://www.apache.org/licenses/LICENSE-2.0
- Used for: Android compatibility support

## Material Components for Android

- Project: https://github.com/material-components/material-components-android
- License: Apache License 2.0
- License text: https://www.apache.org/licenses/LICENSE-2.0
- Used for: UI components and theming

## Catter

- Project: https://github.com/xzyyysh/catter
- Used as: reference for the update checker and the animated cat glyph

Catter is a separate project. No Catter APK or guest application data is included in this repository.

## Chess.com

Chess.com, its Android application, its assets, its name and its trademarks are property of Chess.com. Cheessey Loader does not include the Chess.com APK, its dex files or its resources. The user must install Chess.com separately.

Cheessey Loader is not affiliated with, endorsed by or supported by Chess.com.

## Notes

This file is informational and is not legal advice. If you redistribute Cheessey Loader, review the license terms of every included component and keep the required notices and source offers.
