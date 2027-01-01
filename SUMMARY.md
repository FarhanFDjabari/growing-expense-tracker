# The summary

Status: built for version 3.6, 2027-01-01. The code is in `summary/`, the screen in `ui/SummaryScreen.kt`, the styles and the script of the web page in `assets/summary/`.

A summary says what every account had at the start of a period and at its end, and everything that happened in between, like the consolidated statement of a bank. It also has income, expenses and net worth, both by category and by month, and who owes whom. It is for reading, such as when filling in a tax return, and can't be imported. What can be is in [CSV_FORMAT.md](CSV_FORMAT.md).

It is opened under "Your data" in the settings. The period is this month, the last one, any year with something in it, all time, or any two dates. It ends today at the latest, because nobody knows a balance of tomorrow.

## Two files, for two uses

| PDF | Web page |
|---|---|
| To keep, print or send | To look into |
| Sheets of A4 that look the same everywhere | Fits a phone, a tablet and a large screen, in light and dark |
| Every transaction of every account, in order | Accounts to open, a search, filters by kind, account, category and time, and other exchange rates |

Both are made from the same `Summary`, so their numbers can't differ.

## What the numbers mean

- **They add up.** For each account, the start plus what came in minus what went out is the end. For net worth, it is the start plus income minus expenses, plus "Corrections and other changes". Those are corrected balances, what an exchange gained or lost, and loans if they count as income and expenses.
- **Only what happened counts.** An unpaid bill is left out, like in every balance of the app.
- **A loan is as large as it was on the last day,** also if it has been paid back since.
- **The balance before the first transaction** of an account is its starting balance. The app doesn't know a date for it.
- **Other currencies** are converted with the rates the app has now, because it doesn't keep those of the past. Each account is in its own currency. In the web page, the user can enter the rate of any day, and everything is converted again.
- **It is no tax form.** The app knows what arrived, not the salary before tax or the tax that was withheld, and only what was recorded as an account.

The calculations for a day, `balanceOn`, `outstandingOn` and `netWorthOn`, are compared with the proven rules, and with each other (see [VERIFICATION.md](VERIFICATION.md)).

## The web page is safe to open

- It is one file that loads nothing and sends nothing. Its content security policy forbids every connection.
- Names and notes can come from an import, so they could be made to attack whoever opens the page. Every one is escaped, and the policy only allows the one script whose hash it names.
- Without the script, such as in the preview of an email app, everything can still be read.
- Neither file is encrypted. The screen says so before saving.

## Saving takes no time anybody has to wait for

Both files are written in the background, and the app can be used meanwhile. They are also finished if the user leaves the screen or the app. Measured on 2027-01-01 with an emulator without hardware acceleration, about 100 times slower than a fast computer:

| Transactions | PDF before | PDF now | Web page before | Web page now |
|---|---|---|---|---|
| 500 | 10.1 s | 3.7 s | 3.5 s | 2.1 s |
| 3,000 | 52 s | 20 s | 15.8 s | 9.2 s |

So on a current phone, a year should take about a tenth of a second. That is why there is no notification with the progress, which would also need a permission. The screen says "Saving…" for slow phones with many years.

What made the difference: a formatter of numbers is made once instead of for every amount, which helps the lists of the app as well, and a text that fits in one line of the PDF doesn't go through Android's layout of paragraphs.
