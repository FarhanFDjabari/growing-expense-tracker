# Export and import

Status: built, 2026-12-25. How export and import work. The code is in `transfer/`, the screens in `ui/ImportScreen.kt`. Rule 25 in [PLAN.md](PLAN.md) says what an import may do.

The automatic backup writes the same content [as a SQLite database](#as-a-sqlite-database), as `expense-tracker-backup-<date>.sqlite`. Up to version 3.1 it was the CSV, which can still be restored. See rule 26 in [PLAN.md](PLAN.md).

## The app's own export

One file that a spreadsheet can open, and that restores everything exactly: settings, layout, sources, categories, budget posts, transactions and the exchange rates they need. The chat and the API key are not in it.

- UTF-8, with commas. There is no mark of UTF-8 at the start, because some programs show it as `ï»¿`. Files from before version 3.0 have it, and both can be imported. The export adds no such characters itself: the dot between a title and a note from an import becomes a hyphen, and in the layout they are written as `\u00b7`. Names and notes with an emoji or an accent stay as they are. A program that shows them as strange letters, such as Excel, has to be told that the file is UTF-8.
- Reading also accepts semicolons, tabs and decimal commas, because spreadsheets change them.
- The first column, `record`, says what a row is: `settings`, `layout`, `source`, `category`, `budget`, `transaction` or `rate`.
- Rows refer to each other by ID (`source_id`, `category_id`, `repays_id` and so on). The columns with names are only for people. Changing a name there changes nothing.
- Amounts are decimal numbers, such as `12.50`. Dates are `2026-12-25`. A transaction's `time` is `19:30`, or empty if nobody knows it. Older versions of the app ignore it.
- Text that starts like a formula gets an apostrophe in front, so a spreadsheet doesn't run it. Reading removes it.
- `currency` is what a source or budget is in. An empty one means the main currency, which is the `name` of the `settings` row. On a transaction it is only for people, because it follows from the source. `arrived` is what a transfer brought to a source in another currency.
- `budget_source_ids` are the sources a budget counts. Empty means all, and `none` means that it counts none any more. `not_in_budget_ids` are the budgets an expense was taken out of. `skipped` is `true` for an unpaid bill that doesn't have to be paid any more.
- The `notes` of the `settings` row say how the app was set up, as JSON with the names in `ai/AppSettings.kt`, such as `{"shake":"on"}`. What is off isn't in it, because an import turns nothing off. What needs a permission, a folder or an account is only shown, and the user turns it on. The app lock is never in it. Older versions of the app ignore it.
- `attachments` names the pictures and PDFs of a transaction, as JSON: the name, the type, the SHA-256 of the content and the size. The files themselves aren't in a CSV. On the phone they came from, they are found again. Older versions of the app ignore the column. See [ATTACHMENTS.md](ATTACHMENTS.md).
- A `rate` row says that 1 `name` is `rate` in `currency`. With a date it is from the public table, without one it is the user's own.
- The `id` of the `settings` row is the version of the format, and always the lowest that is enough, so older versions of the app can read as many files as possible: 4 if a payment was skipped, 3 if a budget leaves something out, 2 with several currencies, and 1 otherwise. A newer version is refused, because an app that ignores what it doesn't know would show other totals.

Everything goes through `calculation.Ledger` before it replaces anything. A file with a mistake is refused as a whole, and the app names the line.

If the file has no usable layout, the current one stays, but asks again for every source, category and budget post it points to. The old IDs could belong to other items now.

### As a SQLite database

The same content with one table for each kind of row: `settings`, `layout`, `sources`, `categories`, `budgets`, `transactions` and `rates`, with the same columns. It is for asking questions with SQL, and can be imported like the CSV. Every value is text, so an amount stays exact, and there are no apostrophes. The app's own database file isn't used for this, because its tables change between versions.

If there are attachments, the export is a ZIP file with `expense-tracker.sqlite` and a folder `attachments`. It can be imported as it is. The files in `attachments` are stored without compression, because they are compressed already. The names of the files are for people: which one is which is known from the content, so renaming one changes nothing.

### As an Excel file

For reading and calculating, not for restoring. `transfer/ExcelExport.kt` says what is in it, and `transfer/Workbook.kt` writes the file by hand, because the usual library is larger than the app.

- **Three sheets:** transactions, accounts with their balance, and budgets. The first row stays in view and has filters.
- Names instead of IDs, and everything in the language of the app.
- Amounts, dates and times are real ones, so Excel can add them up, sort them and show them the reader's way. An expense is below zero. Excel only keeps 15 digits.
- An `.xlsx` says itself which characters it uses, so emoji and accents are right in every program. Text can't run as a formula, so there are no apostrophes.
- The app doesn't read Excel files. If one is opened for an import, it says to save the table as CSV.

### Some transactions

Transactions that are picked in a list can be exported alone, as an Excel file with one sheet or as CSV (`transfer/SelectionCsv.kt`). The CSV is a table for people and spreadsheets, with names instead of IDs and expenses below zero. It has no settings, layout or balances, so the app doesn't take it for a backup.

## A backup from Cashew

Cashew can save its data as a file that ends in `.sql`, which is a SQLite database. It says more than Cashew's CSV, so the app has nothing to ask. The code is in `transfer/ForeignDatabase.kt`, written from the tables of Cashew's version 46 and not from its code.

| In Cashew | Here |
|---|---|
| Account | Source. A balance correction before anything else in it is its starting balance |
| Subcategory | A category that names both, such as "Food · Coffee" |
| Two lines of a transfer | One transfer. Between currencies it has both amounts. If they differ in one currency, a correction has the rest |
| Lent and borrowed, also in parts | Loans and their repayments, the oldest loan first |
| Upcoming, subscription, repeating and not paid | Bills with their due date and schedule |
| Skipped payment | A skipped bill on the day it was due |
| Budget by month, year or own dates | The same, with its categories and accounts, or with the expenses picked for it |
| Expense excluded from a budget | The same |
| Budget that ignores expenses of other budgets or of goals | Those expenses are taken out of it, one by one |
| Goal | A note on its transactions |
| Currency of an account or budget | The same. The selected account's is the main one, and rates the user entered stay theirs |

Before anything changes, the app shows the balance of every account and says whether each is the same as in Cashew. It also compares what every budget shows in every period with what Cashew counts, and names the ones that differ. It also lists what is left out or different: archived budgets, budgets for income or for periods such as a week, limits for single categories, budgets that also count income, loans or corrections, intervals such as every 3 months, loans that were repaid in another currency, and accounts in something that isn't a currency.

## Tables from other apps

The first line has to name the columns. The user matches them to what the app knows. Only date and amount are required. The app proposes a column for each from its name, and for some also from what is in it. The columns of a Cashew CSV are found without help, but its backup says more (see above).

- **For every transaction:** date, amount, income or expense, category, source, second account for transfers, title and notes. The title comes first in the notes.
- **For budgets, bills and loans:** budget post, kind, paid or unpaid, due date, how often it repeats, and the person of a loan.

| Question | When the app asks |
|---|---|
| Which date is right? | The dates fit more than one order, such as 03/04/2026 |
| Which amount is right? | The amounts fit both 1,234.56 and 1.234,56, and mean something else in each |
| What does this value mean? | Always, with a proposal, if there is a column for income or expense, kind, paid or unpaid, or how often it repeats |
| How much does this budget allow a month? | If there is a column for budgets, because a file only has their names. Without a limit, the budget is left out and its expenses stay unassigned |

Without a column for income or expense, amounts below zero are expenses, or every line is one.

Lines without a readable date or amount are listed with their line number before anything changes. More decimals than the app is set to are rounded.

### How bills and series are read

- Only a bill can be unpaid. So an unpaid line becomes an upcoming bill, or a subscription if it repeats. It changes no balance until it is paid.
- A bill without a due date is due on its own date.
- A file has a line for each time something was paid. Lines with the same direction, source, category and notes are one series, and only its last line gets the schedule.
- A series that should have come back before today has ended. Going on with it would add transactions the file doesn't have.
- A budget starts in the month of its first expense and counts by month. If the file puts every expense of some categories in it, it counts those categories, and new expenses with them, on its own. If it only has some of them, it counts just the ones in the file and those the user picks later. All of that can be changed in the app.

### How balances are read

Some apps write everything that isn't spending as a correction. Counted as it is written, it would be income or spending.

- The first line that says what was in an account, such as "starting balance", "saldo awal" or Cashew's "balance correction", becomes the starting balance of that source. An account without one starts at 0. The app shows all of them before it changes anything.
- Later ones become balance corrections. They change the balance, but no total.
- The two lines Cashew writes for a transfer become one transfer. If the other line isn't in the file, it is a correction.

### Speed

All of it runs in the background, and the screen only shows the results. Choosing another column keeps the answers about the others.

## Not supported yet

- Repayments, because a file can't say which loan they belong to
- The amounts of accounts in different currencies. All are read as the app's currency
- Transfers that other apps than Cashew write as two lines, an expense and an income
- Separate columns for money in and money out, as some banks have
- Writing a file that Cashew can open
- A sample from a real other app. The tests use files written for them, for Cashew with its real table and column names.
