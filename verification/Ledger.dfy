// The money rules, stated precisely. LedgerProofs.dfy proves things about them,
// and the Kotlin tests compare the app's code against the Java made from this file.
// Amounts are whole numbers in minor units (cents). Balances are never stored.
module LedgerModel {
  datatype Option<T> = None | Some(value: T)
  datatype Direction = Income | Expense | Transfer
  datatype Kind = Default | Upcoming | Subscription | Lent | Borrowed | Repayment
  datatype Date = Date(year: int, month: int, day: int)
  datatype Source = Source(id: int, opening: int)
  datatype Tx = Tx(
    id: int, amount: int, direction: Direction, kind: Kind,
    source: int,            // where money leaves (expense, transfer) or arrives (income)
    toSource: Option<int>,  // transfers only
    loan: Option<int>,      // repayments only: the loan being repaid
    post: Option<int>,      // budget post, expenses only
    date: Date, paid: bool)
  datatype Ledger = Ledger(sources: seq<Source>, txs: seq<Tx>)

  // ---------- Dates and budget periods ----------

  predicate Leap(y: int) { y % 4 == 0 && (y % 100 != 0 || y % 400 == 0) }

  function DaysInMonth(y: int, m: int): int {
    if m == 2 then (if Leap(y) then 29 else 28)
    else if m == 4 || m == 6 || m == 9 || m == 11 then 30 else 31
  }

  predicate ValidDate(d: Date) {
    1 <= d.month <= 12 && 1 <= d.day <= DaysInMonth(d.year, d.month)
  }

  predicate Before(a: Date, b: Date) {
    a.year < b.year || (a.year == b.year &&
      (a.month < b.month || (a.month == b.month && a.day < b.day)))
  }

  predicate InRange(d: Date, start: Date, end: Date) { !Before(d, start) && Before(d, end) }

  // The budget date in a given month; short months use their last day.
  function BudgetDateIn(y: int, m: int, startDay: int): Date {
    var last := DaysInMonth(y, m);
    Date(y, m, if startDay <= last then startDay else last)
  }

  function PeriodStart(d: Date, startDay: int): Date {
    var s := BudgetDateIn(d.year, d.month, startDay);
    if !Before(d, s) then s
    else if d.month == 1 then BudgetDateIn(d.year - 1, 12, startDay)
    else BudgetDateIn(d.year, d.month - 1, startDay)
  }

  // First day after the period.
  function PeriodEnd(d: Date, startDay: int): Date {
    var s := PeriodStart(d, startDay);
    if s.month == 12 then BudgetDateIn(s.year + 1, 1, startDay)
    else BudgetDateIn(s.year, s.month + 1, startDay)
  }

  // ---------- Sums ----------

  function SumBy(txs: seq<Tx>, f: Tx -> int): int {
    if |txs| == 0 then 0 else f(txs[0]) + SumBy(txs[1..], f)
  }

  predicate IsLoan(t: Tx) { t.kind == Lent || t.kind == Borrowed }
  predicate IsLoanRelated(t: Tx) { IsLoan(t) || t.kind == Repayment }

  function Effect(t: Tx, s: int): int {
    if !t.paid then 0
    else match t.direction
      case Income => if t.source == s then t.amount else 0
      case Expense => if t.source == s then -t.amount else 0
      case Transfer =>
        var out := if t.source == s then -t.amount else 0;
        var in_ := if t.toSource == Some(s) then t.amount else 0;
        out + in_
  }
  function EffectOn(s: int): Tx -> int { t => Effect(t, s) }

  function Counted(t: Tx, d: Direction, includeLoans: bool): int {
    if t.paid && t.direction == d && (includeLoans || !IsLoanRelated(t)) then t.amount else 0
  }
  function CountedAs(d: Direction, includeLoans: bool): Tx -> int { t => Counted(t, d, includeLoans) }

  function InBudget(t: Tx, post: int, start: Date, end: Date, includeLoans: bool): int {
    if t.post == Some(post) && InRange(t.date, start, end) then Counted(t, Expense, includeLoans) else 0
  }
  function InBudgetOf(post: int, start: Date, end: Date, includeLoans: bool): Tx -> int {
    t => InBudget(t, post, start, end, includeLoans)
  }

  function RepaidBy(loan: int): Tx -> int {
    (t: Tx) => if t.kind == Repayment && t.loan == Some(loan) then t.amount else 0
  }

  function Balance(txs: seq<Tx>, s: Source): int { s.opening + SumBy(txs, EffectOn(s.id)) }

  function SourcesTotal(sources: seq<Source>, txs: seq<Tx>): int {
    if |sources| == 0 then 0 else Balance(txs, sources[0]) + SourcesTotal(sources[1..], txs)
  }

  function IncomeTotal(txs: seq<Tx>, includeLoans: bool): int { SumBy(txs, CountedAs(Income, includeLoans)) }
  function SpendingTotal(txs: seq<Tx>, includeLoans: bool): int { SumBy(txs, CountedAs(Expense, includeLoans)) }

  function BudgetSpent(txs: seq<Tx>, post: int, start: Date, end: Date, includeLoans: bool): int {
    SumBy(txs, InBudgetOf(post, start, end, includeLoans))
  }

  function Repaid(txs: seq<Tx>, loan: int): int { SumBy(txs, RepaidBy(loan)) }
  function Outstanding(txs: seq<Tx>, loan: Tx): int { loan.amount - Repaid(txs, loan.id) }

  // What others still owe the user minus what the user still owes, over the loans in `loans`.
  function Owed(loans: seq<Tx>, txs: seq<Tx>): int {
    if |loans| == 0 then 0
    else
      var x := loans[0];
      var one := if x.kind == Lent then Outstanding(txs, x) else if x.kind == Borrowed then -Outstanding(txs, x) else 0;
      one + Owed(loans[1..], txs)
  }

