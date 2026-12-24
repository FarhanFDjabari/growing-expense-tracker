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
  function Openings(sources: seq<Source>): int {
    if |sources| == 0 then 0 else sources[0].opening + Openings(sources[1..])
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
    ensures SourcesTotal(sources, txs) == Openings(sources) + IncomeTotal(txs, true) - SpendingTotal(txs, true)
  {
    if |txs| == 0 { assert txs == []; SourcesEmpty(sources); }
    else {
      var r, t := txs[..|txs|-1], txs[|txs|-1];
      assert txs == r + [t];
      SourcesConserved(sources, r); SourcesAdd1(sources, r, t); EffectAllSigned(sources, t);
      SumAdd1(r, t, CountedAs(Income, true)); SumAdd1(r, t, CountedAs(Expense, true));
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
    TransferNotInTotals(l.txs, t, false);
  }

  // 2. Net worth = opening balances + income - spending, with loans and repayments left out.
  lemma NetWorthConserved(l: Ledger)
    requires Valid(l)
    ensures NetWorth(l) == Openings(l.sources) + IncomeTotal(l.txs, false) - SpendingTotal(l.txs, false)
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
    SumAdd1(l.txs, t, CountedAs(Income, false)); SumAdd1(l.txs, t, CountedAs(Expense, false));
  }

  // 3. A transfer moves exactly its amount between the two sources, and nothing else.
  lemma TransferMovesExactly(l: Ledger, t: Tx, s: Source)
    requires Valid(l) && t.direction == Transfer && t.paid && AddTx(l, t).Some?
    ensures Balance(l.txs + [t], s) == Balance(l.txs, s)
      + (if s.id == t.source then -t.amount else if Some(s.id) == t.toSource then t.amount else 0)
  { SumAdd1(l.txs, t, EffectOn(s.id)); }

  // ---------- 4-5: upcoming bills ----------

  // 4. An unpaid bill changes no balance, total or budget.
  lemma UnpaidChangesNothing(txs: seq<Tx>, t: Tx, s: Source, post: int, a: Date, b: Date, loans: bool)
    requires !t.paid
    ensures Balance(txs + [t], s) == Balance(txs, s)
    ensures IncomeTotal(txs + [t], loans) == IncomeTotal(txs, loans)
    ensures SpendingTotal(txs + [t], loans) == SpendingTotal(txs, loans)
    ensures BudgetSpent(txs + [t], post, a, b, loans) == BudgetSpent(txs, post, a, b, loans)
  {
    SumAdd1(txs, t, EffectOn(s.id)); SumAdd1(txs, t, CountedAs(Income, loans));
    SumAdd1(txs, t, CountedAs(Expense, loans)); SumAdd1(txs, t, InBudgetOf(post, a, b, loans));
  }

  // 5. Paying it has the same result as having added it already paid.
  lemma PayingCountsOnce(txs: seq<Tx>, i: int, s: Source)
    requires 0 <= i < |txs| && !txs[i].paid
    ensures Balance(txs[i := txs[i].(paid := true)], s) == Balance(txs, s) + Effect(txs[i].(paid := true), s.id)
  { SumReplace(txs, i, txs[i].(paid := true), EffectOn(s.id)); }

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

  // 10. Every date is in its period; every date of a period agrees on that period; and the
  //     next period starts right where this one ends. So no day is skipped or counted twice.
  lemma PeriodsTile(d: Date, e: Date, startDay: int)
    requires ValidDate(d) && ValidDate(e) && 1 <= startDay <= 31
    ensures ValidDate(PeriodStart(d, startDay)) && ValidDate(PeriodEnd(d, startDay))
    ensures InRange(d, PeriodStart(d, startDay), PeriodEnd(d, startDay))
    ensures InRange(e, PeriodStart(d, startDay), PeriodEnd(d, startDay))
            <==> PeriodStart(e, startDay) == PeriodStart(d, startDay)
    ensures PeriodStart(PeriodEnd(d, startDay), startDay) == PeriodEnd(d, startDay)
  {}

  // 11. Splitting a date range splits the spending exactly.
  lemma BudgetRangesAdd(txs: seq<Tx>, post: int, a: Date, b: Date, c: Date, loans: bool)
    requires !Before(b, a) && !Before(c, b)
    ensures BudgetSpent(txs, post, a, b, loans) + BudgetSpent(txs, post, b, c, loans) == BudgetSpent(txs, post, a, c, loans)
  { SumSplit(txs, InBudgetOf(post, a, b, loans), InBudgetOf(post, b, c, loans), InBudgetOf(post, a, c, loans)); }

  // 12. Restart from zero: spending outside the period never affects it. Nor does another post,
  //     or an expense with no post.
  lemma BudgetIgnoresOthers(txs: seq<Tx>, t: Tx, post: int, a: Date, b: Date, loans: bool)
    requires !InRange(t.date, a, b) || t.post != Some(post)
    ensures BudgetSpent(txs + [t], post, a, b, loans) == BudgetSpent(txs, post, a, b, loans)
  { SumAdd1(txs, t, InBudgetOf(post, a, b, loans)); }

  // 13. A budget never shows more spending than the spending total.
  lemma BudgetWithinSpending(l: Ledger, post: int, a: Date, b: Date, loans: bool)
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
    ensures AddTx(l, t).Some? <==> Valid(Ledger(l.sources, l.txs + [t]))
  {
    var n := Ledger(l.sources, l.txs + [t]);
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
    Ledger(l.sources, l.txs[k := t])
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
    ensures UpdateTx(l, t).Some? <==> Valid(Ledger(l.sources, l.txs[Find(l.txs, t.id).value := t]))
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
    Ledger(l.sources, l.txs[..k] + l.txs[k+1..])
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
      DeleteTx(l, id).Some? <==> Valid(Ledger(l.sources, l.txs[..i] + l.txs[i+1..]))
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
}
