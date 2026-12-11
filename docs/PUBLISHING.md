# Publishing LH GO

Everything here is a one-time setup. After it, publishing a new version is
"push to master, click Run workflow". The short list of what is left to do,
in order: [YOUR-TODO.md](YOUR-TODO.md).

## 0. What runs where

| Piece | Runs on | Cost |
|---|---|---|
| City data (`city-data.yml`) | GitHub Actions, every hour | Free (public repo) |
| Android build (`android.yml`) | GitHub Actions, Ubuntu | Free |
| iOS build (`ios.yml`) + `LHGO.ipa` to test on an iPhone | GitHub Actions, **macOS** | Free (public repo) — no Mac needed |
| Community (accounts, posts, photos) | Firebase project `lhgo-stories` | Free Spark plan, no billing account |
| Map | OpenFreeMap tiles (OpenStreetMap data), drawn by MapLibre | Free, no key, no account |
| 1950s aerial photos (map, tours) | IGN Géoplateforme (data.geopf.fr), Licence Ouverte 2.0 | Free, no key, no account |

After your first push, open the **Actions** tab on GitHub and run
**City data → Run workflow** once, so the `data` branch exists. The app reads
everything from it.

## 1. Firebase (community: accounts, posts, photos)

1. Firebase console → project **lhgo-stories** → **Authentication** →
   Sign-in method → enable **Anonymous** (likes without an account) and
   **Email/Password** (accounts).
2. **Firestore Database → Rules**: paste `firebase/firestore.rules`, Publish.
   Paste it again whenever that file changes.
3. **Firestore Database → Indexes**: composite index on `stories`:
   `isCurated` Ascending, `timestamp` Descending (the newest-first feed).
   Until it is built, the app shows posts unordered and the home screen has
   no photo of the day.
4. **Photos live in Firestore** (the `photos` collection, one JPEG of at
   most 900 KB per document), not in Cloud Storage: a new project only gets
   a Storage bucket on the paid Blaze plan. The free plan allows 1 GiB stored
   (about 2,000 photos), 50,000 reads a day and 10 GiB downloaded a month;
   phones cache each photo, so it is downloaded once per phone. If LH GO
   outgrows that: upgrade to Blaze, paste `firebase/storage.rules` in
   Storage → Rules, set `PHOTOS_IN_STORAGE = true` in `Community.kt`.
   Photos already posted keep working.
5. **Moderation.** Posts go live at once, once their text passes a word
   filter (slurs, hard insults, porn; the app and the rules share the list).
   Anyone can report a post: it disappears for them, a note lands in
   `reports` (with the post id and the time), and after **3 reports from
   different people** the post sets itself to `isCurated = false`, which takes
   it off every feed. Look now and then (Firestore → `stories`, filter
   `isCurated == false`): delete the post, or put it back by setting
   `isCurated` to `true` and emptying `reporters`. To take any post down
   yourself, set its `isCurated` to `false`. Profiles can be reported too: a
   note in `reports` with a `userId`. Look at `users/<userId>`; to remove a
   member, delete their posts and profile, then the account in
   Authentication.
6. For CI builds to include the community, add three repository secrets
   (GitHub → Settings → Secrets and variables → Actions):
   `FIREBASE_PROJECT_ID`, `FIREBASE_API_KEY`, `FIREBASE_BUCKET`
   (values are in your local `google-services.json`, which stays out of git).

### Keep the city data on time (optional, 10 minutes)

The **City data** workflow asks GitHub to run it twice an hour, but GitHub
runs schedules late or skips them when it is busy (once, only one run came in
36 hours). The app copes — it fetches the weather itself and never shows what
has already passed — but events, fuel prices and LiA alerts then age. A free
outside timer makes it dependable:

1. GitHub → your picture → **Settings → Developer settings → Personal access
   tokens → Fine-grained tokens → Generate new token**. Name `LH GO data`,
   the longest expiry offered (note when to renew it), **Only select
   repositories** → `L-`, then **Repository permissions → Actions: Read and
   write**. Generate and copy it. It can only start, re-run or cancel this
   repository's workflows — no code, no secrets — and you can revoke it any time.
