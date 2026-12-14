# Changelog

## 0.3.0-alpha.17

Android version code 20.

- Keep Live’s framing and lighting across Artwork and Settings, with one continuous Passenger Seat animation.
- Bring over the website’s driver nod, rain, passing streetlights and layered highway. Pause playback when the header is hidden, the app is in the background or Android animations are disabled.

## 0.3.0-alpha.16

Android version code 19.

- Bring the website’s Passenger Seat illustration to Live, Artwork, and Settings. Use a navigation rail and two panes when the window has room.
- Start live drives in Glance view. Expand the fields to change the card, and end a drive from any main tab.
- Distinguish pending changes, removal requests, missed updates, and Discord acceptance. Tap the status for details.
- Show elapsed time and publishing status in the ongoing notification without road names, readings, or music.
- Explain first-drive access, isolate demo sharing switches, and reset road sharing after every live drive.

## 0.3.0-alpha.15

Android version code 18.

- Show the current road on Live. Keep it through brief uncertainty at intersections and switch after a new road is confirmed.
- Add opt-in road-name sharing on Discord and include road names in new offline downloads.

## 0.3.0-alpha.14

Android version code 17.

- Combine sharing status and the Discord preview on Live, with field-specific guidance beside the sharing controls.
- Show the image currently used for Discord separately from the preferred artwork.
- Use the CommsCord site’s heading and label fonts across the Android app.

## 0.3.0-alpha.13

Android version code 16.

- Enable automatic road scenes without a hosted renderer in Shuswap, Metro Vancouver, Fraser Valley, Okanagan and Kamloops.
- Show the regional preference as selected while the card uses the fallback icon.

## 0.3.0-alpha.12

Android version code 15. This release records the tested alpha source in Git, including the changes that accumulated after the committed alpha.5 baseline.

- Redesigned the Live screen around the Discord sharing status and a preview of the outgoing activity.
- Added Artwork and Settings tabs, including informational Discord visibility guidance and photo-based car artwork.
- Added one shared road scene per region with on-device region selection and confirmed boundary crossings. The app uses its icon while artwork loads or when a scene is unavailable.
- Added the artwork service for shared scenes and moderated image hosting. These features need a build configured with a deployed artwork service.

## 0.3.0-alpha.5

Android version code 8. The Git baseline includes automatic Discord Rich Presence for live sessions, with a foreground drive service and live road-limit lookup.
