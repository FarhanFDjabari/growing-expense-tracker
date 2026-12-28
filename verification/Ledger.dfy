// The money rules, stated precisely. LedgerProofs.dfy proves things about them,
// and the Kotlin tests compare the app's code against the Java made from this file.
// Amounts are whole numbers in minor units (cents). Balances are never stored.
module LedgerModel {
  datatype Option<T> = None | Some(value: T)
  datatype Direction = Income | Expense | Transfer
  datatype Kind = Default | Upcoming | Subscription | Repeating | Lent | Borrowed | Repayment | Correction
  datatype Date = Date(year: int, month: int, day: int)
  datatype Source = Source(id: int, opening: int)
  datatype Tx = Tx(
    id: int, amount: int, direction: Direction, kind: Kind,
    source: int,            // where money leaves (expense, transfer) or arrives (income)
    toSource: Option<int>,  // transfers only
    loan: Option<int>,      // repayments only: the loan being repaid
    category: Option<int>,  // None: Uncategorized
    post: Option<int>,      // the budget post the user chose, expenses only. Most posts need no choice, see Rule
    skips: seq<int>,        // the budget posts that don't count it, although they otherwise would
    due: Option<Date>,      // bills only
    date: Date, paid: bool)
  // Which expenses a budget post counts: by their category, or only those the user chose for it.
  datatype Rule = Every | Only(ids: seq<int>) | Except(ids: seq<int>) | Chosen
  // Once: a single period from the start to the end date, such as a holiday.
  datatype Cycle = Monthly | Yearly | Once
  datatype Budget = Budget(id: int, limit: int, rule: Rule,
    accounts: Option<seq<int>>,  // None: spending from every source counts
    cycle: Cycle, start: Date, end: Option<Date>)
  datatype Ledger = Ledger(sources: seq<Source>, categories: seq<int>, budgets: seq<Budget>, txs: seq<Tx>)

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

  function NextDay(d: Date): Date {
    if d.day < DaysInMonth(d.year, d.month) then Date(d.year, d.month, d.day + 1)
    else if d.month < 12 then Date(d.year, d.month + 1, 1)
    else Date(d.year + 1, 1, 1)
  }

  // Months counted from year 0, so that moving by months is plain addition.
  function MonthOf(d: Date): int { d.year * 12 + d.month - 1 }

  // The given day in a month; short months use their last day.
  function DayIn(month: int, day: int): Date {
    var y, m := month / 12, month % 12 + 1;
    var last := DaysInMonth(y, m);
    Date(y, m, if day <= last then day else last)
  }

  // Start of the k-th period (from 0). Always counted from the post's own start date, so
  // after a short month the next period returns to the original day.
  function NthStart(b: Budget, k: int): Date {
    DayIn(MonthOf(b.start) + (if b.cycle == Yearly then 12 * k else k), b.start.day)
  }

  predicate Runs(b: Budget, d: Date) {
    !Before(d, b.start) && (b.end.Some? ==> !Before(b.end.value, d))
  }

  // Which period a date is in. Only meaningful when Runs(b, d).
  function PeriodIndex(b: Budget, d: Date): int {
    var months := MonthOf(d) - MonthOf(b.start);
    var k := if b.cycle == Yearly then months / 12 else months;
    if Before(d, NthStart(b, k)) then k - 1 else k
  }

  function PeriodStart(b: Budget, d: Date): Date { if b.cycle == Once then b.start else NthStart(b, PeriodIndex(b, d)) }

  // First day after the period. The post's end date cuts the last period short.
  function PeriodEnd(b: Budget, d: Date): Date {
    var next := NthStart(b, PeriodIndex(b, d) + 1);
    if b.end.Some? && b.cycle == Once then NextDay(b.end.value)
    else if b.end.Some? && Before(NextDay(b.end.value), next) then NextDay(b.end.value) else next
  }

  predicate IsBill(t: Tx) { t.kind == Upcoming || t.kind == Subscription }
  predicate Overdue(t: Tx, today: Date) { !t.paid && t.due.Some? && Before(t.due.value, today) }

  // ---------- Sums ----------

