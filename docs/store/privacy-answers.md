# Store privacy and rating answers

Copy these into the forms when you create the store listings. They match
what the app does today, the privacy policy
(https://muhatuf.github.io/L-/privacy.html) and `iosApp/PrivacyInfo.xcprivacy`.
If the app starts collecting something new, these answers, the policy and
the manifest change together.

What leaves the phone, in one line: only for people who post (or like or
report), to Google Firebase, never shared, never sold. Location never leaves
the phone, so for both stores it is **not collected**.

## Google Play: Data safety

**Data collection and security**

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | Yes |
| Is all of the user data collected by your app encrypted in transit? | Yes |
| Which methods of account creation does your app support? | Username and password (e-mail + password) |
| Link for users to request account and data deletion | https://muhatuf.github.io/L-/privacy.html#delete |
| Can users request that some of their data is deleted without deleting their account? | Yes (any post can be deleted in the app) |

**Data types.** For every row: *Collected* yes, *Shared* no (Firebase only
stores it for us, which Google does not count as sharing), *Processed
ephemerally* no, *Required or optional* **optional** (only when someone uses
the community features).

| Category → type | What it is | Purposes |
|---|---|---|
| Personal info → Name | The first name or nickname on a profile | App functionality, Account management |
| Personal info → Email address | To sign in, reset the password, and tell the member about a moderation decision | Account management |
| Personal info → User IDs | The Firebase ID kept with posts, likes and reports | App functionality, Account management |
| Photos and videos → Photos | Photos in posts, profile photo | App functionality |
| App activity → Other user-generated content | Captions, place names, bios, likes, report reasons | App functionality |

**Not collected:** location (used on the phone only), contacts, calendar
(the app opens the phone's own event editor and never reads the calendar),
messages, financial info, health, files, audio, app activity analytics,
web browsing, device IDs, crash logs and diagnostics. No ads SDK, no analytics
SDK.

**App content (other Play Console pages)**

| Page | Answer |
|---|---|
| Ads | No, the app has no ads |
| App access | Everything works without signing in except posting. Give the reviewer the demo account (e-mail + password) for the community part |
| Target audience | 13–15, 16–17, 18 and over (not under 13, which brings the Families policy). Accounts are 15+ (terms) |
| Could the listing appeal to children? | No |
| News app | No |
| Government app | No (independent, not affiliated with the City or LiA) |
| Health apps | No |
| Financial features | None |
| Privacy policy | https://muhatuf.github.io/L-/privacy.html |

**Content rating questionnaire (IARC)**

- Category: *All other app types* (a city guide).
- Violence, sexuality, nudity, bad language, gambling, horror: **No**.
- Controlled substances: the agenda and the places can list **bars** and
  wine or beer events: answer that the app *references* alcohol (no use is
  shown or encouraged), not "no".
- Users can interact or share content with each other: **Yes** (public photo
  posts; no private messages, no chat).
- Shares the user's current location with other users: **No** (location
  never leaves the phone; a post's place is typed by its author).
- Digital purchases: **No**. Unrestricted web browsing inside the app: **No**
  (links open the phone's browser).

## Apple: App Privacy (App Store Connect)

**Do you or your third-party partners collect data from this app?** Yes.

For every type below: **Linked to the user**: yes. **Used for tracking**: no.
**Purpose**: App Functionality (only).

| Category | Type | What it is |
|---|---|---|
| Contact Info | Email Address | To sign in, reset the password, moderation notices |
| Contact Info | Name | First name or nickname on the profile |
| User Content | Photos or Videos | Post photos, profile photo |
| User Content | Other User Content | Captions, place names, bio, likes, report reasons |
| Identifiers | User ID | The Firebase ID kept with posts, likes and reports |

Not collected: location (on-device only), browsing history, search history,
purchases, diagnostics, usage data, contacts, health, financial info,
sensitive info. No data used to track you.

Privacy policy URL: https://muhatuf.github.io/L-/privacy.html.
Account deletion: in the app (Sortir → Havrais → your photo → Supprimer mon
compte), as guideline 5.1.1(v) asks.

## Apple: Age rating

| Question | Answer |
|---|---|
| Parental controls / age assurance | No |
| Unrestricted web access | No (links open Safari) |
| User-generated content | **Yes** (moderated: word filter, reports, hide author, 24 h review) |
| Messaging and chat | No |
| Advertising | No |
| Violence (all kinds) | None |
| Profanity or crude humour | None (filtered) |
| Sexual content or nudity | None |
| Alcohol, tobacco or drug use or references | **Infrequent/Mild** (bars and wine or beer events can appear in the agenda and places) |
| Mature or suggestive themes, horror, fear | None |
| Medical or treatment information | None (emergency numbers and defibrillator locations only) |
| Gambling, contests, loot boxes | No |

Apple works out the rating from these answers (likely 13+, which fits the
15+ rule for accounts).

## Apple: review notes

See [PUBLISHING 3b.7](../PUBLISHING.md#3b-testflight-and-the-app-store-99year):
moderation tools, contact (Pratique → Nous écrire, contact@zolamir.com), the
15+ terms ticked at sign-up, account deletion in the app, the demo account,
and why the app asks for Background App Refresh.
