# Google Play

Status: a plan from 2026-12-29. It is what [version 4](APP_FUNCTIONS.md) needs, because Gemini only uses apps from there. Nothing is submitted. Google's help pages couldn't be opened directly, only searched, so **every point has to be checked in the Play Console** before relying on it.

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
- **Data safety:** what leaves the phone, and why. Only what the user starts: messages to the AI service with their own key, the backup in their own Drive, and exchange rates.
- **Reading notifications** is the greatest risk. Google wants such access to be necessary for what the listing promises, and only after a clear consent. The app asks first, reads only chosen apps, and keeps everything on the phone. No page was found that forbids or allows it by name. If it is refused, the version for Play leaves it out.
- **Another app's name:** the listing doesn't name other expense apps.

## What is prepared

- **The listing:** texts in English and Indonesian, icon, banners and screenshots in [play](play/README.md)
- **The answers** for the declarations, and a text for testers, in [play/ANSWERS.md](play/ANSWERS.md)
- **Terms of service** in [site/expense-tracker/terms](site/expense-tracker/terms/index.html). They are only a draft, and have to be put on the website
- **The app bundle:** the release workflow builds it with the next release, signs it with the key of the releases, and keeps it with the run on GitHub, under "Artifacts"

The account, the key, the testers and every click in the Play Console are the owner's.

## Order

1. Account and testers, because they take the longest
2. The website with the terms, and a release with the bundle
3. Internal test, then the closed test. The first functions for version 4 can be built meanwhile
4. Request for the release, with the feedback of the test
5. The preview of the Connected Apps Platform. It was for developers in the US when it started, so applying early costs nothing, but it may not open in time
