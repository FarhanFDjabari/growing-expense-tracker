# Verifying the calculations

Status: all 19 statements proven, 2026-12-28. How the app's money calculations are proven correct. The rules themselves are in [PLAN.md](PLAN.md).

## What a proof gives us

A proof shows that a calculation follows a stated rule for every possible input, not only the ones we test. It doesn't show that the rule is what the user wants, that the user typed the right amount, or that code outside the proof is correct.

So only the calculations are proven. They are small, have clear rules, and a mistake in them is hard to notice.

| Part | How it is checked |
|---|---|
| Balances, net worth, totals, budgets, loans, budget periods | Proof, plus comparison with the Kotlin code |
| Saving and loading (Room) | Tests |
| Interface spec validator | Tests |
| Screens and components | Tests |
| AI choices | The test requests in [AI_FLOW.md](AI_FLOW.md) |

## Approach

1. **One calculation core.** All calculations live in one plain Kotlin module with no Android, database or interface code. It takes a list of transactions and returns results. Room only stores and loads rows, and components only display results.
2. **A proven model.** The same rules are written in [Dafny](https://dafny.org), a language that proves code against its stated rules. The build fails if a proof does.
3. **A comparison test.** Dafny can produce Java code from the proven model. A unit test creates thousands of random transaction lists and checks that the Kotlin core and the proven model give identical results.

The proof covers the Dafny model, not the Kotlin code directly. Step 3 connects the two by testing, so it is strong evidence but not a proof. The Dafny code is used only for development and doesn't ship in the app.

**Why Dafny:** it proves much of the routine work automatically, and it can produce Java, which makes step 3 possible. Lean is a more powerful theorem prover, but it needs more proof work by hand and has no direct path to Java or Kotlin. These rules are mostly sums and date ranges, so they don't need that power.

## Statements to prove

**Balances**

1. A transaction changes only its own source, and a transfer only its source and destination.
2. The order of transactions doesn't change any result.
3. All source balances together = starting balances + all income - all expenses + all corrections, with loans and repayments counted.
4. An unpaid bill changes no balance, total or budget. Marking it paid counts it exactly once.
5. Deleting a transaction gives the same results as never having added it.

**Net worth**

6. A transfer doesn't change net worth.
7. Lending, borrowing and repaying don't change net worth.
8. Net worth = starting balances + income - expenses + corrections, without loans and repayments.
9. The setting that counts loans in totals changes no balance and no net worth.

**Totals, budgets and loans**

10. Spending by category, including Uncategorized, adds up to total spending.
11. A budget post that counts every category and source, and out of which nothing was taken, shows exactly the total spending in its period, and one for some categories exactly what was spent in those, no matter when the post was made.
12. What is left of a loan is never below zero or above the loan amount.

**Budget periods**

13. Every date from a budget post's start to its end is in exactly one period. A post with dates of its own has only one.

**Corrections**

14. A balance correction changes the balance of its source and net worth by exactly its amount, and no total, category or budget.

**Several currencies**

15. What is in one currency is a valid ledger of its own, so all statements above hold in each currency.
16. Exchanging money lowers net worth in one currency by exactly what left, raises it in the other by exactly what arrived, and is never income or spending.
17. With a single currency, nothing is different from a ledger without currencies.

**What a budget leaves out**

18. Taking an expense out of a budget post lowers what that post shows by exactly what it counted of it, and changes no other post, balance or total.
19. If every source is in one of two groups, a post for each group together shows what one for all sources does.

## Exactness

- Amounts are whole numbers of the currency's smallest unit, such as cents. Decimal types like `Double` are never used for money.
- Kotlin numbers have a maximum size and Dafny's don't. The core uses checked arithmetic, so an amount that is too large causes an error, never a wrong total.
- Percentages are for display only and are rounded down, so a budget shows 100% only when the limit is reached.
- `assume` and `{:axiom}` make Dafny accept something without proof. They aren't allowed in the model.

## Results

All 19 statements are proven in `verification/LedgerProofs.dfy`, without `assume` or `{:axiom}`.

| Statement | Proven by |
|---|---|
| 1 | `OnlyItsSources` |
| 2 | `OrderDoesNotMatter` |
| 3 | `SourcesConserved` |
| 4 | `UnpaidChangesNothing`, `PayingCountsOnce` |
| 5 | `DeleteUndoesAdd` together with 2 |
| 6 | `TransferKeepsNetWorth` |
| 7 | `LoansKeepNetWorth` |
| 8 | `NetWorthConserved` |
| 9 | Nothing to prove: balances and net worth don't take the setting as an input. `LoanSettingIsExact` shows what it does change |
| 10 | `BreakdownsAddUp`, for any date range |
| 11 | `EverythingIsAllSpending`, `SomeCategoriesAddUp` |
| 12 | `OutstandingInRange` |
| 13 | `InExactlyOnePeriod`, `OnceIsOnePeriod`, `NothingAfterEnd` |
| 14 | `CorrectionOnlyChangesBalance` |
| 15 | `EachCurrencyIsValid` |
| 16 | `ExchangeIsExact` |
| 17 | `OneCurrencyIsTheSame` |
| 18 | `TakingOutIsExact` |
| 19 | `AccountsAddUp` |

Also proven: every accepted change leaves the data valid under the rules in PLAN.md. For adding, editing and deleting transactions, a change is refused only if the result would be invalid (`AddTxCorrect`, `UpdateTxCorrect`, `DeleteTxCorrect`). The same holds with several currencies (`PricedChangesCorrect`, `PricedSourceChangesValid`).

`LedgerMatchesModelTest` makes thousands of random changes to the Kotlin code and the model, and compares every decision and number. Bugs planted on purpose in either one were caught.

**Not covered by the proofs:** converting. Sums are made in each currency, which is proven, and then converted once each. `RatesTest` compares the result with exact arithmetic. Also number size limits: the app refuses single amounts above 10^15 of the smallest unit, and a sum that doesn't fit throws an error.

## Commands

    ./gradlew :calculation:test     # Kotlin tests, including the comparison
    ./gradlew :app:testDebugUnitTest # data layer tests, no emulator needed
    ./gradlew :app:connectedDebugAndroidTest # screen tests, on a running emulator
    verification/check.sh           # checks the proofs, updates verification/generated/ (needs Dafny 4.11.0)

To change a rule: edit `Ledger.dfy`, run `check.sh`, change the Kotlin code, run the tests. Don't edit `verification/generated/` by hand.

## Confirmed choices

Confirmed on 2026-12-24. The core uses the strictest option for each.

- A category can't be deleted while a transaction or a budget rule uses it.
- A budget post can't be deleted while expenses are picked for it.
- For both, the app can move the transactions to Uncategorized or unassigned and then delete, as ordinary changes saved together. The core and its proofs stay as they are.
- Expenses can only be picked for a budget post that counts picked ones, and it can't stop doing so while it has any.
- A loan with repayments can be edited, but not to another kind or to less than what was repaid.
- Source balances may go below zero.
