# Publishing LH GO

Everything here is a one-time setup. After it, publishing a new version is
"push to master, click Run workflow".

## 0. What runs where

| Piece | Runs on | Cost |
|---|---|---|
| City data (`city-data.yml`) | GitHub Actions, every hour | Free (public repo) |
| Android build (`android.yml`) | GitHub Actions, Ubuntu | Free |
| iOS build (`ios.yml`) | GitHub Actions, **macOS** | Free (public repo) — no Mac needed |
| Community stories | Firebase project `lhgo-stories` | Free tier is plenty |

After your first push, open the **Actions** tab on GitHub and run
**City data → Run workflow** once, so the `data` branch exists. The app reads
everything from it.

## 1. Firebase (community stories)

1. Firebase console → project **lhgo-stories** → **Authentication** →
   Sign-in method → enable **Anonymous**.
2. **Firestore Database → Rules**: paste `firebase/firestore.rules`, Publish.
3. **Storage → Rules**: paste `firebase/storage.rules`, Publish.
4. To publish a story someone submitted: Firestore → `stories` → open the
   document → set `isCurated` to `true`. Reports land in `reports`.
5. For CI builds to include stories, add three repository secrets
   (GitHub → Settings → Secrets and variables → Actions):
   `FIREBASE_PROJECT_ID`, `FIREBASE_API_KEY`, `FIREBASE_BUCKET`
   (values are in your local `google-services.json`, which stays out of git).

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
   `docs/store/play-icon-512.png`; screenshots from the app; privacy policy
   URL `https://muhatuf.github.io/L-/privacy.html` (see section 4).
6. Data safety form: location (approximate & precise, not stored, used for
   "near you"); photos (only if the user attaches one to a story);
   no account, no ads, no tracking.

## 3. Apple App Store

1. Join the Apple Developer Program: https://developer.apple.com/programs/
   ($99/year). Note your **Team ID** (Membership page).
2. App Store Connect → Apps → **+** → New App, bundle ID
   `io.github.muhatuf.lhgo`, name **LH GO**.
3. App Store Connect → Users and Access → Integrations → **App Store Connect
   API** → generate a key with **App Manager** role. Download the `.p8`.
4. Add repository secrets: `APPLE_TEAM_ID`, `ASC_KEY_ID`, `ASC_ISSUER_ID`,
   and `ASC_KEY_P8` (the full text of the `.p8` file).
5. GitHub → Actions → **iOS** → Run workflow → tick **testflight**.
   The build is signed in the cloud and appears in TestFlight in ~15 min.
6. Review notes for Apple: stories are moderated before publication, every
   story has Report and Hide-author actions (guideline 1.2).

## 4. Website and privacy policy

Repo **Settings → Pages → Source: GitHub Actions**, once. The **Website**
workflow then publishes `docs/site/` to https://muhatuf.github.io/L-/ with the
privacy policy at `/privacy.html` — use that URL in both stores.

## 5. Before the first public release

- [ ] Privacy policy live at the URL above.
- [ ] Contact e-mail in both store listings (required for user content).
- [ ] Test posting a story end to end once Firebase rules are in place.
- [ ] Bump `versionCode`/`versionName` (Android) and `MARKETING_VERSION`
      (iOS `project.yml`) for every release.
