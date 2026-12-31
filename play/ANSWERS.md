# Answers for the Play Console

Status: drafts for version 3.4, the one on `main`, 2026-12-31. The questions are from what could be found of Google's help pages, so the form may ask in another way. Whoever sends them is responsible for them. When the app changes what it does with data, change these, the [privacy policy](../site/expense-tracker/privacy/index.html) and the texts under Settings, About and legal together.

## Short ones

| Question | Answer |
|---|---|
| App or game, free or paid | App, free |
| Category | Finance |
| Ads | No |
| Everything can be tried without an account | Yes. Two things need something of the user's own: the chat an API key, the Google Drive backup a Google account |
| Financial features | "My app doesn't provide any financial features". It records what the user enters, without a connection to a bank, payments, loans or advice |
| Health features, news, government | No |
| Audience | 18 and over. Google's terms for Gemini Nano ask for it, and the app isn't made for children |
| Privacy policy | `https://www.djabari-dev.my.id/expense-tracker/privacy/` |
| Contact | `farhanf@djabari-dev.my.id` |
| Advertising ID | No, the app doesn't use it |
| Sign-in needed for the review | No. For the parts that need a key or a Google account, say that they are optional |
| Account creation, and deleting an account | The app has no accounts |

## Age rating

The questionnaire asks about the content. Choose the category for tools and other apps, not games or social networks.

| Question | Answer |
|---|---|
| Violence, fear, sex, bad language, drugs, gambling | No |
| Users can talk to each other or share content | No |
| The app shares the user's location with others | No |
| Purchases of digital goods | No |
| A web browser or search engine | No |
| Content made by an AI, if it asks | Yes, text. Only after the user connects an AI service with their own key. The AI is told to arrange the app and answer questions about it. A flag next to each answer reports it to the developer by email |

## Permissions

| Permission | Why |
|---|---|
| Internet, network state | Exchange rates, the AI service and the backup in Google Drive |
| Notifications | Reminders of bills. The app asks when they are turned on |
| Fingerprint and face | The app lock |
| Google's AICore | Gemini Nano, only after the user turns it on |
| Start after the phone does | To set the reminders again |
| Access to notifications | See below. Off by default |

It has no permission for the microphone, the camera, contacts, the location, files, SMS or exact alarms. Speaking uses the speech service of the phone. Photos and PDFs for a transaction come from the camera app and Android's own pickers, which hand over only what the user chose.

## Data safety

The developer receives nothing, except emails the user writes and sends. But Google also counts what an app sends to somebody else.

| Data | Leaves the phone | To whom | When |
|---|---|---|---|
| Messages in the chat, the layout, the date, the currency | Yes | The AI service the user connected with their own key | Only after the user connects it and sends a message |
| A line about a payment | Yes | The same | Only if the user taps for the AI to read it |
| Backups with all records and the attached photos and PDFs | Yes | The user's own Google Drive | Only after the user connects it |
| An answer of the AI that the user reports, and the version of the app | Yes, in an email from the user's own email app | The developer | Only if the user taps the flag and sends the email |
| Email address of the Google account | No, it is read from Drive and stays on the phone | | |
| How Gemini Nano is used: model of the phone, identifiers, errors | Yes, by Google's ML Kit | Google | Only after the user turns Gemini Nano on |
| Notifications, transactions, balances, names, attachments | No, apart from backups, and an attachment the user shares | | |
| Internet address | As with any website | The servers for exchange rates | Only with more than one currency |

- **Encrypted on the way:** yes, always HTTPS.
- **Deleting data:** in the app and by uninstalling it. Backups in the Drive by disconnecting the app there. The developer has no copy. Only an email with a report stays with the developer, and the user can ask for it to be deleted.
- **To decide in the form:** transfers that the user starts and expects don't have to be declared as shared, if the app says so clearly before. That fits the chat, the backup and a reported answer. The data ML Kit sends is the least clear case. **When in doubt, declare it:** "App info and performance" and "Device or other IDs", collected, optional, for analytics.

## Notification access

If there is a form for it, or a question in the review:

> The app's purpose is to record the user's expenses. With the user's consent, it reads notifications of bank and e-wallet apps that the user picks one by one, finds the amount of a payment and suggests it as an expense. The user checks and saves each one. The feature is off by default, and a text explains it before Android's own permission screen opens. Notifications of other apps are never read. Everything happens on the phone, nothing is sent anywhere, and a suggestion is deleted once it is saved or dismissed, or after 3 days. Without the permission, everything else in the app works.

A video for the review shows: Settings, Payments from notifications, the explanation, Android's screen, choosing one app, and a payment waiting to be checked.
