# Verifying the calculations

Status: draft, 2026-12-24. How the app's money calculations are proven correct. The rules themselves are in [PLAN.md](PLAN.md).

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
3. All source balances together = starting balances + all income - all expenses, with loans and repayments counted.
4. An unpaid bill changes no balance, total or budget. Marking it paid counts it exactly once.
5. Deleting a transaction gives the same results as never having added it.

**Net worth**

6. A transfer doesn't change net worth.
7. Lending, borrowing and repaying don't change net worth.
8. Net worth = starting balances + income - expenses, without loans and repayments.
9. The setting that counts loans in totals changes no balance and no net worth.

**Totals, budgets and loans**

10. Spending by category, including Uncategorized, adds up to total spending.
11. Spending by budget post, including unassigned, adds up to total spending.
12. What is left of a loan is never below zero or above the loan amount.

**Budget periods**

13. Every date from a budget post's start to its end is in exactly one period.

## Exactness

- Amounts are whole numbers of the currency's smallest unit, such as cents. Decimal types like `Double` are never used for money.
- Kotlin numbers have a maximum size and Dafny's don't. The core uses checked arithmetic, so an amount that is too large causes an error, never a wrong total.
- Percentages are for display only and are rounded down, so a budget shows 100% only when the limit is reached.
- `assume` and `{:axiom}` make Dafny accept something without proof. They aren't allowed in the model.

## Checked so far

Statements 1 to 4, 6 to 8, and 10 to 13 held in a quick trial with 20,000 random transaction lists and 1,500 budget start dates. Two were only partly covered: statement 2 was checked for balances only, and marking a bill as paid (part of 4) wasn't included. This is a sanity check of the rules, not a proof.

Dafny 4.11.0 is installed. A small trial proved that a transfer keeps the total balance the same, rejected a deliberately wrong version, and ran the proven code as Java. The real model isn't written yet, and how the Java output fits into the Gradle build still has to be tried.

Source: [Dafny installation guide](https://dafny.org/latest/Installation), read 2026-12-24.
