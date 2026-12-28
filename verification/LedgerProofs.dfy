include "Ledger.dfy"

module LedgerProofs {
  import opened LedgerModel

  // ---------- Helpers about sums ----------

  lemma SumAppend(a: seq<Tx>, b: seq<Tx>, f: Tx -> int)
    ensures SumBy(a + b, f) == SumBy(a, f) + SumBy(b, f)
  {
    if |a| == 0 { assert a + b == b; }
    else { assert (a + b)[1..] == a[1..] + b; SumAppend(a[1..], b, f); }
  }

  lemma SumOne(t: Tx, f: Tx -> int) ensures SumBy([t], f) == f(t) {}

  lemma SumAdd1(txs: seq<Tx>, t: Tx, f: Tx -> int)
    ensures SumBy(txs + [t], f) == SumBy(txs, f) + f(t)
  { SumAppend(txs, [t], f); SumOne(t, f); }

  lemma SumRemove(txs: seq<Tx>, i: int, f: Tx -> int)
    requires 0 <= i < |txs|
    ensures SumBy(txs[..i] + txs[i+1..], f) == SumBy(txs, f) - f(txs[i])
  {
    SumAppend(txs[..i], txs[i+1..], f);
    assert txs == txs[..i] + ([txs[i]] + txs[i+1..]);
    SumAppend(txs[..i], [txs[i]] + txs[i+1..], f);
    SumAppend([txs[i]], txs[i+1..], f); SumOne(txs[i], f);
  }

  lemma SumReplace(txs: seq<Tx>, i: int, t: Tx, f: Tx -> int)
    requires 0 <= i < |txs|
    ensures SumBy(txs[i := t], f) == SumBy(txs, f) - f(txs[i]) + f(t)
  {
    var u := txs[i := t];
    SumRemove(txs, i, f); SumRemove(u, i, f);
    assert u[..i] == txs[..i] && u[i+1..] == txs[i+1..];
  }

  lemma SumNonNeg(txs: seq<Tx>, f: Tx -> int)
    requires forall t :: t in txs ==> f(t) >= 0
    ensures SumBy(txs, f) >= 0
  { if |txs| > 0 { SumNonNeg(txs[1..], f); } }

  lemma SumLe(txs: seq<Tx>, f: Tx -> int, g: Tx -> int)
    requires forall t :: t in txs ==> f(t) <= g(t)
    ensures SumBy(txs, f) <= SumBy(txs, g)
  { if |txs| > 0 { SumLe(txs[1..], f, g); } }

  lemma SumSplit(txs: seq<Tx>, f: Tx -> int, g: Tx -> int, h: Tx -> int)
    requires forall t :: t in txs ==> f(t) + g(t) == h(t)
    ensures SumBy(txs, f) + SumBy(txs, g) == SumBy(txs, h)
  { if |txs| > 0 { SumSplit(txs[1..], f, g, h); } }

  lemma FindUnique(txs: seq<Tx>, i: int)
    requires UniqueTxs(txs) && 0 <= i < |txs|
    ensures Find(txs, txs[i].id) == Some(i)
  { var r := Find(txs, txs[i].id); assert txs[i] in txs; }

  // ---------- 1-3: net worth ----------

  function Signed(t: Tx): int {
    if !t.paid then 0 else match t.direction case Income => t.amount case Expense => -t.amount case Transfer => 0
  }
  function EffectAll(sources: seq<Source>, t: Tx): int {
    if |sources| == 0 then 0 else Effect(t, sources[0].id) + EffectAll(sources[1..], t)
  }
  function Hit(sources: seq<Source>, id: int, a: int): int {
    if |sources| == 0 then 0 else (if sources[0].id == id then a else 0) + Hit(sources[1..], id, a)
  }
  lemma HitOnce(sources: seq<Source>, id: int, a: int)
    requires UniqueSources(sources)
    ensures Hit(sources, id, a) == if HasSource(sources, id) then a else 0
  {
    if |sources| > 0 {
      HitOnce(sources[1..], id, a);
      if HasSource(sources[1..], id) {
        var i :| 0 <= i < |sources[1..]| && sources[1..][i].id == id;
        assert sources[i+1].id == id;
      } else if HasSource(sources, id) {
        var i :| 0 <= i < |sources| && sources[i].id == id;
        if i > 0 { assert sources[1..][i-1].id == id; }
      }
    }
  }
  lemma EffectAllIsHits(sources: seq<Source>, t: Tx)
    ensures !t.paid ==> EffectAll(sources, t) == 0
    ensures t.paid && t.direction == Income ==> EffectAll(sources, t) == Hit(sources, t.source, t.amount)
    ensures t.paid && t.direction == Expense ==> EffectAll(sources, t) == Hit(sources, t.source, -t.amount)
    ensures t.paid && t.direction == Transfer && t.toSource.Some? ==>
      EffectAll(sources, t) == Hit(sources, t.source, -t.amount) + Hit(sources, t.toSource.value, t.amount)
  { if |sources| > 0 { EffectAllIsHits(sources[1..], t); } }

  lemma EffectAllSigned(sources: seq<Source>, t: Tx)
    requires UniqueSources(sources) && Shape(t) && Refs(sources, t)
    ensures EffectAll(sources, t) == Signed(t)
  {
    EffectAllIsHits(sources, t);
    HitOnce(sources, t.source, t.amount); HitOnce(sources, t.source, -t.amount);
    if t.toSource.Some? { HitOnce(sources, t.toSource.value, t.amount); }
  }

  lemma SourcesAdd1(sources: seq<Source>, txs: seq<Tx>, t: Tx)
    ensures SourcesTotal(sources, txs + [t]) == SourcesTotal(sources, txs) + EffectAll(sources, t)
  {
    if |sources| > 0 {
      SumAdd1(txs, t, EffectOn(sources[0].id));
      SourcesAdd1(sources[1..], txs, t);
    }
  }
  lemma SourcesEmpty(sources: seq<Source>) ensures SourcesTotal(sources, []) == Openings(sources)
  { if |sources| > 0 { SourcesEmpty(sources[1..]); } }

  lemma SourcesConserved(sources: seq<Source>, txs: seq<Tx>)
    requires UniqueSources(sources) && forall t :: t in txs ==> Shape(t) && Refs(sources, t)
    ensures SourcesTotal(sources, txs) == Openings(sources) + IncomeTotal(txs, true) - SpendingTotal(txs, true) + CorrectionTotal(txs)
  {
    if |txs| == 0 { assert txs == []; SourcesEmpty(sources); }
    else {
      var r, t := txs[..|txs|-1], txs[|txs|-1];
      assert txs == r + [t];
      SourcesConserved(sources, r); SourcesAdd1(sources, r, t); EffectAllSigned(sources, t);
      SumAdd1(r, t, CountedAs(Income, true)); SumAdd1(r, t, CountedAs(Expense, true)); SumAdd1(r, t, Corrected());
    }
  }

  // The part of Owed that comes from the loans themselves, before any repayment.
  function Principal(): Tx -> int {
    (t: Tx) => if t.kind == Lent then t.amount else if t.kind == Borrowed then -t.amount else 0
  }
  // The change to Owed caused by one repayment.
  function Settles(): Tx -> int {
    (t: Tx) => if t.kind != Repayment then 0 else if t.direction == Income then -t.amount else t.amount
  }
  function SettledIn(loans: seq<Tx>, t: Tx): int {
    if |loans| == 0 then 0
    else
      var x := loans[0];
      var one := if x.kind == Lent then -RepaidBy(x.id)(t) else if x.kind == Borrowed then RepaidBy(x.id)(t) else 0;
      one + SettledIn(loans[1..], t)
  }

  lemma OwedEmpty(loans: seq<Tx>) ensures Owed(loans, []) == SumBy(loans, Principal())
  { if |loans| > 0 { OwedEmpty(loans[1..]); } }

  lemma OwedAdd1(loans: seq<Tx>, txs: seq<Tx>, t: Tx)
    ensures Owed(loans, txs + [t]) == Owed(loans, txs) + SettledIn(loans, t)
  { if |loans| > 0 { SumAdd1(txs, t, RepaidBy(loans[0].id)); OwedAdd1(loans[1..], txs, t); } }

  lemma SettledNowhere(loans: seq<Tx>, t: Tx)
    requires t.loan.None? || forall i :: 0 <= i < |loans| ==> loans[i].id != t.loan.value
    ensures SettledIn(loans, t) == 0
  { if |loans| > 0 { SettledNowhere(loans[1..], t); } }

