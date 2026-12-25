# CSV files

Status: built, 2026-12-25. How export and import work. The code is in `transfer/`, the screens in `ui/ImportScreen.kt`. Rule 25 in [PLAN.md](PLAN.md) says what an import may do.

The automatic backup writes the same format, as `expense-tracker-backup-<date>.csv`. See rule 26 in [PLAN.md](PLAN.md).

## The app's own export

One file that a spreadsheet can open, and that restores everything exactly: settings, layout, sources, categories, budget posts and transactions. The chat and the API key are not in it.

- UTF-8, with commas. Reading also accepts semicolons, tabs and decimal commas, because spreadsheets change them.
- The first column, `record`, says what a row is: `settings`, `layout`, `source`, `category`, `budget` or `transaction`.
- Rows refer to each other by ID (`source_id`, `category_id`, `repays_id` and so on). The columns with names are only for people. Changing a name there changes nothing.
- Amounts are decimal numbers, such as `12.50`. Dates are `2026-12-25`.
- Text that starts like a formula gets an apostrophe in front, so a spreadsheet doesn't run it. Reading removes it.
- The `id` of the `settings` row is the version of the format, now 1. A newer version is refused.

Everything goes through `calculation.Ledger` before it replaces anything. A file with a mistake is refused as a whole, and the app names the line.

If the file has no usable layout, the current one stays, but asks again for every source, category and budget post it points to. The old IDs could belong to other items now.

## Files from other apps

The first line has to name the columns. The user matches them to date, amount, income or expense, category, source, second account for transfers, and notes. Only date and amount are required.

| Question | When the app asks |
|---|---|
| Which date is right? | The dates fit more than one order, such as 03/04/2026 |
| Which amount is right? | The amounts fit both 1,234.56 and 1.234,56, and mean something else in each |
| What does this type mean? | Always, with a proposal, if there is a column for income or expense |

Without that column, amounts below zero are expenses, or every line is one.

Lines without a readable date or amount are listed with their line number before anything changes. Budgets, loans, bills and schedules of other apps are not read. Sources start at 0, so their balances may need a new starting balance.

## Not supported yet

- Separate columns for money in and money out, as some banks have
- A sample from a real other app. The tests use files written for them.
