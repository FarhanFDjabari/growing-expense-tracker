# Version 3: the whole app in one description

Status: decided on 2026-12-28. Step 1 is built, 2026-12-28. How the description works today is in [SPEC_FORMAT.md](SPEC_FORMAT.md).

## What changes for the user

- The pages of a budget, an account and a category can be changed in the chat, like the tabs and screens already can. "On the budget page, show the categories first and hide the chart."
- One budget can have a page of its own: a simple one for daily spending, the full one for a trip.
- Settings and layout belong together. One undo takes back what the last message changed, whatever it was, and a backup restores both.

## Pages

A new list `pages` in the spec. A page says what it is about, and has a flat list of components like a screen:

| Field | Meaning |
|---|---|
| `about` | `budget`, `source` or `category` |
| `item` | One of them, or `null` for all that have no page of their own |
| `components` | What is on it, from top to bottom |

They are made of the parts these pages have today:

| Part | Budget | Source | Category |
|---|---|---|---|
| The total or the balance | | yes | yes |
| Progress in the shown period, with the periods before and after | yes | | |
| Spending day by day against the limit | yes | | |
| Spending by category | yes | | |
| The last periods next to each other | yes | | |
| Balance over the last 6 months | | yes | |
| The last 6 months next to each other | | | yes |
| Buttons to transfer and to correct the balance | | yes | |
| Filters | | yes | yes |
| **The list of transactions** | **always** | **always** | **always** |

Parts on the same page go on working together: choosing a category or a period on the page of a budget still narrows the rest, whichever of them are there.

## Rules

1. The list of transactions is on every page and comes last. The button to edit isn't part of the description, so nothing can remove it.
2. The page of a budget keeps its progress, because without it nothing says which period is shown.
3. A page that isn't in the spec is the one the app has today. So every layout from before keeps working and looks the same.
4. If an item with a page of its own is deleted, that page goes, too.
5. A part that has nothing to show, such as a budget's earlier periods in its first month, isn't there, as today.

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
- **The schema gets larger,** and Gemini refuses schemas that are too large. That can only be tried with a real key, before anything else is built on it.
- **An older version can't read a layout with pages.** A backup says so with a higher format version, but only if there is such a page.
