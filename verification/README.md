# Calculation core: what is proven

| Part | What it is |
|---|---|
| `calculation/` | The Kotlin code the app uses. Plain JVM, no Android dependency. |
| `verification/Ledger.dfy` | The same rules, written as a precise model. |
| `verification/LedgerProofs.dfy` | Proofs that the model has the properties below. |
| `verification/generated/` | Java made from the model by Dafny. Tests only. Don't edit. |

The proofs are about the model, not the Kotlin code. `LedgerMatchesModelTest` links the two: it
makes the same random changes to both and compares every accept/refuse decision and every number.
That is strong evidence, not proof, that the Kotlin code follows the model.

## Commands

    ./gradlew :calculation:test     # Kotlin tests, including the comparison
    verification/check.sh           # checks proofs, regenerates generated/ (needs dafny 4.11.0)

After changing a rule: edit `Ledger.dfy`, run `check.sh`, change the Kotlin code, run the tests.

## Proven properties (numbers match LedgerProofs.dfy)

1. A transfer never changes net worth.
2. Net worth = opening balances + income - spending, with loans and repayments left out.
3. A transfer moves exactly its amount between its two sources.
4. An unpaid bill changes no balance, total or budget.
5. Paying a bill changes balances exactly as if it had been added already paid.
6. Transfers never count as income or spending.
7. The loan setting adds exactly the loan and repayment amounts to totals.
8. What is owed on a loan is never negative and never more than the loan.
9. A repayment lowers what is owed on its own loan only, by exactly its amount.
10. Budget periods cover every day exactly once, for any start day from 1 to 31.
11. Splitting a date range splits its budget spending exactly.
12. Spending outside a period, or on another budget post, never affects a budget.
13. A budget's spending is never negative and never more than the spending total.
14. Adding a transaction is accepted exactly when the result is a valid ledger.
15. The same for editing.
16. The same for deleting, so a loan with repayments can't be deleted.
17. Deleting a transaction undoes adding it.
18. Adding a source keeps the ledger valid.
19. A source can only be deleted when no transaction uses it.
20. Lending, borrowing and repaying never change net worth.

## Not covered by the proofs

- `Long` limits. The model has unlimited integers. The Kotlin code refuses single amounts above
  10^15 minor units and throws if a sum overflows.
- Storage, screens and the AI.

## Decided

- Net worth counts owed loans: money in sources, plus what others still owe, minus what the user
  still owes. The loan setting affects totals and budgets only, not net worth.

## Rules assumed while writing this (please confirm)

- Each source has an opening balance.
- Source balances may go below zero.
- Only an "upcoming" transaction can be unpaid.
- Budget periods are monthly.
- A loan that has repayments can be edited, but can't change kind or drop below what was repaid.
