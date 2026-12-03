# CommsCord

An Android-first experiment in sharing real-world driving activity through Discord Rich Presence.

## Alpha MVP

Start and end a manual session. With precise location enabled, the app reads speed from Android GPS. If the reading disappears or becomes unreliable, the activity preview falls back to **On the road**. Optional notification access lets the app read the title and artist from an active Android media session. You can also try a demo with sample data and no permissions.

The card is an in-app preview. Publishing requires a registered Discord application with SDK access through the Developer Portal. The alpha accesses GPS and media only while a live session is open on screen. It keeps coordinates out of its session state and stores no history. The timer and session choices survive rotation, and a process restart resets them.

Read the [alpha walkthrough](outputs/alpha-guide.md) and [Discord integration checkpoint](outputs/discord-alpha-checkpoint.md).

## Open and run

1. Open this repository's root folder in Android Studio, then let Gradle sync finish.
2. Use Android Studio's bundled Java runtime for Gradle. The wrapper pins the version used by the project.
3. Ensure SDK Platform **Android 17 / API 37.0**, Build Tools **36.0.0**, and Platform Tools are installed. The current development machine already has these.
4. Connect an Android 8.0+ device with USB debugging enabled, select it and run the `app` configuration. The Galaxy S21 is the intended first test device.

The machine-specific SDK location lives in ignored `local.properties`. If the project moves to another machine, Android Studio can recreate that file. The current application ID `com.overdrive.app` is a development identifier; choose an identifier you control before public distribution.

## Command-line checks (PowerShell)

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '.gradle-user-home'
$env:ANDROID_USER_HOME = Join-Path (Get-Location) '.android'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Gradle's wrapper and distribution are pinned; the distribution checksum is in `gradle/wrapper/gradle-wrapper.properties`. Dependencies use fixed versions and a Compose BOM. A newer compile/target SDK does not set the minimum installable Android version: `minSdk = 26` does that.

## Code map

| File | Responsibility |
| --- | --- |
| `app/build.gradle.kts` | Android configuration, app version and dependencies |
| `app/src/main/AndroidManifest.xml` | App entry point and platform declarations |
| `MainActivity.kt` | Hosts Compose and connects the ViewModel to the screen |
| `model/DriveState.kt` | Immutable session state, activity card fields and duration rules |
| `ui/DriveViewModel.kt` | Handles actions and produces observable screen state |
| `location/AndroidSpeedSource.kt` | Converts fresh GPS readings into speed and removes the listener when collection stops |
| `media/AndroidMusicSource.kt` | Reads title and artist from the active media session, if access was granted |
| `ui/DriveScreen.kt` | Displays state and sends user actions back |
| `ui/CommsCordTheme.kt` | Shared colors and Material theme |
| `app/src/main/res/values/strings.xml` | UI text resources |
| `app/src/test/.../DriveStateTest.kt` | Session timing and sharing-rule checks |

Kotlin source paths are relative to `app/src/main/java/com/overdrive/app/` in the table.

## Next checkpoint

Validate official Discord Social SDK access, non-game use and Android integration, then publish / update / clear one sample activity. Verify from another account. Separately check background behavior and whether Discord records this presence in activity history or gaming-hour totals; none of those outcomes is promised by the mockup.

## Reference material

- [Android architecture recommendations](https://developer.android.com/topic/architecture/recommendations)
- [State and Jetpack Compose](https://developer.android.com/develop/ui/compose/state)
- [Built-in Kotlin in AGP](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [Run apps on a hardware device](https://developer.android.com/studio/run/device)
- [Discord Rich Presence guide](https://github.com/discord/discord-api-docs/blob/main/developers/discord-social-sdk/development-guides/setting-rich-presence.mdx)
