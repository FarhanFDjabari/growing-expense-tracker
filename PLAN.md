# Growing Expense Tracker: POC plan

Status: the calculation core is built and proven, and the app has its data layer, every component, the catalog, the validator, the renderer, four ready-made layouts and the AI chat (all build order steps), 2026-12-25. After those came a quick entry, motion, an automatic backup, a widget, adding transactions by chat and payments from notifications, with ideas from the open source app Cashew. The chat passes all test requests in [AI_FLOW.md](AI_FLOW.md) with the real Gemini. The name is a placeholder.

## Idea

Software that grows with its user. The app ships with its full feature set, but the first thing a user sees is a chat box. They say what they want to do, and the AI assembles an interface from components the app already has. As they get comfortable, they ask for more and the interface grows.

- The features are the same for everyone. The interface is personal.
- One design system is shared by every generated interface.
- The AI chooses and arranges existing components. It does not write new UI code.
- If the user doesn't know what they need, the AI explains what the app can do.
- If a request can't be met with the existing components, the AI says so and explains why.

The POC is a personal expense tracker, meant to be good enough to replace the one I use now.

## Scope

**In**

- Multiple sources (wallets, bank accounts), with transfers between them
- Budget posts with category rules, a period and a spending limit
- Income, expenses and net worth
- Upcoming and overdue bills, subscriptions, repeating transactions
- Money lent and borrowed
- Charts: net worth over time, expenses and income by category as a pie and bars, and a summary of what a period cost. Each for any period
- Transaction history with a search, filtered by direction, kind, date, category and source
- Chat onboarding, and chat to change the interface later
- A line in the user's own words that fills in the form for a transaction, which the user checks and saves
- A quick entry over any screen, by holding an add button or shaking the phone, to write or say such a line
- Payments from the notifications of chosen apps, which the user checks and saves. See [NOTIFICATIONS.md](NOTIFICATIONS.md)
- User brings their own AI API key, for Gemini, OpenRouter or another gateway
- A single currency at first. On request, one for each source and budget, and one in which everything is added up. Exchange rates come from a public table, or from the user
- Ready-made layouts for using the app without an API key
- A detail screen for each budget, source and category, with charts that react to a tap
- Transfers from a source, balance corrections, and merging two sources
- Export of everything as CSV or SQLite, also as an Excel file for reading, and import of those files, of a backup from Cashew, or of a table from another app
- A summary of any period as a PDF, and as a web page that can be searched and filtered. See [SUMMARY.md](SUMMARY.md)
- Automatic backup of all of it, as SQLite, to a folder of the user's choice, or to the user's own Google Drive. See [CLOUD_BACKUP.md](CLOUD_BACKUP.md)
- Pictures and PDFs attached to a transaction, also in the backups. See [ATTACHMENTS.md](ATTACHMENTS.md)
- A form filled in from the photo or PDF of a receipt, which is then attached. See [RECEIPTS.md](RECEIPTS.md)
- Reminders of unpaid bills, as notifications from the phone itself. Off until the user turns them on
- English and Indonesian. The user chooses one, or the app follows the phone
- A screen with privacy, terms and the licenses of what others made. A test fails if one is missing
- A home screen widget with one budget, and a shortcut to add a transaction

**Raised on the call, not confirmed for the POC**

- Comparing one month to another

## Data model

Four stored entities. Balances, bills, debts and net worth are calculated from them, never stored.

| Entity | Holds |
|---|---|
| Source | Name, starting balance |
| Category | Name, such as food, groceries, electronics, investment |
| Budget post | Name, which expenses it counts, spending limit, period (monthly, yearly, or once between two dates), start and end dates |
| Transaction | Amount, date, time (optional), direction, kind, category, source, budget post (only if the user picks one), notes; plus the fields below |

