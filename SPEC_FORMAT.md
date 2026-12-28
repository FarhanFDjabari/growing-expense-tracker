# Interface spec format

Status: the app validates and renders it, 2026-12-24. Gemini accepts it. The format the AI returns and the app renders. See [PLAN.md](PLAN.md) for the idea, data model and rules.

## Design choices

- **The AI always returns the full spec, never a patch.** A new interface and a changed one go through the same validation and rendering. The app keeps the previous spec so the user can undo a change.
- **Everything is a screen holding a flat list of components.** Dashboards and forms use the same structure, and components never contain other components.
- **All components share one set of parameters.** A separate schema for each component type would be stricter, but Gemini may reject very large or deeply nested schemas. The app checks which parameters each type allows.
- **The schema checks shape, the app checks meaning.** Gemini enforces only part of JSON Schema, and other providers differ. The app validates every response in full.
- **The chat is not in the spec.** The app always shows it, so no spec can remove the user's way to ask for changes.

## Response

| Field | Meaning |
|---|---|
| `language` | The language of the user's message. The app ignores it |
| `plan` | What the AI will change now, in a few words. Empty if nothing. The app refuses `not_possible` with a plan |
| `result` | `interface`, `settings`, `transaction`, `not_possible` or `answer` |
| `spec` | The full interface spec for `interface`, otherwise `null` |
| `settings` | Settings of the app to change, each with a `setting` and a `value`. Mostly empty |
| `message` | What the chat shows the user |

The order matters, because the AI writes from top to bottom. Naming the language first keeps the whole answer in it. Planning before choosing `result` stops it from refusing a request that is partly possible. Writing `message` last makes it describe what was built instead of promising it.