  lemma SettledOnce(loans: seq<Tx>, t: Tx, i: int)
    requires UniqueTxs(loans) && 0 <= i < |loans| && t.kind == Repayment && t.loan == Some(loans[i].id)
    requires Repays(t, loans[i])
    ensures SettledIn(loans, t) == Settles()(t)
  { if i == 0 { SettledNowhere(loans[1..], t); } else { SettledOnce(loans[1..], t, i - 1); } }

  lemma OwedIsSums(l: Ledger, n: int)
    requires Valid(l) && 0 <= n <= |l.txs|
    ensures Owed(l.txs, l.txs[..n]) == SumBy(l.txs, Principal()) + SumBy(l.txs[..n], Settles())
  {
    if n == 0 { assert l.txs[..0] == []; OwedEmpty(l.txs); }
    else {
      var t := l.txs[n-1];
      assert l.txs[..n] == l.txs[..n-1] + [t];
      OwedIsSums(l, n - 1);
      OwedAdd1(l.txs, l.txs[..n-1], t);
      SumAdd1(l.txs[..n-1], t, Settles());
      assert TxOk(l, t);
      if t.loan.Some? { SettledOnce(l.txs, t, Find(l.txs, t.loan.value).value); } else { SettledNowhere(l.txs, t); }
    }
  }

  // Money lent out or paid back, minus money borrowed or received back.
  function LoanFlow(): Tx -> int { (t: Tx) => LoanPart(Expense)(t) - LoanPart(Income)(t) }
  function LoanSum(): Tx -> int { (t: Tx) => Principal()(t) + Settles()(t) }

  lemma FlowIsSum(t: Tx)
    requires Shape(t)
    ensures LoanFlow()(t) == LoanSum()(t)
  {
    assert LoanPart(Expense)(t) == if IsLoanRelated(t) && t.direction == Expense then t.amount else 0;
    assert LoanPart(Income)(t) == if IsLoanRelated(t) && t.direction == Income then t.amount else 0;
    assert Principal()(t) == if t.kind == Lent then t.amount else if t.kind == Borrowed then -t.amount else 0;
    assert Settles()(t) == if t.kind != Repayment then 0 else if t.direction == Income then -t.amount else t.amount;
    assert LoanFlow()(t) == LoanPart(Expense)(t) - LoanPart(Income)(t);
    assert LoanSum()(t) == Principal()(t) + Settles()(t);
  }

  lemma SumDiff(txs: seq<Tx>)
    ensures SumBy(txs, LoanFlow()) == SumBy(txs, LoanPart(Expense)) - SumBy(txs, LoanPart(Income))
  { if |txs| > 0 { SumDiff(txs[1..]); } }

  // 1. A transfer never changes net worth.
  lemma TransferKeepsNetWorth(l: Ledger, t: Tx)
    requires Valid(l) && t.direction == Transfer && AddTx(l, t).Some?
    ensures NetWorth(AddTx(l, t).value) == NetWorth(l)
  {
    AddTxCorrect(l, t);
    NetWorthConserved(l); NetWorthConserved(AddTx(l, t).value);
    TransferNotInTotals(l.txs, t, false); SumAdd1(l.txs, t, Corrected());
  }

  // 2. Net worth = opening balances + income - spending + corrections, with loans and repayments left out.
  lemma NetWorthConserved(l: Ledger)
    requires Valid(l)
    ensures NetWorth(l) == Openings(l.sources) + IncomeTotal(l.txs, false) - SpendingTotal(l.txs, false) + CorrectionTotal(l.txs)
  {
    forall t | t in l.txs ensures Shape(t) && Refs(l.sources, t) && LoanSum()(t) <= LoanFlow()(t) <= LoanSum()(t) {
      var i :| 0 <= i < |l.txs| && l.txs[i] == t; assert TxOk(l, l.txs[i]); FlowIsSum(t);
    }
    SourcesConserved(l.sources, l.txs);
    assert l.txs[..|l.txs|] == l.txs;
    OwedIsSums(l, |l.txs|);
    SumSplit(l.txs, Principal(), Settles(), LoanSum());
    SumLe(l.txs, LoanSum(), LoanFlow()); SumLe(l.txs, LoanFlow(), LoanSum());
    SumDiff(l.txs);
    LoanSettingIsExact(l.txs);
  }

  // 20. Lending, borrowing and repaying never change net worth.
  lemma LoansKeepNetWorth(l: Ledger, t: Tx)
    requires Valid(l) && IsLoanRelated(t) && AddTx(l, t).Some?
    ensures NetWorth(AddTx(l, t).value) == NetWorth(l)
  {
    AddTxCorrect(l, t);
    NetWorthConserved(l); NetWorthConserved(AddTx(l, t).value);
    SumAdd1(l.txs, t, CountedAs(Income, false)); SumAdd1(l.txs, t, CountedAs(Expense, false)); SumAdd1(l.txs, t, Corrected());
  }

  // 25. A correction changes the balance of its source and net worth by exactly its amount, and no total or budget.
  lemma CorrectionOnlyChangesBalance(l: Ledger, t: Tx, s: Source, key: Option<int>, d: Direction,
                                     post: Budget, a: Date, b: Date, loans: bool)
    requires Valid(l) && t.kind == Correction && AddTx(l, t).Some?
    ensures var signed := if t.direction == Income then t.amount else -t.amount;
      && Balance(l.txs + [t], s) == Balance(l.txs, s) + (if s.id == t.source then signed else 0)
      && NetWorth(AddTx(l, t).value) == NetWorth(l) + signed
    ensures IncomeTotal(l.txs + [t], loans) == IncomeTotal(l.txs, loans)
    ensures SpendingTotal(l.txs + [t], loans) == SpendingTotal(l.txs, loans)
    ensures GroupTotal(l.txs + [t], key, d, loans) == GroupTotal(l.txs, key, d, loans)
    ensures BudgetSpent(l.txs + [t], post, a, b, loans) == BudgetSpent(l.txs, post, a, b, loans)
  {
    AddTxCorrect(l, t);
    OnlyItsSources(l.txs, t, s);
    NetWorthConserved(l); NetWorthConserved(AddTx(l, t).value);
    SumAdd1(l.txs, t, CountedAs(Income, false)); SumAdd1(l.txs, t, CountedAs(Expense, false)); SumAdd1(l.txs, t, Corrected());
    SumAdd1(l.txs, t, CountedAs(Income, loans)); SumAdd1(l.txs, t, CountedAs(Expense, loans));
    SumAdd1(l.txs, t, InGroup(key, d, loans)); SumAdd1(l.txs, t, InBudgetOf(post, a, b, loans));
  }

  // 3. A transaction changes only its own source, a transfer only its two sources, each by
  //    exactly the amount.
  lemma OnlyItsSources(txs: seq<Tx>, t: Tx, s: Source)
    requires Shape(t)
    ensures Balance(txs + [t], s) == Balance(txs, s)
      + (if !t.paid then 0
         else if s.id == t.source then (if t.direction == Income then t.amount else -t.amount)
         else if t.toSource == Some(s.id) then t.amount else 0)
  { SumAdd1(txs, t, EffectOn(s.id)); }

  // ---------- 4-5: upcoming bills ----------

  // 4. An unpaid bill changes no balance, total or budget.
  lemma UnpaidChangesNothing(txs: seq<Tx>, t: Tx, s: Source, post: Budget, a: Date, b: Date, loans: bool)
    requires !t.paid
    ensures Balance(txs + [t], s) == Balance(txs, s)
    ensures IncomeTotal(txs + [t], loans) == IncomeTotal(txs, loans)
    ensures SpendingTotal(txs + [t], loans) == SpendingTotal(txs, loans)
    ensures BudgetSpent(txs + [t], post, a, b, loans) == BudgetSpent(txs, post, a, b, loans)
  {
    SumAdd1(txs, t, EffectOn(s.id)); SumAdd1(txs, t, CountedAs(Income, loans));
    SumAdd1(txs, t, CountedAs(Expense, loans)); SumAdd1(txs, t, InBudgetOf(post, a, b, loans));
  }

  // 5. Marking it paid counts it exactly once, in every number.
  lemma PayingCountsOnce(txs: seq<Tx>, i: int, s: Source, post: Budget, a: Date, b: Date, loans: bool)
    requires 0 <= i < |txs| && !txs[i].paid
    ensures var t := txs[i].(paid := true); var after := txs[i := t];
      && Balance(after, s) == Balance(txs, s) + Effect(t, s.id)
      && IncomeTotal(after, loans) == IncomeTotal(txs, loans) + Counted(t, Income, loans)
      && SpendingTotal(after, loans) == SpendingTotal(txs, loans) + Counted(t, Expense, loans)
      && BudgetSpent(after, post, a, b, loans) == BudgetSpent(txs, post, a, b, loans) + InBudget(t, post, a, b, loans)
  {
    var t := txs[i].(paid := true);
    SumReplace(txs, i, t, EffectOn(s.id));
    SumReplace(txs, i, t, CountedAs(Income, loans)); SumReplace(txs, i, t, CountedAs(Expense, loans));
    SumReplace(txs, i, t, InBudgetOf(post, a, b, loans));
  }

