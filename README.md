# CommsCord

An Android-first experiment in sharing real-world driving activity through Discord Rich Presence.

## Alpha MVP

Start and end a manual session. With precise location enabled, the app reads speed from Android GPS. If the reading disappears or becomes unreliable, the activity preview falls back to **On the road**. Optional notification access lets the app read the title and artist from an active Android media session. You can also try a demo with sample data and no permissions.

During a live drive, CommsCord automatically requests nearby road data and shows the mapped speed limit when two GPS readings agree on a confident road match. GPS speed still works where mapped limits are missing. **Mapped limit** is an opt-in field on the Discord card. Use **Settings → Offline maps** to save an area for use without a connection.

**Road name** shows the matched street name or route number and holds it through brief uncertainty, such as crossing an intersection. A turn updates it after repeated matches and movement along the new road. Road sharing starts off and resets when each live drive ends. Refresh older offline maps to add road names. Their speed limits continue to work.

On a phone, Live opens a compact Glance view during a drive. Tap **Edit shared details** for the switches or **Device readings** for local data. Larger windows put the card and switches side by side. Demo switches stay separate from live sharing choices.

Live, Artwork and Settings share an animated header based on the website’s Passenger Seat scene. It runs locally and pauses when hidden or when Android animations are disabled. The header is decorative. The Discord card uses the selection under **Artwork**.

The preview changes immediately. Tap the line below it to check delivery. Discord acceptance refers to a particular update. A newer card can still be waiting, and only Discord controls who sees it. Removing a field requests a clear before the next send. The notification shows the elapsed time and delivery status without showing the individual readings.

In the Discord-enabled build, **Start drive & share to Discord** automatically publishes from the signed-in Discord Android app on the same phone. Speed, mapped limit, and song sharing are separate choices. Android keeps an explicitly started drive running with a foreground service, which can continue accessing GPS and media when you switch apps. Use **End drive** in the app or its ongoing notification to end it and request a Discord clear. The app stores no drive history.

The **Artwork** tab controls the Live preview and Discord activity. Select **Road scene → Use automatic scene** for a landscape from your area. The phone selects built-in photos for five British Columbia regions and confirms a crossing before changing the scene. Discord receives the photo’s public Commons URL. Outside the built-in coverage, CommsCord uses its icon or requests artwork by broad region key if the optional renderer is configured. Publishing a personal car photo also uses that service. [Photo credits and optional artwork service setup](tools/artwork-service/README.md)

Read the [alpha walkthrough](outputs/alpha-guide.md) and [Discord integration checkpoint](outputs/discord-alpha-checkpoint.md).

## Open and run

1. Open this repository's root folder in Android Studio, then let Gradle sync finish.
2. Use Android Studio's bundled Java runtime for Gradle. The wrapper pins the version used by the project.
3. Ensure SDK Platform **Android 17 / API 37.0**, Build Tools **36.0.0**, and Platform Tools are installed. The current development machine already has these.
4. Connect an Android 8.0+ device with USB debugging enabled, select it and run the `app` configuration. The Galaxy S21 is the intended first test device.

The machine-specific SDK location lives in ignored `local.properties`. If the project moves to another machine, Android Studio can recreate that file. The current application ID `com.overdrive.app` is a development identifier; choose an identifier you control before public distribution.

To build with live Discord sharing, place the standalone Android `discord_partner_sdk.aar` and a text file named `application-id.txt` containing the Discord Application ID in `work/discord-sdk/`. Install NDK **28.2.13676358** and CMake **3.22.1** through Android Studio’s SDK Manager, then sync Gradle. Normal builds without the local ID use the preview. See the [Discord checkpoint](outputs/discord-alpha-checkpoint.md) for setup and a phone test.

## Command-line checks (PowerShell)

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '.gradle-user-home'
$env:ANDROID_USER_HOME = Join-Path (Get-Location) '.android'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Gradle's wrapper and distribution are pinned; the distribution checksum is in `gradle/wrapper/gradle-wrapper.properties`. Dependencies use fixed versions and a Compose BOM. A newer compile/target SDK does not set the minimum installable Android version: `minSdk = 26` does that.

## Versioning and releases

Commit completed changes in focused Git commits. Keep the Android version stable across ordinary Android Studio runs. Before sharing a new alpha build, increment the `-alpha.N` suffix in `versionName` and increase Android's `versionCode` in `app/build.gradle.kts`. Use the same version pair for the phone and emulator APKs from that build.

Record the changes in [CHANGELOG.md](CHANGELOG.md), verify the build and tests, and put an annotated `v<versionName>` tag on the release commit. Name the APKs with that version and their target device. A changed build gets a new version, so published tags and APKs can keep their original identity.

## Code map

| File | Responsibility |
| --- | --- |
| `app/build.gradle.kts` | Android configuration, app version and dependencies |
| `app/src/main/AndroidManifest.xml` | App entry point and platform declarations |
| `MainActivity.kt` | Hosts Compose and requests permissions to start a drive |
| `model/DriveState.kt` | Immutable session state, activity card fields and duration rules |
| `drive/DriveSession.kt` and `drive/DriveService.kt` | Own the drive state, foreground service, and notification |
| `discord/` | Handles Discord activity publishing and its session state |
| `app/src/main/cpp/` | Connects the Android app to the Discord Social SDK |
| `location/AndroidSpeedSource.kt` | Converts fresh GPS readings into speed and removes the listener when collection stops |
| `location/RoadIndex.kt` and `location/RoadLimitMatcher.kt` | Match GPS fixes to nearby roads and publish a limit only after two readings agree |
| `media/AndroidMusicSource.kt` | Reads title and artist from the active media session, if access was granted |
| `ui/DriveScreen.kt` | Displays state and sends user actions back |
| `ui/PassengerHeader.kt` | Shares the scene across tabs and controls playback based on visibility and motion preferences |
| `ui/PassengerPainter.kt` and `ui/PassengerMotion.kt` | Draw the layered highway, streetlights, rain and driver using the website’s artwork and timing |
| `ui/DiscordPreview.kt` | Shows the outgoing activity, publishing status and last acceptance details |
| `ui/CommsCordTheme.kt` | Shared colors and Material theme |
| `app/src/main/res/values/strings.xml` | UI text resources |
| `app/src/test/.../DriveStateTest.kt` | Session timing and sharing-rule checks |

Kotlin source paths are relative to `app/src/main/java/com/overdrive/app/` in the table.

## Road data

During a drive the app sends rounded nearby area bounds to an OpenStreetMap Overpass provider and matches individual GPS fixes on the phone. The VK Maps endpoint is the first provider, with Private.coffee as the live fallback. When you tap **Download** in Offline maps, the app sends the bounds of the area you select. Place search uses a bundled [GeoNames catalogue](app/src/main/assets/places/NOTICE.txt). Service availability and speed-limit coverage vary. © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright), road data available under [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/).

## Next checkpoint

Verify publishing, updating, and clearing on the S21 from a second Discord account. Check whether Discord records the presence in its activity history or playtime separately.

## Reference material

- [Android architecture recommendations](https://developer.android.com/topic/architecture/recommendations)
- [State and Jetpack Compose](https://developer.android.com/develop/ui/compose/state)
- [Built-in Kotlin in AGP](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [Run apps on a hardware device](https://developer.android.com/studio/run/device)
- [Discord Rich Presence guide](https://github.com/discord/discord-api-docs/blob/main/developers/discord-social-sdk/development-guides/setting-rich-presence.mdx)
