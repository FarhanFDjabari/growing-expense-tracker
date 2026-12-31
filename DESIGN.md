# Design system

Status: used by every component, and checked against version 3.2 on 2026-12-29. Motion, the quick entry and budget pace were inspired by Cashew, an open source app. Only ideas were taken, because its license (GPL-3.0) covers its code. How the app looks and why. The code is in `ui/design/`; the components in [SPEC_FORMAT.md](SPEC_FORMAT.md) are built from it.

The AI arranges components but never styles them. So every component has to look right next to any other, in any order, in light and dark.

## Idea

A ledger that grows. Calm and precise like bookkeeping, with one warm color for what is alive. The icon says the same: ledger bars, and the tallest one sprouts.

## Rules

1. **Amounts come first.** The amount is the largest or strongest text in every component. It gets smaller when it doesn't fit, and is never cut off.
2. **Red means a problem.** Overdue, over the limit, below zero, or an error. There is one exception, chosen by the owner on 2026-12-28 because it makes a list faster to read: the amount of an expense is red in a list of transactions, in the quick entry and in a suggested payment, as income is green. Since 2026-12-31 the arrow of the expenses on the card with income and expenses has it, too, next to the green one of the income. It has a red of its own (`expense`), closer to pink than the one for problems. A bill that isn't paid yet stays gray, so the colors are only for what has happened. A transfer shows both of its amounts in the same colors: red for the account it leaves, green for the one it arrives in. A correction has no color, because it is neither. Everywhere else, such as in totals and charts, the amount spent is ink-colored.
3. **Green means income,** and what a transfer brings into an account. Also the sum of a day on which more came in than went out, and the word "Saved" after an export. Nothing else.
4. **Marigold is rare.** The line on the net worth panel, the selected filter or choice. If everything is marigold, nothing is.
5. **One dark panel.** Only net worth uses it, so a screen has one clear starting point. The widget has the same look, because on a home screen it is the app's only panel.
6. **Color never speaks alone.** A state also has words ("Overdue since", "over", "Unpaid"), and an item's color comes with its first letter.
7. **An item keeps its color.** A category, source or person gets a tint from its ID, so Food looks the same in every list and chart.

## Colors

`Palette` in `Color.kt` names colors by what they mean. Components never contain a color value. `PaletteTest` checks every text pair for a contrast of at least 4.5, and bars for at least 3.

| Name | Light | Dark | Used for |
|---|---|---|---|
| `background` | `#EFF3F2` | `#0B1413` | Behind everything |
| `panel` | `#FFFFFF` | `#14201F` | Panels, inputs, chips, sheets and the panel with the keypad |
| `quiet` | `#E3EAE8` | `#243432` | Tracks of bars, quiet buttons |
| `line` | `#C5D0CD` | `#3C4E4B` | Thin lines: the grid of a chart, outlines, between the two sides of a transfer |
| `ink`, `mutedInk` | `#10211F`, `#50625E` | `#E6EFED`, `#A0B4B0` | Text, secondary text |
| `primary` | `#0E5257` | `#8CD3D0` | Main button, links, bars |
| `hero` | `#0C3B40` | `#12464B` | The net worth panel |
| `accent` | `#FFB938` | `#FFB938` | Net worth line and its link |
| `selected` | `#FFE2A6` | `#5A4000` | Selected filter, choice |
| `income`, `warning`, `danger` | green, amber, red | same, adjusted | States |
| `expense` | `#BF1B38` | `#FF93A6` | The amount of a single expense, and what a transfer takes out |
| `tints` | 6 soft pairs | 6 deep pairs | Items the user named |

The colors don't follow the phone's wallpaper (Material You), because green, amber and red carry meaning here.

## Type

IBM Plex Sans in three weights, included in the app. Its digits all have the same width, so amounts line up, and it has every common currency symbol. License: `assets/licenses/ibm_plex_sans.txt`.