  // ---------- 6-7: totals and the loan setting ----------

  // 6. Transfers never count as income or spending.
  lemma TransferNotInTotals(txs: seq<Tx>, t: Tx, loans: bool)
    requires t.direction == Transfer
    ensures IncomeTotal(txs + [t], loans) == IncomeTotal(txs, loans)
    ensures SpendingTotal(txs + [t], loans) == SpendingTotal(txs, loans)
  { SumAdd1(txs, t, CountedAs(Income, loans)); SumAdd1(txs, t, CountedAs(Expense, loans)); }

  // 7. The loan setting adds exactly the loan and repayment amounts, nothing else.
  function LoanPart(d: Direction): Tx -> int { (t: Tx) => if IsLoanRelated(t) then Counted(t, d, true) else 0 }
  lemma LoanSettingIsExact(txs: seq<Tx>)
    ensures IncomeTotal(txs, true) == IncomeTotal(txs, false) + SumBy(txs, LoanPart(Income))
    ensures SpendingTotal(txs, true) == SpendingTotal(txs, false) + SumBy(txs, LoanPart(Expense))
  {
    SumSplit(txs, CountedAs(Income, false), LoanPart(Income), CountedAs(Income, true));
    SumSplit(txs, CountedAs(Expense, false), LoanPart(Expense), CountedAs(Expense, true));
  }

  // ---------- 8-9: loans ----------

  // 8. What is still owed is never negative and never more than the loan.
  lemma OutstandingInRange(l: Ledger, i: int)
    requires Valid(l) && 0 <= i < |l.txs| && IsLoan(l.txs[i])
    ensures 0 <= Outstanding(l.txs, l.txs[i]) <= l.txs[i].amount
  {
    assert TxOk(l, l.txs[i]);
    forall t | t in l.txs ensures RepaidBy(l.txs[i].id)(t) >= 0 { assert Shape(t); }
    SumNonNeg(l.txs, RepaidBy(l.txs[i].id));
  }

  // 9. A repayment lowers what is owed on its own loan by its amount, and on no other loan.
  lemma RepaymentIsExact(l: Ledger, t: Tx, loan: Tx)
    requires AddTx(l, t).Some? && t.kind == Repayment
    ensures Outstanding(l.txs + [t], loan) == Outstanding(l.txs, loan) - (if t.loan == Some(loan.id) then t.amount else 0)
  { SumAdd1(l.txs, t, RepaidBy(loan.id)); }

  // ---------- 10-12: budgets ----------

  lemma StartsIncrease(b: Budget, k: int)
    requires ValidDate(b.start)
    ensures ValidDate(NthStart(b, k)) && Before(NthStart(b, k), NthStart(b, k + 1))
    ensures MonthOf(NthStart(b, k)) == MonthOf(b.start) + (if b.cycle == Yearly then 12 * k else k)
  {}
  lemma StartsOrdered(b: Budget, j: int, k: int)
    requires ValidDate(b.start) && j <= k
    ensures !Before(NthStart(b, k), NthStart(b, j))
    decreases k - j
  { if j < k { StartsOrdered(b, j, k - 1); StartsIncrease(b, k - 1); } }

  lemma BeforeMonths(a: Date, b: Date)
    requires ValidDate(a) && ValidDate(b)
    ensures MonthOf(a) < MonthOf(b) ==> Before(a, b)
    ensures Before(a, b) ==> MonthOf(a) <= MonthOf(b)
  {}

  lemma FirstStart(b: Budget) requires ValidDate(b.start) ensures NthStart(b, 0) == b.start {}

  lemma NextDayIsNext(d: Date, e: Date)
    requires ValidDate(d) && ValidDate(e)
    ensures ValidDate(NextDay(d)) && (Before(e, NextDay(d)) <==> !Before(d, e))
  {}

  // 10. Every date from a post's start to its end is in exactly one period: the one found by
  //     PeriodIndex, and in no other.
  lemma InExactlyOnePeriod(b: Budget, d: Date, k: int)
    requires ValidDate(b.start) && ValidDate(d) && Runs(b, d)
    requires b.end.Some? ==> ValidDate(b.end.value)
    requires b.cycle == Once ==> b.end.Some?
    ensures PeriodIndex(b, d) >= 0
    ensures InRange(d, PeriodStart(b, d), PeriodEnd(b, d))
    ensures b.cycle != Once ==> (InRange(d, NthStart(b, k), NthStart(b, k + 1)) <==> k == PeriodIndex(b, d))
  {
    var i := PeriodIndex(b, d);
    var months := MonthOf(d) - MonthOf(b.start);
    var g := if b.cycle == Yearly then months / 12 else months;
    BeforeMonths(d, b.start);
    StartsIncrease(b, g); StartsIncrease(b, g - 1); StartsIncrease(b, g + 1);
    BeforeMonths(NthStart(b, g - 1), d); BeforeMonths(d, NthStart(b, g + 1));
    assert !Before(d, NthStart(b, i)) && Before(d, NthStart(b, i + 1)) by {
      BeforeMonths(d, NthStart(b, g - 1)); BeforeMonths(NthStart(b, g + 1), d);
    }
    FirstStart(b);
    if i < 0 { StartsOrdered(b, i + 1, 0); assert false; }
    if b.end.Some? { NextDayIsNext(b.end.value, d); }
    if k < i { StartsOrdered(b, k + 1, i); }
    if k > i { StartsOrdered(b, i + 1, k); }
  }

  // 10a. A post with a single period has the same one on every date.
  lemma OnceIsOnePeriod(b: Budget, d: Date, e: Date)
    requires b.cycle == Once && b.end.Some?
    ensures PeriodStart(b, d) == PeriodStart(b, e) == b.start && PeriodEnd(b, d) == PeriodEnd(b, e) == NextDay(b.end.value)
  {}

  // 10b. No date after the end date is in the last period.
  lemma NothingAfterEnd(b: Budget, d: Date, e: Date)
    requires ValidDate(d) && ValidDate(e) && b.end.Some? && ValidDate(b.end.value) && Before(b.end.value, e)
    ensures !InRange(e, PeriodStart(b, d), PeriodEnd(b, d))
  { NextDayIsNext(b.end.value, e); }

  // 11. Splitting a date range splits the spending exactly.
  lemma BudgetRangesAdd(txs: seq<Tx>, post: Budget, a: Date, b: Date, c: Date, loans: bool)
    requires !Before(b, a) && !Before(c, b)
    ensures BudgetSpent(txs, post, a, b, loans) + BudgetSpent(txs, post, b, c, loans) == BudgetSpent(txs, post, a, c, loans)
  { SumSplit(txs, InBudgetOf(post, a, b, loans), InBudgetOf(post, b, c, loans), InBudgetOf(post, a, c, loans)); }

  // 12. Restart from zero: spending outside the period never affects it. Nor does an
  //     expense that the post doesn't count.
  lemma BudgetIgnoresOthers(txs: seq<Tx>, t: Tx, post: Budget, a: Date, b: Date, loans: bool)
    requires !InRange(t.date, a, b) || !Takes(post, t)
    ensures BudgetSpent(txs + [t], post, a, b, loans) == BudgetSpent(txs, post, a, b, loans)
  { SumAdd1(txs, t, InBudgetOf(post, a, b, loans)); }

  // 13. A budget never shows more spending than the spending total.
  lemma BudgetWithinSpending(l: Ledger, post: Budget, a: Date, b: Date, loans: bool)
    requires Valid(l)
    ensures 0 <= BudgetSpent(l.txs, post, a, b, loans) <= SpendingTotal(l.txs, loans)
  {
    forall t | t in l.txs ensures 0 <= InBudgetOf(post, a, b, loans)(t) <= CountedAs(Expense, loans)(t) { assert Shape(t); }
    SumNonNeg(l.txs, InBudgetOf(post, a, b, loans));
    SumLe(l.txs, InBudgetOf(post, a, b, loans), CountedAs(Expense, loans));
  }

  // ---------- 14-19: changes keep the ledger valid ----------

  lemma NoRepaymentsMeansZero(txs: seq<Tx>, loan: int)
    requires !HasRepayments(txs, loan)
    ensures Repaid(txs, loan) == 0
  {
    if |txs| > 0 {
      assert txs[0].loan != Some(loan);
      forall i | 0 <= i < |txs[1..]| ensures txs[1..][i].loan != Some(loan) { assert txs[1..][i] == txs[i+1]; }
      NoRepaymentsMeansZero(txs[1..], loan);
    }
  }

