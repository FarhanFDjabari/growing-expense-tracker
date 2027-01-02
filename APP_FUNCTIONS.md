# Version 4: using the app from Gemini

Status: a plan from 2026-12-29. Steps 1 to 3 are built on `development-v4` and not released. What it says about Google was read on that day in [Android's documentation](https://developer.android.com/ai/appfunctions), which calls App Functions experimental.

## What changes for the user

"Add 45k for lunch from cash", "put my budgets at the top" or "remind me of bills at 8" can be said to Gemini, without opening the app and without an API key. The app does the work on the phone, by the same rules as today.

## How it works

App Functions are tools that an app offers to assistants on the phone. Android keeps a list of them, and an assistant picks one and calls it with values. The library is `androidx.appfunctions`, stable since 1.0.0.

- It needs **Android 16** or newer. On older phones the app stays as it is.
- Only assistants that Android trusts can call another app. Other apps can't.
- **Gemini only uses apps that are registered with Google.** That needs access to the developer preview of the Connected Apps Platform, the app in the same Google Play account, and an app bundle uploaded there. Until it is released on Google Play, only listed testers can use it, and only with the uploaded version. Google reviews it together with the release.

So the APK from GitHub alone can't be used by Gemini, whatever is built into it. According to [TechCrunch](https://techcrunch.com/2026/10/28/as-ai-agents-reshape-the-web-google-opens-gemini-and-search-to-more-apps/), the preview was only for developers in the US when it started in October 2026, with a waiting list. Google's own pages, as far as they were read, don't name the countries.

## The functions

Few and narrow, because an assistant picks wrongly between many similar ones.

| Function | Takes | Does |
|---|---|---|
| Add a transaction | Amount, income or expense, and if said: category, account, note, date, currency | Matches the names on the phone, as the quick entry does, and records it |
| Change a setting | One of the names and values the chat already has | The same as in the chat. What needs the user opens the real switch |
| Show a part, or take it away | A part of the catalog, and if said: a screen, a place | Adds, moves or removes it, checked by the same rules as a change by chat |
| Choose a ready-made layout | Its name | Replaces the layout |
| Undo | Nothing | Takes back the last change made this way |
| Open a screen | A feature | Opens the app there |

**The layout is changed in small steps** and not as one large JSON. The instructions for that JSON have about 20,000 characters, and Google says that assistants may not read long descriptions. Small steps also need no API key, because Gemini does the thinking. The chat in the app stays as it is.

[Google's policy](https://developers.google.com/connected-apps/connected-apps-policy) leaves no other way: an app may not have functions that hand out a schema or run any command, and it may not pass a request on to another AI.

## Rules

1. **Off until the user turns it on.** One switch in the settings turns on all functions. It says that what is said to Gemini goes to Google.
2. **No balance, total or list of transactions is given out.** Google's guidelines don't allow functions that return financial details, and this app has never told an AI any.
3. The answer to a new transaction says only what the user said themselves, and that it is recorded.
4. **Gemini asks before anything is recorded or changed.** The policy wants a confirmation for tools that change what is stored. So it stays as it is today: nothing an AI understood is saved without a yes.
5. If an account or category doesn't match clearly, nothing is guessed. The payment waits in the app to be checked, like one found in a notification.
6. Everything can be undone. Nothing can be deleted, imported or exported, and the app lock can't be changed.
7. While the app is locked, a transaction can be added, as in the quick entry, but the answer names no account or category. Layout and settings can't be changed.
8. Every call goes through what is there already: `LedgerStore`, `SettingsDesk`, `InterfaceStore` and the validator. An assistant gets no way around a rule.

## Order

1. **A test of the path:** the switch, adding a transaction and undo. Built, see [below](#step-1). It can be tried on a phone with `adb` and with Google's test assistant, without Gemini and without Google Play.
2. **Settings,** and opening a screen. Built, see [below](#step-2).
3. **The layout.** Built, see [below](#step-3).
4. **Gemini:** register the app, upload a bundle, and try it with real sentences in English and Indonesian.

Steps 1 to 3 need nothing from Google. Step 4 does, and access can take a while, so it is worth applying at the beginning.

## Step 1

The switch is in the settings, below the app lock, and only there on phones with App Functions. Until it is on, Android lists the functions as disabled, and the app refuses them as well.

- [`Assistant`](app/src/main/kotlin/dev/djabari/growingexpensetracker/assistant/Assistant.kt) does the work and holds the rules. It knows nothing of App Functions, so it is tested without a phone.
- [`AssistantFunctions`](app/src/main/kotlin/dev/djabari/growingexpensetracker/assistant/AssistantFunctions.kt) is what Android calls. Its comments are what an assistant reads about each function.
- A payment that isn't clear waits with those from notifications, for up to 3 days. The words for its account and category are kept with it, which is version 16 of the database. Version 15 is that of 3.4 on `main`, so a test build of this branch from before 2026-12-31 has to be uninstalled first.
- Every recorded payment shows a notification with a button to undo it. While the app lock is on, it shows neither the amount nor the note.
- The assistant can only undo its own last change, within an hour, and only if it wasn't changed since.

**What isn't enforced yet is rule 4.** Version 1.0.0 of the library can't tell an assistant that a function needs a confirmation. That only comes with 1.1.0, which is an alpha. Until then it is up to the assistant whether it asks first, and the notification is what the user can rely on. This has to be settled before anything is released.

**What was found out on emulators:**

- On Android 17 the whole path works, also while the app is closed, and with the version shrunk by R8.
- Android only knows the functions some time after an installation. On the emulator it took more than 2 minutes. The app keeps trying to turn them on for over 5 minutes, and again whenever it is opened. In the background, Android freezes the app before that. So a function that comes with an update may only work after the app was opened once.
- The first image of Android 16 showed the switch, but never listed the functions, and has no `adb` command for them. Whether real phones with Android 16 do hasn't been tested.
- The amount is a text such as "45000". As a number, 45000 without decimals was refused, and that is how most amounts in rupiah are said.

To try it with `adb`, on Android 17, after turning on the switch (`dev.djabari.growingexpensetracker.dev` is the preview build, and without `.dev` it is the released app):

```bash
adb shell cmd app_function list-app-functions --package dev.djabari.growingexpensetracker.dev
```

```bash
adb shell "cmd app_function execute-app-function --package dev.djabari.growingexpensetracker.dev --function 'dev.djabari.growingexpensetracker.assistant.AssistantFunctions#addTransaction' --parameters '{\"amount\":\"45000\",\"type\":\"expense\",\"note\":\"lunch\",\"account\":\"cash\"}'"
```

```bash
adb shell "cmd app_function execute-app-function --package dev.djabari.growingexpensetracker.dev --function 'dev.djabari.growingexpensetracker.assistant.AssistantFunctions#undoLastChange' --parameters '{}'"
```

## Step 2

- **`changeSetting`** changes what the chat can change, by the same rules and the same values. The app lock and this switch itself aren't among them. What needs a permission, a folder or an account isn't changed. Instead, the answer has the place in the app where the user can do it.
- **`openScreen`** gives the assistant something that opens the app at one of 12 screens. The app can't open itself from the background, so whether it opens is up to the assistant. A locked app asks to be unlocked first.
- **`undoLastChange`** takes back the last payment or setting. A setting that was already so, or that needs the user, leaves nothing to undo, so "undo that" never reaches something older.
- While the app is locked, no setting can be changed or taken back.
- The answer doesn't say what a setting was before. If only the user can turn something on and it is on already, the answer does say that it is on.
- The lists of settings and screens are written once more for the assistant. A test compares them with what the app has.

```bash
adb shell "cmd app_function execute-app-function --package dev.djabari.growingexpensetracker.dev --function 'dev.djabari.growingexpensetracker.assistant.AssistantFunctions#changeSetting' --parameters '{\"setting\":\"reminder_time\",\"value\":\"20:00\"}'"
```

```bash
adb shell "cmd app_function execute-app-function --package dev.djabari.growingexpensetracker.dev --function 'dev.djabari.growingexpensetracker.assistant.AssistantFunctions#openScreen' --parameters '{\"screen\":\"budgets\"}' --pending-intent-path property/androidAppfunctionsReturnValue"
```

## Step 3

- **`showPart`** puts one of 12 parts, such as the budgets or the next bills, on a screen. A part that is somewhere else moves there. It can go to the top, to the bottom or below another part. **`hidePart`** takes one away. **`chooseLayout`** replaces everything with one of the four ready-made layouts.
- **The assistant never gets the layout.** Titles of screens can be personal. It names a screen by what it is for, such as "start" or "accounts", and [`Steps.kt`](app/src/main/kotlin/dev/djabari/growingexpensetracker/spec/Steps.kt) finds the one that is meant: a tab with that icon first, then the screen where that feature is.
- If there is no such screen, a part that belongs there gets a new tab, up to 5. Anything else is refused, or there would be a tab called "Budgets" with only bills in it. A tab that has nothing left goes away, as with a change by chat.
- Every result goes through the same corrections and the same validator as a layout from the AI. A test takes every possible step on all ready-made layouts, and more steps on many of the results.
- **Undo** by the assistant takes back one step. The button of the notification takes back all steps since the assistant began, within an hour of each other. If the user has changed the layout since, neither does anything.
- The undo button in the chat disappears after the assistant changed the layout. It would otherwise take back the wrong change.
- What it can't do: single budgets or accounts, periods, titles, forms, pages of a budget or account, and currencies. The chat in the app can.

```bash
adb shell "cmd app_function execute-app-function --package dev.djabari.growingexpensetracker.dev --function 'dev.djabari.growingexpensetracker.assistant.AssistantFunctions#showPart' --parameters '{\"part\":\"budgets\",\"screen\":\"start\",\"position\":\"top\"}'"
```

## Open

- **Google Play.** Decided on 2026-12-29: the app goes there. The way is in [PLAY.md](PLAY.md).
- **Whether everything is allowed.** An app is registered in one category, and may only offer what fits it. Adding an expense should fit an app about money. Changing its layout may not. The guidelines also speak against functions that *require* financial details. An amount the user says is probably fine, but only Google's review can tell.
- **Data at rest.** The policy wants it encrypted. The app leaves that to Android, which encrypts the storage of the phone. Whether that is enough has to be found out.
- **It may change.** Google still calls it an experimental preview.
