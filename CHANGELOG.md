# Changelog

What is new for people who use the app. The section of a version is also the text of its release on GitHub.

## 2.3

- **Lock the app** with your fingerprint, your face or the PIN of your phone. It is in the settings, and off until you turn it on. The app locks again a minute after you leave it. While the lock is on, widgets, reminders and the list of recent apps show no amounts. The quick entry still works without unlocking, but doesn't show your accounts and categories. The lock hides your data and doesn't encrypt it.
- **Skip a payment.** If you pause a subscription for a month, tap Skip next to its bill. The next bill comes as usual. The form of a subscription has it too, and so does the form of a repeating transaction, for its next date.
- **Skipped payments stay in the history,** marked as skipped, and count in no total. If you skipped one by mistake, open it and tap "Pay it after all".
- The import of another app's backup brings its skipped payments, too. Until now they were left out.
- A backup with a skipped payment can't be read by older versions, which would show it as an overdue bill.

## 2.2

- **Budgets from Cashew are right now.** Until this version, the import ignored expenses that you had excluded from a budget, that belonged to another budget, or that were paid from an account the budget doesn't count. So some budgets looked overspent although they weren't. Balances were always right.
- The import now compares every budget with Cashew, in every period, and names those that differ.
- **Take an expense out of a budget.** An expense now shows the budgets it counts in. Tap one to leave it out.
- **A budget for certain accounts.** Choose which accounts count when you add or edit a budget.

If you imported a Cashew backup before: import a new one, which replaces everything in the app, or take the expenses out of the budget yourself.

## 2.1

- **The small widget says more.** Also when it is only one row high, it shows what you can spend per day until the period ends, when the period starts and ends, and the percentage. The large one shows the dates, too. The add button is only on the large one and on one of a single cell. Sizes and distances are clearer.
- **Tapping the widget** opens the budget it shows, not the start of the app.
- **Fixed:** the microphone in the quick entry was black in dark mode, and so were the arrows of the calendar that opens from there.
- **Fixed:** the keyboard covered part of that calendar.
- The privacy text in the app says more exactly what a connected AI service gets when you change settings by chat.

## 2

Version 2 makes entering money much quicker, keeps your data safe in your own Google Drive, and can be changed almost entirely by chat. Updating from version 1 keeps everything you recorded.

### Entering transactions

- **Write or say it in one line,** in English or Indonesian: "lunch 45k from cash", "makan malam jam 7 45rb pakai gopay". The app fills in the rest.
- **A chat box for quick entries.** Hold the add button, and only a box opens. You see what was understood before anything is added, and correct it by writing "no, 50k". It also opens from a widget, a tile in the quick settings, the app icon or, if you turn it on, by shaking the phone.
- **Gemini Nano,** on phones that have it, works out lines such as "dinner 300k shared by 4". It runs on the phone and is off until you turn it on.
- **Time of day** for transactions, filled in by itself for those of today.

### Looking at your money

- A pie chart of your spending, a spending summary, and any period for every card, also with dates of your own.
- **Several currencies,** one for each account and budget, with exchange rates.
- **Transfers** are easy to recognize: one entry with what left and what arrived.
- **Pick several transactions** by holding one, then delete them or export them as a table.

### Keeping it safe

- **Backup to your own Google Drive,** and restoring it on another phone.
- Automatic backups keep the last 3 files, and you choose how often a new one starts.
- **Bill reminders,** made on the phone itself.
- A prepared file or a broken server can no longer freeze the app with absurd numbers or endless answers.

### Changing the app

- **Settings by chat,** such as "remind me 3 days before". What needs an account or a permission is always turned on by you.
- **Indonesian** next to English.
- The app is much smaller: 3.4 MB instead of 11.

### Good to know

- For Android 8.0 and up. Download the APK below and open it on your phone. Android may warn about it, because it doesn't come from Google Play and can read notifications if you allow that.
- The AI chat needs your own API key, for Gemini, OpenRouter or another service. Everything else works without one.
- Gemini Nano reports to Google how it is used, but not what you write. Google allows it only from the age of 18.

## 1

The first version: an expense tracker whose interface starts small and grows with what you need.

- Four ready-made layouts, or one that you describe to an AI in the chat, with your own API key.
- Income, expenses and transfers, with accounts, categories, notes and search.
- Budgets that count by themselves, monthly, yearly or with dates of your own.
- Bills, subscriptions that repeat, and money lent and borrowed.
- Payments found in the notifications of apps you choose, read only on the phone.
- Export and import, also from Cashew and from the CSV files of other apps, and an automatic backup to a folder.
- A widget for a budget.