  // 14. Adding is accepted exactly when the resulting ledger is valid.
  lemma AddTxCorrect(l: Ledger, t: Tx)
    requires Valid(l)
    ensures AddTx(l, t).Some? <==> Valid(l.(txs := l.txs + [t]))
  {
    var n := l.(txs := l.txs + [t]);
    var k := |l.txs|;
    assert n.txs[k] == t;
    forall i | 0 <= i < k ensures n.txs[i] == l.txs[i] {}
    if Find(l.txs, t.id).Some? {
      var i := Find(l.txs, t.id).value;
      assert n.txs[i].id == n.txs[k].id;
    } else {
      assert UniqueTxs(n.txs) by {
        forall i, j | 0 <= i < j < |n.txs| ensures n.txs[i].id != n.txs[j].id {
          if j == k { assert l.txs[i] in l.txs; }
        }
      }
      FindUnique(n.txs, k);
      assert !HasRepayments(l.txs, t.id) by {
        if HasRepayments(l.txs, t.id) {
          var i :| 0 <= i < k && l.txs[i].loan == Some(t.id);
          assert TxOk(l, l.txs[i]);
        }
      }
      NoRepaymentsMeansZero(l.txs, t.id);
      forall i | 0 <= i < k
        ensures Find(n.txs, l.txs[i].id) == Some(i) && Find(l.txs, l.txs[i].id) == Some(i)
      { assert n.txs[i] == l.txs[i]; FindUnique(n.txs, i); FindUnique(l.txs, i); }
      forall id ensures Repaid(n.txs, id) == Repaid(l.txs, id) + RepaidBy(id)(t) { SumAdd1(l.txs, t, RepaidBy(id)); }
      if AddTx(l, t).Some? {
        forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) {
          if i < k {
            assert TxOk(l, l.txs[i]);
            if l.txs[i].loan.Some? { var j := Find(l.txs, l.txs[i].loan.value).value; assert Find(n.txs, l.txs[j].id) == Some(j); }
            if IsLoan(l.txs[i]) && t.loan == Some(l.txs[i].id) { assert Find(l.txs, l.txs[i].id) == Some(i); }
          } else if t.loan.Some? {
            var j := Find(l.txs, t.loan.value).value; assert Find(n.txs, l.txs[j].id) == Some(j);
          }
        }
      }
      if Valid(n) {
        assert TxOk(n, n.txs[k]);
        if t.loan.Some? {
          var j := Find(n.txs, t.loan.value).value;
          assert j != k;
          assert n.txs[j] == l.txs[j] && TxOk(n, n.txs[j]);
          assert Find(l.txs, l.txs[j].id) == Some(j);
        }
      }
    }
  }

  // Small facts used by 15 and 16, stated for one transaction at a time.
  lemma LoanOf(l: Ledger, i: int) returns (j: int)
    requires Valid(l) && 0 <= i < |l.txs| && l.txs[i].loan.Some?
    ensures 0 <= j < |l.txs| && j != i && l.txs[j].id == l.txs[i].loan.value && Repays(l.txs[i], l.txs[j])
    ensures Find(l.txs, l.txs[i].loan.value) == Some(j)
  { assert TxOk(l, l.txs[i]); j := Find(l.txs, l.txs[i].loan.value).value; }

  lemma ZeroOrLinked(txs: seq<Tx>, loan: int)
    ensures !HasRepayments(txs, loan) ==> Repaid(txs, loan) == 0
  { if !HasRepayments(txs, loan) { NoRepaymentsMeansZero(txs, loan); } }

  ghost function Edited(l: Ledger, k: int, t: Tx): Ledger requires 0 <= k < |l.txs| {
    l.(txs := l.txs[k := t])
  }

  lemma EditKeepsOthers(l: Ledger, t: Tx, k: int, i: int)
    requires Valid(l) && Find(l.txs, t.id) == Some(k) && UpdateTx(l, t).Some?
    requires 0 <= i < |l.txs| && i != k
    ensures TxOk(Edited(l, k, t), l.txs[i])
  {
    var n := Edited(l, k, t);
    var x := l.txs[i];
    assert TxOk(l, x);
    assert UniqueTxs(n.txs);
    if x.loan.Some? {
      var j := LoanOf(l, i);
      assert n.txs[j].id == x.loan.value;
      FindUnique(n.txs, j);
      if j == k { assert HasRepayments(l.txs, t.id); assert t.kind == l.txs[k].kind; }
    }
    if IsLoan(x) {
      SumReplace(l.txs, k, t, RepaidBy(x.id));
      assert Shape(l.txs[k]) by { assert TxOk(l, l.txs[k]); }
      FindUnique(l.txs, i);
    }
  }

  lemma EditedIsOk(l: Ledger, t: Tx, k: int)
    requires Valid(l) && Find(l.txs, t.id) == Some(k) && UpdateTx(l, t).Some?
    ensures TxOk(Edited(l, k, t), t)
  {
    var n := Edited(l, k, t);
    assert UniqueTxs(n.txs);
    if t.loan.Some? {
      var j := Find(l.txs, t.loan.value).value;
      assert j != k;
      assert n.txs[j] == l.txs[j];
      FindUnique(n.txs, j);
    }
    if IsLoan(t) {
      ZeroOrLinked(l.txs, t.id);
      SumReplace(l.txs, k, t, RepaidBy(t.id));
      assert Shape(l.txs[k]) by { assert TxOk(l, l.txs[k]); }
    }
  }

  lemma ValidEditIsAccepted(l: Ledger, t: Tx, k: int)
    requires Valid(l) && Find(l.txs, t.id) == Some(k) && Valid(Edited(l, k, t))
    ensures UpdateTx(l, t).Some?
  {
    var n := Edited(l, k, t);
    var prev := l.txs[k];
    assert n.txs[k] == t;
    assert TxOk(n, t);
    if t.loan.Some? {
      var j := LoanOf(n, k);
      assert n.txs[j] == l.txs[j];
      assert TxOk(n, n.txs[j]);
      FindUnique(l.txs, j);
      SumReplace(l.txs, k, t, RepaidBy(t.loan.value));
      assert Shape(prev) by { assert TxOk(l, prev); }
    }
    if HasRepayments(l.txs, t.id) {
      var i :| 0 <= i < |l.txs| && l.txs[i].loan == Some(t.id);
      var j := LoanOf(l, i);
      assert j == k;
      assert n.txs[i] == l.txs[i];
      var j' := LoanOf(n, i);
      assert j' == k by { assert n.txs[j'].id == n.txs[k].id; }
      assert Repays(l.txs[i], prev) && Repays(l.txs[i], t);
      SumReplace(l.txs, k, t, RepaidBy(t.id));
      assert prev.loan.None? && t.loan.None? by { assert TxOk(l, prev); }
    }
  }

  // 15. Editing is accepted exactly when the resulting ledger is valid.
  lemma UpdateTxCorrect(l: Ledger, t: Tx)
    requires Valid(l) && Find(l.txs, t.id).Some?
    ensures UpdateTx(l, t).Some? <==> Valid(l.(txs := l.txs[Find(l.txs, t.id).value := t]))
  {
    var k := Find(l.txs, t.id).value;
    var n := Edited(l, k, t);
    if UpdateTx(l, t).Some? {
      assert UniqueTxs(n.txs);
      forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) {
        if i == k { EditedIsOk(l, t, k); } else { EditKeepsOthers(l, t, k, i); }
      }
    }
    if Valid(n) { ValidEditIsAccepted(l, t, k); }
  }

  ghost function Without(l: Ledger, k: int): Ledger requires 0 <= k < |l.txs| {
    l.(txs := l.txs[..k] + l.txs[k+1..])
  }

  lemma WithoutAt(l: Ledger, k: int, i: int) returns (j: int)
    requires 0 <= k < |l.txs| && 0 <= i < |l.txs| && i != k
    ensures 0 <= j < |Without(l, k).txs| && Without(l, k).txs[j] == l.txs[i]
  { j := if i < k then i else i - 1; }

  lemma WithoutUnique(l: Ledger, k: int)
    requires 0 <= k < |l.txs| && UniqueTxs(l.txs)
    ensures UniqueTxs(Without(l, k).txs)
  {
    var n := Without(l, k);
    forall i, j | 0 <= i < j < |n.txs| ensures n.txs[i].id != n.txs[j].id {
      assert n.txs[i] == l.txs[if i < k then i else i + 1];
      assert n.txs[j] == l.txs[if j < k then j else j + 1];
    }
  }

  lemma DeleteKeepsOthers(l: Ledger, k: int, i: int)
    requires Valid(l) && 0 <= k < |l.txs| && 0 <= i < |l.txs| && i != k && !HasRepayments(l.txs, l.txs[k].id)
    ensures TxOk(Without(l, k), l.txs[i])
  {
    var n := Without(l, k);
    var x := l.txs[i];
    assert TxOk(l, x);
    WithoutUnique(l, k);
    if x.loan.Some? {
      var j := LoanOf(l, i);
      assert j != k;
      var j' := WithoutAt(l, k, j);
      FindUnique(n.txs, j');
    }
    if IsLoan(x) {
      SumRemove(l.txs, k, RepaidBy(x.id));
      assert Shape(l.txs[k]) by { assert TxOk(l, l.txs[k]); }
    }
  }

  // 16. Deleting is accepted exactly when the resulting ledger is valid, so a loan
  //     with repayments cannot be deleted.
  lemma DeleteTxCorrect(l: Ledger, id: int)
    requires Valid(l) && Find(l.txs, id).Some?
    ensures var i := Find(l.txs, id).value;
      DeleteTx(l, id).Some? <==> Valid(l.(txs := l.txs[..i] + l.txs[i+1..]))
  {
    var k := Find(l.txs, id).value;
    var n := Without(l, k);
    if DeleteTx(l, id).Some? {
      WithoutUnique(l, k);
      forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) {
        var i' := if i < k then i else i + 1;
        assert n.txs[i] == l.txs[i'];
        DeleteKeepsOthers(l, k, i');
      }
    }
    if Valid(n) && HasRepayments(l.txs, id) {
      var i :| 0 <= i < |l.txs| && l.txs[i].loan == Some(id);
      var j := LoanOf(l, i);
      var i' := WithoutAt(l, k, i);
      var m := LoanOf(n, i');
      var m' := if m < k then m else m + 1;
      assert n.txs[m] == l.txs[m'];
      assert l.txs[m'].id == l.txs[k].id;
    }
  }

  // 17. Deleting undoes adding.
  lemma DeleteUndoesAdd(l: Ledger, t: Tx)
    requires Valid(l) && AddTx(l, t).Some?
    ensures DeleteTx(AddTx(l, t).value, t.id) == Some(l)
  {
    var n := AddTx(l, t).value;
    AddTxCorrect(l, t);
    assert n.txs[|l.txs|] == t;
    FindUnique(n.txs, |l.txs|);
    if HasRepayments(n.txs, t.id) {
      var i :| 0 <= i < |n.txs| && n.txs[i].loan == Some(t.id);
      if i < |l.txs| { assert TxOk(l, l.txs[i]); }
      assert false;
    }
    assert n.txs[..|l.txs|] + n.txs[|l.txs|+1..] == l.txs;
  }

  // 18. Adding a source keeps the ledger valid.
  lemma AddSourceValid(l: Ledger, s: Source)
    requires Valid(l) && AddSource(l, s).Some?
    ensures Valid(AddSource(l, s).value)
  {
    var n := AddSource(l, s).value;
    forall id | HasSource(l.sources, id) ensures HasSource(n.sources, id) {
      var i :| 0 <= i < |l.sources| && l.sources[i].id == id; assert n.sources[i].id == id;
    }
    forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) { assert TxOk(l, l.txs[i]); }
  }

  lemma WithoutSourceFacts(s: seq<Source>, id: int)
    requires UniqueSources(s)
    ensures UniqueSources(WithoutSource(s, id))
    ensures forall x :: HasSource(WithoutSource(s, id), x) <==> HasSource(s, x) && x != id
  {
    if |s| > 0 {
      var r := WithoutSource(s, id);
      WithoutSourceFacts(s[1..], id);
      forall x ensures HasSource(s, x) <==> s[0].id == x || HasSource(s[1..], x) {
        if HasSource(s, x) && s[0].id != x { var i :| 0 <= i < |s| && s[i].id == x; assert s[1..][i-1].id == x; }
        if HasSource(s[1..], x) { var i :| 0 <= i < |s[1..]| && s[1..][i].id == x; assert s[i+1].id == x; }
      }
      if s[0].id != id {
        var w := WithoutSource(s[1..], id);
        assert r == [s[0]] + w;
        assert !HasSource(s[1..], s[0].id);
        forall x ensures HasSource(r, x) <==> s[0].id == x || HasSource(w, x) {
          if HasSource(r, x) && s[0].id != x { var i :| 0 <= i < |r| && r[i].id == x; assert w[i-1].id == x; }
          if HasSource(w, x) { var i :| 0 <= i < |w| && w[i].id == x; assert r[i+1].id == x; }
          if s[0].id == x { assert r[0].id == x; }
        }
        forall i, j | 0 <= i < j < |r| ensures r[i].id != r[j].id {
          if i == 0 { assert HasSource(w, r[j].id) by { assert w[j-1].id == r[j].id; } }
        }
      } else {
        assert !HasSource(s[1..], id);
      }
    }
  }

  // 19. A source is only deleted when no transaction uses it, and the ledger stays valid.
  lemma DeleteSourceValid(l: Ledger, id: int)
    requires Valid(l)
    ensures (exists t :: t in l.txs && Uses(t, id)) ==> DeleteSource(l, id).None?
    ensures DeleteSource(l, id).Some? ==> Valid(DeleteSource(l, id).value) && !HasSource(DeleteSource(l, id).value.sources, id)
  {
    WithoutSourceFacts(l.sources, id);
    if DeleteSource(l, id).Some? {
      var n := DeleteSource(l, id).value;
      forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) { assert TxOk(l, l.txs[i]); assert !Uses(l.txs[i], id); }
    }
  }

  // ---------- 21-23: order and dates ----------

  lemma SumOrder(a: seq<Tx>, b: seq<Tx>, f: Tx -> int)
    requires multiset(a) == multiset(b)
    ensures SumBy(a, f) == SumBy(b, f)
  {
    if |a| == 0 { assert |multiset(b)| == 0; assert b == []; }
    else {
      assert a[0] in multiset(a); assert a[0] in b;
      var i :| 0 <= i < |b| && b[i] == a[0];
      assert a == [a[0]] + a[1..];
      assert b == b[..i] + ([b[i]] + b[i+1..]);
      var rest := b[..i] + b[i+1..];
      assert multiset(a) == multiset{a[0]} + multiset(a[1..]);
      assert multiset(b) == multiset{b[i]} + multiset(rest) by { assert multiset(b) == multiset(b[..i]) + multiset([b[i]] + b[i+1..]); }
      assert multiset(a[1..]) == multiset(a) - multiset{a[0]} == multiset(rest);
      SumOrder(a[1..], rest, f);
      SumRemove(b, i, f);
    }
  }

  // 21. The order of transactions changes no result.
  lemma OrderDoesNotMatter(l: Ledger, m: Ledger, s: Source, key: Option<int>, d: Direction,
                           post: Budget, a: Date, b: Date, loans: bool, loan: Tx)
    requires Valid(l) && Valid(m) && l.sources == m.sources && multiset(l.txs) == multiset(m.txs)
    ensures Balance(l.txs, s) == Balance(m.txs, s)
    ensures NetWorth(l) == NetWorth(m)
    ensures IncomeTotal(l.txs, loans) == IncomeTotal(m.txs, loans)
    ensures SpendingTotal(l.txs, loans) == SpendingTotal(m.txs, loans)
    ensures GroupTotal(l.txs, key, d, loans) == GroupTotal(m.txs, key, d, loans)
    ensures BudgetSpent(l.txs, post, a, b, loans) == BudgetSpent(m.txs, post, a, b, loans)
    ensures Outstanding(l.txs, loan) == Outstanding(m.txs, loan)
  {
    SumOrder(l.txs, m.txs, EffectOn(s.id));
    NetWorthConserved(l); NetWorthConserved(m);
    SumOrder(l.txs, m.txs, CountedAs(Income, false)); SumOrder(l.txs, m.txs, CountedAs(Expense, false)); SumOrder(l.txs, m.txs, Corrected());
    SumOrder(l.txs, m.txs, CountedAs(Income, loans)); SumOrder(l.txs, m.txs, CountedAs(Expense, loans));
    SumOrder(l.txs, m.txs, InGroup(key, d, loans));
    SumOrder(l.txs, m.txs, InBudgetOf(post, a, b, loans));
    SumOrder(l.txs, m.txs, RepaidBy(loan.id));
  }

  // 22. Splitting a date range splits any total over it exactly.
  lemma RangesAdd(txs: seq<Tx>, a: Date, b: Date, c: Date, f: Tx -> int)
    requires !Before(b, a) && !Before(c, b)
    ensures SumBy(During(txs, a, b), f) + SumBy(During(txs, b, c), f) == SumBy(During(txs, a, c), f)
  {
    if |txs| > 0 {
      RangesAdd(txs[1..], a, b, c, f);
      DuringStep(txs, a, b, f); DuringStep(txs, b, c, f); DuringStep(txs, a, c, f);
    }
  }
  lemma DuringStep(txs: seq<Tx>, a: Date, b: Date, f: Tx -> int)
    requires |txs| > 0
    ensures SumBy(During(txs, a, b), f)
      == (if InRange(txs[0].date, a, b) then f(txs[0]) else 0) + SumBy(During(txs[1..], a, b), f)
  { if InRange(txs[0].date, a, b) { SumAppend([txs[0]], During(txs[1..], a, b), f); SumOne(txs[0], f); }
    else { assert During(txs, a, b) == During(txs[1..], a, b); } }

  // 23. The net worth chart ends at the current net worth.
  lemma UpToAll(txs: seq<Tx>, after: Date)
    requires forall t :: t in txs ==> Before(t.date, after)
    ensures UpTo(txs, after) == txs
  { if |txs| > 0 { UpToAll(txs[1..], after); } }
  lemma ChartEndsAtNetWorth(l: Ledger, after: Date)
    requires Valid(l) && forall t :: t in l.txs ==> Before(t.date, after)
    ensures NetWorthAt(l, after) == NetWorth(l)
  { UpToAll(l.txs, after); NetWorthConserved(l); }

  // ---------- 24: groups add up ----------

  function GroupsTotal(txs: seq<Tx>, ids: seq<int>, d: Direction, loans: bool): int {
    if |ids| == 0 then 0 else GroupTotal(txs, Some(ids[0]), d, loans) + GroupsTotal(txs, ids[1..], d, loans)
  }
  function KeyHits(ids: seq<int>, key: Option<int>, a: int): int {
    if |ids| == 0 then 0 else (if key == Some(ids[0]) then a else 0) + KeyHits(ids[1..], key, a)
  }
  lemma KeyHitsOnce(ids: seq<int>, key: Option<int>, a: int)
    requires UniqueIds(ids)
    ensures KeyHits(ids, key, a) == if key.Some? && key.value in ids then a else 0
  { if |ids| > 0 { KeyHitsOnce(ids[1..], key, a); } }
  lemma GroupsEmpty(ids: seq<int>, d: Direction, loans: bool)
    ensures GroupsTotal([], ids, d, loans) == 0
  { if |ids| > 0 { GroupsEmpty(ids[1..], d, loans); } }
  lemma GroupsStep(txs: seq<Tx>, ids: seq<int>, d: Direction, loans: bool)
    requires |txs| > 0
    ensures GroupsTotal(txs, ids, d, loans)
      == GroupsTotal(txs[1..], ids, d, loans) + KeyHits(ids, txs[0].category, Counted(txs[0], d, loans))
  { if |ids| > 0 { GroupsStep(txs, ids[1..], d, loans); } }

  lemma GroupsAddUp(txs: seq<Tx>, ids: seq<int>, d: Direction, loans: bool)
    requires UniqueIds(ids)
    requires forall t :: t in txs ==> t.category.None? || t.category.value in ids
    ensures GroupTotal(txs, None, d, loans) + GroupsTotal(txs, ids, d, loans) == SumBy(txs, CountedAs(d, loans))
  {
    if |txs| == 0 { assert txs == []; GroupsEmpty(ids, d, loans); }
    else {
      GroupsStep(txs, ids, d, loans);
      KeyHitsOnce(ids, txs[0].category, Counted(txs[0], d, loans));
      assert txs[0] in txs;
      GroupsAddUp(txs[1..], ids, d, loans);
    }
  }

  lemma DuringSubset(txs: seq<Tx>, a: Date, b: Date)
    ensures forall t :: t in During(txs, a, b) ==> t in txs
  { if |txs| > 0 { DuringSubset(txs[1..], a, b); } }

  // 24. In any date range, the totals by category (with Uncategorized) add up to the full total.
  lemma BreakdownsAddUp(l: Ledger, a: Date, b: Date, d: Direction, loans: bool)
    requires Valid(l)
    ensures var txs := During(l.txs, a, b);
      GroupTotal(txs, None, d, loans) + GroupsTotal(txs, l.categories, d, loans) == SumBy(txs, CountedAs(d, loans))
  {
    var txs := During(l.txs, a, b);
    DuringSubset(l.txs, a, b);
    forall t | t in txs ensures t.category.None? || t.category.value in l.categories {
      var i :| 0 <= i < |l.txs| && l.txs[i] == t;
      assert TxOk(l, t);
    }
    GroupsAddUp(txs, l.categories, d, loans);
  }

  // Whether the post counts from every source, and nothing was taken out of it.
  ghost predicate LeavesNothingOut(txs: seq<Tx>, post: Budget) {
    post.accounts.None? && forall t :: t in txs ==> post.id !in t.skips
  }

  // 24b. A budget post that counts everything shows exactly the spending in its period.
  lemma EverythingIsAllSpending(txs: seq<Tx>, post: Budget, a: Date, b: Date, loans: bool)
    requires post.rule == Every && LeavesNothingOut(txs, post)
    ensures BudgetSpent(txs, post, a, b, loans) == SpendingTotal(During(txs, a, b), loans)
  {
    if |txs| > 0 {
      EverythingIsAllSpending(txs[1..], post, a, b, loans);
      DuringStep(txs, a, b, CountedAs(Expense, loans));
    }
  }

  // 24c. A budget post for some categories shows exactly what was spent in those categories in its period, whether
  //      the user recorded it before or after making the post.
  lemma SomeCategoriesAddUp(txs: seq<Tx>, post: Budget, a: Date, b: Date, loans: bool)
    requires post.rule.Only? && UniqueIds(post.rule.ids) && LeavesNothingOut(txs, post)
    ensures BudgetSpent(txs, post, a, b, loans) == GroupsTotal(During(txs, a, b), post.rule.ids, Expense, loans)
  {
    var ids := post.rule.ids;
    if |txs| == 0 { GroupsEmpty(ids, Expense, loans); }
    else {
      SomeCategoriesAddUp(txs[1..], post, a, b, loans);
      KeyHitsOnce(ids, txs[0].category, Counted(txs[0], Expense, loans));
      if InRange(txs[0].date, a, b) {
        var all := During(txs, a, b);
        assert all[0] == txs[0] && all[1..] == During(txs[1..], a, b);
        GroupsStep(all, ids, Expense, loans);
      } else { assert During(txs, a, b) == During(txs[1..], a, b); }
    }
  }

  // 24d. Taking an expense out of a budget post lowers what that post shows by exactly what it counted of it, and
  //      changes no other post, balance or total.
  lemma TakingOutIsExact(txs: seq<Tx>, i: int, post: Budget, other: Budget, s: Source, d: Direction, a: Date, b: Date, loans: bool)
    requires 0 <= i < |txs| && other.id != post.id
    ensures var t := txs[i]; var after := txs[i := t.(skips := t.skips + [post.id])];
      && BudgetSpent(after, post, a, b, loans) == BudgetSpent(txs, post, a, b, loans) - InBudget(t, post, a, b, loans)
      && BudgetSpent(after, other, a, b, loans) == BudgetSpent(txs, other, a, b, loans)
      && Balance(after, s) == Balance(txs, s)
      && SumBy(after, CountedAs(d, loans)) == SumBy(txs, CountedAs(d, loans))
  {
    var t := txs[i];
    var u := t.(skips := t.skips + [post.id]);
    assert post.id in u.skips;
    assert other.id in u.skips <==> other.id in t.skips;
    SumReplace(txs, i, u, InBudgetOf(post, a, b, loans));
    SumReplace(txs, i, u, InBudgetOf(other, a, b, loans));
    SumReplace(txs, i, u, EffectOn(s.id));
    SumReplace(txs, i, u, CountedAs(d, loans));
  }

  // 24e. If every source is in exactly one of two groups, a post for each group together shows what one for all sources does.
  lemma AccountsAddUp(txs: seq<Tx>, post: Budget, some: seq<int>, rest: seq<int>, a: Date, b: Date, loans: bool)
    requires forall t :: t in txs ==> (t.source in some <==> t.source !in rest)
    ensures BudgetSpent(txs, post.(accounts := Some(some)), a, b, loans) + BudgetSpent(txs, post.(accounts := Some(rest)), a, b, loans)
      == BudgetSpent(txs, post.(accounts := None), a, b, loans)
  {
    if |txs| > 0 { AccountsAddUp(txs[1..], post, some, rest, a, b, loans); }
  }

  // ---------- 25-27: categories, budget posts and sources ----------

  lemma ReopenedFacts(all: seq<Source>, s: Source)
    ensures |Reopened(all, s)| == |all|
    ensures forall i :: 0 <= i < |all| ==> Reopened(all, s)[i].id == all[i].id
  { if |all| > 0 { ReopenedFacts(all[1..], s); } }

  // 25. Changing an opening balance keeps the ledger valid.
  lemma UpdateSourceValid(l: Ledger, s: Source)
    requires Valid(l) && UpdateSource(l, s).Some?
    ensures Valid(UpdateSource(l, s).value)
  {
    var n := UpdateSource(l, s).value;
    ReopenedFacts(l.sources, s);
    forall id | HasSource(l.sources, id) ensures HasSource(n.sources, id) {
      var i :| 0 <= i < |l.sources| && l.sources[i].id == id; assert n.sources[i].id == id;
    }
    forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) { assert TxOk(l, l.txs[i]); }
  }

  lemma WithoutIdFacts(s: seq<int>, id: int)
    requires UniqueIds(s)
    ensures UniqueIds(WithoutId(s, id))
    ensures forall x :: x in WithoutId(s, id) <==> x in s && x != id
  {
    if |s| > 0 {
      WithoutIdFacts(s[1..], id);
      var w := WithoutId(s[1..], id);
      assert s[0] !in s[1..];
      assert WithoutId(s, id) == if s[0] == id then w else [s[0]] + w;
    }
  }

  // 26. Adding or deleting a category keeps the ledger valid.
  lemma CategoryChangesValid(l: Ledger, id: int)
    requires Valid(l)
    ensures AddCategory(l, id).Some? ==> Valid(AddCategory(l, id).value)
    ensures DeleteCategory(l, id).Some? ==> Valid(DeleteCategory(l, id).value)
  {
    if AddCategory(l, id).Some? {
      var n := AddCategory(l, id).value;
      forall i | 0 <= i < |n.budgets| ensures BudgetOk(n.categories, n.budgets[i]) { assert BudgetOk(l.categories, l.budgets[i]); }
      forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) { assert TxOk(l, l.txs[i]); }
    }
    if DeleteCategory(l, id).Some? {
      var n := DeleteCategory(l, id).value;
      WithoutIdFacts(l.categories, id);
      forall i | 0 <= i < |n.budgets| ensures BudgetOk(n.categories, n.budgets[i]) {
        assert BudgetOk(l.categories, l.budgets[i]);
        assert id !in RuleIds(l.budgets[i].rule);
      }
      forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) { assert TxOk(l, l.txs[i]); }
    }
  }

  lemma FindBudgetAt(b: seq<Budget>, i: int)
    requires UniqueBudgets(b) && 0 <= i < |b|
    ensures FindBudget(b, b[i].id) == Some(i)
  { assert b[i] in b; }

  // 27. Adding, editing or deleting a budget post keeps the ledger valid. So an expense is only
  //     ever chosen for a post that counts chosen ones.
  lemma AddBudgetValid(l: Ledger, b: Budget)
    requires Valid(l) && AddBudget(l, b).Some?
    ensures Valid(AddBudget(l, b).value)
  {
    var n := AddBudget(l, b).value;
    assert UniqueBudgets(n.budgets) by {
      forall i, j | 0 <= i < j < |n.budgets| ensures n.budgets[i].id != n.budgets[j].id {
        if j == |l.budgets| { assert l.budgets[i] in l.budgets; }
      }
    }
    forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) {
      assert TxOk(l, l.txs[i]);
      if l.txs[i].post.Some? {
        var j := FindBudget(l.budgets, l.txs[i].post.value).value;
        assert n.budgets[j] == l.budgets[j]; FindBudgetAt(n.budgets, j);
      }
    }
  }
  lemma UpdateBudgetValid(l: Ledger, b: Budget)
    requires Valid(l) && UpdateBudget(l, b).Some?
    ensures Valid(UpdateBudget(l, b).value)
  {
    var n := UpdateBudget(l, b).value;
    var k := FindBudget(l.budgets, b.id).value;
    assert UniqueBudgets(n.budgets);
    forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) {
      assert TxOk(l, l.txs[i]);
      if l.txs[i].post.Some? {
        var j := FindBudget(l.budgets, l.txs[i].post.value).value;
        FindBudgetAt(n.budgets, j);
        if j == k { assert l.txs[i].post == Some(b.id); }
      }
    }
  }
  lemma DeleteBudgetValid(l: Ledger, id: int)
    requires Valid(l) && DeleteBudget(l, id).Some?
    ensures Valid(DeleteBudget(l, id).value)
  {
    var n := DeleteBudget(l, id).value;
    var k := FindBudget(l.budgets, id).value;
    forall i | 0 <= i < |n.budgets| ensures n.budgets[i] == l.budgets[if i < k then i else i + 1] {}
    assert UniqueBudgets(n.budgets);
    forall i | 0 <= i < |n.txs| ensures TxOk(n, n.txs[i]) {
      assert TxOk(l, l.txs[i]);
      if l.txs[i].post.Some? {
        var j := FindBudget(l.budgets, l.txs[i].post.value).value;
        assert j != k;
        var j' := if j < k then j else j - 1;
        assert n.budgets[j'] == l.budgets[j]; FindBudgetAt(n.budgets, j');
      }
    }
  }

  // ---------- 28-31: several currencies ----------

  lemma AllSeenAppend(m: Priced, c: int, a: seq<Tx>, b: seq<Tx>)
    ensures AllSeen(m, c, a + b) == AllSeen(m, c, a) + AllSeen(m, c, b)
  {
    if |a| == 0 { assert a + b == b; }
    else { assert (a + b)[1..] == a[1..] + b; AllSeenAppend(m, c, a[1..], b); }
  }

  // Where something seen comes from.
  lemma SeenFrom(m: Priced, c: int, txs: seq<Tx>, x: Tx) returns (i: int)
    requires x in AllSeen(m, c, txs)
    ensures 0 <= i < |txs| && x in Seen(m, c, txs[i]) && x.id == txs[i].id
  {
    if x in Seen(m, c, txs[0]) { i := 0; }
    else { var j := SeenFrom(m, c, txs[1..], x); i := j + 1; }
  }

  lemma IsSeen(m: Priced, c: int, txs: seq<Tx>, i: int, x: Tx)
    requires 0 <= i < |txs| && x in Seen(m, c, txs[i])
    ensures x in AllSeen(m, c, txs)
  { if i > 0 { IsSeen(m, c, txs[1..], i - 1, x); } }

  lemma SeenUnique(m: Priced, c: int, txs: seq<Tx>)
    requires UniqueTxs(txs)
    ensures UniqueTxs(AllSeen(m, c, txs))
  {
    if |txs| > 0 {
      SeenUnique(m, c, txs[1..]);
      var h: seq<Tx> := Seen(m, c, txs[0]);
      var r: seq<Tx> := AllSeen(m, c, txs[1..]);
      var hr: seq<Tx> := h + r;
      assert |h| <= 1;
      forall i, j | 0 <= i < j < |hr| ensures hr[i].id != hr[j].id {
        if i < |h| {
          assert hr[j] == r[j - |h|];
          var k := SeenFrom(m, c, txs[1..], r[j - |h|]);
          assert txs[1..][k] == txs[k + 1];
        } else { assert hr[i] == r[i - |h|] && hr[j] == r[j - |h|]; }
      }
    }
  }

  lemma SourcesInFacts(m: Priced, c: int, s: seq<Source>)
    requires UniqueSources(s)
    ensures UniqueSources(SourcesIn(m, c, s))
    ensures forall x :: HasSource(SourcesIn(m, c, s), x) <==> HasSource(s, x) && Currency(m, x) == c
  {
    if |s| > 0 {
      var h: seq<Source> := if Currency(m, s[0].id) == c then [s[0]] else [];
      var r := SourcesIn(m, c, s[1..]);
      var hr: seq<Source> := h + r;
      SourcesInFacts(m, c, s[1..]);
      forall x ensures HasSource(s, x) <==> s[0].id == x || HasSource(s[1..], x) {
        if HasSource(s, x) && s[0].id != x { var i :| 0 <= i < |s| && s[i].id == x; assert s[1..][i-1].id == x; }
        if HasSource(s[1..], x) { var i :| 0 <= i < |s[1..]| && s[1..][i].id == x; assert s[i+1].id == x; }
      }
      forall x ensures HasSource(hr, x) <==> (|h| == 1 && s[0].id == x) || HasSource(r, x) {
        if HasSource(hr, x) && !(|h| == 1 && s[0].id == x) {
          var i :| 0 <= i < |hr| && hr[i].id == x; assert r[i - |h|].id == x;
        }
        if HasSource(r, x) { var i :| 0 <= i < |r| && r[i].id == x; assert hr[i + |h|].id == x; }
        if |h| == 1 && s[0].id == x { assert hr[0].id == x; }
      }
      forall i, j | 0 <= i < j < |hr| ensures hr[i].id != hr[j].id {
        if i < |h| {
          assert HasSource(r, hr[j].id) by { assert r[j - |h|].id == hr[j].id; }
          if s[0].id == hr[j].id {
            assert HasSource(s[1..], s[0].id);
            var k :| 0 <= k < |s[1..]| && s[1..][k].id == s[0].id; assert s[k + 1].id == s[0].id;
          }
        } else { assert hr[i] == r[i - |h|] && hr[j] == r[j - |h|]; }
      }
    }
  }

  lemma RepaidIn(m: Priced, c: int, txs: seq<Tx>, loan: int)
    requires forall t :: t in txs ==> t.amount > 0
    ensures Repaid(AllSeen(m, c, txs), loan) <= Repaid(txs, loan)
  {
    if |txs| > 0 {
      RepaidIn(m, c, txs[1..], loan);
      SumAppend(Seen(m, c, txs[0]), AllSeen(m, c, txs[1..]), RepaidBy(loan));
      assert |Seen(m, c, txs[0])| <= 1;
      if |Seen(m, c, txs[0])| == 1 { SumOne(Seen(m, c, txs[0])[0], RepaidBy(loan)); }
    }
  }

  // 28. What is in one currency is a valid ledger. So everything proven above holds in each currency.
  lemma EachCurrencyIsValid(m: Priced, c: int)
    requires PricedValid(m)
    ensures Valid(In(m, c))
  {
    var n := In(m, c);
    SourcesInFacts(m, c, m.l.sources);
    SeenUnique(m, c, m.l.txs);
    forall k | 0 <= k < |n.txs| ensures TxOk(n, n.txs[k]) {
      var x := n.txs[k];
      assert x in n.txs;
      var i := SeenFrom(m, c, m.l.txs, x);
      var t := m.l.txs[i];
      assert TxOk(m.l, t) && CurrencyOk(m, t);
      if x.loan.Some? {
        var j := LoanOf(m.l, i);
        var loan := m.l.txs[j];
        assert TxOk(m.l, loan);
        assert Seen(m, c, loan) == [loan];
        IsSeen(m, c, m.l.txs, j, loan);
        var j' :| 0 <= j' < |n.txs| && n.txs[j'] == loan;
        FindUnique(n.txs, j');
      }
      if IsLoan(x) {
        forall u | u in m.l.txs ensures u.amount > 0 { var a :| 0 <= a < |m.l.txs| && m.l.txs[a] == u; assert TxOk(m.l, u); }
        RepaidIn(m, c, m.l.txs, x.id);
      }
    }
  }

  // 29. Every change is accepted exactly when the result is valid, also with several currencies.
  lemma PricedChangesCorrect(m: Priced, t: Tx, arrived: Option<int>)
    requires PricedValid(m)
    ensures AddPriced(m, t, arrived).Some? <==> PricedValid(Priced(m.l.(txs := m.l.txs + [t]), m.of, Arrivals(m, t.id, arrived)))
    ensures AddPriced(m, t, arrived).Some? ==> PricedValid(AddPriced(m, t, arrived).value)
    ensures UpdatePriced(m, t, arrived).Some? ==> PricedValid(UpdatePriced(m, t, arrived).value)
    ensures DeletePriced(m, t.id).Some? ==> PricedValid(DeletePriced(m, t.id).value)
  {
    AddTxCorrect(m.l, t);
    if Find(m.l.txs, t.id).Some? { UpdateTxCorrect(m.l, t); DeleteTxCorrect(m.l, t.id); }
  }
  lemma PricedSourceChangesValid(m: Priced, s: Source, c: int)
    requires PricedValid(m)
    ensures AddPricedSource(m, s, c).Some? ==> PricedValid(AddPricedSource(m, s, c).value)
    ensures UpdatePricedSource(m, s, c).Some? ==> PricedValid(UpdatePricedSource(m, s, c).value)
  {
    if AddSource(m.l, s).Some? { AddSourceValid(m.l, s); }
    if UpdateSource(m.l, s).Some? { UpdateSourceValid(m.l, s); }
  }

  // Forgetting or adding what arrived for t changes nothing for the others.
  lemma SeenTheSame(m: Priced, n: Priced, c: int, txs: seq<Tx>)
    requires m.of == n.of
    requires forall t :: t in txs ==> (t.id in m.arrived <==> t.id in n.arrived) && (t.id in m.arrived ==> m.arrived[t.id] == n.arrived[t.id])
    ensures AllSeen(m, c, txs) == AllSeen(n, c, txs)
  { if |txs| > 0 { SeenTheSame(m, n, c, txs[1..]); } }

  // 30. Exchanging money lowers net worth in one currency by exactly what left, raises it in the other by exactly what
  //     arrived, and changes it in no third one. It is never income or spending.
  lemma ExchangeIsExact(m: Priced, t: Tx, arrived: int, c: int, d: Direction, loans: bool)
    requires PricedValid(m) && AddPriced(m, t, Some(arrived)).Some? && t.paid
    ensures var n := AddPriced(m, t, Some(arrived)).value;
      && NetWorth(In(n, c)) == NetWorth(In(m, c))
        - (if c == Currency(m, t.source) then t.amount else 0)
        + (if t.toSource.Some? && c == Currency(m, t.toSource.value) then arrived else 0)
      && SumBy(In(n, c).txs, CountedAs(d, loans)) == SumBy(In(m, c).txs, CountedAs(d, loans))
  {
    var n := AddPriced(m, t, Some(arrived)).value;
    PricedChangesCorrect(m, t, Some(arrived));
    EachCurrencyIsValid(m, c); EachCurrencyIsValid(n, c);
    assert n.l.txs[|m.l.txs|] == t;
    assert CurrencyOk(n, t) && TxOk(n.l, t);
    forall u | u in m.l.txs ensures u.id != t.id { assert Find(m.l.txs, t.id).None?; }
    SeenTheSame(m, n, c, m.l.txs);
    AllSeenAppend(n, c, m.l.txs, [t]);
    assert AllSeen(n, c, [t]) == Seen(n, c, t);
    assert SourcesInSame(m, n, c, m.l.sources);
    var before, after := In(m, c), In(n, c);
    assert after.txs == before.txs + Seen(n, c, t);
    NetWorthConserved(before); NetWorthConserved(after);
    SumAppend(before.txs, Seen(n, c, t), CountedAs(d, loans));
    SumAppend(before.txs, Seen(n, c, t), CountedAs(Income, false));
    SumAppend(before.txs, Seen(n, c, t), CountedAs(Expense, false));
    SumAppend(before.txs, Seen(n, c, t), Corrected());
    if |Seen(n, c, t)| == 1 {
      var x := Seen(n, c, t)[0];
      assert Seen(n, c, t) == [x];
      SumOne(x, CountedAs(d, loans)); SumOne(x, CountedAs(Income, false)); SumOne(x, CountedAs(Expense, false)); SumOne(x, Corrected());
    }
  }
  ghost predicate SourcesInSame(m: Priced, n: Priced, c: int, s: seq<Source>)
    requires m.of == n.of
    ensures SourcesInSame(m, n, c, s)
    ensures SourcesIn(m, c, s) == SourcesIn(n, c, s)
  { if |s| == 0 then true else SourcesInSame(m, n, c, s[1..]) }

  // 31. With a single currency, nothing is different from before.
  lemma OneCurrencyIsTheSame(m: Priced, c: int)
    requires PricedValid(m) && forall s :: Currency(m, s) == c
    ensures In(m, c) == m.l
  { SameSources(m, c, m.l.sources); SameTxs(m, c, m.l.txs); }
  lemma SameSources(m: Priced, c: int, s: seq<Source>)
    requires forall x :: Currency(m, x) == c
    ensures SourcesIn(m, c, s) == s
  { if |s| > 0 { SameSources(m, c, s[1..]); } }
  lemma SameTxs(m: Priced, c: int, txs: seq<Tx>)
    requires forall x :: Currency(m, x) == c
    ensures AllSeen(m, c, txs) == txs
  { if |txs| > 0 { SameTxs(m, c, txs[1..]); } }
}