2. https://cron-job.org (free) → create an account → **Create cronjob**:
   - URL: `https://api.github.com/repos/muhatuf/L-/actions/workflows/city-data.yml/dispatches`
   - Schedule: every hour (say at minute 20).
   - In the advanced settings: method **POST**; headers
     `Accept: application/vnd.github+json`, `Authorization: Bearer <your token>`,
     `X-GitHub-Api-Version: 2022-11-28`; body `{"ref":"master"}`.
3. Save, then **Test run**: it should answer `204`, and GitHub → Actions →
   City data shows a new run.

## 2. Google Play

1. Create a developer account: https://play.google.com/console ($25, once).
2. Create an **upload key** on your PC — keep the file and password safe
   forever, a lost key is painful to replace:
   ```
   keytool -genkeypair -v -keystore lhgo-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
3. Build the signed bundle (`.aab`) — either way works:
   - **On your PC**: copy `keystore.properties.example` to
     `keystore.properties`, fill in the passwords, run
     `./gradlew :composeApp:bundleRelease`. The file and the `.jks` are
     gitignored. Output: `composeApp/build/outputs/bundle/release/`.
   - **On GitHub**: add secrets `LHGO_UPLOAD_KEYSTORE_BASE64` (the `.jks`,
     base64: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("lhgo-upload.jks"))`
     in PowerShell), `LHGO_UPLOAD_STORE_PASSWORD`, `LHGO_UPLOAD_KEY_ALIAS`
     (`upload`), `LHGO_UPLOAD_KEY_PASSWORD`. Then Actions → **Android** →
     Run workflow; download `lhgo-play-bundle` from the run.
4. In Play Console: create the app **LH GO**, package
   `io.github.muhatuf.lhgo`, upload the `.aab` to Internal testing first.
5. Store listing: texts in `docs/store/listing.md`; icon
   `docs/store/play-icon-512.png`; feature graphic and phone screenshots
   (French and English) in `play/` on the `store-shots` branch, see
   `docs/store/README.md`; privacy policy URL
   `https://muhatuf.github.io/L-/privacy.html` (see section 4).
6. Data safety form and content rating: every answer is written out in
   `docs/store/privacy-answers.md`. Contact e-mail: contact@zolamir.com.
   Deletion link: `https://muhatuf.github.io/L-/privacy.html#delete`.
