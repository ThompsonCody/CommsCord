# CommsCord 0.3.0-alpha.1

Install the supplied APK on an Android 8.0 or newer phone. To transfer it without a cable, attach the APK to a Discord channel, download it on your phone, and open the file from Downloads. Use the ZIP if Discord rejects the direct APK, then extract it before opening the APK. If Android asks, allow installation from the file app that opened it.

## Try at your desk

1. Open CommsCord and choose **Try a demo**. The example speed, mapped limit, track and elapsed time work anywhere with no setup.
2. Turn on **Mapped speed limit** under **Include on activity card**. The demo card adds the sample limit. Move the slider to see the speed update.
3. Choose **End demo** when you're ready for a live session.

## Download a map and try a live session

1. Open **Offline maps** and search for a city or type decimal coordinates. Tap **Download** beside the area. Downloads usually cover about 20 by 20 km. If a dense area or slow provider needs a smaller map, the app retries and shows the saved area's actual size. You can save up to six areas.
2. Wait for the area to appear under **Downloaded areas**. On that screen you can remove an area or search for it again to refresh it. The chosen area is sent to a public map service during the download. Live GPS fixes stay on your phone.
3. Back on the drive screen, start a session while parked and choose **Enable GPS speed**. Grant precise location while using the app. A mapped limit appears once the app has enough matching GPS readings. Outside a downloaded area or where the map is incomplete, the speed can still appear on its own. Mapped limits can lag posted signs.
4. To add music, start playback in your music app and use **Enable track detection**. Android calls the permission **Notification access**. Some Android versions require you to allow this permission for apps installed from a downloaded APK before enabling it. You can skip music detection.
5. **Copy Discord status text** copies the fields you chose during a live session. Paste the text into Discord's custom status yourself and pick an expiry. It's a snapshot. The card in CommsCord is a preview of automatic Rich Presence, which requires the official Discord SDK setup described in the [Discord checkpoint](discord-alpha-checkpoint.md).

CommsCord reads GPS and media while its drive screen is active. Keep the app visible for the first drive test and let a passenger check it.

The Android emulator test covered a clean installation, a real map download, reopening the saved pack after a cold start, matching a speed limit with networking disabled, and removing the pack. Road testing on a physical phone is still pending.