- `interface`: a new or changed interface. If only part of the request was possible, `message` says what was left out and why.
- `settings`: only settings of the app change. See [AI_FLOW.md](AI_FLOW.md#changing-settings).
- `transaction`: the user wrote about a payment. It belongs in the form for a transaction, so the message leads there with what they wrote. The interface stays as it is.
- `not_possible`: nothing in the catalog fits. `message` explains why. The interface stays as it is.
- `answer`: the user asked a question, such as "what can this app do?". The interface stays as it is.

## Spec

| Field | Meaning |
|---|---|
| `version` | Format version, currently `1` |
| `tabs` | 1 to 5 entries, each with a `screen` ID and an `icon`. The first is the start screen. With one tab, no navigation bar is shown. |
| `screens` | Every screen, including forms |
| `currencies` | `single` or `several`, and `single` if it is missing. With `several`, forms of sources and budgets have a currency, and net worth can be seen in each one in use. With `single`, none of that is there and lists show everything in the main currency, with the real amount next to it. It never changes what is recorded |

**Screen**

| Field | Meaning |
|---|---|
| `id` | Unique, such as `home` |
| `title` | Shown at the top and as the tab label |
| `form` | `null` for a normal screen. For a form: the `entity` it saves, and for transactions an optional fixed `direction` and `kind` |
| `components` | 1 to 20 components, shown top to bottom |

**Component**

| Field | Meaning |
|---|---|
| `id` | Unique across the spec. It stays the same when the interface changes, so the app can tell what moved and what is new |
| `type` | A component from the catalog |
| Parameters | Only those the type allows |

## Parameters

| Parameter | Values |
|---|---|
| `label` | Text |
| `period` | `last_7_days`, `this_month`, `last_month`, `last_6_months`, `this_year`, `all_time` |
| `direction` | `income`, `expense`, `transfer` |
| `kind` | `default`, `upcoming`, `subscription`, `repeating`, `lent`, `borrowed`, `repayment`, `correction` |
| `source`, `budget`, `category` | `all`, `ask_user`, or an ID already in the current spec |
| `status` | `upcoming`, `overdue`, `all` |
| `limit` | 1 to 50 items |
| `filters` | Any of `direction`, `kind`, `date`, `category`, `source`, `budget`, `unpaid` |
| `setting` | `count_loans_in_totals` |
| `opens` | A screen ID |

**`ask_user`** keeps names private. The AI doesn't know the user's budget posts, so for "a card for my Life budget" it returns `"budget": "ask_user"`. The app shows a picker on the device and saves the chosen item's ID, such as `budget_7`, in the spec. Later requests include that ID but never the name.

## Components

### Display

| Type | Parameters |
|---|---|
| `source_list` | `label`, `limit` |
| `net_worth_card` | `label` |
| `income_expense_summary` | `label`, `period`, `direction` (shows one side only) |
| `budget_card` | `label`, `budget` |
| `spending_summary` | `label`, `period` |
| `net_worth_chart` | `label`, `period` |
| `category_chart` | `label`, `period`, `direction` (`income` or `expense`) |
| `transaction_list` | `label`, `period`, `direction`, `kind`, `source`, `category`, `limit` |
| `bill_list` | `label`, `status`, `limit` |
| `loan_summary` | `label` |
| `category_list` | `label` |

Defaults for parameters left out: `income_expense_summary`, `spending_summary` and `category_chart` show this month, `net_worth_chart` the last 6 months, `category_chart` expenses, `budget_card` every budget post, `bill_list` every unpaid bill, and `transaction_list` everything. A missing `label` gets the usual name. Only an `action_button` has `opens`. Where everything else leads is up to the app, see below.

Several `action_button`s directly below each other are shown as tiles in a row, in the same order.

### Structure

| Type | Parameters |
|---|---|
| `section_header` | `label` (required) |
| `filter_bar` | `filters` (required) |
| `action_button` | `label` and `opens` (both required) |
| `setting_switch` | `setting` (required) |
| `data_tools` | `label` |

### Pages

Tapping a budget, a source or a category opens its page. The app has one for each. A screen with the first part of a page replaces it. What the parts show is in [PAGES.md](PAGES.md).

| Page | Its first part, and what it can name | Other parts, in the usual order |
|---|---|---|
| Budget | `budget_progress`, `budget` | `budget_spending`, `budget_categories`, `budget_periods`, `transaction_list` |
| Source | `source_balance`, `source` | `source_actions`, `source_chart`, `filter_bar`, `transaction_list` |
| Category | `category_total`, `category` | `category_months`, `filter_bar`, `transaction_list` |

Without an item, the page is for all that have none of their own. The other parts have no parameters, except for `filters` of a `filter_bar`, and `label` and `limit` of a `transaction_list`, which always comes last. If a page has no `filter_bar`, the app shows it anyway while the transactions are narrowed to something, such as a month, so nobody takes a part for the whole.

A new page is compared with what the item shows now, so the app asks before anything is left out.

### Form fields

Fields take only `label`. A field that isn't listed is hidden.

| Form entity | Fields | Must be shown |
|---|---|---|
| `transaction` | `amount_field`, `source_field`, `category_field`, `date_field`, `direction_field`, `kind_field`, `budget_field`, `destination_field`, `due_date_field`, `repeat_field`, `person_field`, `loan_field`, `notes_field` | `amount_field`, `source_field` |
| `source` | `name_field`, `starting_balance_field` | `name_field` |
| `category` | `name_field` | `name_field` |
| `budget` | `name_field`, `spending_limit_field`, `budget_period_field`, `date_range_field`, `category_rules_field` | `name_field`, `spending_limit_field`, `budget_period_field` |

Defaults for hidden fields:

| Hidden field | Default |
|---|---|
| Date | Today |
| Direction | The form's `direction`, otherwise `expense` |
| Kind | The form's `kind`, otherwise `default` |
| Category | Uncategorized |
| Budget post | None picked. Most budgets count by category on their own |
| Notes | Empty |

Only a transaction form can hide fields, because transactions are added often. A form for a source, category or budget always shows all of its fields, so adding one looks the same as editing it.

## What the app does by itself

These don't appear in the spec, so the AI can't get them wrong:

- Shows the chat and the save button on forms.
- Decides where a tap leads, so the same tap does the same in every layout ([DESIGN.md](DESIGN.md#one-app-many-layouts)). What a component shows only in part, such as the last 5 transactions, leads to the screen that shows all of it. That is a tab of the interface if it has one, and otherwise a complete screen of the app.
- Gives the full `transaction_list` a search and filters, even if the interface has no `filter_bar`. Search is also in the top bar of every screen.
- Shows a floating button that adds a transaction, on the first tab and wherever transactions are listed. It fills in the source or category the screen is about, and hides while an `action_button` that does the same is in view.
- Puts a line at the top of every form that adds a transaction. What the user writes there fills in the rest. See [AI_FLOW.md](AI_FLOW.md#adding-a-transaction).
- Shows every transaction form with the app's own keypad, and the fields and labels the form lists. If it leaves some out, and its `kind` isn't fixed, a button shows the rest. A fixed `direction` stays fixed: a form titled Add expense can't save an income.
- Tapping something that is made of transactions shows them: a source, a category, a budget, a category in a chart, or a total of income or spending. That screen has the same amount at the top and a button to edit the source, category or budget. These screens are the same in every interface:
  - A budget shows how it is doing, its spending day by day against the limit and the period before, its categories, and its other periods. Choosing a category narrows the chart and the list to it.
  - A source shows its balance over the last 6 months, and buttons to transfer from it and to correct its balance.
  - A category or total shows each of the last 6 months, and filters that start with what was tapped.
- Tapping a transaction, bill or loan opens it for editing. The app has a complete built-in form for each entity, so every field can be edited even when the user's own form hides it.
- Tidies up an interface saved by an earlier version. A `transaction_list` for one budget goes away, because tapping the budget shows the same. If the screen has no `budget_card`, one takes its place. Links that components other than buttons used to have are dropped. A screen that only such a link opened gets an `action_button`, unless everything on it is on another screen, too.
- A complete `source_list`, `category_list`, `budget_card`, `bill_list` or `loan_summary` has a button to add an item, unless an `action_button` on the same screen does that already.
- Pickers can create a new item. A beginner can add their first source from the expense form.
- Shows `budget_field` only if there is a budget that counts expenses the user picks. Every other budget counts by category on its own.
- If a form shows `kind_field` or `direction_field`, choosing a value reveals the extra field it needs, such as the person for a loan.
- Bills can be marked as paid from `bill_list`, and those of a subscription skipped, also in the list of what is upcoming above a history. A skipped one is only in a `transaction_list`, and says so.
- If the user closes an `ask_user` picker, the component shows a button to choose later. The same happens when the item a component points to is deleted: the app treats that parameter as `ask_user` again.

## Validation

Every response is checked in this order. Nothing is rendered until all rules pass.

1. The response matches the schema. `spec` is present for `interface` and `null` otherwise.
2. Screen IDs and component IDs are unique.
3. Every `screen` in `tabs` and every `opens` points to an existing screen. A screen has at most one tab.
4. Every screen can be reached from a tab, except a page.
5. Each component has only the parameters its type allows, and all the ones it requires.
6. Normal screens have display and structure components. Forms have fields and `section_header` only.
7. A form has only its entity's fields, no field twice, and every field that must be shown.
8. A screen doesn't end with a `section_header`, because a heading with nothing below it looks broken. A saved interface that still has one is repaired when it is loaded: on a settings screen `data_tools` takes its place, and any other screen that is empty without it goes away.
9. A form with a fixed `direction` or `kind` shows the field it needs:
   - `transfer`: `destination_field`
   - `upcoming` or `subscription`: `due_date_field`
   - `repeating`: `repeat_field`
   - `lent` or `borrowed`: `person_field`
   - `repayment`: `loan_field`
   - `correction`: `direction_field`, unless the direction is fixed too
10. A form with fixed kind `lent` has direction `expense` or none, one with `borrowed` has `income` or none, and one with `repayment` or `correction` isn't a `transfer`. The app fills in the right direction, so these forms don't show `direction_field`.
11. `filter_bar` needs exactly one `transaction_list` on the same screen, which it controls. A screen has at most one `filter_bar`. On a page it can be without a list, because it also narrows the amount and the chart.
12. `category_chart` and `income_expense_summary` don't use `transfer`.
13. A `source`, `budget` or `category` ID exists on the device.
14. At least one form saves a transaction. Otherwise nothing could be recorded.
15. A page has one of `budget_progress`, `source_balance` and `category_total`, other parts of the same page at most once, and `section_header`, but nothing else. Its `transaction_list` has only `label` and `limit`. It is no tab, and no `opens` points to it. An item has at most one page of its own, and there is at most one for all others of its kind. The parts are on no other screen.

If a response fails, the app sends the errors back to the AI once. If the second response also fails, the current interface stays and the chat says the change didn't work.

## Examples

### 1. Beginner

> I'm new to this. I just want to record what I spend and see my total for the month.

```json
{
  "language": "English",
  "plan": "Add this month's spending, an expense button and form, and recent expenses",
  "result": "interface",
  "spec": {
    "version": 1,
    "tabs": [{ "screen": "home", "icon": "home" }],
    "screens": [
      {
        "id": "home",
        "title": "Home",
        "form": null,
        "components": [
          { "id": "month_total", "type": "income_expense_summary", "label": "Spent this month", "period": "this_month", "direction": "expense" },
          { "id": "add_button", "type": "action_button", "label": "Add expense", "opens": "add_expense" },
          { "id": "recent", "type": "transaction_list", "label": "Last 7 days", "period": "last_7_days", "direction": "expense", "limit": 10 }
        ]
      },
      {
        "id": "add_expense",
        "title": "Add expense",
        "form": { "entity": "transaction", "direction": "expense" },
        "components": [
          { "id": "expense_amount", "type": "amount_field" },
          { "id": "expense_category", "type": "category_field" },
          { "id": "expense_source", "type": "source_field", "label": "Paid from" }
        ]
      }
    ]
  },
  "settings": [],
  "message": "Here's a simple start: this month's spending, your recent expenses and a button to add one. Ask me any time you want more, such as budgets or charts."
}
```

### 2. The same user, later

> I made a Life budget and one for our wedding. Show how much is left of Life, let me pick what belongs to the wedding when I add an expense, and give me a place to search my history.

The existing components keep their IDs and order. The AI adds a budget card, a field and a tab.

```json
{
  "language": "English",
  "plan": "Add a budget card, a budget field and a History tab with filters",
  "result": "interface",
  "spec": {
    "version": 1,
    "tabs": [
      { "screen": "home", "icon": "home" },
      { "screen": "history", "icon": "history" }
    ],
    "screens": [
      {
        "id": "home",
        "title": "Home",
        "form": null,
        "components": [
          { "id": "month_total", "type": "income_expense_summary", "label": "Spent this month", "period": "this_month", "direction": "expense" },
          { "id": "life_budget", "type": "budget_card", "budget": "ask_user" },
          { "id": "add_button", "type": "action_button", "label": "Add expense", "opens": "add_expense" },
          { "id": "recent", "type": "transaction_list", "label": "Last 7 days", "period": "last_7_days", "direction": "expense", "limit": 10 }
        ]
      },
      {
        "id": "history",
        "title": "History",
        "form": null,
        "components": [
          { "id": "history_filters", "type": "filter_bar", "filters": ["date", "category", "source", "budget"] },
          { "id": "history_list", "type": "transaction_list", "period": "all_time" }
        ]
      },
      {
        "id": "add_expense",
        "title": "Add expense",
        "form": { "entity": "transaction", "direction": "expense" },
        "components": [
          { "id": "expense_amount", "type": "amount_field" },
          { "id": "expense_category", "type": "category_field" },
          { "id": "expense_source", "type": "source_field", "label": "Paid from" },
          { "id": "expense_budget", "type": "budget_field" }
        ]
      }
    ]
  },
  "settings": [],
  "message": "I added a budget card to Home, a budget field to the expense form and a History tab. Pick which budget the card should show. You can search and filter your history."
}
```

### 3. Not possible

> Scan my receipts and fill in the expense for me.

```json
{
  "language": "English",
  "plan": "",
  "result": "not_possible",
  "spec": null,
  "settings": [],
  "message": "This app can't read receipts, because it has no camera or scanning component. I can make a shorter expense form instead, so typing one in is quicker."
}
```

### The page of a budget

*"For my trip budget I only need what is left and the categories"*, added to the interface above. The app asks which budget that is. Only the new screen is shown here, inside a small interface:

```json
{
  "language": "English",
  "plan": "Add a page for the trip budget",
  "result": "interface",
  "settings": [],
  "message": "Your trip budget now shows only its progress and categories. Please pick the budget.",
  "spec": {
    "version": 1,
    "tabs": [{"screen": "home", "icon": "home"}],
    "screens": [
      {"id": "home", "title": "Home", "form": null, "components": [
        {"id": "add", "type": "action_button", "label": "Add expense", "opens": "add_expense"},
        {"id": "budgets", "type": "budget_card"}
      ]},
      {"id": "trip_page", "title": "Trip page", "form": null, "components": [
        {"id": "trip_progress", "type": "budget_progress", "budget": "ask_user"},
        {"id": "trip_categories", "type": "budget_categories"}
      ]},
      {"id": "add_expense", "title": "Add expense", "form": {"entity": "transaction", "direction": "expense"}, "components": [
        {"id": "amount", "type": "amount_field"},
        {"id": "source", "type": "source_field"}
      ]}
    ],
    "currencies": "single"
  }
}
```

## JSON Schema

Sent to the provider with each request. It is generated from the catalog in `ai/Prompt.kt`, and a test keeps this copy the same. It uses only keywords Gemini's documentation covers. Limits on numbers and list sizes are left out, because they make the schema much more complex for Gemini. The app checks them.

```json
{
  "type": "object",
  "additionalProperties": false,
  "required": ["language", "plan", "result", "spec", "settings", "message"],
  "properties": {
    "language": {"type": "string", "description": "The language of the user's new message"},
    "plan": {"type": "string", "description": "What will be added, changed or removed now. Empty if nothing"},
    "result": {"type": "string", "enum": ["interface", "settings", "transaction", "not_possible", "answer"]},
    "spec": {
      "type": ["object", "null"],
      "description": "The full interface when result is interface, otherwise null",
      "additionalProperties": false,
      "required": ["version", "tabs", "screens", "currencies"],
      "properties": {
        "version": {"type": "integer"},
        "currencies": {"type": "string", "enum": ["single", "several"]},
        "tabs": {
          "type": "array",
          "items": {
            "type": "object",
            "additionalProperties": false,
            "required": ["screen", "icon"],
            "properties": {
              "screen": {"type": "string", "description": "A screen ID"},
              "icon": {"type": "string", "enum": ["home", "history", "budget", "chart", "wallet", "bill", "loan", "settings"]}
            }
          }
        },
        "screens": {
          "type": "array",
          "items": {
            "type": "object",
            "additionalProperties": false,
            "required": ["id", "title", "form", "components"],
            "properties": {
              "id": {"type": "string"},
              "title": {"type": "string"},
              "form": {
                "type": ["object", "null"],
                "additionalProperties": false,
                "required": ["entity"],
                "properties": {
                  "entity": {"type": "string", "enum": ["transaction", "source", "category", "budget"]},
                  "direction": {"type": "string", "enum": ["income", "expense", "transfer"]},
                  "kind": {
                    "type": "string",
                    "enum": ["default", "upcoming", "subscription", "repeating", "lent", "borrowed", "repayment", "correction"]
                  }
                }
              },
              "components": {
                "type": "array",
                "items": {
                  "type": "object",
                  "additionalProperties": false,
                  "required": ["id", "type"],
                  "properties": {
                    "id": {"type": "string"},
                    "type": {
                      "type": "string",
                      "enum": [
                        "source_list", "net_worth_card", "income_expense_summary", "spending_summary", "budget_card", "net_worth_chart",
                        "category_chart", "transaction_list", "bill_list", "loan_summary", "category_list", "section_header",
                        "filter_bar", "action_button", "setting_switch", "data_tools", "budget_progress", "budget_spending",
                        "budget_categories", "budget_periods", "source_balance", "source_actions", "source_chart",
                        "category_total", "category_months", "amount_field", "source_field", "category_field",
                        "date_field", "direction_field", "kind_field", "budget_field", "destination_field", "due_date_field",
                        "repeat_field", "person_field", "loan_field", "notes_field", "name_field", "starting_balance_field",
                        "spending_limit_field", "budget_period_field", "date_range_field", "category_rules_field"
                      ]
                    },
                    "label": {"type": "string"},
                    "period": {
                      "type": "string",
                      "enum": ["last_7_days", "this_month", "last_month", "last_6_months", "this_year", "all_time"]
                    },
                    "direction": {"type": "string", "enum": ["income", "expense", "transfer"]},
                    "kind": {
                      "type": "string",
                      "enum": ["default", "upcoming", "subscription", "repeating", "lent", "borrowed", "repayment", "correction"]
                    },
                    "source": {"type": "string", "description": "all, ask_user, or an ID already in the current interface"},
                    "budget": {"type": "string", "description": "all, ask_user, or an ID already in the current interface"},
                    "category": {"type": "string", "description": "all, ask_user, or an ID already in the current interface"},
                    "status": {"type": "string", "enum": ["upcoming", "overdue", "all"]},
                    "limit": {"type": "integer"},
                    "filters": {
                      "type": "array",
                      "items": {"type": "string", "enum": ["direction", "kind", "date", "category", "source", "budget", "unpaid"]}
                    },
                    "setting": {"type": "string", "enum": ["count_loans_in_totals"]},
                    "opens": {"type": "string", "description": "A screen ID"}
                  }
                }
              }
            }
          }
        }
      }
    },
    "settings": {
      "type": "array",
      "items": {
        "type": "object",
        "additionalProperties": false,
        "required": ["setting", "value"],
        "properties": {
          "setting": {"type": "string", "enum": ["folder_backup", "folder_backup_every", "drive_backup", "drive_backup_every", "gemini_nano", "reminders", "reminder_days_before", "reminder_time", "shake", "decimals", "count_loans", "payments_from_notifications", "language", "main_currency"]},
          "value": {"type": "string", "description": "One of the values of this setting"}
        }
      }
    },
    "message": {"type": "string", "description": "What the chat shows the user"}
  }
}
```

## Not tested yet

- Whether the AI reliably keeps IDs and order when it changes an existing interface.

Source: [Gemini structured output documentation](https://ai.google.dev/gemini-api/docs/structured-output), read 2026-12-24.