  // Money in sources, plus what others still owe the user, minus what the user still owes.
  function NetWorth(l: Ledger): int { SourcesTotal(l.sources, l.txs) + Owed(l.txs, l.txs) }

  // ---------- What a valid ledger is ----------

  function Find(txs: seq<Tx>, id: int): Option<int>  // index
    ensures Find(txs, id).Some? ==> 0 <= Find(txs, id).value < |txs| && txs[Find(txs, id).value].id == id
    ensures Find(txs, id).None? ==> forall t :: t in txs ==> t.id != id
  {
    if |txs| == 0 then None
    else if txs[0].id == id then Some(0)
    else match Find(txs[1..], id) case None => None case Some(i) => Some(i + 1)
  }

  predicate HasSource(sources: seq<Source>, id: int) {
    exists i :: 0 <= i < |sources| && sources[i].id == id
  }

  predicate Shape(t: Tx) {
    && t.amount > 0
    && ValidDate(t.date)
    && (t.paid || t.kind == Upcoming)
    && (t.direction == Transfer <==> t.toSource.Some?)
    && t.toSource != Some(t.source)
    && (t.kind == Repayment <==> t.loan.Some?)
    && (t.kind == Lent ==> t.direction == Expense)
    && (t.kind == Borrowed ==> t.direction == Income)
    && (t.kind == Repayment ==> t.direction != Transfer)
    && (t.post.Some? ==> t.direction == Expense)
  }

  predicate Refs(sources: seq<Source>, t: Tx) {
    HasSource(sources, t.source) && (t.toSource.Some? ==> HasSource(sources, t.toSource.value))
  }

  // A repayment runs opposite to its loan: lent money comes back as income.
  predicate Repays(t: Tx, loan: Tx) {
    IsLoan(loan) && (loan.kind == Lent <==> t.direction == Income)
  }

  predicate LinkOk(txs: seq<Tx>, t: Tx) {
    t.loan.Some? ==>
      var i := Find(txs, t.loan.value);
      i.Some? && Repays(t, txs[i.value])
  }

  predicate TxOk(l: Ledger, t: Tx) {
    && Shape(t) && Refs(l.sources, t) && LinkOk(l.txs, t)
    && (IsLoan(t) ==> Repaid(l.txs, t.id) <= t.amount)
  }

  predicate UniqueSources(s: seq<Source>) { forall i, j :: 0 <= i < j < |s| ==> s[i].id != s[j].id }
  predicate UniqueTxs(t: seq<Tx>) { forall i, j :: 0 <= i < j < |t| ==> t[i].id != t[j].id }

  predicate Valid(l: Ledger) {
    && UniqueSources(l.sources) && UniqueTxs(l.txs)
    && forall i :: 0 <= i < |l.txs| ==> TxOk(l, l.txs[i])
  }

  // ---------- Changes. None means the change is refused. ----------

  function AddSource(l: Ledger, s: Source): Option<Ledger> {
    if HasSource(l.sources, s.id) then None else Some(Ledger(l.sources + [s], l.txs))
  }

  predicate Uses(t: Tx, s: int) { t.source == s || t.toSource == Some(s) }

  function DeleteSource(l: Ledger, id: int): Option<Ledger> {
    if !HasSource(l.sources, id) || exists i :: 0 <= i < |l.txs| && Uses(l.txs[i], id) then None
    else Some(Ledger(WithoutSource(l.sources, id), l.txs))
  }
  function WithoutSource(s: seq<Source>, id: int): seq<Source> {
    if |s| == 0 then [] else if s[0].id == id then s[1..] else [s[0]] + WithoutSource(s[1..], id)
  }

  // Room left on the loan that t repays, ignoring what `already` of it is t's own old amount.
  predicate RepaymentFits(txs: seq<Tx>, t: Tx, already: int) {
    t.loan.Some? ==>
      var i := Find(txs, t.loan.value);
      i.Some? && Repays(t, txs[i.value])
      && Repaid(txs, t.loan.value) - already + t.amount <= txs[i.value].amount
  }

  function AddTx(l: Ledger, t: Tx): Option<Ledger> {
    if Find(l.txs, t.id).Some? || !Shape(t) || !Refs(l.sources, t) || !RepaymentFits(l.txs, t, 0) then None
    else Some(Ledger(l.sources, l.txs + [t]))
  }

  predicate HasRepayments(txs: seq<Tx>, loan: int) {
    exists i :: 0 <= i < |txs| && txs[i].loan == Some(loan)
  }

  // Replaces the transaction with the same id. A loan that has repayments keeps its
  // kind and cannot shrink below what was repaid.
  function UpdateTx(l: Ledger, t: Tx): Option<Ledger> {
    var i := Find(l.txs, t.id);
    if i.None? || !Shape(t) || !Refs(l.sources, t) || t.loan == Some(t.id) then None
    else
      var prev := l.txs[i.value];
      if HasRepayments(l.txs, t.id) && (t.kind != prev.kind || Repaid(l.txs, t.id) > t.amount) then None
      else if !RepaymentFits(l.txs, t, if prev.loan == t.loan then prev.amount else 0) then None
      else Some(Ledger(l.sources, l.txs[i.value := t]))
  }

  function DeleteTx(l: Ledger, id: int): Option<Ledger> {
    var i := Find(l.txs, id);
    if i.None? || HasRepayments(l.txs, id) then None
    else Some(Ledger(l.sources, l.txs[..i.value] + l.txs[i.value + 1..]))
  }
}