| Style | Size | Used for |
|---|---|---|
| `displayMedium` | 44 | Net worth, the amount in a form |
| `displaySmall` | 34 | A single total, the first words of the app |
| `headlineMedium` | 28 | The title of a tab or a first screen, the amount of a chart, of the page of an account or category, and of the quick entry |
| `titleLarge` | 20 | The title of a screen that was opened, next to the arrow back. `AppBar` decides this, not the screen |
| `headlineSmall` | 22 | Budget and summary amounts |
| `titleMedium` | 16 | Panel labels, buttons |
| `titleSmall` | 14 | The day above its transactions, and its sum |
| `bodyLarge` | 16 | Rows |
| `bodyMedium` | 14 | Text that explains something |
| `bodySmall`, `label*` | 11 to 14 | Details, chips, links |

## Amounts

`Money` writes every amount, so they look the same everywhere.

- **The number stands out.** The symbol is smaller and apart from it: "Rp 61,193,000", not "IDR61,193,000".
- **The symbol people use.** If the phone's language only knows a code, the symbol from the currency's own country is used. If two currencies in use would share a symbol such as $, one of them shows its code. Only one dollar is $: that of the phone's own country, or else the US dollar. Next to other currencies, every other dollar has its code, such as SGD and AUD. A sign the user types means the currency it is shown for.
- **Each amount in its own currency,** wherever a single account, transaction or budget is shown. Only what is added up is converted, and an account in another currency has its worth in small below its name, with "≈".
- **No empty decimals** where nobody uses them, such as in IDR. Real cents are always shown.
- **A day adds up.** Each day in a transaction list has its sum next to it: what came in minus what went out, in the rows below. Transfers aren't in it. If a list ends in the middle of a day, that day has no sum.
- **What is still to pay is apart from what has happened.** Every list of transactions has its unpaid bills in one row at the top, "Upcoming", which opens with a tap, or by itself during a search. Their tile is a page of a calendar instead of the category. A short list next to the bills leaves them out.
- **Separators** follow the language of the app, and appear while typing too.
- **Exact where it matters.** What a component is about is always exact. An amount that only explains another one is rounded from a million on: "Rp 3.02M of Rp 4M".
- **Negative** amounts have a real minus sign in front of the symbol.

## Space and shape

- 16 from the screen edge and inside panels, 12 between panels.
- What scrolls sideways goes from edge to edge, and the 16 scroll with it. `ChipRow` is the only row of chips.
- Corners: 24 for panels, 16 for buttons and inputs, 12 for tiles, round for chips and bars.
- Panels have no shadow and no outline, and stand out through color alone. Only what floats above the content has a shadow: the add button and menus.
- An outline is for the second button of a screen, the segments of a switch, today in the calendar, and the quick entry, which lies over another screen.
- Everything that can be tapped takes a touch at least 44 high, also if it looks smaller.

## Languages

Every text is in `values/strings.xml` in English and in `values-in/strings.xml` in Indonesian. A test fails if one is missing or has other placeholders.

- **Indonesian says "kamu"** and uses the words of everyday banking: "akun" for everything that holds money, "anggaran", "tagihan", "utang piutang", "kekayaan bersih". Words that people here use in English stay, such as "transfer", "e-wallet" and "API key".
- **Dates, amounts and names of currencies** come from Android, so they never need a translation: "Rp 45.000,50", "26 Des 2026", "7,6 jt".
- **A sentence is one text,** never put together from parts, because the order of words differs.
- From Android 13 on, the choice is the phone's own setting for each app. Before that, `Language.kt` keeps it. Texts outside a screen, such as in the widget, have to go through `Language.localized`.

## Motion

Movement says where something came from. It is never decoration, and it never makes the user wait: a screen can be used while it is still arriving.

| What | How |
|---|---|
| Opening an item, or pressing an add button | The item grows into the screen, and the screen shrinks back into it |
| Following a link | The next screen slides in from the right, and back out the same way |
| Changing tabs | A fade, because tabs are next to each other |
| Swiping back | The same way back follows the finger, so the user sees where it leads before they let go. Stopping returns to where it was. Android sends the finger from version 14 on (`navigation/Screens.kt`) |
| An amount that changed | It counts to the new value. After adding an expense, Home shows the totals move |
| Bars and lines | They fill once when first seen, then move from where they were |
| Rows that come, go or move | They slide to their place |

