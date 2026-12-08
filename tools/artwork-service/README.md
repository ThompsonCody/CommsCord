# CommsCord artwork service

Automatic scenes for the five built-in BC regions work directly from the Android app. A hosted renderer can extend coverage beyond those regions and enables personal photo publishing.

## Built-in photo credits

- Shuswap Lake near Salmon Arm by Florian Fuchs, CC BY 3.0. [Photo and license](https://commons.wikimedia.org/wiki/File:Shuswap_Lake_near_Salmon_Arm.jpg)
- Vancouver Burrard Inlet by ItzaFineDay, CC BY 2.0. [Photo and license](https://commons.wikimedia.org/wiki/File:Vancouver_Burrard_Inlet.jpg)
- Fraser River and Lake Okanagan by Jack Borno, CC BY-SA 3.0. [Fraser photo and license](https://commons.wikimedia.org/wiki/File:Fraser_River_-_panoramio.jpg) · [Okanagan photo and license](https://commons.wikimedia.org/wiki/File:Lake_Okanagan_-_panoramio.jpg)
- Columbia Lookout in Kamloops by Tlönorbis, CC0. [Photo and license](https://commons.wikimedia.org/wiki/File:View_from_Columbia_Lookout,_Kamloops.jpg)

The app bundles the Commons thumbnails and crops them to fit the activity preview.

## Run and connect

The operator supplies the public origin when building the Android app and keeps the image provider key on the server.

1. Install Node.js 22.17 or later. In this directory, run `npm ci` and `npm test`.
2. Create `.env` in this directory using the settings below. Use an OpenAI project with image API access.
3. Run one instance with `npm start` so requests share the same queue. Serve the same origin for the API and images through an HTTPS reverse proxy. Route `/v1/`, `/artwork/`, and `/healthz` to the service, and give image requests at least three minutes to finish. Set the proxy's upload limit to at least 3 MiB and use a persistent volume for published images.
4. Build the Android APK with `-PcommscordArtworkOrigin=https://artwork.example.com`, substituting the deployed origin. Select **Artwork → Road scene → Use automatic scene**. The first usable location fix during a live drive selects the area. For a car photo, use **My car** and confirm publication.
5. Keep the repository's `app/src/main/assets/places/world.places` accessible to the service. For standalone deployments, copy that file and its GeoNames NOTICE and set `ARTWORK_PLACES_FILE` to the copied catalogue. It provides region descriptions outside the named BC areas.

```dotenv
OPENAI_API_KEY=
ARTWORK_PUBLIC_ORIGIN=https://artwork.example.com
ARTWORK_IMAGE_DIR=./data
ARTWORK_BIND_HOST=127.0.0.1
ARTWORK_PORT=8787
ARTWORK_MAX_PER_HOUR=60
ARTWORK_RENDERS_PER_DAY=30
```

`OPENAI_IMAGE_MODEL` optionally overrides the default `gpt-image-2.6-flare`. Generation and edits use square JPEGs. The service checks prompts, input photos, and output images for safety and rejects artwork if a check fails. [OpenAI image generation guide](https://developers.openai.com/api/docs/guides/image-generation), [OpenAI moderation guide](https://developers.openai.com/api/docs/guides/moderation)

## Storage and sharing

- Generation and styling return a private preview to the phone. The artwork service does not save these drafts or the uploaded originals. Android and the service remove image metadata during processing. The original option keeps visible content such as license plates.
- The publish request saves only the approved JPEG in `ARTWORK_IMAGE_DIR`. The generated HTTPS URL is unlisted and readable without an access code, which lets Discord retrieve it. Switching or ending a drive updates Discord. The file remains on the host until its operator removes it. The host and Discord can cache public images.
- Personalized renders have an allowance of three attempts per app install per UTC day. Photo publication has a separate allowance. Regional cache misses use the same global daily render cap, and cache hits use no render allowance. The daily counters persist in SQLite in the image directory.
- Automatic artwork posts `{"region":"ca-bc-shuswap"}` to `/v1/regional-scene`. It sends no installation ID, coordinates, or route history. The service generates one shared JPEG per region on the first request, combines concurrent requests, and retains each image across restarts. The response supplies the JPEG and its public HTTPS URL for Discord in `Content-Location`. [Discord Rich Presence assets](https://docs.discord.com/developers/discord-social-sdk/development-guides/setting-rich-presence#setting-assets)
- The app recognizes Shuswap, Metro Vancouver, Fraser Valley, Okanagan and Kamloops locally. Elsewhere it uses one-degree cells. The service uses the largest catalogued settlement in that cell as a landscape reference when available. These areas approximate scenery and can cross administrative boundaries.
- Android stores the last loaded regional image separately from personal artwork. A boundary buffer and at least three consistent fixes over at least five seconds confirm a region change. CommsCord uses its icon while artwork loads or when the region has no scene.