  function SumBy(txs: seq<Tx>, f: Tx -> int): int {
    if |txs| == 0 then 0 else f(txs[0]) + SumBy(txs[1..], f)
  }

  // The transactions dated in a range.
  function During(txs: seq<Tx>, start: Date, end: Date): seq<Tx> {
    if |txs| == 0 then []
    else (if InRange(txs[0].date, start, end) then [txs[0]] else []) + During(txs[1..], start, end)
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

  // A correction makes a balance right. It is neither income nor spending, because nobody knows what it was.
  function Counted(t: Tx, d: Direction, includeLoans: bool): int {
    if t.paid && t.direction == d && t.kind != Correction && (includeLoans || !IsLoanRelated(t)) then t.amount else 0
  }
  function CountedAs(d: Direction, includeLoans: bool): Tx -> int { t => Counted(t, d, includeLoans) }

  function Corrected(): Tx -> int {
    (t: Tx) => if !t.paid || t.kind != Correction then 0
      else if t.direction == Income then t.amount else if t.direction == Expense then -t.amount else 0
  }
  function CorrectionTotal(txs: seq<Tx>): int { SumBy(txs, Corrected()) }

  // Whether a budget post counts t, if its date is right. Several posts can count the same expense.
  predicate Takes(b: Budget, t: Tx) {
    && b.id !in t.skips
    && (b.accounts.Some? ==> t.source in b.accounts.value)
    && (if b.rule == Chosen then t.post == Some(b.id) else Accepts(b.rule, t.category))
  }
  function InBudget(t: Tx, post: Budget, start: Date, end: Date, includeLoans: bool): int {
    if Takes(post, t) && InRange(t.date, start, end) then Counted(t, Expense, includeLoans) else 0
  }
  function InBudgetOf(post: Budget, start: Date, end: Date, includeLoans: bool): Tx -> int {
    t => InBudget(t, post, start, end, includeLoans)
  }

  function InGroup(key: Option<int>, d: Direction, includeLoans: bool): Tx -> int {
    (t: Tx) => if t.category == key then Counted(t, d, includeLoans) else 0
  }
  // Income or spending of one category; None is Uncategorized.
  function GroupTotal(txs: seq<Tx>, key: Option<int>, d: Direction, includeLoans: bool): int {
    SumBy(txs, InGroup(key, d, includeLoans))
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

  function BudgetSpent(txs: seq<Tx>, post: Budget, start: Date, end: Date, includeLoans: bool): int {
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

  function Openings(sources: seq<Source>): int {
    if |sources| == 0 then 0 else sources[0].opening + Openings(sources[1..])
  }

  // Net worth at the end of a day, for the chart. `after` is the day after it.
  function UpTo(txs: seq<Tx>, after: Date): seq<Tx> {
    if |txs| == 0 then []
    else (if Before(txs[0].date, after) then [txs[0]] else []) + UpTo(txs[1..], after)
  }
  function NetWorthAt(l: Ledger, after: Date): int {
    var txs := UpTo(l.txs, after);
    Openings(l.sources) + IncomeTotal(txs, false) - SpendingTotal(txs, false) + CorrectionTotal(txs)
  }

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
    && (t.paid || IsBill(t))
    && (t.due.Some? <==> IsBill(t))
    && (t.due.Some? ==> ValidDate(t.due.value))
    && (t.direction == Transfer <==> t.toSource.Some?)
    && t.toSource != Some(t.source)
    && (t.kind == Repayment <==> t.loan.Some?)
    && (t.kind == Lent ==> t.direction == Expense)
    && (t.kind == Borrowed ==> t.direction == Income)
    && (t.kind == Repayment ==> t.direction != Transfer)
    && (t.kind == Correction ==> t.direction != Transfer && t.post.None?)
    && (t.post.Some? ==> t.direction == Expense)
  }

  predicate Refs(sources: seq<Source>, t: Tx) {
    HasSource(sources, t.source) && (t.toSource.Some? ==> HasSource(sources, t.toSource.value))
  }

  function FindBudget(budgets: seq<Budget>, id: int): Option<int>  // index
    ensures FindBudget(budgets, id).Some? ==>
      0 <= FindBudget(budgets, id).value < |budgets| && budgets[FindBudget(budgets, id).value].id == id
    ensures FindBudget(budgets, id).None? ==> forall b :: b in budgets ==> b.id != id
  {
    if |budgets| == 0 then None
    else if budgets[0].id == id then Some(0)
    else match FindBudget(budgets[1..], id) case None => None case Some(i) => Some(i + 1)
  }

  predicate Accepts(rule: Rule, category: Option<int>) {
    match rule
    case Every => true
    case Only(ids) => category.Some? && category.value in ids
    case Except(ids) => category.None? || category.value !in ids
    case Chosen => false  // not by category
  }

  // Its category exists, and only a budget post that counts chosen expenses is chosen.
  predicate Filed(categories: seq<int>, budgets: seq<Budget>, t: Tx) {
    && (t.category.Some? ==> t.category.value in categories)
    && (t.post.Some? ==>
        var i := FindBudget(budgets, t.post.value);
        i.Some? && budgets[i.value].rule == Chosen)
  }

  function RuleIds(rule: Rule): seq<int> { match rule case Every => [] case Only(ids) => ids case Except(ids) => ids case Chosen => [] }

  predicate BudgetOk(categories: seq<int>, b: Budget) {
    && b.limit > 0
    && ValidDate(b.start)
    && (b.end.Some? ==> ValidDate(b.end.value) && !Before(b.end.value, b.start))
    && (b.cycle == Once ==> b.end.Some?)
    && var ids := RuleIds(b.rule);
       forall i :: 0 <= i < |ids| ==> ids[i] in categories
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
    && Shape(t) && Refs(l.sources, t) && Filed(l.categories, l.budgets, t) && LinkOk(l.txs, t)
    && (IsLoan(t) ==> Repaid(l.txs, t.id) <= t.amount)
  }

  predicate UniqueSources(s: seq<Source>) { forall i, j :: 0 <= i < j < |s| ==> s[i].id != s[j].id }
  predicate UniqueTxs(t: seq<Tx>) { forall i, j :: 0 <= i < j < |t| ==> t[i].id != t[j].id }

  predicate UniqueIds(s: seq<int>) { forall i, j :: 0 <= i < j < |s| ==> s[i] != s[j] }
  predicate UniqueBudgets(b: seq<Budget>) { forall i, j :: 0 <= i < j < |b| ==> b[i].id != b[j].id }

  predicate Valid(l: Ledger) {
    && UniqueSources(l.sources) && UniqueIds(l.categories) && UniqueBudgets(l.budgets) && UniqueTxs(l.txs)
    && (forall i :: 0 <= i < |l.budgets| ==> BudgetOk(l.categories, l.budgets[i]))
    && forall i :: 0 <= i < |l.txs| ==> TxOk(l, l.txs[i])
  }

  // ---------- Changes. None means the change is refused. ----------

  function AddSource(l: Ledger, s: Source): Option<Ledger> {
    if HasSource(l.sources, s.id) then None else Some(l.(sources := l.sources + [s]))
  }

  predicate Uses(t: Tx, s: int) { t.source == s || t.toSource == Some(s) }

  function DeleteSource(l: Ledger, id: int): Option<Ledger> {
    if !HasSource(l.sources, id) || exists i :: 0 <= i < |l.txs| && Uses(l.txs[i], id) then None
    else Some(l.(sources := WithoutSource(l.sources, id)))
  }
  function WithoutSource(s: seq<Source>, id: int): seq<Source> {
    if |s| == 0 then [] else if s[0].id == id then s[1..] else [s[0]] + WithoutSource(s[1..], id)
  }

  // Only the opening balance can change.
  function UpdateSource(l: Ledger, s: Source): Option<Ledger> {
    if !HasSource(l.sources, s.id) then None else Some(l.(sources := Reopened(l.sources, s)))
  }
  function Reopened(all: seq<Source>, s: Source): seq<Source> {
    if |all| == 0 then [] else [if all[0].id == s.id then s else all[0]] + Reopened(all[1..], s)
  }

  function AddCategory(l: Ledger, id: int): Option<Ledger> {
    if id in l.categories then None else Some(l.(categories := l.categories + [id]))
  }
  function WithoutId(s: seq<int>, id: int): seq<int> {
    if |s| == 0 then [] else (if s[0] == id then [] else [s[0]]) + WithoutId(s[1..], id)
  }
  // Refused while a transaction or a budget rule uses the category.
  function DeleteCategory(l: Ledger, id: int): Option<Ledger> {
    if id !in l.categories
      || (exists i :: 0 <= i < |l.txs| && l.txs[i].category == Some(id))
      || (exists i :: 0 <= i < |l.budgets| && id in RuleIds(l.budgets[i].rule)) then None
    else Some(l.(categories := WithoutId(l.categories, id)))
  }

  function AddBudget(l: Ledger, b: Budget): Option<Ledger> {
    if FindBudget(l.budgets, b.id).Some? || !BudgetOk(l.categories, b) then None
    else Some(l.(budgets := l.budgets + [b]))
  }
  // Refused if an expense is chosen for the post and the new rule doesn't count chosen ones.
  function UpdateBudget(l: Ledger, b: Budget): Option<Ledger> {
    var i := FindBudget(l.budgets, b.id);
    if i.None? || !BudgetOk(l.categories, b)
      || exists j :: 0 <= j < |l.txs| && l.txs[j].post == Some(b.id) && b.rule != Chosen then None
    else Some(l.(budgets := l.budgets[i.value := b]))
  }
  // Refused while an expense is assigned to the post.
  function DeleteBudget(l: Ledger, id: int): Option<Ledger> {
    var i := FindBudget(l.budgets, id);
    if i.None? || exists j :: 0 <= j < |l.txs| && l.txs[j].post == Some(id) then None
    else Some(l.(budgets := l.budgets[..i.value] + l.budgets[i.value + 1..]))
  }

  // Room left on the loan that t repays, ignoring what `already` of it is t's own old amount.
  predicate RepaymentFits(txs: seq<Tx>, t: Tx, already: int) {
    t.loan.Some? ==>
      var i := Find(txs, t.loan.value);
      i.Some? && Repays(t, txs[i.value])
      && Repaid(txs, t.loan.value) - already + t.amount <= txs[i.value].amount
  }

  function AddTx(l: Ledger, t: Tx): Option<Ledger> {
    if Find(l.txs, t.id).Some? || !Shape(t) || !Refs(l.sources, t) || !Filed(l.categories, l.budgets, t) || !RepaymentFits(l.txs, t, 0) then None
    else Some(l.(txs := l.txs + [t]))
  }

  predicate HasRepayments(txs: seq<Tx>, loan: int) {
    exists i :: 0 <= i < |txs| && txs[i].loan == Some(loan)
  }

  // Replaces the transaction with the same id. A loan that has repayments keeps its
  // kind and cannot shrink below what was repaid.
  function UpdateTx(l: Ledger, t: Tx): Option<Ledger> {
    var i := Find(l.txs, t.id);
    if i.None? || !Shape(t) || !Refs(l.sources, t) || !Filed(l.categories, l.budgets, t) || t.loan == Some(t.id) then None
    else
      var prev := l.txs[i.value];
      if HasRepayments(l.txs, t.id) && (t.kind != prev.kind || Repaid(l.txs, t.id) > t.amount) then None
      else if !RepaymentFits(l.txs, t, if prev.loan == t.loan then prev.amount else 0) then None
      else Some(l.(txs := l.txs[i.value := t]))
  }

  function DeleteTx(l: Ledger, id: int): Option<Ledger> {
    var i := Find(l.txs, id);
    if i.None? || HasRepayments(l.txs, id) then None
    else Some(l.(txs := l.txs[..i.value] + l.txs[i.value + 1..]))
  }

  // ---------- Several currencies ----------

  // Every source has one currency, and every transaction is in the currency of its source. Amounts in different
  // currencies are never added up. Instead, what is in one currency is a ledger of its own, see In, and everything above
  // applies to it. A transfer to a source in another currency says what arrived there.
  datatype Priced = Priced(l: Ledger, of: map<int, int>, arrived: map<int, int>)

  function Currency(m: Priced, source: int): int { if source in m.of then m.of[source] else 0 }

  predicate Crosses(m: Priced, t: Tx) {
    t.toSource.Some? && Currency(m, t.source) != Currency(m, t.toSource.value)
  }

  // What arrived is known exactly for the transfers that need it. A loan is repaid in its own currency.
  predicate CurrencyOk(m: Priced, t: Tx) {
    && (t.id in m.arrived <==> Crosses(m, t))
    && (t.id in m.arrived ==> m.arrived[t.id] > 0)
    && (t.loan.Some? ==>
        var i := Find(m.l.txs, t.loan.value);
        i.Some? && Currency(m, m.l.txs[i.value].source) == Currency(m, t.source))
  }

  predicate PricedValid(m: Priced) {
    Valid(m.l) && forall i :: 0 <= i < |m.l.txs| ==> CurrencyOk(m, m.l.txs[i])
  }

  // How t looks to someone who only knows the currency c. Exchanged money leaves or arrives like a correction, because it
  // is neither income nor spending.
  function Seen(m: Priced, c: int, t: Tx): seq<Tx> {
    if !Crosses(m, t) then (if Currency(m, t.source) == c then [t] else [])
    else if !t.paid || t.id !in m.arrived then []
    else if Currency(m, t.source) == c then [t.(direction := Expense, kind := Correction, toSource := None, due := None)]
    else if Currency(m, t.toSource.value) == c then
      [t.(amount := m.arrived[t.id], direction := Income, kind := Correction, source := t.toSource.value, toSource := None, due := None)]
    else []
  }
  function AllSeen(m: Priced, c: int, txs: seq<Tx>): seq<Tx> {
    if |txs| == 0 then [] else Seen(m, c, txs[0]) + AllSeen(m, c, txs[1..])
  }
  function SourcesIn(m: Priced, c: int, sources: seq<Source>): seq<Source> {
    if |sources| == 0 then []
    else (if Currency(m, sources[0].id) == c then [sources[0]] else []) + SourcesIn(m, c, sources[1..])
  }
  function In(m: Priced, c: int): Ledger {
    Ledger(SourcesIn(m, c, m.l.sources), m.l.categories, m.l.budgets, AllSeen(m, c, m.l.txs))
  }

  // The changes above, refused as well if the currencies wouldn't fit any more.
  function IfPriced(l: Option<Ledger>, of: map<int, int>, arrived: map<int, int>): Option<Priced> {
    if l.None? then None
    else
      var m := Priced(l.value, of, arrived);
      if forall i :: 0 <= i < |m.l.txs| ==> CurrencyOk(m, m.l.txs[i]) then Some(m) else None
  }
  function Arrivals(m: Priced, id: int, arrived: Option<int>): map<int, int> {
    if arrived.Some? then m.arrived[id := arrived.value] else m.arrived - {id}
  }
  function AddPriced(m: Priced, t: Tx, arrived: Option<int>): Option<Priced> {
    IfPriced(AddTx(m.l, t), m.of, Arrivals(m, t.id, arrived))
  }
  function UpdatePriced(m: Priced, t: Tx, arrived: Option<int>): Option<Priced> {
    IfPriced(UpdateTx(m.l, t), m.of, Arrivals(m, t.id, arrived))
  }
  function DeletePriced(m: Priced, id: int): Option<Priced> { IfPriced(DeleteTx(m.l, id), m.of, m.arrived - {id}) }
  function AddPricedSource(m: Priced, s: Source, c: int): Option<Priced> {
    IfPriced(AddSource(m.l, s), m.of[s.id := c], m.arrived)
  }
  // The amounts stay as they are, so this can also correct a currency that was chosen by mistake.
  function UpdatePricedSource(m: Priced, s: Source, c: int): Option<Priced> {
    IfPriced(UpdateSource(m.l, s), m.of[s.id := c], m.arrived)
  }
}
