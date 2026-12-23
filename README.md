# Machine Library

An Android app that keeps a maintenance engineer's manuals, photos, books and video links together, in one folder per machine. Everything stays on the phone. No account, no server.

![Library, folder, save from share, saved](docs/main-screens.png)
![Folder color, reorder, dark mode, restore](docs/more-screens.png)

The first start is a short practice run. "How to use" in the menu shows it again.

![First run](docs/first-run.png)

## Install on a phone

1. On the phone, download [MachineLibrary-debug.apk](https://github.com/Vinzy0/machine-library/releases/latest/download/MachineLibrary-debug.apk) and tap it.
2. Android asks to allow installs from that app. Allow it, then tap Install. Play Protect may warn about an unknown developer; choose to install anyway.

Needs Android 8.0 or later. With USB debugging on, `adb install -r MachineLibrary-debug.apk` does the same.

**Updating:** install the new APK over the old one and the library is kept. This only works if both were built on the same computer, because debug builds are signed with that computer's `~/.android/debug.keystore`. Keep a copy of that file. Uninstalling deletes the library, so export a backup first (menu, then Backup & restore).

## Build

Needs JDK 17 or later and the Android SDK with platform 37.2 and build tools 36.0.0. Opening the folder in Android Studio sets this up. From a terminal, set `JAVA_HOME`, and put the SDK path in `local.properties` (`sdk.dir=...`) or `ANDROID_HOME`.

    ./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
    ./gradlew testDebugUnitTest    # tests, no phone needed
    ./gradlew lintDebug

On Windows use `gradlew.bat`.

## How it is put together

Kotlin, Jetpack Compose, Room. Code is in `app/src/main/java/com/machinelibrary`.

| Where | What |
| --- | --- |
| `data/Entry.kt` | The one table: folders, links and files share a sequence. Its fields are also the backup format. |
| `data/Library.kt` | In-memory view of the tree: paths, search, recent folders. Every screen reads this. |
| `data/Repository.kt` | All changes: saving, importing, moving, covers, previews, backup and restore. |
| `data/Backup.kt` | Writes and validates the backup zip (`manifest.json`, then `assets/`). |
| `data/Links.kt`, `data/Previews.kt` | Finding addresses in text; titles and thumbnails. |
| `ui/`, `MainActivity.kt`, `ShareActivity.kt` | Screens, and the page behind Android's Share button. |

- Imported files are copied to private storage under random names. A card appears only after its copy finishes.
- Restore unpacks and checks the backup beside the current library, then switches in one database transaction.
- When `Entry` changes, raise the database version with a Room migration. If the backup format changes, raise `BACKUP_FORMAT` and keep reading old backups.
- The app goes online only to read the title and picture of links he saves, directly from those sites.

Design rules are in [DESIGN.md](DESIGN.md). Barlow (OFL) and Phosphor Icons (MIT) licenses are in `licenses/`.