Durations and curves are in `Motion.kt`. Screens take 350 ms, amounts 700 ms. All of it stops when the user turns on "Remove animations" in Android. A screen reader always gets the final amount.

## Touch

The phone vibrates shortly for a few kinds of action, each always the same way. `Touch.kt` is the only place that does it, and it follows the phone's own setting.

| What happened | Feels like |
|---|---|
| Something was chosen: a chip, a tab, a day, a slice, an entry of a menu | A tick, and a lighter one while a finger moves along a chart |
| A key of the keypad, a switch | A key, on or off |
| Something was really saved, paid, removed or replaced | Done. Not for the tap, because that can still fail |
| It wasn't, because something is missing or not possible | Refused |
| A screen was opened | Nothing |

## Adding a transaction

The most frequent task, so it has its own layout: the amount on a keypad that also calculates, and everything else as chips that are visible at once. The usual expense is amount, category, save.

- There is one form for a transaction, for adding, editing, bills and loans alike. What only some transactions have, such as a person or a due date, appears below the kind.
- If a form of the interface leaves fields out, **Show all fields** adds the rest in the same place. Nothing that was entered is lost, and nothing moves to another screen.
- A transfer has a line for each account, with what left and what arrived there, because it is neither spent nor earned. The idea is from Cashew.
- The keypad and the save button share one panel at the bottom, with 16 around it and 8 between the keys. The same panel ends every form, and every sheet that asks for an amount.
- The keypad makes room as soon as someone scrolls, and comes back with a tap on the amount. When editing, it starts hidden.
- Every amount in the app is typed on this keypad, never on the phone's keyboard, so calculating and the decimal mark work the same everywhere. The phone's keyboard is only for words.
- The source used last is already chosen. Categories used most come first. There is no budget to choose, unless the user made one that only counts what they pick.
- The add button floats on the first tab and wherever transactions are listed. It hides while a button of the interface that does the same is in view, so there are never two.

## One app, many layouts

Every user has a different layout, so it can't be what the app's behavior depends on. The layout decides **what is visible and where**. The app decides **what everything does**.

1. **Every feature has one home.** For the history, charts, budgets, bills, loans, sources and categories, that is the tab that shows all of it. If the layout has none, it is a complete screen of the app. `Feature` and `homeOf` find it, and `go` is the only way there.
2. **A part leads to its home.** The net worth card, the last transactions or the next bills name the home in their corner and open it, with the same thing in view. Nothing leads to a second version of what a tab already shows.
3. **One item always opens the same detail screen:** a source, a category, a budget or a total. It opens on top of the current tab.
4. **The frame never changes.** Search and the assistant are at the top of every screen that isn't a form. Back closes what was opened, then goes to the first tab, then leaves the app. Each tab remembers what is open in it. Tapping the current tab closes that, and then scrolls to the top. Only a link to all of a feature starts its tab from the beginning, and an import closes everything.
5. **An action is where it makes sense.** The add button is on the first tab and wherever transactions are listed, and fills in what the screen is about. A complete list has a link to add to it. Two things that do the same are never in view together.
6. **Hiding removes a shortcut, not a feature.** What is recorded can still be found through search and the detail screens, and the chat lists every feature, hidden or not. See "What can this app do?" in [AI_FLOW.md](AI_FLOW.md).
7. **What is a kind of something else isn't a second place.** A bill is a transaction that isn't paid yet, so it is in the history with the others, with a filter for unpaid ones and a button to pay it. A tab with only bills makes sense for someone who only wants bills, not next to a history.