The app also stores exchange rates (the last public table and the user's own) and its settings: the main currency, how many decimals it has (at least 2 at first, whatever the phone says, because newer Android versions give currencies such as IDR none; the user can change it as long as no amount would be rounded), and whether loans count in totals (rule 13).

Every transaction has two separate fields:

- **Direction:** income, expense or transfer
- **Kind:** default, upcoming, subscription, repeating, lent, borrowed, repayment or correction

Extra fields:

- Transfer: destination source
- Upcoming or subscription: due date, paid or unpaid
- Repeating or subscription: repeat schedule (daily, weekly, monthly or yearly)
- Lent or borrowed: the other person
- Repayment: the loan it pays back

### Rules

These live in the domain layer, never in the UI, so data stays valid whatever form the AI builds.

1. Amount and source are always required.
2. A transaction affects only its own source. A transfer affects its source and its destination.
3. A transfer never counts as income or spending.
4. A budget post counts every expense in its period that fits its categories, without the user assigning anything, and also what was recorded before the post was made. So one expense can count toward several posts: a yearly one for everything, and one for a holiday.
5. A budget post can instead count only the expenses the user picks for it, such as for a wedding. Only these posts can be picked in a transaction form, and are offered there next to those that count the expense by themselves, see 45.
6. A bill is overdue when its due date has passed and it is unpaid.
7. An unpaid bill changes neither the source balance nor the budget. Both change when it is marked paid.
8. A repayment is its own transaction linked to a loan. Partial repayments are allowed. What is left = loan amount - its repayments.
9. Net worth = source balances + unpaid part of money lent - unpaid part of money borrowed.
10. Buying an investment is an expense, so it lowers net worth. The app does not track what investments are worth.
11. Budget progress = spent in the current period / limit.
12. A budget post restarts from zero each month or year until its end date. Leftover money is not carried over. A post with dates of its own runs once, and its result stays visible afterwards. A new monthly or yearly post starts on the first day of the month or year, unless the user chooses another date.
13. The user chooses whether loans (lent, borrowed and repayments) count in the income, spending and budget totals. It is one app-wide setting, off by default, so every total follows the same rule. Source balances and net worth are the same either way.
14. Amounts are above zero and stored as whole numbers of the currency's smallest unit.
15. The two sources of a transfer are different.
16. Repayments of a loan can't add up to more than the loan. Interest is recorded as a separate income or expense.
17. The app sets a repayment's direction from its loan: income for money lent, expense for money borrowed.
18. A loan with repayments, or a source with transactions, can't be deleted until those are removed.
19. Monthly and yearly budget periods are counted from the post's start date. If a month is too short, the period starts on its last day, and the next one returns to the original day.
20. When the app opens or its widget updates, it adds every repeating transaction that has come due, including missed ones. Each copies the newest one of its series, so a changed amount or category carries forward. Deleting the newest one asks whether the series continues, and its schedule can also be stopped by editing it. The next date can be skipped, see rule 47. Dates follow rule 19.
21. A category or budget post in use can't be deleted directly. The app offers to move its transactions to Uncategorized or unassigned first. A category named in a budget post's rule stays until that rule is changed.
22. Every source has one currency, and a transaction is in the currency of its source. Every budget post has one, too. The main currency is chosen before anything else, is what everything is added up in, and can be changed at any time. That changes no recorded amount.
23. Marking a bill as paid from the bills list sets its date and time to that moment, so it counts in the month and budget period it was paid in.
24. A subscription is a bill that repeats. Paying it adds the next bill, unpaid, with the next due date. There is only one open bill per subscription. Skipping that bill adds the next one, too. Deleting it can keep the subscription going or end it.
25. An import replaces everything, after showing what is in the file and what is deleted. It never adds to existing data, because the same file could then be imported twice. If a file can be read in more than one way, such as 03/04/2026 or 1.000, the user is asked. Lines that can't be used are listed before anything changes. A file from another app can bring budgets, bills, series and loans too, but the app never makes up what is missing: a budget needs a limit from the user, and a series that has ended stays ended.
26. With automatic backup on, every change updates the newest file, in the folder the user chose. A new one starts each day, week, month or year, as the user chooses. The last 3 are kept, and the fourth deletes the earliest. The app only overwrites or deletes files it created itself since it was installed, so choosing the same folder after reinstalling can't destroy an older backup. If saving fails, every screen says so until it works again.
27. A transaction the AI filled in is a suggestion. It becomes a transaction only when the user saves it, and is checked like any other.
28. Notifications are only read from apps the user chose, on the phone and with fixed rules. A payment found there is a suggestion like in rule 27. Its text is deleted once it is saved or dismissed, or after 3 days, because the text of a bank is private.
29. A balance correction makes the balance of a source right, up or down. It changes that balance and net worth, but it is neither income nor spending and has no category or budget post, because nobody knows what the money was.
30. Merging a source into another moves all its transactions and its starting balance, so the other one then has what was in both, and net worth stays the same. Transfers between the two are deleted, because they would go from a source to itself.
31. An unpaid bill is reminded of on the day it is due and, if the user wants, 1, 3 or 7 days before. Each reminder comes once, also if the phone was off then. Bills that were already due when the reminders were turned on are not announced. Paying a bill takes its reminder away.
32. Amounts in different currencies are added up in each currency first and then converted once, at the latest known rate. So a total of the past can change a little when rates do. The user's own rate wins over the public one.
33. Without a rate, a total leaves those amounts out and the app says so. A missing rate is never taken for 1.
34. A transfer between two currencies records what left and what arrived. What arrived is filled in from the rate, and the user can say what it really was. It is neither income nor spending.
35. A loan is repaid in its own currency, and only sources in the same currency can be merged. Another currency for a source corrects what its amounts are in and converts nothing. Another currency for a budget post converts its limit.
36. Whether there are several currencies is part of the interface, like everything else that not everyone needs. The user picks it at the first start, asks for it in the chat, or switches it in the settings. With a single one, amounts in another currency are shown as what they are worth, marked with "≈" and with the real amount next to them.
37. The app is in English or Indonesian. Titles and labels that the app itself wrote into a layout follow the language. What the user or the AI wrote stays as it is.
38. With the backup in Google Drive on, the same files go into the app's hidden folder there, uploaded once there is a connection. Every installation writes and deletes only its own files. A backup from any phone can be restored, after the app has shown what is in it.
39. What the user writes in the line of a form fills in its fields, but is only saved with Save. Words the app doesn't understand stay in the notes. A field changed by hand is kept until the line says something new about it. With several payments, the next one comes after the first is saved.
40. Holding an add button opens the quick entry, and tapping it the complete form. The quick entry shows what it understood, and saves nothing before the user adds it. Shaking the phone opens it too, if the user turned that on, and only while the app is on the screen. It never covers a form. A tile, a widget and the app icon open it over other apps, but not on a locked phone.
41. The time of a transaction is optional and changes no number. A new one from today gets the time at which it is saved. For another day the app makes none up. Within a day, the latest is first, and those without a time come last.
42. Settings can be changed in the chat, from a fixed list. What needs a folder, an account, a permission or an explanation is turned on by the user, with the real switch. Nothing is deleted, imported or replaced from the chat, and API keys aren't changed there.
43. Holding a transaction in a list picks it, and then a tap picks more. All that are picked can be deleted, together or not at all, or exported as a table, for Excel or as CSV. That table isn't a backup, because it is only a part.
44. A budget post can count only what is paid from certain sources. Without any chosen, it counts all of them.
45. An expense can be taken out of any budget post that would count it. It stays spending everywhere else. The form for an expense shows every post that counts it, so this is also where to see which ones do.
46. If a budget post's last source is deleted, it counts nothing. It never starts to count everything by itself.
47. A skipped payment stays in the history as an unpaid bill that is marked as skipped. Like every unpaid bill, it counts in no balance, total or budget. Unlike others, it isn't upcoming or overdue, and nobody is reminded of it. It can be paid after all.
48. The app can be locked with the fingerprint, the face or the phone's own PIN. It is off until the user turns it on, and turning it on or off asks for the same. It locks when the app starts and a minute after it was left. It protects from someone who holds the unlocked phone and encrypts nothing. Without a screen lock on the phone it stays open, because nobody could open it any more.
49. With the lock on, widgets, reminders and the list of recent apps show no amounts, also while the app is unlocked. While it is locked, the quick entry still records, but shows no account, category or balance. If there is no account to choose by itself, it asks to unlock the app.
50. A picture or PDF belongs to one transaction and changes no number. The next one of a series starts without any. It is stored once the transaction is saved, and deleted with it. No AI ever gets the file, see also rule 53.
51. An attachment is saved next to the backups once, and deleted there when none of the kept backups names it any more. If there is no room for it, the records are still saved, and the app says that the backup isn't complete. An import says which attachments are missing before it replaces anything.
52. A summary covers any period, until today at the latest. In it, the balances of each account, net worth, and income and expenses add up. It leaves out unpaid bills, and shows a loan as large as it was on the last day. It can't be imported.
53. What the app reads on a receipt is a suggestion like in rule 27. One receipt is one transaction, whatever was bought. The text is read on the phone, also by Gemini Nano if that is on. A connected AI gets the text only if the user taps for it, without long numbers, and never the picture. An amount from an AI only counts if it is on the receipt. If a transaction with the same amount is there on the same day or the one before or after, the app offers to attach the receipt to that one, so it isn't counted twice.

Example: lunch paid from Bank A reduces Bank A only, and counts toward every budget that accepts Food and runs that day.

## Component catalog

Each component takes parameters, so one component covers several uses. The transaction list, for example, takes filters, a period and a limit: "last week" on the home screen and full history are the same component.

**Dashboard**

- Sources list with balances
- Net worth card
- Income versus expense summary
- Budget post card with progress bar
- Net worth line chart
- Category breakdown chart (expenses or income)
- Transaction list
- Bills list (upcoming, overdue)
- Lent and borrowed summary
- Category list

**Form fields: transactions**

- Amount
- Date
- Direction
- Kind
- Category picker
- Source picker
- Destination picker (transfers)
- Budget post picker
- Due date
- Repeat schedule
- Person
- Loan picker (repayments)
- Notes

**Form fields: sources, categories and budget posts**

- Name
- Starting balance
- Spending limit
- Budget period
- Start and end dates
- Category rules

**Structure**

- Section header
- Filter bar
- Action button (opens a form or screen)
- Setting switch (such as counting loans in totals)
- Data tools (export, import, and the way to the automatic backup)

The chat box is always reachable. The app provides it, so it is not a component the AI can place or remove.

Each catalog entry needs a name, a plain-language description for the AI, its parameters, and its contract: the data it needs, what it depends on, and what it can't be combined with.

## How rendering works

1. The AI receives the user's request, the component catalog and, for later changes, the current spec.
2. It returns structured output: a JSON interface spec, "not possible" with the reason, or an answer to a question about the app. The format is in [SPEC_FORMAT.md](SPEC_FORMAT.md).
3. The app validates the spec against the catalog and contracts. An invalid spec is never rendered.
4. A renderer maps each entry to its Compose component.
5. The spec is saved on the device, so the layout stays put until it is changed.

The interface changes only when the user asks. AI suggestions are out of scope for the POC.

The AI shapes the whole app, not only the home screen: navigation, dashboards, detail screens and input forms. An earlier idea of keeping forms hand-built was dropped.

**Limit on forms:** the AI can choose which fields appear and in what order, but it can hide a required field only if a default exists for it. A beginner's expense form might show just amount, category and source, which leaves the budget post unassigned.

### Privacy

The AI provider receives only the user's chat messages, a line about a payment if the user taps for the AI to read it, the component catalog, the current spec, today's date and the currency. Balances, transactions, and the names of sources, categories and budget posts are never added to a request.

- Anything the user types in the chat is sent, including names or amounts they mention.
- The spec is sent too, so it must refer to a source, category or budget post by a neutral ID, not its name.
- The AI can't match "my Life budget" to a real budget post. The app has to let the user pick it on the device.
- For such a line, the AI returns guesses for names, and the app matches them on the device. See [AI_FLOW.md](AI_FLOW.md).

## Technical direction

- Android, Jetpack Compose. Colors, type and building blocks: [DESIGN.md](DESIGN.md)
- Hilt builds the parts that the whole app shares, in `AppModule.kt`. The classes don't know of it, so tests build them directly. Screens get what they need as parameters
- Navigation 3. The app owns the lists of open screens, one for each tab, because the spec decides which tabs and screens there are
- Room for expense data
- One plain Kotlin module for all calculations, checked against a model proven in Dafny. See [VERIFICATION.md](VERIFICATION.md)
- Room or DataStore for the saved spec
- API key encrypted on the device
- AI access behind one provider interface: request in, JSON or a known error out. Gemini was the first implementation, and a second one covers OpenRouter and similar gateways. Adding another provider means adding an implementation, with no change to the chat, validator or renderer.
- Best-value model for each provider: the cheapest one that reliably turns requests into the right interface. Gemini starts with `gemini-3.5-flash-lite`. See [AI_FLOW.md](AI_FLOW.md)
- Generation takes a few seconds, so the chat needs a loading state

## Version 2

In this order. What is done is described in the documents above.

1. **Seeing the money:** a pie chart, a spending summary, any period for every card, and dates of the user's own. Built.
2. **Dependency injection,** before the parts that add the most to wire together. With Hilt, because the app stays on Android. What the app does stays the same. Built.
3. **Touch:** a short vibration for the same kind of action everywhere. Built.
4. **Reminders** for bills, from the phone itself. Built.
5. **Currencies** for each source and budget, and balances in any of them. Built.
6. **Languages:** Indonesian next to English, chosen at the first start or in the settings. Built.
7. **Backup in the user's own Google Drive,** and restoring it on another phone. Built. See [CLOUD_BACKUP.md](CLOUD_BACKUP.md).
8. **Describing a transaction where transactions are added,** apart from the chat. The form starts with a line such as "lunch 45k from cash", which fills it in for the user to check. The phone reads it, or the connected AI if the user asks for it. The chat is then only for the layout and for questions about the app. Built. See [AI_FLOW.md](AI_FLOW.md#adding-a-transaction).
9. **AI on the phone** with Gemini Nano, on phones that have it, behind that same line. Off until the user turns it on. Layouts stay with the connected AI, because the instructions for them are long. Built. See [AI_FLOW.md](AI_FLOW.md#gemini-nano).

## Version 3

A major version is only for a large change. This one is **one description for the whole app:** the pages of a budget, a source and a category become part of the same JSON as the layout, so all of them can be changed in the chat. Layout and settings get one undo and are in one backup. The lock, permissions and accounts stay outside. The design and the order are in [PAGES.md](PAGES.md).

All of it is in version 3.0.

## Version 4

Planned: **using the app from Gemini.** Adding transactions and changing settings and the layout, by talking to the assistant of the phone instead of this app. The plan, its limits and the open decisions are in [APP_FUNCTIONS.md](APP_FUNCTIONS.md). The functions are built: a switch in the settings, adding a transaction, changing a setting or the layout, opening a screen, and undo. What is left is registering the app for Gemini. It needs the app on Google Play, see [PLAY.md](PLAY.md).

## Build order

1. Calculation core with its proofs, then the data layer
2. Components, starting with a small set
3. Component catalog
4. Renderer and validator, tested with handwritten JSON specs, which become the ready-made layouts
5. AI: onboarding chat, spec generation, "not possible" answers, later changes. See [AI_FLOW.md](AI_FLOW.md)

The AI comes last on purpose. Once handwritten specs render correctly, its only job is to produce the same JSON.

**Testing:** test each component, the domain rules and the validator, then check that the AI picks sensible components for sample requests. Testing every possible interface isn't feasible.
