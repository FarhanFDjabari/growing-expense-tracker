# Version 3: the whole app in one description

Status: decided on 2026-12-28. All three steps are built, 2026-12-28, and the owner tried all three kinds of pages with Gemini. How the description works today is in [SPEC_FORMAT.md](SPEC_FORMAT.md).

## What changes for the user

- The pages of a budget, an account and a category can be changed in the chat, like the tabs and screens already can. "On the budget page, show the categories first and hide the chart."
- One budget can have a page of its own: a simple one for daily spending, the full one for a trip.
- Settings and layout belong together. One undo takes back what the last message changed, whatever it was, and a backup restores both.

## Pages

A page is a screen like any other in the spec, with one part that says what it is about. So the format hardly grows, and picking, deleting and restoring items works as everywhere else.

| Page | The part that makes it one | Other parts |
|---|---|---|
| Budget | `budget_progress`: the shown period, the ones before and after, the limit and what is left | `budget_spending` day by day against the limit, `budget_categories`, `budget_periods` next to each other, `transaction_list` |
| Source | `source_balance`: the balance and how many transactions there are | `source_actions` to transfer and to correct the balance, `source_chart` over the last 6 months, `filter_bar`, `transaction_list` |
| Category | `category_total`: what its transactions add up to, and how many there are | `category_months` next to each other, `filter_bar`, `transaction_list` |

That part can name one item. Otherwise the page is for all that have none of their own.

Parts on the same page go on working together: choosing a category or a period on the page of a budget still narrows the rest, whichever of them are there.

## Rules

1. The button to edit is always at the top of a page. It isn't part of the description, so nothing can remove it. The transactions can be left out, but always come last, because nobody would get to what is below them.
2. The app compares a new page with what the item shows now, and asks before anything is left out. So a part that the AI forgets doesn't go unnoticed.
3. A page isn't a tab, and no button opens it. Tapping the item does.
4. Without such a screen, the page is the one the app has. So every layout from before keeps working and looks the same.
5. If an item with a page of its own is deleted, that page goes, too.
6. A page without filters shows them anyway while its transactions are narrowed to something, such as the month of the chart that was tapped. Otherwise the amount at the top would look like all of it.
7. If two sources with pages of their own are merged, the page of the one that is left stays.
8. A part that has nothing to show, such as a budget's earlier periods in its first month, isn't there.

## Settings

One undo takes back what a message changed, in the layout and in the settings. A backup has both.

They don't become part of the JSON that the AI gets. It only names a setting and a value, and never learns how the app is set up, and that stays so. It would also mean that every switch in the app had to be written down in two places.

- **What needs the user:** a folder, an account, a permission. The AI and a backup can only ask for it, and the user turns it on with the real switch.
- **An import turns nothing off.** An old file could end reminders without anyone noticing.
- **The app lock** isn't in it at all. Neither an AI nor a file can turn it on or off.

## Order

1. **Settings and layout together,** with one undo and in one backup.
2. **The page of a budget.** Then it is used for a while. If nobody wants to change it, the rest is thought over again.
3. **The pages of a source and a category.**

## What can go wrong

- **The answer of the AI gets longer,** because it always returns the full spec. Pages that are as usual are left out of it, so this only costs something once a page is changed.
- **The schema gets a little larger,** by four names for step 2, and Gemini refuses schemas that are too large. It accepts this one, tried by the owner on 2026-12-28.
- **An older version can't read a layout with pages.** It then keeps the layout it has. The data of a backup isn't affected.