7. Going public: with a **personal** developer account, Google first wants a
   closed test with at least 12 testers opted in for 14 days in a row, then
   an application for production access
   ([Google's page](https://support.google.com/googleplay/android-developer/answer/14151465)).
   Start that closed test early.

## 3. iPhone

### 3a. Test on your iPhone for free (no Apple Developer account)

Every push builds **LHGO.ipa**, an unsigned iPhone app. Sideloadly signs it
with your ordinary Apple ID and installs it from a Windows PC. It's free; the
catch is that Apple makes such an install stop working after **7 days**, so
you install it again (or let Sideloadly refresh it).

Once, on the PC:
1. Install **iTunes** and **iCloud** from Apple's website, not the Microsoft
   Store (uninstall the Store versions first). The download links are on
   https://sideloadly.io.
2. Install **Sideloadly** from https://sideloadly.io.

Each time you want the latest version:
1. GitHub → **Actions** → **iOS** → the newest green run → **Artifacts** →
   **LHGO-iphone** (sign in to GitHub first). Unzip it: you get `LHGO.ipa`.
2. Plug the iPhone into the PC with a cable, unlock it, tap **Trust**.
3. Open Sideloadly, drag `LHGO.ipa` onto it, type your Apple ID, click
   **Start**, enter your password (and the code Apple sends, if asked).
   Sideloadly says it sends them only to Apple's servers.
4. First time only, on the iPhone:
   - Settings → General → **VPN & Device Management** → tap your Apple ID
     e-mail → **Trust**.
   - Settings → Privacy & Security → **Developer Mode** → on (the iPhone
     restarts and asks you to confirm).
5. Open **LH GO**. Installing a newer `LHGO.ipa` with the same Apple ID
   replaces the app and keeps your data (account, favourites).

A free Apple ID can keep 3 such apps at a time. This build has its own bundle
ID (`io.github.muhatuf.lhgo.sideload`), so it never takes the App Store one.

### 3b. TestFlight and the App Store ($99/year)

1. Join the Apple Developer Program: https://developer.apple.com/programs/
   ($99/year). Note your **Team ID** (Membership page).
2. App Store Connect → Apps → **+** → New App, bundle ID
   `io.github.muhatuf.lhgo`, name **LH GO**. If the bundle ID is not in the
   list, first add it at developer.apple.com → Certificates, IDs & Profiles →
   Identifiers → **+** → App IDs → App → explicit `io.github.muhatuf.lhgo`.
3. App Store Connect → Users and Access → Integrations → **App Store Connect
   API** → generate a key with **Admin** access (the cloud build signs the app
   with a cloud-managed certificate, which App Manager keys are refused).
   Download the `.p8`: Apple lets you download it only once.
4. Add repository secrets: `APPLE_TEAM_ID`, `ASC_KEY_ID`, `ASC_ISSUER_ID`,
   and `ASC_KEY_P8` (the full text of the `.p8` file).
5. GitHub → Actions → **iOS** → Run workflow → tick **testflight**.
   The build is signed in the cloud and appears in TestFlight in ~15 min.
6. **Test it on your iPhone**: App Store Connect → your app → **TestFlight**
   → Internal Testing → **+** → create a group, add yourself (your Apple ID
   must be a member of the team; the account holder already is). On the
   iPhone, install **TestFlight** from the App Store, sign in with that Apple
   ID, open the invitation e-mail or the TestFlight app, tap **Install**.
   Every new build you send shows up there.
7. Review notes for Apple (guideline 1.2): posts go live at once after a
   word filter that the server enforces too; every post has **Report** (three
   reports take it down for everyone until reviewed) and **Hide this author**,
   in the feed and in the full-screen viewer, and every member's page has
   **Report this profile** and **Hide this author**; **Pratique → Nous écrire**
   opens an e-mail to contact@zolamir.com, also shown as text. Creating an
   account means ticking "I am 15 or older and accept the terms of use and
   community rules", which have zero tolerance for objectionable content and
   abusive users (`/terms.html`, also linked from the post screen and Pratique).
   Accounts can be deleted in the app (guideline 5.1.1(v)). Give Apple a demo account (e-mail + password) so the reviewer
   can try posting. Background App Refresh (`UIBackgroundModes: fetch`) is
   only for the opt-in alerts in Pratique: the app checks public data now
   and then and posts local notifications; there is no push server. "Add to my calendar" (on an event) uses Apple's own
   event editor (EventKitUI): from iOS 17 it needs no calendar access, the
   app never asks for any, and the button is hidden on iOS 15 and 16.

8. Screenshots: `appstore-fr/` and `appstore-en/` on the `store-shots`
   branch, for the **iPhone 6.9" Display** slot (App Store Connect scales
   them for smaller iPhones). Actions → **iPhone screenshots** makes them
   again; see `docs/store/README.md`.

## 4. Website and privacy policy

Repo **Settings → Pages → Source: GitHub Actions**, once. The **Website**
workflow then publishes `docs/site/` to https://muhatuf.github.io/L-/ with the
privacy policy at `/privacy.html` — use that URL in both stores — the terms
of use and community rules at `/terms.html`, and the legal notice
(mentions légales: publisher, hosts, credits) at `/legal.html`; the app links
to all three.

## 5. Before the first public release

The owner's own list, in order, is [YOUR-TODO.md](YOUR-TODO.md).

- [x] Privacy policy, terms of use and legal notice live at the URLs above,
      with the publisher (TOUFIK Mohammed) and contact@zolamir.com.
- [x] Latest `firebase/firestore.rules` published in the console (report
      counting, profile reports and the server-side word filter need it).
      Paste it again whenever that file changes.
- [x] Test posts deleted (with the whole `stories` collection, which the first
      post creates again).
- [x] Map: OpenFreeMap asks whoever builds on it to be 18 or older (the owner
      is).
- [ ] Contact e-mail contact@zolamir.com in both store listings (required for
      user content).
- [ ] The terms promise that reports are reviewed within 24 hours (Apple
      expects it): check `reports` in the Firestore console every day, or
      change that sentence in `docs/site/terms.html`. When a post or account
      is removed, e-mail the author the reason (also promised there).
- [ ] Map: OpenFreeMap may stop without notice; if it ever does, change the
      style URLs in `pipeline/build.py` (`APP_SETTINGS`) and the app follows.
- [ ] Bump `versionCode`/`versionName` (Android) and `MARKETING_VERSION`
      (iOS `project.yml`) for every release.
