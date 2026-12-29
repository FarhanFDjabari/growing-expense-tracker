# Payments from notifications

Status: built, 2026-12-25. Tested with made-up texts only. How the app fills in payments that a bank or wallet app shows. The code is in `payments/`, the screens in `ui/PaymentScreens.kt`. Rule 28 in [PLAN.md](PLAN.md) says what it may do.

## How it works

1. The user turns it on in Settings: first Android's own permission, then the apps to read. Without a chosen app, it does nothing.
2. When a chosen app shows a notification, the phone looks for a payment in its text. Android wakes the app for this, so it also works while the app is closed. If Android had stopped the app, what is still shown is read as soon as Android starts it again. For this, the app remembers when the last notification it read was shown, for each chosen app.
3. A payment waits in the app. Every screen says how many there are.
4. The user saves, edits or dismisses it. Its text is deleted at that moment.
5. What still waits after 3 days is deleted, unsaved. This happens when the app is opened, and at most once an hour when any app shows a notification, so it also works while the app is closed. If the permission was taken back, it happens the next time the app is opened.

The app sends nothing anywhere. The AI is not involved, even if it is connected. If backup is on in Android's own settings, a payment that still waits is part of that copy, like everything else in the app's database.

## What is recognized

`PaymentReader` uses fixed rules, in English and Indonesian.

| Part | Rule |
|---|---|
| Amount | The first number next to the currency, such as `Rp45.000`, `IDR 45,000.00` or `$12.50`. With several currencies in use, the main one is looked for first, and an account in the right currency is offered. An amount after words such as "saldo" or "balance" is skipped |
| Direction | Income after words such as "received", "diterima" or "refund". Otherwise an expense |
| Name | What follows "at", "to", "ke", "di", "from" or "dari". It becomes the note |
| Not a payment | Texts with words such as "OTP", "promo", "gagal", "declined" or "tagihan" |

- **Source:** the one used last for a payment from this app. The first time, a source with the app's name, otherwise the one used last.
- **Category:** the one used last with the same note.

## Known limits

- A notification that comes while the app is stopped, and is gone before Android starts it again, is missed.
- Some phones stop apps for good to save the battery. On a Samsung phone, the app has to be in the list of apps that never sleep.
- The rules were written without real notifications. Expect to add words once there are some.
- A purchase that two apps report, such as a bank app and an SMS, is found twice. Dismiss one.
- The same text again within 10 minutes counts as one payment, because apps update their notifications.
- An app installed outside a store is restricted from Android 13 on: the user first has to choose "Allow restricted settings" in its app info.
- Google Play only allows this permission for apps that need it for their main purpose. That has to be checked before a release.