| Tapped | Leads to | If no tab shows it |
|---|---|---|
| Net worth card | The tab with the net worth chart | The app's charts screen |
| Some transactions, search | The tab with the full history | The app's history |
| Some bills | The tab with all bills, or else the history with only the unpaid ones | The app's history, the same way |
| Some sources | The tab with all of them | The app's screen with all of them |
| A source, category or budget | Its detail screen | The same |
| Income or expenses, a bar of a chart | The transactions behind it | The same |
| A transaction, bill or loan | Its form | The same |

### The page of a budget, an account or a category

Since version 3 the chat can change what is on it, for one item or for all. [PAGES.md](PAGES.md) has the parts and the rules. For the look, this means:

- **Every order has to look right.** A part never relies on the one above it, and the amount that says what the page is about can also be in the middle.
- **What says it isn't everything can't be hidden.** While a page is narrowed to a month or a kind, its filters are there, even if the layout leaves them out.
- **The frame stays:** the button to edit at the top, and the transactions at the end.

## Rows of transactions

- **Paid or not is seen at once.** A paid one has the tile of its category and a colored amount. An unpaid one has a page of a calendar and a gray amount, and a round button to pay it. A skipped one has the icon for skipping, a gray amount and the word "Skipped".
- **Skip has its own line below the bill,** in line with the text, and not next to the button to pay. The two are opposites, so they shouldn't be mistaken for each other. It asks first and says which date is left out.
- **Holding one picks it.** From then on a tap picks more. The title is replaced by how many are picked and what they add up to, and the buttons by those for all of them: select all, export, delete. The cross ends it. A picked row has a check and the color for what is selected.
- **A choice of a few opens a menu** at the button, such as Excel or CSV for an export. A question that needs an explanation is a dialog.

## Quick entry

Holding an add button opens it over the current screen, because the usual expense isn't worth leaving it for. [AI_FLOW.md](AI_FLOW.md) says how it reads a line.

- It looks like a chat: a box at the bottom, what the user wrote as a bubble, and a card with what was understood.
- **Nothing is saved before Add.** The amount is the largest text on the card. Everything else is a chip that can be tapped to change it.
- Several payments in one line get a card each, and only one of them is open.
- The amount has the same color as in a list: red or green, and none for a bill that is still to pay. A payment that the app suggests has them, too.

## Notices

What waits for the user is one line above every screen that isn't a form, with one button. Its color says how much it matters: the one for problems if a backup doesn't work, the one for warnings if an exchange rate is missing, and the one for what is selected if payments wait to be checked.

## Lock

If the user turned it on, a locked app is a screen with a lock, one sentence and one button. No amount, name or tab is there. As soon as another app is in front, the same lock covers the content, so the list of recent apps shows nothing. Widgets and reminders leave out their amounts.

## Dates

One calendar for a single day and for a range, in `Calendar.kt`. Material's own has margins of its own for its heading, months, weekdays and buttons, which can't be changed. Here the heading, the month, the days and the buttons share the same two edges. The month is swiped or changed with the arrows, and a tap on its name shows the years. The week starts as it does in the user's country.

## Charts

- **The form follows the question.** A line for how something went over time, a pie for what a whole is made of, bars from the largest to the smallest to compare those parts, columns to compare months or periods. The pie is never alone, because close slices can't be compared by eye.
- **Colors belong to items.** A slice and its bar have the color of the category's tile, in a stronger tone (`slices` in `Color.kt`). Any two can be next to each other, so all pairs were checked for people with red-green and blue-yellow color blindness, in both themes. A pie has at most 6 colors, and the rest is one gray slice.
- **Everything else is teal.** What is chosen keeps its color and the rest gets paler. Only a column over its limit is red.
- **What it is compared with is quiet:** the period before is a thin gray line, and a limit is dashed. A key below says which is which.
- **Every card about a period can show another one.** The period is in its corner: the usual ones, all time, or dates of the user's own. It is the same list as in the filters. The layout says where a card starts, and the choice lasts until the app starts again.
- **A tap answers.** Dragging along a line shows the amount on that day. Tapping a column or category narrows everything below it, and tapping it again goes back. The amounts shown are always exact.

## Budget pace

