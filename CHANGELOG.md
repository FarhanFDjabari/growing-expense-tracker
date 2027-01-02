# Changelog

What is new for people who use the app. The section of a version is also the text of its release on GitHub.

## 3.7

**This version is a new app for Android,** because it has a new package name: `dev.djabari.expensetracker`. It doesn't update the one you have, and your data doesn't come along by itself. To move:

1. In the old app, open the settings and choose "Export everything as SQLite" under "Your data".
2. Install this version. Both can be on your phone at the same time.
3. On its first screen, tap "Restore from a file" and choose what you exported. Your records, budgets, layout and attachments are in it.
4. Set up again what belongs to a phone: your API key, Google Drive, notifications, the app lock, Gemini Nano and widgets.
5. Compare your balances, and uninstall the old app after that.

Everything else is as in 3.6.

## 3.6

- **Add a transaction from a receipt.** Tap the receipt next to the microphone in the form for a new transaction, and take a photo or choose a picture or PDF. The app fills in the total, the day, the shop and what you paid with, and attaches the receipt. Check it, then save.
- **In the quick entry, too.** Hold the add button, or open it from the widget or the tile, and tap the receipt there. What was read comes back as a card, and you can write what is wrong, such as "no, 50k". You never leave the app you were in.
- **Or share it from another app,** such as the confirmation of a payment. Choose "Add from receipt" in the list of apps.
- **It is read on your phone.** The first time, Google Play services downloads what is needed for that. If Gemini Nano is on, it helps by itself. An AI that you connected only gets the text, never the picture, and only if you tap for it.
- **Nothing counts twice.** If you already recorded a payment with the same amount on that day, the app offers to attach the receipt to it.
- **A summary of any period.** What every account had at the start and at the end, and everything in between. Also your net worth, your income and expenses by category and by month, and who owes whom. Useful when you fill in your tax return, for example. You find it in the settings, under "Your data".
- **You choose the period:** this year or an earlier one, this month or the last one, all time, or any two dates.
- **As a PDF** to keep, print or send.
- **Or as a web page** to look into. Search it, filter it, open each account, or tap a month or a category to see its transactions. It fits a phone as well as a large screen, and needs no internet. If you use several currencies, you can enter other exchange rates in it.
- Neither file is encrypted, so take care where you save it and who gets it.

## 3.5

- **Tabs remember where you were.** Open an account, look at another tab and come back: the account is still open.
- **Tap the current tab to go back to its start.** That closes what is open in it. Tap it again to scroll to the top.
- **See where you get to when you swipe back.** From Android 14 on, the screen below appears while you swipe, and stays away if you change your mind. This also works in the settings and the chat.
- **Fixed:** the keys for an amount could move while the phone's keyboard was closing, so a quick tap could miss.

## 3.4

- **Attach photos and PDFs to a transaction,** such as the slip to your salary or the receipt to an expense. At the end of its form, take a photo, choose a picture, or choose a PDF. A paperclip in the lists shows which transactions have something attached. Tap an attachment to see it large, share it or delete it.
- **In your backup, too.** Each file is saved once next to your backups, in your folder or in Google Drive, and comes back when you restore one. If any is missing, you see that before anything is replaced. Android's own backup leaves attachments out, because it only has room for a little, so turn on one of the app's backups to keep them.
- **"Export everything as SQLite" is a ZIP file** if you have attachments, with all of them inside. You can import it again. CSV and Excel stay without files.
- A photo is made smaller, but stays readable. Where it was taken is removed from it. A PDF stays exactly as it is and can have up to 10 MB.
- **The arrow of your expenses is red** on the card with your income and expenses, like the green one of your income.
- After allowing Google Drive again, the backup goes on with the files it had, instead of starting new ones next to them.

## 3.3

- **Report an answer of the AI.** If the chat writes something offensive, harmful or wrong, tap the flag next to it. Your email app opens with that answer, and you can add what is wrong. Nothing is sent before you send the email.
- **Fixed:** the summary in the charts could show another percentage for a category than the chart below it, such as 55% and 56%. Both are rounded the same way now.

## 3.2

- **The automatic backup saves a SQLite file now,** no longer a CSV, in the folder on your phone and in Google Drive. It is the same file as "Export everything as SQLite". The next backup replaces today's CSV. Older CSV backups stay until newer ones take their place, and you can still restore them.
- **Choose the Google account for your backup.** Connecting Google Drive now always asks which account to use. Before, the app silently took the first one again, also after you had turned the backup off. "Use another account" changes it directly. Your backups in the other account stay there.
- Restoring from Google Drive asks for the account too, if the backup is off on this phone.
- **Expenses are red** in the quick entry and in suggested payments as well.

## 3.1

- **Export to Excel.** A real Excel file with a sheet each for your transactions, accounts and budgets. Dates and amounts are ready to sort, filter and add up, and emoji and accents look right in every spreadsheet. You find it next to the other exports in the settings.
- **Only some transactions:** pick them in a list, tap the export button and choose Excel or CSV.
- The Excel file is for reading and calculating. To move your data to another phone, or as a backup, use the CSV or SQLite export as before.
- If you try to import an Excel file, the app now says what to do instead.

## 3.0

Until now, the chat could change your tabs, screens and forms. In version 3 it can also change what you see when you tap a budget, an account or a category. Updating keeps everything you recorded and your layout.

### Pages you can change by chat

- **The page of a budget, an account or a category** can be the way you want it. Write "on my account pages, show the chart first and hide the transfer buttons", or "for a budget I only want to see what is left and the transactions".
- **For one or for all.** "For my Food category, only show the months and the total" changes just that one. If the app has to know which one you mean, it asks.
- **Nothing disappears by surprise.** Before a part is left out, the app asks. "Set all pages back to normal" brings everything back.
- As before, this needs your own API key for Gemini or another AI service. Without one, the pages stay as they were.

### One undo, one backup

- **Undo takes back everything the last message changed,** the layout and the settings together.
- **A backup now also brings your settings.** What needs a permission, a folder or an account is listed after the import, so you can turn it on yourself. The lock is never in a backup. Older versions can still read these files.

### Transactions

- **Expenses are red in the lists,** as income is green, and so is what a transfer takes out of an account. Bills that aren't paid yet stay gray.
- **Skip a payment right from "Upcoming"** in the history, without opening the bill first.
- **Payments from notifications are caught up.** If Android had stopped the app when a bank showed a payment, the app now reads it as soon as it runs again, as long as the notification is still there.

### Export

- **Fewer strange symbols in the CSV.** Some programs showed letters such as "ï»¿" at the start of the file and "Â·" in names and notes. The app doesn't add these characters any more. If you use emoji or accents yourself, tell your spreadsheet to open the file as UTF-8. In Excel, that is under Data > From Text/CSV.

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
