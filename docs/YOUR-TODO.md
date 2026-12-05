# What's left for you

Everything that can be done without your accounts, money or decisions is
done. What remains needs you. The steps are written out in
[PUBLISHING.md](PUBLISHING.md); this page is the order to do them in.
Tick as you go.

## Free, 15 minutes, any time

- [ ] **Paste the latest Firestore rules.** Firebase console → lhgo-stories →
      Firestore Database → Rules → paste `firebase/firestore.rules` → Publish.
      Until then, reports don't add up and nothing gets taken down.
      ([PUBLISHING 1.2](PUBLISHING.md#1-firebase-community-accounts-posts-photos))
- [ ] **Delete the test post** "Test LH GO - a supprimer": Firestore →
      `stories` → that document → Delete.
- [ ] *Optional:* **an outside timer for the city data**, so events and fuel
      prices are never hours old (GitHub's own timer is unreliable).
      ([PUBLISHING 1, "Keep the city data on time"](PUBLISHING.md#keep-the-city-data-on-time-optional-10-minutes))
- [ ] *Optional:* **try the iPhone app** on your phone for free with
      Sideloadly. ([PUBLISHING 3a](PUBLISHING.md#3a-test-on-your-iphone-for-free-no-apple-developer-account))

## Three decisions

- [ ] **A contact e-mail** for both store listings (required when people can
      post). It's public: a separate address just for LH GO is a good idea.
      Tell me which one and I'll put it on the privacy page and in the app.
- [ ] **Reports within 24 hours.** The community rules promise it (Apple
      expects it). Either look at Firestore → `reports` every day, or ask me
      to soften that sentence.
- [ ] **OpenFreeMap** (the map) asks that whoever builds on it is 18 or older.
      If you're not, tell me and I'll switch maps.

## Google Play ($25, once)

- [ ] Developer account, upload key, signed bundle, the app in Play Console.
      ([PUBLISHING 2](PUBLISHING.md#2-google-play))
- [ ] Store listing: texts in [store/listing.md](store/listing.md); icon,
      feature graphic and screenshots on the `store-shots` branch
      ([store/README.md](store/README.md)).
- [ ] Data safety form ([PUBLISHING 2.6](PUBLISHING.md#2-google-play)) and the
      content rating questionnaire.

## App Store ($99 a year)

- [ ] Apple Developer Program, the app in App Store Connect, the API key and
      the four secrets; then Actions → iOS → Run workflow with **testflight**
      ticked, and try it with TestFlight. ([PUBLISHING 3b](PUBLISHING.md#3b-testflight-and-the-app-store-99year))
- [ ] Store listing: same texts; screenshots from the `store-shots` branch
      (`appstore-fr`, `appstore-en`).
- [ ] App Privacy answers: e-mail address, name, photos and posts, all
      linked to the member, used for app functionality only, no tracking
      (the same list as `iosApp/PrivacyInfo.xcprivacy`).
- [ ] A demo account (e-mail + password) and the review notes for Apple
      ([PUBLISHING 3b.7](PUBLISHING.md#3b-testflight-and-the-app-store-99year)).
- [ ] Then tell me: **the iPhone home-screen widget** needs the paid account
      (App Groups), and I'll build it.

## Just before release

- [ ] Ask me to retake the screenshots if the screens have changed (or run
      Actions → **iPhone screenshots** yourself).
- [ ] Ask me to raise the version numbers.
- [ ] Post one story end to end on a real phone: photo, caption, like,
      report, delete.
