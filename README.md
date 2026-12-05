# LH GO — Le Havre, en direct

The live pulse of Le Havre in one app: real-time buses and trams, weather
and the rain of the next two hours, sea and tides, the shareable beach index,
events you can add to your calendar, heritage walks with a badge for each,
the locals' photo of the day, fuel prices and the essentials around you.
Android and iOS from one Kotlin codebase.

See [`docs/VISION.md`](docs/VISION.md) for the product,
[`docs/PUBLISHING.md`](docs/PUBLISHING.md) to ship it and
[`docs/YOUR-TODO.md`](docs/YOUR-TODO.md) for what is left before release.

## Layout

| Path | What |
|---|---|
| `composeApp/` | The app — Kotlin Multiplatform + Compose Multiplatform |
| `iosApp/` | iOS wrapper; the Xcode project is generated with XcodeGen |
| `pipeline/` | Python data pipeline, published to the `data` branch twice an hour |
| `.github/workflows/` | City data (twice an hour), Android APK, iOS build, iPhone `.ipa` + TestFlight, iPhone screenshots (runs the app in Apple's simulator) |
| `tools/` | Live preview script; `store_frames.py` for the store pictures (`docs/store/README.md`) |
| `firebase/` | Firestore and Storage security rules, and their emulator tests (`rules_test.py`) |
| `legacy-android-app/` | The original 2025 Views app, kept for reference |

## Build

```
./gradlew :composeApp:assembleDebug          # Android APK
./gradlew :composeApp:testDebugUnitTest      # unit tests
cd iosApp && xcodegen generate               # iOS (macOS only)
python -m pipeline.build --out site --all    # data, from pipeline/requirements.txt
```

Community stories need Firebase settings at build time, from a local
`google-services.json` (gitignored) or `FIREBASE_*` environment variables.
Without them the app builds fine and the stories tab says "coming soon".

## Community

Havrais (Go out → Locals) is the one part with user content: photo posts,
profiles and likes on Firebase (Auth + Firestore; photos are stored in
Firestore, as Cloud Storage needs a paid plan). Posts go live at once, so:

- a word filter (slurs, hard insults, porn) in the app, `data/Moderation.kt`,
  and the same list in `firebase/firestore.rules`, which a unit test keeps in step;
- creating an account means accepting the community rules
  ([`docs/site/terms.html`](docs/site/terms.html));
- every post and profile can be reported, and any author hidden; three
  reports from different people take a post off the feed until reviewed
  (see PUBLISHING.md, "Moderation").

The home screen shows the locals' photo of the day (the most-liked photo of
the last 24 hours, else of the week). It reuses the feed when it is fresh and
otherwise reads only the 20 newest posts, at most every half hour: Firestore's
free plan allows 50,000 document reads a day.

Privacy policy: [`docs/site/privacy.html`](docs/site/privacy.html). Rule
tests run against the local emulators:
`firebase emulators:exec --project demo-lhgo --only auth,firestore,storage "python rules_test.py"`
from `firebase/` (Java 21).

## Data

Open data from LiA / Le Havre Seine Métropole (ODbL), the City of Le Havre
(Licence Ouverte), Open-Meteo (CC BY 4.0), Voi (GBFS), Brittany Ferries,
prix-carburants (Licence Ouverte) and the Le Havre Étretat tourist office.
LH GO is independent and not affiliated with any of them.

## Maps

Map data © OpenStreetMap contributors (ODbL), vector tiles and styles from
[OpenFreeMap](https://openfreemap.org) (OpenMapTiles schema), drawn by
MapLibre Native through [maplibre-compose](https://github.com/maplibre/maplibre-compose)
(both BSD). No key, no account. The style URL is read from `app.json` on the
data branch (written by `pipeline/build.py`), so another MapLibre style can be
swapped in without an app update.

## Typeface

Titles and big numbers use Big Shoulders Display and Big Shoulders Stencil
Display (The Big Shoulders Project Authors, SIL Open Font License 1.1, see
[`docs/licenses/BigShoulders-OFL.txt`](docs/licenses/BigShoulders-OFL.txt)),
cut down to Latin and fixed weights in `composeApp/src/commonMain/composeResources/font/`.
