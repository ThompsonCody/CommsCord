# CommsCord 0.2.0-alpha.1

Open the existing project folder in Android Studio, select your S21 or the emulator, then click **Run** for `app`. Use **Try a demo** to exercise the preview and its switches at your desk without enabling any permissions.

For a live session, tap **Start session**. **Enable GPS speed** prompts for precise location while using the app. Start the session while parked, then let a passenger check the reading or check it while someone else drives. A reliable stop reads `0 km/h`. If a reading is missing or becomes stale, the speed disappears from the card and the card shows **On the road**.

To test now playing, play something in your usual music app. In CommsCord, scroll to **Now playing**, tap **Enable track detection**, and allow notification access for CommsCord in Android Settings. This gives Android permission to expose the active media session. CommsCord reads the title and artist and does not inspect notifications. Check that changing or pausing playback updates the card. The switches under **Include on activity card** control what the local card displays.

This alpha collects device readings only while the live session is on screen. **End session** clears the card. It does not publish to Discord. See the [Discord checkpoint](discord-alpha-checkpoint.md) for the application ID, SDK and first profile test.

To follow the code, start with `MainActivity.kt`, where Android starts and stops collection with the screen lifecycle. In `DriveViewModel.kt`, follow a reading from `AndroidSpeedSource` into `DriveState`. Compare `speedKmh` with `presenceSpeedKmh` to see why turning off a field hides it from the card without hiding it from your own driving screen.

The build passed eight unit tests and Android lint with zero errors. On an Android 17 emulator, a simulated GPS fix and a test Android media player supplied data through the real Android APIs. The checks also covered denied location permission, disabled location, the track switch, paused playback, and ending the session. A road test and a test with your usual player on the S21 are still pending.
