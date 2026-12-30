# From no account to Google Play

Status: 2026-12-30, nothing started. Every step here is done by the owner. The Play Console may name or order things differently, because Google's help pages could only be searched. Why each step is needed is in [PLAY.md](../PLAY.md).

## Before anything else

- [ ] Check that everything here still fits the app: texts, pictures, [answers](ANSWERS.md), [privacy policy](../site/expense-tracker/privacy/index.html). It was made for version 3.3, the one on `main`. What is only on `development-v3` isn't in it
- [ ] Look at [Google's list of policy changes](https://developer.android.com/distribute/play-policies)
- [ ] Settle the open points in [PLAY.md](../PLAY.md#open-points)
- [ ] Put the folders of [site](../site/README.md) on the website, with the terms, and open both addresses in a private window

## The account

- [ ] Create a **personal** account at play.google.com/console, pay the fee once, and confirm identity, phone number and address. Google shows a name and country in the store, so check what else before you confirm
- [ ] Set the public contact to `farhanf@djabari-dev.my.id`
- [ ] Find at least 15 testers with an Android phone and a Google account. [TESTING.md](TESTING.md) has the invitation

## The bundle

- [ ] Bring the workflow that builds the bundle to `main`. It is only on `development-v3` so far, in [release.yml](../.github/workflows/release.yml). If what is new there isn't ready by then, take only that file, on a branch from `main`
- [ ] Release a version from `main` with it, with a new `versionCode`. It is with the run on GitHub under **Actions > Release > Artifacts**, as `app-bundle-v…`. GitHub deletes it after 90 days
- [ ] Keep a copy of the signing key and its password in two safe places. Without it, nobody who installed the app from GitHub can update

## The app in the Play Console

- [ ] Create the app: name from `title.txt`, English (United States) as the default language, app, free. **A free app can't become a paid one later**
- [ ] **Before the first upload:** Play App Signing, "use an existing key", and the key of the releases on GitHub. This can't be corrected later. Google gives a tool that encrypts the key for the upload. Never send the key itself
- [ ] Fill in the declarations with [ANSWERS.md](ANSWERS.md)
- [ ] Main store listing: texts, icon, banner, phone pictures, and `tablet-…` for both sizes of tablets
- [ ] Add Indonesian as a translation, with the files in `id`
- [ ] Category **Finance**, and the address of the website

## The tests

- [ ] Internal test with the bundle and your own phone. Install it **over the version from GitHub**: if Android refuses, the key is wrong, so stop here
- [ ] Connect Google Drive in that version, and open a backup from the GitHub version
- [ ] Closed test with the testers, for at least 14 days without a break. Use `new.txt` as the release notes
- [ ] Note their feedback in the table in [TESTING.md](TESTING.md), and release at least one fix from it

## The release

- [ ] Apply for production with the answers prepared in [TESTING.md](TESTING.md)
- [ ] Release to a part of the users first, such as 20 %, and look at the crashes after a few days
