# Answers for the Play Console

Status: drafts for version 3.2, 2026-12-29. The questions are from what could be found of Google's help pages, so the form may ask in another way. Whoever sends them is responsible for them. When the app changes what it does with data, change these, the [privacy policy](../site/expense-tracker/privacy/index.html) and the texts under Settings, About and legal together.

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

## Data safety

The developer receives nothing. But Google also counts what an app sends to somebody else.

| Data | Leaves the phone | To whom | When |
|---|---|---|---|
| Messages in the chat, the layout, the date, the currency | Yes | The AI service the user connected with their own key | Only after the user connects it and sends a message |
| A line about a payment | Yes | The same | Only if the user taps for the AI to read it |
| Backups with all records | Yes | The user's own Google Drive | Only after the user connects it |
| Email address of the Google account | No, it is read from Drive and stays on the phone | | |
| How Gemini Nano is used: model of the phone, identifiers, errors | Yes, by Google's ML Kit | Google | Only after the user turns Gemini Nano on |
| Notifications, transactions, balances, names | No, apart from backups | | |
| Internet address | As with any website | The servers for exchange rates | Only with more than one currency |

- **Encrypted on the way:** yes, always HTTPS.
- **Deleting data:** in the app and by uninstalling it. Backups in the Drive by disconnecting the app there. The developer has no copy.
- **To decide in the form:** transfers that the user starts and expects don't have to be declared as shared, if the app says so clearly before. That fits the chat and the backup. The data ML Kit sends is the least clear case. **When in doubt, declare it:** "App info and performance" and "Device or other IDs", collected, optional, for analytics.

## Notification access

If there is a form for it, or a question in the review:

> The app's purpose is to record the user's expenses. With the user's consent, it reads notifications of bank and e-wallet apps that the user picks one by one, finds the amount of a payment and suggests it as an expense. The user checks and saves each one. The feature is off by default, and a text explains it before Android's own permission screen opens. Notifications of other apps are never read. Everything happens on the phone, nothing is sent anywhere, and a suggestion is deleted once it is saved or dismissed, or after 3 days. Without the permission, everything else in the app works.

A video for the review shows: Settings, Payments from notifications, the explanation, Android's screen, choosing one app, and a payment waiting to be checked.

## For the testers

> Thank you for testing! Please keep the app for at least 14 days without leaving the test, and open it now and then. Record a few real expenses, try a budget, and tell me what was confusing or missing. Your records stay on your phone.

Google asks afterwards how the testers were found, how they used the app, what they said, and what was changed. So write down their feedback with the date.
