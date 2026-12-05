# What's left for you

Everything that can be done without your accounts, money or decisions is
done. What remains needs you. The steps are written out in
[PUBLISHING.md](PUBLISHING.md); this page is the order to do them in.
Tick as you go.

## Done (5 December 2026)

- [x] Latest Firestore rules published. Nothing to paste again: if
      `firebase/firestore.rules` ever changes in a later update, you will be
      told exactly what changed.
- [x] Test posts gone. You deleted the whole `stories` collection: that's
      fine. Firestore creates it again with the first post, and the app's
      feed query and its index still answer normally (checked).
- [x] Publisher (TOUFIK Mohammed) and contact e-mail (contact@zolamir.com) in
      the app (Pratique → Données et crédits), on the website (privacy policy,
      terms of use, legal notice) and in the store texts.
- [x] OpenFreeMap (the map) asks builders to be 18 or older: you are.

## Optional, free, any time

- [ ] **An outside timer for the city data**, so events and fuel prices are
      never hours old (GitHub's own timer is unreliable).
      ([PUBLISHING 1, "Keep the city data on time"](PUBLISHING.md#keep-the-city-data-on-time-optional-10-minutes))
- [ ] **Try the iPhone app on your own iPhone** with Sideloadly, from a
      Windows PC. Two downloads:
      1. **Sideloadly**: https://sideloadly.io → Download for Windows. The
         same page links to **iTunes** and **iCloud** from Apple's website,
         which it needs (not the Microsoft Store versions).
      2. **The app file, `LHGO.ipa`**: sign in to GitHub, open
         https://github.com/muhatuf/L-/actions/workflows/ios.yml, click the
         newest run with a green tick, scroll down to **Artifacts**, click
         **LHGO-iphone** and unzip it. Each file stays there 30 days; if the
         list is empty, click **Run workflow** on that page and wait about
         20 minutes.

      Then follow [PUBLISHING 3a](PUBLISHING.md#3a-test-on-your-iphone-for-free-no-apple-developer-account)
      (cable, Trust, Developer Mode). It works 7 days, then install again.

## Google Play, later ($25, once)

- [ ] Developer account, upload key, signed bundle, the app in Play Console.
      ([PUBLISHING 2](PUBLISHING.md#2-google-play))
- [ ] **Plan 12 testers.** With a personal developer account, Google lets
      the app go public only after a closed test with at least 12 people
      (Android phones, Google accounts) who stay opted in for 14 days in a
      row; then you apply for production access.
- [ ] Store listing: texts, URLs and contact e-mail in
      [store/listing.md](store/listing.md); icon, feature graphic and
      screenshots on the `store-shots` branch ([store/README.md](store/README.md)).
- [ ] Data safety form and content rating questionnaire: the answers are
      written out in [store/privacy-answers.md](store/privacy-answers.md).

## App Store, later ($99 a year)

- [ ] Apple Developer Program, the app in App Store Connect, the API key and
      the four secrets; then Actions → iOS → Run workflow with **testflight**
      ticked, and try it with TestFlight. ([PUBLISHING 3b](PUBLISHING.md#3b-testflight-and-the-app-store-99year))
- [ ] Store listing: same texts; screenshots from the `store-shots` branch
      (`appstore-fr`, `appstore-en`).
- [ ] App Privacy and age rating answers: [store/privacy-answers.md](store/privacy-answers.md).
- [ ] A demo account (e-mail + password) and the review notes for Apple
      ([PUBLISHING 3b.7](PUBLISHING.md#3b-testflight-and-the-app-store-99year)).
- [ ] Then tell me: **the iPhone home-screen widget** needs the paid account
      (App Groups), and I'll build it.

## Both stores: the "trader" question (EU law)

Both stores ask every developer whether they are a **trader** under the EU
Digital Services Act; Apple removes apps from its EU stores until it's
answered. A trader acts for their trade, business or profession (selling
the app, in-app purchases, ads, or publishing as a company). If you answer
"trader", the store shows your address, phone number and e-mail on the
app's page in the EU. Your call when you create the accounts.

If you publish LH GO as a business (company or micro-entrepreneur) rather
than as a private person, the legal notice on the website must also show the
business name, address, phone number and SIRET: send them and they get added.

## Once the app is public

- [ ] **Reports within 24 hours.** The terms promise it (Apple expects it):
      look at Firestore → `reports` every day, and delete each note once
      handled (the privacy policy keeps them a year at most).
- [ ] **When you remove a post or an account**, e-mail its author the reason
      (the terms promise it; EU law requires it). Their address: Firebase
      console → Authentication → search the post's `uid` (for a reported
      profile, the report's `userId`).
- [ ] **Answer contact@zolamir.com**: data requests within one month, account
      deletions asked by e-mail within one month (the privacy policy says so).

## Just before release

- [ ] Ask me to retake the screenshots if the screens have changed (or run
      Actions → **iPhone screenshots** yourself).
- [ ] Ask me to raise the version numbers.
- [ ] Post one story end to end on a real phone: photo, caption, like,
      report, delete.
