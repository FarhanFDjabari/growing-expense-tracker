# Design system

Status: used by every component, 2026-12-25. How the app looks and why. The code is in `ui/design/`; the components in [SPEC_FORMAT.md](SPEC_FORMAT.md) are built from it.

The AI arranges components but never styles them. So every component has to look right next to any other, in any order, in light and dark.

## Idea

A ledger that grows. Calm and precise like bookkeeping, with one warm color for what is alive. The icon says the same: ledger bars, and the tallest one sprouts.

## Rules

1. **Amounts come first.** The amount is the largest or strongest text in every component. It gets smaller when it doesn't fit, and is never cut off.
2. **Red means a problem.** Overdue, over the limit, below zero, or an error. Ordinary spending is ink-colored, because spending money isn't a mistake.
3. **Green means income.** Nothing else.
4. **Marigold is rare.** The line on the net worth panel, the selected tab, filter or choice. If everything is marigold, nothing is.
5. **One dark panel.** Only net worth uses it, so a screen has one clear starting point.
6. **Color never speaks alone.** A state also has words ("Overdue since", "over", "Unpaid"), and an item's color comes with its first letter.
7. **An item keeps its color.** A category, source or person gets a tint from its ID, so Food looks the same in every list and chart.

## Colors

`Palette` in `Color.kt` names colors by what they mean. Components never contain a color value. `PaletteTest` checks every text pair for a contrast of at least 4.5, and bars for at least 3.

| Name | Light | Dark | Used for |
|---|---|---|---|
| `background` | `#EFF3F2` | `#0B1413` | Behind everything |
| `panel` | `#FFFFFF` | `#14201F` | Panels, inputs, navigation bar |
| `quiet` | `#E3EAE8` | `#243432` | Tracks of bars, quiet buttons |
| `ink`, `mutedInk` | `#10211F`, `#50625E` | `#E6EFED`, `#A0B4B0` | Text, secondary text |
| `primary` | `#0E5257` | `#8CD3D0` | Main button, links, bars |
| `hero` | `#0C3B40` | `#12464B` | The net worth panel |
| `accent` | `#FFB938` | `#FFB938` | Net worth line and its link |
| `selected` | `#FFE2A6` | `#5A4000` | Selected tab, filter, choice |
| `income`, `warning`, `danger` | green, amber, red | same, adjusted | States |
| `tints` | 6 soft pairs | 6 deep pairs | Items the user named |

The colors don't follow the phone's wallpaper (Material You), because green, amber and red carry meaning here.

## Type

IBM Plex Sans in three weights, included in the app. Its digits all have the same width, so amounts line up, and it has every common currency symbol. License: `assets/licenses/ibm_plex_sans.txt`.

| Style | Size | Used for |
|---|---|---|
| `displayMedium` | 44 | Net worth |
| `displaySmall` | 34 | A single total, the amount in a form |
| `headlineMedium` | 28 | Screen titles, chart amount |
| `headlineSmall` | 22 | Budget and summary amounts |
| `titleMedium` | 16 | Panel labels, buttons |
| `bodyLarge` | 16 | Rows |
| `bodySmall`, `label*` | 11 to 14 | Details, chips, links |

## Space and shape

- 16 from the screen edge and inside panels, 12 between panels.
- Corners: 24 for panels, 16 for buttons and inputs, 12 for tiles, round for chips and bars.
- No shadows. Panels stand out through color alone, and the only outlines are between the segments of a switch.
- Everything that can be tapped is at least 44 high.

## Building blocks

| Block | Use it for |
|---|---|
| `Panel` | The container of a component, with its label and link |
| `ItemRow` | One item: tile, name, details, amount |
| `LetterTile`, `IconTile`, `DateTile` | The start of a row: something the user named, a kind of movement, a due date |
| `BigAmount` | Any amount larger than a row |
| `Bar` | How much of something is used. One color, on a quiet track |
| `StatusChip` | A short state in words |
| `EmptyText` | What a component says before there is data |

## Adding a component

1. Build it from the blocks above. If something is missing, add a block, not a one-off.
2. Take colors from `palette` and text styles from `MaterialTheme.typography`.
3. Check it empty, with long names, with a very large amount, and in dark mode.
