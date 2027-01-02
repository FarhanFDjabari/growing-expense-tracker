# Google Play

Status: a plan from 2026-12-29, updated on 2026-12-31. **There is no account, and none is planned soon.** Everything that can be made without one is ready in [play](play/README.md), and [the checklist](play/CHECKLIST.md) starts at the account. What is prepared is for version 3.4, the one on `main`. [Version 4](APP_FUNCTIONS.md) would need Google Play as well, because Gemini only uses apps from there. Nothing is submitted. Google's help pages couldn't be opened directly, only searched, so **every point has to be checked in the Play Console** before relying on it.

## What fits already

| Google asks for | The app |
|---|---|
| A recent target version | 37 |
| An app bundle (`.aab`) | `./gradlew :app:bundleRelease` |
| A key for signing: RSA with at least 2048 bits | The key of the releases has 4096 |
| A privacy policy on the web | [site/expense-tracker/privacy](site/expense-tracker/privacy/index.html), has to be up to date with every version |
| No ads, no tracking, no account | None of them |

## The key

Google signs what people get from Play. It has to be **the key of the releases on GitHub,** given to Google when the app is created there (Play App Signing, "use an existing key"). Then someone can change between the two without losing their data, and Google Drive goes on working, because Google knows the app by that key. With a new key made by Google, neither would work. This can't be corrected later, so it comes first and is done by the owner.

## The account

- A **personal account** is meant for an individual. If it was created after 13 November 2023, a closed test comes before the release: at least **12 testers for 14 days without a break,** then a request with questions about the test. More than 12 are better, because one who leaves counts as if they had never been there. Google also looks at whether they really used the app. **This applies here:** there is no older account (2026-12-29).
- An **organization account** needs a D-U-N-S number. Google asks for one for financial products such as banking, loans, trading and crypto. This app only records what the user enters, so a personal account should do. In Google's forum someone reports an app for shops that was taken for a financial one anyway.

## Declarations

- **Financial features:** every app has to fill this in. The app has no bank connection, payments, loans or advice, so "My app doesn't provide any financial features" fits best.
- **Data safety:** what leaves the phone, and why. Only what the user starts: messages to the AI service with their own key, the text of a receipt if they tap for that, the backup in their own Drive, and exchange rates.
- **Reading notifications** is the greatest risk. Google wants such access to be necessary for what the listing promises, and only after a clear consent. The app asks first, reads only chosen apps, and keeps everything on the phone. No page was found that forbids or allows it by name. If it is refused, the version for Play leaves it out.
- **Another app's name:** the listing doesn't name other expense apps.

## What is prepared

- **The listing:** texts in English and Indonesian, the text for the first release, icon, banners, and screenshots of a phone and a tablet in [play](play/README.md)
- **The answers** for the declarations and the age rating in [play/ANSWERS.md](play/ANSWERS.md)
- **The closed test:** the invitation, a table for feedback, and the questions Google asks afterwards in [play/TESTING.md](play/TESTING.md)
- **Terms of service** in [site/expense-tracker/terms](site/expense-tracker/terms/index.html). They are only a draft, and have to be put on the website
- **The app bundle:** the release workflow on `development-v4` builds it, the one on `main` doesn't yet. It signs it with the key of the releases, and keeps it with the run on GitHub, under "Artifacts"

The account, the key, the testers and every click in the Play Console are the owner's.

## Open points

To settle before the first version is sent to Google:

- **Reporting what the AI wrote.** Google wants apps with a chatbot as a central feature to have a way to report offensive answers inside the app. The chat here only arranges the app and needs the user's own key, but it does show text the AI wrote, and no exception for that was found. **Done in version 3.3:** a flag next to each answer opens an email to the developer with that answer. If the review wants a report that doesn't need an email app, that would need a server, which the app doesn't have.
- **Which version goes first.** Everything prepared is for 3.4, without the functions for assistants, and that also gives the review less to question. If a version with them goes there, the texts, the answers, the privacy policy and the terms have to say so before. From 14 April 2027, Google's rules name such functions: they may not deceive an assistant, get around security or disturb other apps.
- **Notification access** may be refused, see above.

## Order

[The checklist](play/CHECKLIST.md) has every step. The account and the testers take the longest. After the release comes the preview of the Connected Apps Platform. It was for developers in the US when it started, so applying early costs nothing, but it may not open in time.