The line on a budget bar is today. A bar that ends before it is within the limit so far. Below it is what can be spent per day until the period ends, rounded down to whole units. A budget with dates of its own has no line before it starts and after it ends.

## Widget

Placing it asks what it shows: one budget, or this month's spending. Android 12 can skip that question, but then nobody would know there is a choice. Holding the widget lets the user change it later.

What is left of one budget, as large as it fits. It has three layouts, chosen by the size the user gives it:

| Size | Shows |
|---|---|
| One cell wide | Only the add button |
| A row | Name, dates of the period, amount, what can be spent per day and the percentage, without a button. From 78 dp high also the bar. With large letters both need more room |
| 200 dp high and more | All of it, with the percentage and a wide add button |

The sizes are those of a budget in Cashew, with a smaller name: 18 sp for the name and for the amount, whose number is bold, 13 sp for what is around it and for what can be spent per day, and 12 sp for the dates. In a low row only the name gets smaller. The name is as bright as the amount, and everything else is muted. The bar has the same distance to the digits above it as to the text below it, about 8 dp in a row and 11 dp in a large widget. That counts from the digits, not from their line, which is higher.

A tap opens the budget it shows. With this month's spending, it opens the app. While the app lock is on, it shows no amounts.

The bar is drawn as a picture, because no widget view can show today on it. Android 12 and newer show the real layout in the widget list, with example texts. Older versions show a picture of it, which `WidgetPreviewTest` draws from the same layout. Draw it again after changing the layout.

## Splash screen

The icon grows: three ledger bars rise from the ground, then the tallest one sprouts. It is the app's idea in 0.7 seconds, on the same dark green as the icon and the net worth panel, in light and dark.

- It never makes the user wait. It stays only until the data is loaded and then fades out, even if the animation isn't finished.
- It hides the empty moment before the first screen, so the app never opens on a blank page.
- Before Android 12 the icon stands still, because Android can't move it there.

## Tabs

Inspired by the Claude app. The tabs are part of the screen, not a bar with its own color: solid icons without names, and one quiet pill that slides to the chosen tab. The finger can also slide along them. The name is the title at the top of the screen, and appears when a tab is held. A screen reader always gets it. If the AI gives two tabs the same icon, the names are shown, because the icons alone would say nothing.

A list goes on under the tabs, and there is no line between them. Towards the bottom it gets more blurred and paler. A form ends above the tabs instead, because its buttons are at the bottom.

- The blur needs Android 13. Android 12 can blur too, but there a blurred screen isn't drawn again when its content moves. Older versions only get the fade.
- The list itself is blurred. A blurred copy inside the bar keeps showing old content, because Android doesn't draw it again when the list scrolls.
- Android paints no strip of its own behind the phone's three buttons, because that would be a line again.

## Building blocks

| Block | Use it for |
|---|---|
| `Panel` | The container of a component, with its label and link |
| `ItemRow` | One item: tile, name, details, amount |
| `LetterTile`, `IconTile`, `DateTile` | The start of a row: something the user named, a kind of movement, a due date |
| `BigAmount`, `RollingAmount` | Any amount larger than a row. `RollingAmount` counts when it changes |
| `Bar` | How much of something is used. One color, on a quiet track, with an optional line to compare with |
| `Modifier.opens` | Instead of `clickable`, for anything that opens a screen |
| `Chip`, `ChipRow` | A filter or one of several choices, and the row for them |
| `HeroSwitch` | A choice on the dark panel, such as the language or the currency of the net worth |
| `ActionTiles` | Two to four actions next to each other, none louder than the others |
| `RowButton` | What can be done with the row above it, such as Skip |
| `FilterBar` | The filters above a list |
| `StatusChip` | A short state in words |
| `EmptyText` | What a component says before there is data |

## Adding a component

1. Build it from the blocks above. If something is missing, add a block, not a one-off.
2. Take colors from `palette` and text styles from `MaterialTheme.typography`.
3. Check it empty, with long names, with a very large amount, and in dark mode.
