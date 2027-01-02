# Growing Expense Tracker

An Android expense tracker whose interface starts small and grows with its user. After choosing a currency, the user gets one question: what do you want to use this app for? They pick what they need, or describe it to an AI, and get an interface put together from components the app already has. When the user needs more, they ask, and the interface grows.

It is a proof of concept. It runs on Android 8.0 (API 26) and up, and works without AI too, with four ready-made layouts. The app is in English and Indonesian.

| Basic | Budgets | Full |
|---|---|---|
| ![One screen with this month's spending](docs/images/basic.png) | ![Budgets with their progress](docs/images/budgets.png) | ![Five tabs](docs/images/full.png) |

The same app with the same data. Only the interface is different. A fourth layout, Bills, is for someone who only wants to keep track of those.

## What it can do

| Quick entry | History | Charts |
|---|---|---|
| ![A chat box with what was understood](docs/images/quick.png) | ![Transactions by day, with a transfer](docs/images/history.png) | ![A pie chart of the spending](docs/images/charts.png) |

- **Record in one line.** Hold the add button and write or say "lunch 45k from cash" or "makan malam jam 7 45rb pakai gopay". The app shows what it understood, and saves it after a tap. It also opens from a widget, a tile in the quick settings or, if turned on, by shaking the phone.
- **Accounts, categories, budgets, bills, subscriptions and loans,** in several currencies with exchange rates.
- **Charts** of spending, balances and budgets, for any period.
- **Payments from notifications** of the apps you choose, such as a bank. They are read only on the phone, and saved only after a tap.
- **From a receipt.** Take a photo of it in the form or in the quick entry, or share a picture or PDF from another app. The phone reads the total, the day and the shop, fills in the form and attaches the receipt. See [RECEIPTS.md](RECEIPTS.md).
- **Photos and PDFs** attached to a transaction, such as a receipt or a salary slip. They are in the backups, too.
- **Reminders** for unpaid bills.
- **A lock** with the fingerprint, the face or the phone's PIN.
- **Export to Excel** with transactions, accounts and budgets, or only the transactions that are picked.
- **A summary** of any period, such as a year for the tax return: every account from the first to the last day, as a PDF, or as a web page to search and filter. See [SUMMARY.md](SUMMARY.md).
- **Backups** into a folder or the user's own Google Drive, and import from the CSV files of other apps. A backup from Cashew can be imported, too: choose its data file, which ends in `.sql`, not its CSV. See [CSV_FORMAT.md](CSV_FORMAT.md).
- **An AI chat** that changes the interface and the settings, with the user's own API key. On phones that have it, Gemini Nano reads payments without a key.

### Pages that change, too

| An account | After one sentence |
|---|---|
| ![The balance, two buttons, a chart, filters and transactions](docs/images/account.png) | ![The chart first, then the balance, filters and transactions, without the buttons](docs/images/account-changed.png) |

"On my account pages, show the chart first and hide the transfer buttons." What opens after tapping a budget, an account or a category can be changed in the chat like any screen, for one of them or for all. See [PAGES.md](PAGES.md).

[CHANGELOG.md](CHANGELOG.md) says what is new. The APK is on the [releases page](https://github.com/FarhanFDjabari/growing-expense-tracker/releases).

## The growing concept

Most apps show every feature to everyone, or hide them behind settings. Here every feature is always in the app, and a small JSON document decides which of them are visible, where, and how they are connected. That document is the **interface spec**. Growing means replacing it with a larger one.

| Grows | Stays the same |
|---|---|
| The tabs, the screens and the pages of a budget, an account and a category | The user's data |
| Which components are on them, and their settings | What the components do and how they look |
| Which fields a form asks for | How money is calculated |

Three consequences:

- **The AI writes data, not code.** It can only name components from a fixed catalog, so nothing it answers can run.
- **Nothing is lost by shrinking.** Removing a budget card hides it. The budget stays, and comes back with the card.
- **It never grows by itself.** The interface changes only when the user asks, and every change can be undone.

### What a spec looks like

The Basic layout has one tab, one screen and one form ([basic.json](app/src/main/assets/layouts/basic.json)). Shortened:

```json
{
  "version": 1,
  "tabs": [{"screen": "home", "icon": "home"}],
  "screens": [
    {"id": "home", "title": "Home", "form": null, "components": [
      {"id": "month_total", "type": "income_expense_summary", "period": "this_month", "direction": "expense"},
      {"id": "add_button", "type": "action_button", "label": "Add expense", "opens": "add_expense"}
    ]},
    {"id": "add_expense", "title": "Add expense", "form": {"entity": "transaction", "direction": "expense"}, "components": [
      {"id": "expense_amount", "type": "amount_field"},
      {"id": "expense_category", "type": "category_field"},
      {"id": "expense_source", "type": "source_field", "label": "Paid from"}
    ]}
  ]
}
```

A screen is a flat list of components, shown from top to bottom. A form is a screen too, so the AI also decides how much a form asks for. This one has three fields. The others get a default: the date is today, and the kind is an ordinary expense.

### One step of growth

The user types "I don't want to spend more than 2 million on food each month". The AI could return the whole spec again, with one more component on the home screen:

```json
{"id": "food_budget", "type": "budget_card", "budget": "ask_user"}
```

It doesn't know the user's budgets, and it isn't told. `ask_user` makes the app show a button to pick one, or to create it. After that the spec holds an ID, such as `budget_7`, and never a name.

```mermaid
flowchart TD
    U["The user asks for something"] --> P["Prompt: catalog, current spec,<br/>last 6 messages, new message"]
    P --> AI["AI provider"]
    AI --> V{"Valid?"}
    V -- "no, first time: send the errors back" --> AI
    V -- "no, again" --> F["Nothing changes, the user can retry"]
    V -- yes --> D["Compare with the current spec, by component ID"]
    D --> R{"Is anything removed?"}
    R -- no --> S["Save, and keep the previous spec for undo"]
    R -- yes --> Q["Ask the user first"]
    Q -- yes --> S
    Q -- no --> K["Nothing changes, and the AI is told next time"]
    S --> C["Compose draws the new spec"]
```

| Step | Code |
|---|---|
| Build the request and its JSON Schema | [`Prompt`](app/src/main/kotlin/dev/djabari/growingexpensetracker/ai/Prompt.kt) |
| Send it, check the answer, correct it once | [`InterfaceDesigner`](app/src/main/kotlin/dev/djabari/growingexpensetracker/ai/InterfaceDesigner.kt) |
| Check the rules | [`Validator`](app/src/main/kotlin/dev/djabari/growingexpensetracker/spec/Validator.kt) |
| Find what was added, changed, moved or removed | [`SpecChanges`](app/src/main/kotlin/dev/djabari/growingexpensetracker/spec/SpecChanges.kt) |
| Ask before removing, apply, undo | [`AiChat`](app/src/main/kotlin/dev/djabari/growingexpensetracker/ai/AiChat.kt) |
| Save the spec and the one before it | [`InterfaceStore`](app/src/main/kotlin/dev/djabari/growingexpensetracker/spec/InterfaceStore.kt) |
| Draw it | [`ScreenRenderer`](app/src/main/kotlin/dev/djabari/growingexpensetracker/ui/ScreenRenderer.kt), [`PersonalInterface`](app/src/main/kotlin/dev/djabari/growingexpensetracker/ui/PersonalInterface.kt) |

### Why it holds together

**One catalog.** [`ComponentType`](app/src/main/kotlin/dev/djabari/growingexpensetracker/spec/Catalog.kt) lists every component with its description, its parameters and which of them are required. The prompt, the JSON Schema, the validator and the renderer all use this list, so the AI is never offered something the app can't draw.

**The full spec, not a patch.** The AI returns the complete interface every time. A first interface and the tenth change then take the same path, and there is no patch that could fail halfway.

**The schema checks the shape, the app checks the meaning.** A JSON Schema can't express that every screen must be reachable, or that a form for bills needs a due date. The validator checks 15 such rules, and its messages are written so the AI can act on them. One of the rules: there must be a way to record a transaction. Neither the AI nor a request can build an app that locks the user out.

**The app works out what changed.** It compares component IDs itself instead of trusting the AI's summary. That is why it can reliably ask before something disappears.

**The chat isn't part of the spec.** The app always shows it, so no spec can remove the way to ask for changes.

**Any combination has to look right.** The AI arranges components but never styles them. All of them are built from one design system ([DESIGN.md](DESIGN.md)).

### Where growing stops

- Only what is in the catalog can appear. If a request needs something else, the AI says so and names the closest thing.
- At most 5 tabs, and 20 components on a screen.
- Undo goes back one step, for the interface and the settings together.
- A deleted item turns its place in the interface back into `ask_user`, and the app asks again.

## Architecture

```mermaid
flowchart LR
    subgraph app [":app, Android"]
        ui["ui: Compose screens, forms, design system"]
        ai["ai: chat, prompts, providers"]
        spec["spec: catalog, validator, saved interface"]
        data["data: Room, LedgerStore"]
        other["entry: reads a line about a payment<br/>quick: tile, widget and chat box over other apps<br/>nano: Gemini Nano on the phone<br/>settings: what the chat may change<br/>transfer: files and backup<br/>payments: notifications<br/>reminders: bills<br/>widget: budget widget"]
    end
    calc[":calculation, plain Kotlin"]
    dafny["verification: Dafny proofs"]
    ui --> ai
    ui --> spec
    ui --> data
    ai --> spec
    spec --> data
    other --> data
    data --> calc
    dafny -. "compared by tests" .- calc
```

**The interface and the money are separate.** Components only display what [`Ledger`](calculation/src/main/kotlin/calculation/Ledger.kt) calculates. The interface can grow in any direction without touching a calculation.

- **`:calculation`** holds every balance, total, budget and loan calculation, without Android. The same rules are written in Dafny and proven there. Tests compare both with thousands of random ledgers. This is strong evidence, not a proof of the Kotlin code ([VERIFICATION.md](VERIFICATION.md)).
- **`LedgerStore`** is the only way to change data. Every change goes through `Ledger` first and is saved only if it accepts it. The result is one immutable `Book` in a `StateFlow`, which the whole interface reads.
- **`InterfaceStore`** does the same for the spec, with the validator.
- **Amounts** are whole numbers of the smallest unit, never floating point.
- [`AppModule`](app/src/main/kotlin/dev/djabari/growingexpensetracker/AppModule.kt) says how the shared parts are made, with Hilt.
- **Navigation** is Navigation 3, because its list of open screens belongs to the app: the tabs and screens come from the spec, not from the code. [`Stacks`](app/src/main/kotlin/dev/djabari/growingexpensetracker/ui/navigation/Stacks.kt) says what is open in each tab, and [`stages`](app/src/main/kotlin/dev/djabari/growingexpensetracker/ui/navigation/Stages.kt) what covers the whole interface, such as the settings. Both are plain Kotlin, tested without a screen.

### What the AI can see and do

A request contains the chat messages, the catalog, the current spec, the date and the currency. A line about a payment is read on the phone, and only sent, with the date and the currency, if the user taps for the AI to read it. Balances, transactions and the names of sources, categories and budgets are never added to it. What the user types themselves is sent, including names and amounts.

A line such as "lunch 45k from cash" fills in the form for a transaction. The phone reads it by itself. If the user lets the AI read it instead, that returns guesses for the names, and the phone matches them to the real ones. The user checks the result and saves it. The AI can't save, change or read any transaction.

On phones that have it, Gemini Nano can read such lines instead. It runs on the phone, needs no key, and is off until the user turns it on. An amount it gives only counts if the app can work it out again from the numbers in the line.

The chat can change settings too, such as how often a backup starts. The AI picks from a fixed list. It is only told what became of the changes asked for in the chat, not what else is set. What needs an account, a permission or an explanation, such as the backup to Google Drive, is left to the user, with the real switch below the message.

The user brings their own API key, for Gemini, OpenRouter or another gateway that is compatible with OpenAI's API. It is encrypted with a key from the Android Keystore. Each service is one [`AiProvider`](app/src/main/kotlin/dev/djabari/growingexpensetracker/ai/AiProvider.kt), which knows nothing about interfaces. See [AI_FLOW.md](AI_FLOW.md).

### Security

There is no server and no account, so the risk is on the phone and in what comes from outside.

- **Nothing from outside is trusted.** Files, exchange rates and answers of an AI are limited in size and checked before they change anything. The AI can only name what is in the catalog and the list of settings.
- **Keys stay where they belong.** The API key is encrypted, only sent to the address it was entered for, only over HTTPS, and never part of a backup. The app never stores Google's access token.
- **Other apps can't reach the data.** They can only open the app and the screen for setting up a widget. The quick settings tile asks to unlock the phone first, and reminders hide their details on the lock screen.
- **Exports aren't encrypted,** so they are as safe as the place they are saved in. Text that a spreadsheet would run as a formula is made harmless.
- **A lock of its own,** if turned on: the app opens with the fingerprint, the face or the PIN of the phone, and widgets, reminders and the list of recent apps show no amounts. It hides the data and doesn't encrypt it.

## Adding a component

1. Add it to `ComponentType` in `Catalog.kt`. The description is what the AI reads, so say what it shows and when to use it. The prompt, schema and parameter checks follow from the entry.
2. Draw it in `Component()` in `ScreenRenderer.kt`, with parts from `ui/design/`. For a form field, add it to `Field` and the forms in `ui/form/`.
3. If it depends on other components, add a rule to `Validator.kt`.
4. Describe it in [SPEC_FORMAT.md](SPEC_FORMAT.md). A test compares the schema there with the real one.
5. Try it with the test requests in [AI_FLOW.md](AI_FLOW.md). A description that is clear to people can still mislead a model.

Saved specs stay valid, because nothing in them changes. An app update that removes or renames a component is different: a spec that can't be read anymore is ignored, and the user chooses an interface again.

## More detail

| Document | About |
|---|---|
| [CHANGELOG.md](CHANGELOG.md) | What is new in each version |
| [PLAN.md](PLAN.md) | The idea, the scope, the data model and its rules |
| [SPEC_FORMAT.md](SPEC_FORMAT.md) | The interface spec: every component, parameter and rule |
| [PAGES.md](PAGES.md) | The pages of a budget, an account and a category |
| [APP_FUNCTIONS.md](APP_FUNCTIONS.md) | The plan for version 4, using the app from Gemini, and what is built of it |
| [PLAY.md](PLAY.md) | The way to Google Play |
| [AI_FLOW.md](AI_FLOW.md) | The chat, the instructions, models, privacy and test results |
| [DESIGN.md](DESIGN.md) | How it looks and moves, and why |
| [VERIFICATION.md](VERIFICATION.md) | How the calculations are proven |
| [CSV_FORMAT.md](CSV_FORMAT.md) | Export, import and backup |
| [SUMMARY.md](SUMMARY.md) | The summary of a period as a PDF and a web page |
| [NOTIFICATIONS.md](NOTIFICATIONS.md) | Payments found in notifications |
| [SECURITY.md](SECURITY.md) | How to report a weakness, and what counts as one |
| [CLOUD_BACKUP.md](CLOUD_BACKUP.md) | The backup in the user's Google Drive, and what a build needs for it |

## Bugs, ideas and security

**Found a bug or have an idea?** Please [open an issue](https://github.com/FarhanFDjabari/growing-expense-tracker/issues).

**Found a security weakness?** Please report it privately, so it can be fixed before others learn about it. [SECURITY.md](SECURITY.md) says how.

## How it was made

Designed and directed by Farhan Djabari, and written mostly with AI coding agents. What the app does, how it should feel and what was wrong on a real phone was decided by a person. The commits show which ones an agent wrote.

## License

Copyright 2026 Farhan Djabari. Under the [Apache License 2.0](LICENSE).

The libraries, icons and font in the app are by others and have their own licenses. The app lists them under Settings, About and legal. Google's libraries for signing in to Google Drive and for Gemini Nano aren't open source.
