// Class __default
// Dafny class __default compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class __default {
  public __default() {
  }
  public static boolean Leap(java.math.BigInteger y) {
    return ((dafny.DafnyEuclidean.EuclideanModulus(y, java.math.BigInteger.valueOf(4L))).signum() == 0) && (((dafny.DafnyEuclidean.EuclideanModulus(y, java.math.BigInteger.valueOf(100L))).signum() != 0) || ((dafny.DafnyEuclidean.EuclideanModulus(y, java.math.BigInteger.valueOf(400L))).signum() == 0));
  }
  public static java.math.BigInteger DaysInMonth(java.math.BigInteger y, java.math.BigInteger m)
  {
    if (java.util.Objects.equals(m, java.math.BigInteger.valueOf(2L))) {
      if (__default.Leap(y)) {
        return java.math.BigInteger.valueOf(29L);
      } else {
        return java.math.BigInteger.valueOf(28L);
      }
    } else if ((((java.util.Objects.equals(m, java.math.BigInteger.valueOf(4L))) || (java.util.Objects.equals(m, java.math.BigInteger.valueOf(6L)))) || (java.util.Objects.equals(m, java.math.BigInteger.valueOf(9L)))) || (java.util.Objects.equals(m, java.math.BigInteger.valueOf(11L)))) {
      return java.math.BigInteger.valueOf(30L);
    } else {
      return java.math.BigInteger.valueOf(31L);
    }
  }
  public static boolean ValidDate(Date d) {
    return (((java.math.BigInteger.ONE).compareTo((d).dtor_month()) <= 0) && (((d).dtor_month()).compareTo(java.math.BigInteger.valueOf(12L)) <= 0)) && (((java.math.BigInteger.ONE).compareTo((d).dtor_day()) <= 0) && (((d).dtor_day()).compareTo(__default.DaysInMonth((d).dtor_year(), (d).dtor_month())) <= 0));
  }
  public static boolean Before(Date a, Date b)
  {
    return (((a).dtor_year()).compareTo((b).dtor_year()) < 0) || ((java.util.Objects.equals((a).dtor_year(), (b).dtor_year())) && ((((a).dtor_month()).compareTo((b).dtor_month()) < 0) || ((java.util.Objects.equals((a).dtor_month(), (b).dtor_month())) && (((a).dtor_day()).compareTo((b).dtor_day()) < 0))));
  }
  public static boolean InRange(Date d, Date start, Date end)
  {
    return (!(__default.Before(d, start))) && (__default.Before(d, end));
  }
  public static Date NextDay(Date d) {
    if (((d).dtor_day()).compareTo(__default.DaysInMonth((d).dtor_year(), (d).dtor_month())) < 0) {
      return Date.create((d).dtor_year(), (d).dtor_month(), ((d).dtor_day()).add(java.math.BigInteger.ONE));
    } else if (((d).dtor_month()).compareTo(java.math.BigInteger.valueOf(12L)) < 0) {
      return Date.create((d).dtor_year(), ((d).dtor_month()).add(java.math.BigInteger.ONE), java.math.BigInteger.ONE);
    } else {
      return Date.create(((d).dtor_year()).add(java.math.BigInteger.ONE), java.math.BigInteger.ONE, java.math.BigInteger.ONE);
    }
  }
  public static java.math.BigInteger MonthOf(Date d) {
    return ((((d).dtor_year()).multiply(java.math.BigInteger.valueOf(12L))).add((d).dtor_month())).subtract(java.math.BigInteger.ONE);
  }
  public static Date DayIn(java.math.BigInteger month, java.math.BigInteger day)
  {
    java.math.BigInteger _0_y = dafny.DafnyEuclidean.EuclideanDivision(month, java.math.BigInteger.valueOf(12L));
    java.math.BigInteger _1_m = (dafny.DafnyEuclidean.EuclideanModulus(month, java.math.BigInteger.valueOf(12L))).add(java.math.BigInteger.ONE);
    java.math.BigInteger _2_last = __default.DaysInMonth(_0_y, _1_m);
    return Date.create(_0_y, _1_m, (((day).compareTo(_2_last) <= 0) ? (day) : (_2_last)));
  }
  public static Date NthStart(Budget b, java.math.BigInteger k)
  {
    return __default.DayIn((__default.MonthOf((b).dtor_start())).add(((java.util.Objects.equals((b).dtor_cycle(), Cycle.create_Yearly())) ? ((java.math.BigInteger.valueOf(12L)).multiply(k)) : (k))), ((b).dtor_start()).dtor_day());
  }
  public static boolean Runs(Budget b, Date d)
  {
    return (!(__default.Before(d, (b).dtor_start()))) && (!(((b).dtor_end()).is_Some()) || (!(__default.Before(((b).dtor_end()).dtor_value(), d))));
  }
  public static java.math.BigInteger PeriodIndex(Budget b, Date d)
  {
    java.math.BigInteger _0_months = (__default.MonthOf(d)).subtract(__default.MonthOf((b).dtor_start()));
    java.math.BigInteger _1_k = ((java.util.Objects.equals((b).dtor_cycle(), Cycle.create_Yearly())) ? (dafny.DafnyEuclidean.EuclideanDivision(_0_months, java.math.BigInteger.valueOf(12L))) : (_0_months));
    if (__default.Before(d, __default.NthStart(b, _1_k))) {
      return (_1_k).subtract(java.math.BigInteger.ONE);
    } else {
      return _1_k;
    }
  }
  public static Date PeriodStart(Budget b, Date d)
  {
    if (java.util.Objects.equals((b).dtor_cycle(), Cycle.create_Once())) {
      return (b).dtor_start();
    } else {
      return __default.NthStart(b, __default.PeriodIndex(b, d));
    }
  }
  public static Date PeriodEnd(Budget b, Date d)
  {
    Date _0_next = __default.NthStart(b, (__default.PeriodIndex(b, d)).add(java.math.BigInteger.ONE));
    if ((((b).dtor_end()).is_Some()) && (java.util.Objects.equals((b).dtor_cycle(), Cycle.create_Once()))) {
      return __default.NextDay(((b).dtor_end()).dtor_value());
    } else if ((((b).dtor_end()).is_Some()) && (__default.Before(__default.NextDay(((b).dtor_end()).dtor_value()), _0_next))) {
      return __default.NextDay(((b).dtor_end()).dtor_value());
    } else {
      return _0_next;
    }
  }
  public static boolean IsBill(Tx t) {
    return (java.util.Objects.equals((t).dtor_kind(), Kind.create_Upcoming())) || (java.util.Objects.equals((t).dtor_kind(), Kind.create_Subscription()));
  }
  public static boolean Overdue(Tx t, Date today)
  {
    return ((!((t).dtor_paid())) && (((t).dtor_due()).is_Some())) && (__default.Before(((t).dtor_due()).dtor_value(), today));
  }
  public static java.math.BigInteger SumBy(dafny.DafnySequence<? extends Tx> txs, java.util.function.Function<Tx, java.math.BigInteger> f)
  {
    java.math.BigInteger _0___accumulator = java.math.BigInteger.ZERO;
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((txs).length())).signum() == 0) {
        return (java.math.BigInteger.ZERO).add(_0___accumulator);
      } else {
        _0___accumulator = (_0___accumulator).add(((java.math.BigInteger)(java.lang.Object)((f).apply(((Tx)(java.lang.Object)((txs).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))))));
        dafny.DafnySequence<? extends Tx> _in0 = (txs).drop(java.math.BigInteger.ONE);
        java.util.function.Function<Tx, java.math.BigInteger> _in1 = f;
        txs = _in0;
        f = _in1;
        continue TAIL_CALL_START;
      }
    }
  }
  public static dafny.DafnySequence<? extends Tx> During(dafny.DafnySequence<? extends Tx> txs, Date start, Date end)
  {
    dafny.DafnySequence<? extends Tx> _0___accumulator = dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor());
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((txs).length())).signum() == 0) {
        return dafny.DafnySequence.<Tx>concatenate(_0___accumulator, dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor()));
      } else {
        _0___accumulator = dafny.DafnySequence.<Tx>concatenate(_0___accumulator, ((__default.InRange((((Tx)(java.lang.Object)((txs).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))).dtor_date(), start, end)) ? (dafny.DafnySequence.<Tx> of(Tx._typeDescriptor(), ((Tx)(java.lang.Object)((txs).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO))))))) : (dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor()))));
        dafny.DafnySequence<? extends Tx> _in0 = (txs).drop(java.math.BigInteger.ONE);
        Date _in1 = start;
        Date _in2 = end;
        txs = _in0;
        start = _in1;
        end = _in2;
        continue TAIL_CALL_START;
      }
    }
  }
  public static boolean IsLoan(Tx t) {
    return (java.util.Objects.equals((t).dtor_kind(), Kind.create_Lent())) || (java.util.Objects.equals((t).dtor_kind(), Kind.create_Borrowed()));
  }
  public static boolean IsLoanRelated(Tx t) {
    return (__default.IsLoan(t)) || (java.util.Objects.equals((t).dtor_kind(), Kind.create_Repayment()));
  }
  public static java.math.BigInteger Effect(Tx t, java.math.BigInteger s)
  {
    if (!((t).dtor_paid())) {
      return java.math.BigInteger.ZERO;
    } else {
      Direction _source0 = (t).dtor_direction();
      if (_source0.is_Income()) {
        if (java.util.Objects.equals((t).dtor_source(), s)) {
          return (t).dtor_amount();
        } else {
          return java.math.BigInteger.ZERO;
        }
      } else if (_source0.is_Expense()) {
        if (java.util.Objects.equals((t).dtor_source(), s)) {
          return (java.math.BigInteger.ZERO).subtract((t).dtor_amount());
        } else {
          return java.math.BigInteger.ZERO;
        }
      } else {
        java.math.BigInteger _0_out = ((java.util.Objects.equals((t).dtor_source(), s)) ? ((java.math.BigInteger.ZERO).subtract((t).dtor_amount())) : (java.math.BigInteger.ZERO));
        java.math.BigInteger _1_in__ = ((java.util.Objects.equals((t).dtor_toSource(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, s))) ? ((t).dtor_amount()) : (java.math.BigInteger.ZERO));
        return (_0_out).add(_1_in__);
      }
    }
  }
  public static java.util.function.Function<Tx, java.math.BigInteger> EffectOn(java.math.BigInteger s) {
    return ((java.util.function.Function<java.math.BigInteger, java.util.function.Function<Tx, java.math.BigInteger>>)(_0_s) -> {return ((java.util.function.Function<Tx, java.math.BigInteger>)(_1_t_boxed0) -> {
      Tx _1_t = ((Tx)(java.lang.Object)(_1_t_boxed0));
      return __default.Effect(_1_t, _0_s);
    });}).apply(s);
  }
  public static java.math.BigInteger Counted(Tx t, Direction d, boolean includeLoans)
  {
    if (((((t).dtor_paid()) && (java.util.Objects.equals((t).dtor_direction(), d))) && (!java.util.Objects.equals((t).dtor_kind(), Kind.create_Correction()))) && ((includeLoans) || (!(__default.IsLoanRelated(t))))) {
      return (t).dtor_amount();
    } else {
      return java.math.BigInteger.ZERO;
    }
  }
  public static java.util.function.Function<Tx, java.math.BigInteger> CountedAs(Direction d, boolean includeLoans)
  {
    return ((dafny.Function2<Direction, Boolean, java.util.function.Function<Tx, java.math.BigInteger>>)(_0_d, __1_includeLoans0) -> {boolean _1_includeLoans = ((boolean)(java.lang.Object)(__1_includeLoans0));
    return ((java.util.function.Function<Tx, java.math.BigInteger>)(_2_t_boxed0) -> {
      Tx _2_t = ((Tx)(java.lang.Object)(_2_t_boxed0));
      return __default.Counted(_2_t, _0_d, _1_includeLoans);
    });}).apply(d, includeLoans);
  }
  public static java.util.function.Function<Tx, java.math.BigInteger> Corrected() {
    return ((java.util.function.Function<Tx, java.math.BigInteger>)(_0_t_boxed0) -> {
      Tx _0_t = ((Tx)(java.lang.Object)(_0_t_boxed0));
      return (((!((_0_t).dtor_paid())) || (!java.util.Objects.equals((_0_t).dtor_kind(), Kind.create_Correction()))) ? (java.math.BigInteger.ZERO) : (((java.util.Objects.equals((_0_t).dtor_direction(), Direction.create_Income())) ? ((_0_t).dtor_amount()) : (((java.util.Objects.equals((_0_t).dtor_direction(), Direction.create_Expense())) ? ((java.math.BigInteger.ZERO).subtract((_0_t).dtor_amount())) : (java.math.BigInteger.ZERO))))));
    });
  }
  public static java.math.BigInteger CorrectionTotal(dafny.DafnySequence<? extends Tx> txs) {
    return __default.SumBy(txs, __default.Corrected());
  }
  public static boolean Takes(Budget b, Tx t)
  {
    return ((!((t).dtor_skips()).contains((b).dtor_id())) && (!(((b).dtor_accounts()).is_Some()) || ((((b).dtor_accounts()).dtor_value()).contains((t).dtor_source())))) && (((java.util.Objects.equals((b).dtor_rule(), Rule.create_Chosen())) ? (java.util.Objects.equals((t).dtor_post(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, (b).dtor_id()))) : (__default.Accepts((b).dtor_rule(), (t).dtor_category()))));
  }
  public static java.math.BigInteger InBudget(Tx t, Budget post, Date start, Date end, boolean includeLoans)
  {
    if ((__default.Takes(post, t)) && (__default.InRange((t).dtor_date(), start, end))) {
      return __default.Counted(t, Direction.create_Expense(), includeLoans);
    } else {
      return java.math.BigInteger.ZERO;
    }
  }
  public static java.util.function.Function<Tx, java.math.BigInteger> InBudgetOf(Budget post, Date start, Date end, boolean includeLoans)
  {
    return ((dafny.Function4<Budget, Date, Date, Boolean, java.util.function.Function<Tx, java.math.BigInteger>>)(_0_post, _1_start, _2_end, __3_includeLoans0) -> {boolean _3_includeLoans = ((boolean)(java.lang.Object)(__3_includeLoans0));
    return ((java.util.function.Function<Tx, java.math.BigInteger>)(_4_t_boxed0) -> {
      Tx _4_t = ((Tx)(java.lang.Object)(_4_t_boxed0));
      return __default.InBudget(_4_t, _0_post, _1_start, _2_end, _3_includeLoans);
    });}).apply(post, start, end, includeLoans);
  }
  public static java.util.function.Function<Tx, java.math.BigInteger> InGroup(Option<java.math.BigInteger> key, Direction d, boolean includeLoans)
  {
    return ((dafny.Function3<Option<java.math.BigInteger>, Direction, Boolean, java.util.function.Function<Tx, java.math.BigInteger>>)(_0_key, _1_d, __2_includeLoans0) -> {boolean _2_includeLoans = ((boolean)(java.lang.Object)(__2_includeLoans0));
    return ((java.util.function.Function<Tx, java.math.BigInteger>)(_3_t_boxed0) -> {
      Tx _3_t = ((Tx)(java.lang.Object)(_3_t_boxed0));
      return ((java.util.Objects.equals((_3_t).dtor_category(), _0_key)) ? (__default.Counted(_3_t, _1_d, _2_includeLoans)) : (java.math.BigInteger.ZERO));
    });}).apply(key, d, includeLoans);
  }
  public static java.math.BigInteger GroupTotal(dafny.DafnySequence<? extends Tx> txs, Option<java.math.BigInteger> key, Direction d, boolean includeLoans)
  {
    return __default.SumBy(txs, __default.InGroup(key, d, includeLoans));
  }
  public static java.util.function.Function<Tx, java.math.BigInteger> RepaidBy(java.math.BigInteger loan) {
    return ((java.util.function.Function<java.math.BigInteger, java.util.function.Function<Tx, java.math.BigInteger>>)(_0_loan) -> {return ((java.util.function.Function<Tx, java.math.BigInteger>)(_1_t_boxed0) -> {
      Tx _1_t = ((Tx)(java.lang.Object)(_1_t_boxed0));
      return (((java.util.Objects.equals((_1_t).dtor_kind(), Kind.create_Repayment())) && (java.util.Objects.equals((_1_t).dtor_loan(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, _0_loan)))) ? ((_1_t).dtor_amount()) : (java.math.BigInteger.ZERO));
    });}).apply(loan);
  }
  public static java.math.BigInteger Balance(dafny.DafnySequence<? extends Tx> txs, Source s)
  {
    return ((s).dtor_opening()).add(__default.SumBy(txs, __default.EffectOn((s).dtor_id())));
  }
  public static java.math.BigInteger SourcesTotal(dafny.DafnySequence<? extends Source> sources, dafny.DafnySequence<? extends Tx> txs)
  {
    java.math.BigInteger _0___accumulator = java.math.BigInteger.ZERO;
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((sources).length())).signum() == 0) {
        return (java.math.BigInteger.ZERO).add(_0___accumulator);
      } else {
        _0___accumulator = (_0___accumulator).add(__default.Balance(txs, ((Source)(java.lang.Object)((sources).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))));
        dafny.DafnySequence<? extends Source> _in0 = (sources).drop(java.math.BigInteger.ONE);
        dafny.DafnySequence<? extends Tx> _in1 = txs;
        sources = _in0;
        txs = _in1;
        continue TAIL_CALL_START;
      }
    }
  }
  public static java.math.BigInteger IncomeTotal(dafny.DafnySequence<? extends Tx> txs, boolean includeLoans)
  {
    return __default.SumBy(txs, __default.CountedAs(Direction.create_Income(), includeLoans));
  }
  public static java.math.BigInteger SpendingTotal(dafny.DafnySequence<? extends Tx> txs, boolean includeLoans)
  {
    return __default.SumBy(txs, __default.CountedAs(Direction.create_Expense(), includeLoans));
  }
  public static java.math.BigInteger BudgetSpent(dafny.DafnySequence<? extends Tx> txs, Budget post, Date start, Date end, boolean includeLoans)
  {
    return __default.SumBy(txs, __default.InBudgetOf(post, start, end, includeLoans));
  }
  public static java.math.BigInteger Repaid(dafny.DafnySequence<? extends Tx> txs, java.math.BigInteger loan)
  {
    return __default.SumBy(txs, __default.RepaidBy(loan));
  }
  public static java.math.BigInteger Outstanding(dafny.DafnySequence<? extends Tx> txs, Tx loan)
  {
    return ((loan).dtor_amount()).subtract(__default.Repaid(txs, (loan).dtor_id()));
  }
  public static java.math.BigInteger Owed(dafny.DafnySequence<? extends Tx> loans, dafny.DafnySequence<? extends Tx> txs)
  {
    java.math.BigInteger _0___accumulator = java.math.BigInteger.ZERO;
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((loans).length())).signum() == 0) {
        return (java.math.BigInteger.ZERO).add(_0___accumulator);
      } else {
        Tx _1_x = ((Tx)(java.lang.Object)((loans).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))));
        java.math.BigInteger _2_one = ((java.util.Objects.equals((_1_x).dtor_kind(), Kind.create_Lent())) ? (__default.Outstanding(txs, _1_x)) : (((java.util.Objects.equals((_1_x).dtor_kind(), Kind.create_Borrowed())) ? ((java.math.BigInteger.ZERO).subtract(__default.Outstanding(txs, _1_x))) : (java.math.BigInteger.ZERO))));
        _0___accumulator = (_0___accumulator).add(_2_one);
        dafny.DafnySequence<? extends Tx> _in0 = (loans).drop(java.math.BigInteger.ONE);
        dafny.DafnySequence<? extends Tx> _in1 = txs;
        loans = _in0;
        txs = _in1;
        continue TAIL_CALL_START;
      }
    }
  }
  public static java.math.BigInteger NetWorth(Ledger l) {
    return (__default.SourcesTotal((l).dtor_sources(), (l).dtor_txs())).add(__default.Owed((l).dtor_txs(), (l).dtor_txs()));
  }
  public static java.math.BigInteger Openings(dafny.DafnySequence<? extends Source> sources) {
    java.math.BigInteger _0___accumulator = java.math.BigInteger.ZERO;
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((sources).length())).signum() == 0) {
        return (java.math.BigInteger.ZERO).add(_0___accumulator);
      } else {
        _0___accumulator = (_0___accumulator).add((((Source)(java.lang.Object)((sources).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))).dtor_opening());
        dafny.DafnySequence<? extends Source> _in0 = (sources).drop(java.math.BigInteger.ONE);
        sources = _in0;
        continue TAIL_CALL_START;
      }
    }
  }
  public static dafny.DafnySequence<? extends Tx> UpTo(dafny.DafnySequence<? extends Tx> txs, Date after)
  {
    dafny.DafnySequence<? extends Tx> _0___accumulator = dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor());
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((txs).length())).signum() == 0) {
        return dafny.DafnySequence.<Tx>concatenate(_0___accumulator, dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor()));
      } else {
        _0___accumulator = dafny.DafnySequence.<Tx>concatenate(_0___accumulator, ((__default.Before((((Tx)(java.lang.Object)((txs).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))).dtor_date(), after)) ? (dafny.DafnySequence.<Tx> of(Tx._typeDescriptor(), ((Tx)(java.lang.Object)((txs).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO))))))) : (dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor()))));
        dafny.DafnySequence<? extends Tx> _in0 = (txs).drop(java.math.BigInteger.ONE);
        Date _in1 = after;
        txs = _in0;
        after = _in1;
        continue TAIL_CALL_START;
      }
    }
  }
  public static java.math.BigInteger NetWorthAt(Ledger l, Date after)
  {
    dafny.DafnySequence<? extends Tx> _0_txs = __default.UpTo((l).dtor_txs(), after);
    return (((__default.Openings((l).dtor_sources())).add(__default.IncomeTotal(_0_txs, false))).subtract(__default.SpendingTotal(_0_txs, false))).add(__default.CorrectionTotal(_0_txs));
  }
  public static Option<java.math.BigInteger> Find(dafny.DafnySequence<? extends Tx> txs, java.math.BigInteger id)
  {
    if ((java.math.BigInteger.valueOf((txs).length())).signum() == 0) {
      return Option.<java.math.BigInteger>create_None(dafny.TypeDescriptor.BIG_INTEGER);
    } else if (java.util.Objects.equals((((Tx)(java.lang.Object)((txs).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))).dtor_id(), id)) {
      return Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, java.math.BigInteger.ZERO);
    } else {
      Option<java.math.BigInteger> _source0 = __default.Find((txs).drop(java.math.BigInteger.ONE), id);
      if (_source0.is_None()) {
        return Option.<java.math.BigInteger>create_None(dafny.TypeDescriptor.BIG_INTEGER);
      } else {
        java.math.BigInteger _0___mcc_h0 = ((LedgerModel.Option_Some<java.math.BigInteger>)_source0)._value;
        java.math.BigInteger _1_i = _0___mcc_h0;
        return Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, (_1_i).add(java.math.BigInteger.ONE));
      }
    }
  }
  public static boolean HasSource(dafny.DafnySequence<? extends Source> sources, java.math.BigInteger id)
  {
    return ((dafny.Function2<dafny.DafnySequence<? extends Source>, java.math.BigInteger, Boolean>)(_0_sources, _1_id) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf((_0_sources).length())), false, ((_exists_var_0_boxed0) -> {
      java.math.BigInteger _exists_var_0 = ((java.math.BigInteger)(java.lang.Object)(_exists_var_0_boxed0));
      java.math.BigInteger _2_i = (java.math.BigInteger)_exists_var_0;
      return (((_2_i).signum() != -1) && ((_2_i).compareTo(java.math.BigInteger.valueOf((_0_sources).length())) < 0)) && (java.util.Objects.equals((((Source)(java.lang.Object)((_0_sources).select(dafny.Helpers.toInt((_2_i)))))).dtor_id(), _1_id));
    }));}).apply(sources, id);
  }
  public static boolean Shape(Tx t) {
    return ((((((((((((((t).dtor_amount()).signum() == 1) && (__default.ValidDate((t).dtor_date()))) && (((t).dtor_paid()) || (__default.IsBill(t)))) && ((((t).dtor_due()).is_Some()) == (__default.IsBill(t)))) && (!(((t).dtor_due()).is_Some()) || (__default.ValidDate(((t).dtor_due()).dtor_value())))) && ((java.util.Objects.equals((t).dtor_direction(), Direction.create_Transfer())) == (((t).dtor_toSource()).is_Some()))) && (!java.util.Objects.equals((t).dtor_toSource(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, (t).dtor_source())))) && ((java.util.Objects.equals((t).dtor_kind(), Kind.create_Repayment())) == (((t).dtor_loan()).is_Some()))) && (!(java.util.Objects.equals((t).dtor_kind(), Kind.create_Lent())) || (java.util.Objects.equals((t).dtor_direction(), Direction.create_Expense())))) && (!(java.util.Objects.equals((t).dtor_kind(), Kind.create_Borrowed())) || (java.util.Objects.equals((t).dtor_direction(), Direction.create_Income())))) && (!(java.util.Objects.equals((t).dtor_kind(), Kind.create_Repayment())) || (!java.util.Objects.equals((t).dtor_direction(), Direction.create_Transfer())))) && (!(java.util.Objects.equals((t).dtor_kind(), Kind.create_Correction())) || ((!java.util.Objects.equals((t).dtor_direction(), Direction.create_Transfer())) && (((t).dtor_post()).is_None())))) && (!(((t).dtor_post()).is_Some()) || (java.util.Objects.equals((t).dtor_direction(), Direction.create_Expense())));
  }
  public static boolean Refs(dafny.DafnySequence<? extends Source> sources, Tx t)
  {
    return (__default.HasSource(sources, (t).dtor_source())) && (!(((t).dtor_toSource()).is_Some()) || (__default.HasSource(sources, ((t).dtor_toSource()).dtor_value())));
  }
  public static Option<java.math.BigInteger> FindBudget(dafny.DafnySequence<? extends Budget> budgets, java.math.BigInteger id)
  {
    if ((java.math.BigInteger.valueOf((budgets).length())).signum() == 0) {
      return Option.<java.math.BigInteger>create_None(dafny.TypeDescriptor.BIG_INTEGER);
    } else if (java.util.Objects.equals((((Budget)(java.lang.Object)((budgets).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))).dtor_id(), id)) {
      return Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, java.math.BigInteger.ZERO);
    } else {
      Option<java.math.BigInteger> _source0 = __default.FindBudget((budgets).drop(java.math.BigInteger.ONE), id);
      if (_source0.is_None()) {
        return Option.<java.math.BigInteger>create_None(dafny.TypeDescriptor.BIG_INTEGER);
      } else {
        java.math.BigInteger _0___mcc_h0 = ((LedgerModel.Option_Some<java.math.BigInteger>)_source0)._value;
        java.math.BigInteger _1_i = _0___mcc_h0;
        return Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, (_1_i).add(java.math.BigInteger.ONE));
      }
    }
  }
  public static boolean Accepts(Rule rule, Option<java.math.BigInteger> category)
  {
    Rule _source0 = rule;
    if (_source0.is_Every()) {
      return true;
    } else if (_source0.is_Only()) {
      dafny.DafnySequence<? extends java.math.BigInteger> _0___mcc_h0 = ((LedgerModel.Rule_Only)_source0)._ids;
      dafny.DafnySequence<? extends java.math.BigInteger> _1_ids = _0___mcc_h0;
      return ((category).is_Some()) && ((_1_ids).contains((category).dtor_value()));
    } else if (_source0.is_Except()) {
      dafny.DafnySequence<? extends java.math.BigInteger> _2___mcc_h1 = ((LedgerModel.Rule_Except)_source0)._ids;
      dafny.DafnySequence<? extends java.math.BigInteger> _3_ids = _2___mcc_h1;
      return ((category).is_None()) || (!(_3_ids).contains((category).dtor_value()));
    } else {
      return false;
    }
  }
  public static boolean Filed(dafny.DafnySequence<? extends java.math.BigInteger> categories, dafny.DafnySequence<? extends Budget> budgets, Tx t)
  {
    dafny.DafnySequence<? extends Budget> _pat_let_tv0 = budgets;
    return (!(((t).dtor_category()).is_Some()) || ((categories).contains(((t).dtor_category()).dtor_value()))) && (!(((t).dtor_post()).is_Some()) || (((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(__default.FindBudget(budgets, ((t).dtor_post()).dtor_value()), boxed0 -> {
      Option<java.math.BigInteger> _pat_let0_0 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed0));
      return ((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(_pat_let0_0, boxed1 -> {
        Option<java.math.BigInteger> _0_i = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed1));
        return ((_0_i).is_Some()) && (java.util.Objects.equals((((Budget)(java.lang.Object)((_pat_let_tv0).select(dafny.Helpers.toInt(((_0_i).dtor_value())))))).dtor_rule(), Rule.create_Chosen()));
      }
      )));
    }
    )))));
  }
  public static dafny.DafnySequence<? extends java.math.BigInteger> RuleIds(Rule rule) {
    Rule _source0 = rule;
    if (_source0.is_Every()) {
      return dafny.DafnySequence.<java.math.BigInteger> empty(dafny.TypeDescriptor.BIG_INTEGER);
    } else if (_source0.is_Only()) {
      dafny.DafnySequence<? extends java.math.BigInteger> _0___mcc_h0 = ((LedgerModel.Rule_Only)_source0)._ids;
      dafny.DafnySequence<? extends java.math.BigInteger> _1_ids = _0___mcc_h0;
      return _1_ids;
    } else if (_source0.is_Except()) {
      dafny.DafnySequence<? extends java.math.BigInteger> _2___mcc_h1 = ((LedgerModel.Rule_Except)_source0)._ids;
      dafny.DafnySequence<? extends java.math.BigInteger> _3_ids = _2___mcc_h1;
      return _3_ids;
    } else {
      return dafny.DafnySequence.<java.math.BigInteger> empty(dafny.TypeDescriptor.BIG_INTEGER);
    }
  }
  public static boolean BudgetOk(dafny.DafnySequence<? extends java.math.BigInteger> categories, Budget b)
  {
    dafny.DafnySequence<? extends java.math.BigInteger> _pat_let_tv0 = categories;
    return ((((((b).dtor_limit()).signum() == 1) && (__default.ValidDate((b).dtor_start()))) && (!(((b).dtor_end()).is_Some()) || ((__default.ValidDate(((b).dtor_end()).dtor_value())) && (!(__default.Before(((b).dtor_end()).dtor_value(), (b).dtor_start())))))) && (!(java.util.Objects.equals((b).dtor_cycle(), Cycle.create_Once())) || (((b).dtor_end()).is_Some()))) && (((boolean)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends java.math.BigInteger>, Boolean>Let(__default.RuleIds((b).dtor_rule()), boxed2 -> {
      dafny.DafnySequence<? extends java.math.BigInteger> _pat_let1_0 = ((dafny.DafnySequence<? extends java.math.BigInteger>)(java.lang.Object)(boxed2));
      return ((boolean)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends java.math.BigInteger>, Boolean>Let(_pat_let1_0, boxed3 -> {
        dafny.DafnySequence<? extends java.math.BigInteger> _0_ids = ((dafny.DafnySequence<? extends java.math.BigInteger>)(java.lang.Object)(boxed3));
        return ((dafny.Function2<dafny.DafnySequence<? extends java.math.BigInteger>, dafny.DafnySequence<? extends java.math.BigInteger>, Boolean>)(_1_ids, _2_categories) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf((_1_ids).length())), true, ((_forall_var_0_boxed0) -> {
          java.math.BigInteger _forall_var_0 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_0_boxed0));
          java.math.BigInteger _3_i = (java.math.BigInteger)_forall_var_0;
          return !(((_3_i).signum() != -1) && ((_3_i).compareTo(java.math.BigInteger.valueOf((_1_ids).length())) < 0)) || ((_2_categories).contains(((java.math.BigInteger)(java.lang.Object)((_1_ids).select(dafny.Helpers.toInt((_3_i)))))));
        }));}).apply(_0_ids, _pat_let_tv0);
      }
      )));
    }
    ))));
  }
  public static boolean Repays(Tx t, Tx loan)
  {
    return (__default.IsLoan(loan)) && ((java.util.Objects.equals((loan).dtor_kind(), Kind.create_Lent())) == (java.util.Objects.equals((t).dtor_direction(), Direction.create_Income())));
  }
  public static boolean LinkOk(dafny.DafnySequence<? extends Tx> txs, Tx t)
  {
    Tx _pat_let_tv0 = t;
    dafny.DafnySequence<? extends Tx> _pat_let_tv1 = txs;
    return !(((t).dtor_loan()).is_Some()) || (((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(__default.Find(txs, ((t).dtor_loan()).dtor_value()), boxed4 -> {
      Option<java.math.BigInteger> _pat_let2_0 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed4));
      return ((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(_pat_let2_0, boxed5 -> {
        Option<java.math.BigInteger> _0_i = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed5));
        return ((_0_i).is_Some()) && (__default.Repays(_pat_let_tv0, ((Tx)(java.lang.Object)((_pat_let_tv1).select(dafny.Helpers.toInt(((_0_i).dtor_value())))))));
      }
      )));
    }
    ))));
  }
  public static boolean TxOk(Ledger l, Tx t)
  {
    return ((((__default.Shape(t)) && (__default.Refs((l).dtor_sources(), t))) && (__default.Filed((l).dtor_categories(), (l).dtor_budgets(), t))) && (__default.LinkOk((l).dtor_txs(), t))) && (!(__default.IsLoan(t)) || ((__default.Repaid((l).dtor_txs(), (t).dtor_id())).compareTo((t).dtor_amount()) <= 0));
  }
  public static boolean UniqueSources(dafny.DafnySequence<? extends Source> s) {
    return ((java.util.function.Function<dafny.DafnySequence<? extends Source>, Boolean>)(_0_s) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf((_0_s).length())), true, ((_forall_var_0_boxed0) -> {
      java.math.BigInteger _forall_var_0 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_0_boxed0));
      java.math.BigInteger _1_i = (java.math.BigInteger)_forall_var_0;
      return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange((_1_i).add(java.math.BigInteger.ONE), java.math.BigInteger.valueOf((_0_s).length())), true, ((_forall_var_1_boxed0) -> {
        java.math.BigInteger _forall_var_1 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_1_boxed0));
        java.math.BigInteger _2_j = (java.math.BigInteger)_forall_var_1;
        return !((((_1_i).signum() != -1) && ((_1_i).compareTo(_2_j) < 0)) && ((_2_j).compareTo(java.math.BigInteger.valueOf((_0_s).length())) < 0)) || (!java.util.Objects.equals((((Source)(java.lang.Object)((_0_s).select(dafny.Helpers.toInt((_1_i)))))).dtor_id(), (((Source)(java.lang.Object)((_0_s).select(dafny.Helpers.toInt((_2_j)))))).dtor_id()));
      }));
    }));}).apply(s);
  }
  public static boolean UniqueTxs(dafny.DafnySequence<? extends Tx> t) {
    return ((java.util.function.Function<dafny.DafnySequence<? extends Tx>, Boolean>)(_0_t) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf((_0_t).length())), true, ((_forall_var_0_boxed0) -> {
      java.math.BigInteger _forall_var_0 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_0_boxed0));
      java.math.BigInteger _1_i = (java.math.BigInteger)_forall_var_0;
      return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange((_1_i).add(java.math.BigInteger.ONE), java.math.BigInteger.valueOf((_0_t).length())), true, ((_forall_var_1_boxed0) -> {
        java.math.BigInteger _forall_var_1 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_1_boxed0));
        java.math.BigInteger _2_j = (java.math.BigInteger)_forall_var_1;
        return !((((_1_i).signum() != -1) && ((_1_i).compareTo(_2_j) < 0)) && ((_2_j).compareTo(java.math.BigInteger.valueOf((_0_t).length())) < 0)) || (!java.util.Objects.equals((((Tx)(java.lang.Object)((_0_t).select(dafny.Helpers.toInt((_1_i)))))).dtor_id(), (((Tx)(java.lang.Object)((_0_t).select(dafny.Helpers.toInt((_2_j)))))).dtor_id()));
      }));
    }));}).apply(t);
  }
  public static boolean UniqueIds(dafny.DafnySequence<? extends java.math.BigInteger> s) {
    return ((java.util.function.Function<dafny.DafnySequence<? extends java.math.BigInteger>, Boolean>)(_0_s) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf((_0_s).length())), true, ((_forall_var_0_boxed0) -> {
      java.math.BigInteger _forall_var_0 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_0_boxed0));
      java.math.BigInteger _1_i = (java.math.BigInteger)_forall_var_0;
      return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange((_1_i).add(java.math.BigInteger.ONE), java.math.BigInteger.valueOf((_0_s).length())), true, ((_forall_var_1_boxed0) -> {
        java.math.BigInteger _forall_var_1 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_1_boxed0));
        java.math.BigInteger _2_j = (java.math.BigInteger)_forall_var_1;
        return !((((_1_i).signum() != -1) && ((_1_i).compareTo(_2_j) < 0)) && ((_2_j).compareTo(java.math.BigInteger.valueOf((_0_s).length())) < 0)) || (!java.util.Objects.equals(((java.math.BigInteger)(java.lang.Object)((_0_s).select(dafny.Helpers.toInt((_1_i))))), ((java.math.BigInteger)(java.lang.Object)((_0_s).select(dafny.Helpers.toInt((_2_j)))))));
      }));
    }));}).apply(s);
  }
  public static boolean UniqueBudgets(dafny.DafnySequence<? extends Budget> b) {
    return ((java.util.function.Function<dafny.DafnySequence<? extends Budget>, Boolean>)(_0_b) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf((_0_b).length())), true, ((_forall_var_0_boxed0) -> {
      java.math.BigInteger _forall_var_0 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_0_boxed0));
      java.math.BigInteger _1_i = (java.math.BigInteger)_forall_var_0;
      return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange((_1_i).add(java.math.BigInteger.ONE), java.math.BigInteger.valueOf((_0_b).length())), true, ((_forall_var_1_boxed0) -> {
        java.math.BigInteger _forall_var_1 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_1_boxed0));
        java.math.BigInteger _2_j = (java.math.BigInteger)_forall_var_1;
        return !((((_1_i).signum() != -1) && ((_1_i).compareTo(_2_j) < 0)) && ((_2_j).compareTo(java.math.BigInteger.valueOf((_0_b).length())) < 0)) || (!java.util.Objects.equals((((Budget)(java.lang.Object)((_0_b).select(dafny.Helpers.toInt((_1_i)))))).dtor_id(), (((Budget)(java.lang.Object)((_0_b).select(dafny.Helpers.toInt((_2_j)))))).dtor_id()));
      }));
    }));}).apply(b);
  }
  public static boolean Valid(Ledger l) {
    return (((((__default.UniqueSources((l).dtor_sources())) && (__default.UniqueIds((l).dtor_categories()))) && (__default.UniqueBudgets((l).dtor_budgets()))) && (__default.UniqueTxs((l).dtor_txs()))) && (((java.util.function.Function<Ledger, Boolean>)(_0_l) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf(((_0_l).dtor_budgets()).length())), true, ((_forall_var_0_boxed0) -> {
      java.math.BigInteger _forall_var_0 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_0_boxed0));
      java.math.BigInteger _1_i = (java.math.BigInteger)_forall_var_0;
      return !(((_1_i).signum() != -1) && ((_1_i).compareTo(java.math.BigInteger.valueOf(((_0_l).dtor_budgets()).length())) < 0)) || (__default.BudgetOk((_0_l).dtor_categories(), ((Budget)(java.lang.Object)(((_0_l).dtor_budgets()).select(dafny.Helpers.toInt((_1_i)))))));
    }));}).apply(l))) && (((java.util.function.Function<Ledger, Boolean>)(_2_l) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf(((_2_l).dtor_txs()).length())), true, ((_forall_var_1_boxed0) -> {
      java.math.BigInteger _forall_var_1 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_1_boxed0));
      java.math.BigInteger _3_i = (java.math.BigInteger)_forall_var_1;
      return !(((_3_i).signum() != -1) && ((_3_i).compareTo(java.math.BigInteger.valueOf(((_2_l).dtor_txs()).length())) < 0)) || (__default.TxOk(_2_l, ((Tx)(java.lang.Object)(((_2_l).dtor_txs()).select(dafny.Helpers.toInt((_3_i)))))));
    }));}).apply(l));
  }
  public static Option<Ledger> AddSource(Ledger l, Source s)
  {
    Ledger _pat_let_tv0 = l;
    Source _pat_let_tv1 = s;
    if (__default.HasSource((l).dtor_sources(), (s).dtor_id())) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed6 -> {
  Ledger _pat_let3_0 = ((Ledger)(java.lang.Object)(boxed6));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let3_0, boxed7 -> {
    Ledger _0_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed7));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Source>, Ledger>Let(dafny.DafnySequence.<Source>concatenate((_pat_let_tv0).dtor_sources(), dafny.DafnySequence.<Source> of(Source._typeDescriptor(), _pat_let_tv1)), boxed8 -> {
      dafny.DafnySequence<? extends Source> _pat_let4_0 = ((dafny.DafnySequence<? extends Source>)(java.lang.Object)(boxed8));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Source>, Ledger>Let(_pat_let4_0, boxed9 -> {
        dafny.DafnySequence<? extends Source> _1_dt__update_hsources_h0 = ((dafny.DafnySequence<? extends Source>)(java.lang.Object)(boxed9));
        return Ledger.create(_1_dt__update_hsources_h0, (_0_dt__update__tmp_h0).dtor_categories(), (_0_dt__update__tmp_h0).dtor_budgets(), (_0_dt__update__tmp_h0).dtor_txs());
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static boolean Uses(Tx t, java.math.BigInteger s)
  {
    return (java.util.Objects.equals((t).dtor_source(), s)) || (java.util.Objects.equals((t).dtor_toSource(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, s)));
  }
  public static Option<Ledger> DeleteSource(Ledger l, java.math.BigInteger id)
  {
    Ledger _pat_let_tv0 = l;
    java.math.BigInteger _pat_let_tv1 = id;
    if ((!(__default.HasSource((l).dtor_sources(), id))) || (((dafny.Function2<Ledger, java.math.BigInteger, Boolean>)(_0_l, _1_id) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf(((_0_l).dtor_txs()).length())), false, ((_exists_var_0_boxed0) -> {
      java.math.BigInteger _exists_var_0 = ((java.math.BigInteger)(java.lang.Object)(_exists_var_0_boxed0));
      java.math.BigInteger _2_i = (java.math.BigInteger)_exists_var_0;
      return (((_2_i).signum() != -1) && ((_2_i).compareTo(java.math.BigInteger.valueOf(((_0_l).dtor_txs()).length())) < 0)) && (__default.Uses(((Tx)(java.lang.Object)(((_0_l).dtor_txs()).select(dafny.Helpers.toInt((_2_i))))), _1_id));
    }));}).apply(l, id))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed10 -> {
  Ledger _pat_let5_0 = ((Ledger)(java.lang.Object)(boxed10));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let5_0, boxed11 -> {
    Ledger _3_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed11));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Source>, Ledger>Let(__default.WithoutSource((_pat_let_tv0).dtor_sources(), _pat_let_tv1), boxed12 -> {
      dafny.DafnySequence<? extends Source> _pat_let6_0 = ((dafny.DafnySequence<? extends Source>)(java.lang.Object)(boxed12));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Source>, Ledger>Let(_pat_let6_0, boxed13 -> {
        dafny.DafnySequence<? extends Source> _4_dt__update_hsources_h0 = ((dafny.DafnySequence<? extends Source>)(java.lang.Object)(boxed13));
        return Ledger.create(_4_dt__update_hsources_h0, (_3_dt__update__tmp_h0).dtor_categories(), (_3_dt__update__tmp_h0).dtor_budgets(), (_3_dt__update__tmp_h0).dtor_txs());
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static dafny.DafnySequence<? extends Source> WithoutSource(dafny.DafnySequence<? extends Source> s, java.math.BigInteger id)
  {
    dafny.DafnySequence<? extends Source> _0___accumulator = dafny.DafnySequence.<Source> empty(Source._typeDescriptor());
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((s).length())).signum() == 0) {
        return dafny.DafnySequence.<Source>concatenate(_0___accumulator, dafny.DafnySequence.<Source> empty(Source._typeDescriptor()));
      } else if (java.util.Objects.equals((((Source)(java.lang.Object)((s).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))).dtor_id(), id)) {
        return dafny.DafnySequence.<Source>concatenate(_0___accumulator, (s).drop(java.math.BigInteger.ONE));
      } else {
        _0___accumulator = dafny.DafnySequence.<Source>concatenate(_0___accumulator, dafny.DafnySequence.<Source> of(Source._typeDescriptor(), ((Source)(java.lang.Object)((s).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))));
        dafny.DafnySequence<? extends Source> _in0 = (s).drop(java.math.BigInteger.ONE);
        java.math.BigInteger _in1 = id;
        s = _in0;
        id = _in1;
        continue TAIL_CALL_START;
      }
    }
  }
  public static Option<Ledger> UpdateSource(Ledger l, Source s)
  {
    Ledger _pat_let_tv0 = l;
    Source _pat_let_tv1 = s;
    if (!(__default.HasSource((l).dtor_sources(), (s).dtor_id()))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed14 -> {
  Ledger _pat_let7_0 = ((Ledger)(java.lang.Object)(boxed14));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let7_0, boxed15 -> {
    Ledger _0_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed15));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Source>, Ledger>Let(__default.Reopened((_pat_let_tv0).dtor_sources(), _pat_let_tv1), boxed16 -> {
      dafny.DafnySequence<? extends Source> _pat_let8_0 = ((dafny.DafnySequence<? extends Source>)(java.lang.Object)(boxed16));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Source>, Ledger>Let(_pat_let8_0, boxed17 -> {
        dafny.DafnySequence<? extends Source> _1_dt__update_hsources_h0 = ((dafny.DafnySequence<? extends Source>)(java.lang.Object)(boxed17));
        return Ledger.create(_1_dt__update_hsources_h0, (_0_dt__update__tmp_h0).dtor_categories(), (_0_dt__update__tmp_h0).dtor_budgets(), (_0_dt__update__tmp_h0).dtor_txs());
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static dafny.DafnySequence<? extends Source> Reopened(dafny.DafnySequence<? extends Source> all, Source s)
  {
    dafny.DafnySequence<? extends Source> _0___accumulator = dafny.DafnySequence.<Source> empty(Source._typeDescriptor());
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((all).length())).signum() == 0) {
        return dafny.DafnySequence.<Source>concatenate(_0___accumulator, dafny.DafnySequence.<Source> empty(Source._typeDescriptor()));
      } else {
        _0___accumulator = dafny.DafnySequence.<Source>concatenate(_0___accumulator, dafny.DafnySequence.<Source> of(Source._typeDescriptor(), ((java.util.Objects.equals((((Source)(java.lang.Object)((all).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))).dtor_id(), (s).dtor_id())) ? (s) : (((Source)(java.lang.Object)((all).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))))));
        dafny.DafnySequence<? extends Source> _in0 = (all).drop(java.math.BigInteger.ONE);
        Source _in1 = s;
        all = _in0;
        s = _in1;
        continue TAIL_CALL_START;
      }
    }
  }
  public static Option<Ledger> AddCategory(Ledger l, java.math.BigInteger id)
  {
    Ledger _pat_let_tv0 = l;
    java.math.BigInteger _pat_let_tv1 = id;
    if (((l).dtor_categories()).contains(id)) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed18 -> {
  Ledger _pat_let9_0 = ((Ledger)(java.lang.Object)(boxed18));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let9_0, boxed19 -> {
    Ledger _0_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed19));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends java.math.BigInteger>, Ledger>Let(dafny.DafnySequence.<java.math.BigInteger>concatenate((_pat_let_tv0).dtor_categories(), dafny.DafnySequence.<java.math.BigInteger> of(dafny.TypeDescriptor.BIG_INTEGER, _pat_let_tv1)), boxed20 -> {
      dafny.DafnySequence<? extends java.math.BigInteger> _pat_let10_0 = ((dafny.DafnySequence<? extends java.math.BigInteger>)(java.lang.Object)(boxed20));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends java.math.BigInteger>, Ledger>Let(_pat_let10_0, boxed21 -> {
        dafny.DafnySequence<? extends java.math.BigInteger> _1_dt__update_hcategories_h0 = ((dafny.DafnySequence<? extends java.math.BigInteger>)(java.lang.Object)(boxed21));
        return Ledger.create((_0_dt__update__tmp_h0).dtor_sources(), _1_dt__update_hcategories_h0, (_0_dt__update__tmp_h0).dtor_budgets(), (_0_dt__update__tmp_h0).dtor_txs());
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static dafny.DafnySequence<? extends java.math.BigInteger> WithoutId(dafny.DafnySequence<? extends java.math.BigInteger> s, java.math.BigInteger id)
  {
    dafny.DafnySequence<? extends java.math.BigInteger> _0___accumulator = dafny.DafnySequence.<java.math.BigInteger> empty(dafny.TypeDescriptor.BIG_INTEGER);
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((s).length())).signum() == 0) {
        return dafny.DafnySequence.<java.math.BigInteger>concatenate(_0___accumulator, dafny.DafnySequence.<java.math.BigInteger> empty(dafny.TypeDescriptor.BIG_INTEGER));
      } else {
        _0___accumulator = dafny.DafnySequence.<java.math.BigInteger>concatenate(_0___accumulator, ((java.util.Objects.equals(((java.math.BigInteger)(java.lang.Object)((s).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO))))), id)) ? (dafny.DafnySequence.<java.math.BigInteger> empty(dafny.TypeDescriptor.BIG_INTEGER)) : (dafny.DafnySequence.<java.math.BigInteger> of(dafny.TypeDescriptor.BIG_INTEGER, ((java.math.BigInteger)(java.lang.Object)((s).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))))));
        dafny.DafnySequence<? extends java.math.BigInteger> _in0 = (s).drop(java.math.BigInteger.ONE);
        java.math.BigInteger _in1 = id;
        s = _in0;
        id = _in1;
        continue TAIL_CALL_START;
      }
    }
  }
  public static Option<Ledger> DeleteCategory(Ledger l, java.math.BigInteger id)
  {
    Ledger _pat_let_tv0 = l;
    java.math.BigInteger _pat_let_tv1 = id;
    if (((!((l).dtor_categories()).contains(id)) || (((dafny.Function2<Ledger, java.math.BigInteger, Boolean>)(_0_l, _1_id) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf(((_0_l).dtor_txs()).length())), false, ((_exists_var_0_boxed0) -> {
      java.math.BigInteger _exists_var_0 = ((java.math.BigInteger)(java.lang.Object)(_exists_var_0_boxed0));
      java.math.BigInteger _2_i = (java.math.BigInteger)_exists_var_0;
      return (((_2_i).signum() != -1) && ((_2_i).compareTo(java.math.BigInteger.valueOf(((_0_l).dtor_txs()).length())) < 0)) && (java.util.Objects.equals((((Tx)(java.lang.Object)(((_0_l).dtor_txs()).select(dafny.Helpers.toInt((_2_i)))))).dtor_category(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, _1_id)));
    }));}).apply(l, id))) || (((dafny.Function2<Ledger, java.math.BigInteger, Boolean>)(_3_l, _4_id) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf(((_3_l).dtor_budgets()).length())), false, ((_exists_var_1_boxed0) -> {
      java.math.BigInteger _exists_var_1 = ((java.math.BigInteger)(java.lang.Object)(_exists_var_1_boxed0));
      java.math.BigInteger _5_i = (java.math.BigInteger)_exists_var_1;
      return (((_5_i).signum() != -1) && ((_5_i).compareTo(java.math.BigInteger.valueOf(((_3_l).dtor_budgets()).length())) < 0)) && ((__default.RuleIds((((Budget)(java.lang.Object)(((_3_l).dtor_budgets()).select(dafny.Helpers.toInt((_5_i)))))).dtor_rule())).contains(_4_id));
    }));}).apply(l, id))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed22 -> {
  Ledger _pat_let11_0 = ((Ledger)(java.lang.Object)(boxed22));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let11_0, boxed23 -> {
    Ledger _6_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed23));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends java.math.BigInteger>, Ledger>Let(__default.WithoutId((_pat_let_tv0).dtor_categories(), _pat_let_tv1), boxed24 -> {
      dafny.DafnySequence<? extends java.math.BigInteger> _pat_let12_0 = ((dafny.DafnySequence<? extends java.math.BigInteger>)(java.lang.Object)(boxed24));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends java.math.BigInteger>, Ledger>Let(_pat_let12_0, boxed25 -> {
        dafny.DafnySequence<? extends java.math.BigInteger> _7_dt__update_hcategories_h0 = ((dafny.DafnySequence<? extends java.math.BigInteger>)(java.lang.Object)(boxed25));
        return Ledger.create((_6_dt__update__tmp_h0).dtor_sources(), _7_dt__update_hcategories_h0, (_6_dt__update__tmp_h0).dtor_budgets(), (_6_dt__update__tmp_h0).dtor_txs());
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static Option<Ledger> AddBudget(Ledger l, Budget b)
  {
    Ledger _pat_let_tv0 = l;
    Budget _pat_let_tv1 = b;
    if (((__default.FindBudget((l).dtor_budgets(), (b).dtor_id())).is_Some()) || (!(__default.BudgetOk((l).dtor_categories(), b)))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed26 -> {
  Ledger _pat_let13_0 = ((Ledger)(java.lang.Object)(boxed26));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let13_0, boxed27 -> {
    Ledger _0_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed27));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Budget>, Ledger>Let(dafny.DafnySequence.<Budget>concatenate((_pat_let_tv0).dtor_budgets(), dafny.DafnySequence.<Budget> of(Budget._typeDescriptor(), _pat_let_tv1)), boxed28 -> {
      dafny.DafnySequence<? extends Budget> _pat_let14_0 = ((dafny.DafnySequence<? extends Budget>)(java.lang.Object)(boxed28));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Budget>, Ledger>Let(_pat_let14_0, boxed29 -> {
        dafny.DafnySequence<? extends Budget> _1_dt__update_hbudgets_h0 = ((dafny.DafnySequence<? extends Budget>)(java.lang.Object)(boxed29));
        return Ledger.create((_0_dt__update__tmp_h0).dtor_sources(), (_0_dt__update__tmp_h0).dtor_categories(), _1_dt__update_hbudgets_h0, (_0_dt__update__tmp_h0).dtor_txs());
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static Option<Ledger> UpdateBudget(Ledger l, Budget b)
  {
    Ledger _pat_let_tv0 = l;
    Budget _pat_let_tv1 = b;
    Option<java.math.BigInteger> _0_i = __default.FindBudget((l).dtor_budgets(), (b).dtor_id());
    if ((((_0_i).is_None()) || (!(__default.BudgetOk((l).dtor_categories(), b)))) || (((dafny.Function2<Ledger, Budget, Boolean>)(_1_l, _2_b) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf(((_1_l).dtor_txs()).length())), false, ((_exists_var_0_boxed0) -> {
      java.math.BigInteger _exists_var_0 = ((java.math.BigInteger)(java.lang.Object)(_exists_var_0_boxed0));
      java.math.BigInteger _3_j = (java.math.BigInteger)_exists_var_0;
      return ((((_3_j).signum() != -1) && ((_3_j).compareTo(java.math.BigInteger.valueOf(((_1_l).dtor_txs()).length())) < 0)) && (java.util.Objects.equals((((Tx)(java.lang.Object)(((_1_l).dtor_txs()).select(dafny.Helpers.toInt((_3_j)))))).dtor_post(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, (_2_b).dtor_id())))) && (!java.util.Objects.equals((_2_b).dtor_rule(), Rule.create_Chosen()));
    }));}).apply(l, b))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed30 -> {
  Ledger _pat_let15_0 = ((Ledger)(java.lang.Object)(boxed30));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let15_0, boxed31 -> {
    Ledger _4_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed31));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Budget>, Ledger>Let(dafny.DafnySequence.<Budget>update((_pat_let_tv0).dtor_budgets(), dafny.Helpers.toInt(((_0_i).dtor_value())), _pat_let_tv1), boxed32 -> {
      dafny.DafnySequence<? extends Budget> _pat_let16_0 = ((dafny.DafnySequence<? extends Budget>)(java.lang.Object)(boxed32));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Budget>, Ledger>Let(_pat_let16_0, boxed33 -> {
        dafny.DafnySequence<? extends Budget> _5_dt__update_hbudgets_h0 = ((dafny.DafnySequence<? extends Budget>)(java.lang.Object)(boxed33));
        return Ledger.create((_4_dt__update__tmp_h0).dtor_sources(), (_4_dt__update__tmp_h0).dtor_categories(), _5_dt__update_hbudgets_h0, (_4_dt__update__tmp_h0).dtor_txs());
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static Option<Ledger> DeleteBudget(Ledger l, java.math.BigInteger id)
  {
    Ledger _pat_let_tv0 = l;
    Ledger _pat_let_tv1 = l;
    Option<java.math.BigInteger> _0_i = __default.FindBudget((l).dtor_budgets(), id);
    if (((_0_i).is_None()) || (((dafny.Function2<Ledger, java.math.BigInteger, Boolean>)(_1_l, _2_id) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf(((_1_l).dtor_txs()).length())), false, ((_exists_var_0_boxed0) -> {
      java.math.BigInteger _exists_var_0 = ((java.math.BigInteger)(java.lang.Object)(_exists_var_0_boxed0));
      java.math.BigInteger _3_j = (java.math.BigInteger)_exists_var_0;
      return (((_3_j).signum() != -1) && ((_3_j).compareTo(java.math.BigInteger.valueOf(((_1_l).dtor_txs()).length())) < 0)) && (java.util.Objects.equals((((Tx)(java.lang.Object)(((_1_l).dtor_txs()).select(dafny.Helpers.toInt((_3_j)))))).dtor_post(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, _2_id)));
    }));}).apply(l, id))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed34 -> {
  Ledger _pat_let17_0 = ((Ledger)(java.lang.Object)(boxed34));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let17_0, boxed35 -> {
    Ledger _4_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed35));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Budget>, Ledger>Let(dafny.DafnySequence.<Budget>concatenate(((_pat_let_tv0).dtor_budgets()).take((_0_i).dtor_value()), ((_pat_let_tv1).dtor_budgets()).drop(((_0_i).dtor_value()).add(java.math.BigInteger.ONE))), boxed36 -> {
      dafny.DafnySequence<? extends Budget> _pat_let18_0 = ((dafny.DafnySequence<? extends Budget>)(java.lang.Object)(boxed36));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Budget>, Ledger>Let(_pat_let18_0, boxed37 -> {
        dafny.DafnySequence<? extends Budget> _5_dt__update_hbudgets_h0 = ((dafny.DafnySequence<? extends Budget>)(java.lang.Object)(boxed37));
        return Ledger.create((_4_dt__update__tmp_h0).dtor_sources(), (_4_dt__update__tmp_h0).dtor_categories(), _5_dt__update_hbudgets_h0, (_4_dt__update__tmp_h0).dtor_txs());
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static boolean RepaymentFits(dafny.DafnySequence<? extends Tx> txs, Tx t, java.math.BigInteger already)
  {
    Tx _pat_let_tv0 = t;
    dafny.DafnySequence<? extends Tx> _pat_let_tv1 = txs;
    dafny.DafnySequence<? extends Tx> _pat_let_tv2 = txs;
    Tx _pat_let_tv3 = t;
    java.math.BigInteger _pat_let_tv4 = already;
    Tx _pat_let_tv5 = t;
    dafny.DafnySequence<? extends Tx> _pat_let_tv6 = txs;
    return !(((t).dtor_loan()).is_Some()) || (((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(__default.Find(txs, ((t).dtor_loan()).dtor_value()), boxed38 -> {
      Option<java.math.BigInteger> _pat_let19_0 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed38));
      return ((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(_pat_let19_0, boxed39 -> {
        Option<java.math.BigInteger> _0_i = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed39));
        return (((_0_i).is_Some()) && (__default.Repays(_pat_let_tv0, ((Tx)(java.lang.Object)((_pat_let_tv1).select(dafny.Helpers.toInt(((_0_i).dtor_value())))))))) && ((((__default.Repaid(_pat_let_tv2, ((_pat_let_tv3).dtor_loan()).dtor_value())).subtract(_pat_let_tv4)).add((_pat_let_tv5).dtor_amount())).compareTo((((Tx)(java.lang.Object)((_pat_let_tv6).select(dafny.Helpers.toInt(((_0_i).dtor_value())))))).dtor_amount()) <= 0);
      }
      )));
    }
    ))));
  }
  public static Option<Ledger> AddTx(Ledger l, Tx t)
  {
    Ledger _pat_let_tv0 = l;
    Tx _pat_let_tv1 = t;
    if ((((((__default.Find((l).dtor_txs(), (t).dtor_id())).is_Some()) || (!(__default.Shape(t)))) || (!(__default.Refs((l).dtor_sources(), t)))) || (!(__default.Filed((l).dtor_categories(), (l).dtor_budgets(), t)))) || (!(__default.RepaymentFits((l).dtor_txs(), t, java.math.BigInteger.ZERO)))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed40 -> {
  Ledger _pat_let20_0 = ((Ledger)(java.lang.Object)(boxed40));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let20_0, boxed41 -> {
    Ledger _0_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed41));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Tx>, Ledger>Let(dafny.DafnySequence.<Tx>concatenate((_pat_let_tv0).dtor_txs(), dafny.DafnySequence.<Tx> of(Tx._typeDescriptor(), _pat_let_tv1)), boxed42 -> {
      dafny.DafnySequence<? extends Tx> _pat_let21_0 = ((dafny.DafnySequence<? extends Tx>)(java.lang.Object)(boxed42));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Tx>, Ledger>Let(_pat_let21_0, boxed43 -> {
        dafny.DafnySequence<? extends Tx> _1_dt__update_htxs_h0 = ((dafny.DafnySequence<? extends Tx>)(java.lang.Object)(boxed43));
        return Ledger.create((_0_dt__update__tmp_h0).dtor_sources(), (_0_dt__update__tmp_h0).dtor_categories(), (_0_dt__update__tmp_h0).dtor_budgets(), _1_dt__update_htxs_h0);
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static boolean HasRepayments(dafny.DafnySequence<? extends Tx> txs, java.math.BigInteger loan)
  {
    return ((dafny.Function2<dafny.DafnySequence<? extends Tx>, java.math.BigInteger, Boolean>)(_0_txs, _1_loan) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf((_0_txs).length())), false, ((_exists_var_0_boxed0) -> {
      java.math.BigInteger _exists_var_0 = ((java.math.BigInteger)(java.lang.Object)(_exists_var_0_boxed0));
      java.math.BigInteger _2_i = (java.math.BigInteger)_exists_var_0;
      return (((_2_i).signum() != -1) && ((_2_i).compareTo(java.math.BigInteger.valueOf((_0_txs).length())) < 0)) && (java.util.Objects.equals((((Tx)(java.lang.Object)((_0_txs).select(dafny.Helpers.toInt((_2_i)))))).dtor_loan(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, _1_loan)));
    }));}).apply(txs, loan);
  }
  public static Option<Ledger> UpdateTx(Ledger l, Tx t)
  {
    Ledger _pat_let_tv0 = l;
    Tx _pat_let_tv1 = t;
    Option<java.math.BigInteger> _0_i = __default.Find((l).dtor_txs(), (t).dtor_id());
    if ((((((_0_i).is_None()) || (!(__default.Shape(t)))) || (!(__default.Refs((l).dtor_sources(), t)))) || (!(__default.Filed((l).dtor_categories(), (l).dtor_budgets(), t)))) || (java.util.Objects.equals((t).dtor_loan(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, (t).dtor_id())))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      Tx _1_prev = ((Tx)(java.lang.Object)(((l).dtor_txs()).select(dafny.Helpers.toInt(((_0_i).dtor_value())))));
      if ((__default.HasRepayments((l).dtor_txs(), (t).dtor_id())) && ((!java.util.Objects.equals((t).dtor_kind(), (_1_prev).dtor_kind())) || ((__default.Repaid((l).dtor_txs(), (t).dtor_id())).compareTo((t).dtor_amount()) > 0))) {
        return Option.<Ledger>create_None(Ledger._typeDescriptor());
      } else if (!(__default.RepaymentFits((l).dtor_txs(), t, ((java.util.Objects.equals((_1_prev).dtor_loan(), (t).dtor_loan())) ? ((_1_prev).dtor_amount()) : (java.math.BigInteger.ZERO))))) {
        return Option.<Ledger>create_None(Ledger._typeDescriptor());
      } else {
        return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed44 -> {
  Ledger _pat_let22_0 = ((Ledger)(java.lang.Object)(boxed44));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let22_0, boxed45 -> {
    Ledger _2_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed45));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Tx>, Ledger>Let(dafny.DafnySequence.<Tx>update((_pat_let_tv0).dtor_txs(), dafny.Helpers.toInt(((_0_i).dtor_value())), _pat_let_tv1), boxed46 -> {
      dafny.DafnySequence<? extends Tx> _pat_let23_0 = ((dafny.DafnySequence<? extends Tx>)(java.lang.Object)(boxed46));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Tx>, Ledger>Let(_pat_let23_0, boxed47 -> {
        dafny.DafnySequence<? extends Tx> _3_dt__update_htxs_h0 = ((dafny.DafnySequence<? extends Tx>)(java.lang.Object)(boxed47));
        return Ledger.create((_2_dt__update__tmp_h0).dtor_sources(), (_2_dt__update__tmp_h0).dtor_categories(), (_2_dt__update__tmp_h0).dtor_budgets(), _3_dt__update_htxs_h0);
      }
      )));
    }
    )));
  }
  )));
}
))));
      }
    }
  }
  public static Option<Ledger> DeleteTx(Ledger l, java.math.BigInteger id)
  {
    Ledger _pat_let_tv0 = l;
    Ledger _pat_let_tv1 = l;
    Option<java.math.BigInteger> _0_i = __default.Find((l).dtor_txs(), id);
    if (((_0_i).is_None()) || (__default.HasRepayments((l).dtor_txs(), id))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(l, boxed48 -> {
  Ledger _pat_let24_0 = ((Ledger)(java.lang.Object)(boxed48));
  return ((Ledger)(java.lang.Object)(dafny.Helpers.<Ledger, Ledger>Let(_pat_let24_0, boxed49 -> {
    Ledger _1_dt__update__tmp_h0 = ((Ledger)(java.lang.Object)(boxed49));
    return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Tx>, Ledger>Let(dafny.DafnySequence.<Tx>concatenate(((_pat_let_tv0).dtor_txs()).take((_0_i).dtor_value()), ((_pat_let_tv1).dtor_txs()).drop(((_0_i).dtor_value()).add(java.math.BigInteger.ONE))), boxed50 -> {
      dafny.DafnySequence<? extends Tx> _pat_let25_0 = ((dafny.DafnySequence<? extends Tx>)(java.lang.Object)(boxed50));
      return ((Ledger)(java.lang.Object)(dafny.Helpers.<dafny.DafnySequence<? extends Tx>, Ledger>Let(_pat_let25_0, boxed51 -> {
        dafny.DafnySequence<? extends Tx> _2_dt__update_htxs_h0 = ((dafny.DafnySequence<? extends Tx>)(java.lang.Object)(boxed51));
        return Ledger.create((_1_dt__update__tmp_h0).dtor_sources(), (_1_dt__update__tmp_h0).dtor_categories(), (_1_dt__update__tmp_h0).dtor_budgets(), _2_dt__update_htxs_h0);
      }
      )));
    }
    )));
  }
  )));
}
))));
    }
  }
  public static java.math.BigInteger Currency(Priced m, java.math.BigInteger source)
  {
    if (((m).dtor_of()).<java.math.BigInteger>contains(source)) {
      return ((java.math.BigInteger)(java.lang.Object)(((m).dtor_of()).get(source)));
    } else {
      return java.math.BigInteger.ZERO;
    }
  }
  public static boolean Crosses(Priced m, Tx t)
  {
    return (((t).dtor_toSource()).is_Some()) && (!java.util.Objects.equals(__default.Currency(m, (t).dtor_source()), __default.Currency(m, ((t).dtor_toSource()).dtor_value())));
  }
  public static boolean CurrencyOk(Priced m, Tx t)
  {
    Priced _pat_let_tv0 = m;
    Priced _pat_let_tv1 = m;
    Priced _pat_let_tv2 = m;
    Tx _pat_let_tv3 = t;
    return (((((m).dtor_arrived()).<java.math.BigInteger>contains((t).dtor_id())) == (__default.Crosses(m, t))) && (!(((m).dtor_arrived()).<java.math.BigInteger>contains((t).dtor_id())) || ((((java.math.BigInteger)(java.lang.Object)(((m).dtor_arrived()).get((t).dtor_id())))).signum() == 1))) && (!(((t).dtor_loan()).is_Some()) || (((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(__default.Find(((m).dtor_l()).dtor_txs(), ((t).dtor_loan()).dtor_value()), boxed52 -> {
      Option<java.math.BigInteger> _pat_let26_0 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed52));
      return ((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(_pat_let26_0, boxed53 -> {
        Option<java.math.BigInteger> _0_i = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed53));
        return ((_0_i).is_Some()) && (java.util.Objects.equals(__default.Currency(_pat_let_tv0, (((Tx)(java.lang.Object)((((_pat_let_tv1).dtor_l()).dtor_txs()).select(dafny.Helpers.toInt(((_0_i).dtor_value())))))).dtor_source()), __default.Currency(_pat_let_tv2, (_pat_let_tv3).dtor_source())));
      }
      )));
    }
    )))));
  }
  public static boolean PricedValid(Priced m) {
    return (__default.Valid((m).dtor_l())) && (((java.util.function.Function<Priced, Boolean>)(_0_m) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf((((_0_m).dtor_l()).dtor_txs()).length())), true, ((_forall_var_0_boxed0) -> {
      java.math.BigInteger _forall_var_0 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_0_boxed0));
      java.math.BigInteger _1_i = (java.math.BigInteger)_forall_var_0;
      return !(((_1_i).signum() != -1) && ((_1_i).compareTo(java.math.BigInteger.valueOf((((_0_m).dtor_l()).dtor_txs()).length())) < 0)) || (__default.CurrencyOk(_0_m, ((Tx)(java.lang.Object)((((_0_m).dtor_l()).dtor_txs()).select(dafny.Helpers.toInt((_1_i)))))));
    }));}).apply(m));
  }
  public static dafny.DafnySequence<? extends Tx> Seen(Priced m, java.math.BigInteger c, Tx t)
  {
    Tx _pat_let_tv0 = t;
    Priced _pat_let_tv1 = m;
    Tx _pat_let_tv2 = t;
    if (!(__default.Crosses(m, t))) {
      if (java.util.Objects.equals(__default.Currency(m, (t).dtor_source()), c)) {
        return dafny.DafnySequence.<Tx> of(Tx._typeDescriptor(), t);
      } else {
        return dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor());
      }
    } else if ((!((t).dtor_paid())) || (!((m).dtor_arrived()).<java.math.BigInteger>contains((t).dtor_id()))) {
      return dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor());
    } else if (java.util.Objects.equals(__default.Currency(m, (t).dtor_source()), c)) {
      return dafny.DafnySequence.<Tx> of(Tx._typeDescriptor(), ((Tx)(java.lang.Object)(dafny.Helpers.<Tx, Tx>Let(t, boxed54 -> {
        Tx _pat_let27_0 = ((Tx)(java.lang.Object)(boxed54));
        return ((Tx)(java.lang.Object)(dafny.Helpers.<Tx, Tx>Let(_pat_let27_0, boxed55 -> {
          Tx _0_dt__update__tmp_h0 = ((Tx)(java.lang.Object)(boxed55));
          return ((Tx)(java.lang.Object)(dafny.Helpers.<Option<Date>, Tx>Let(Option.<Date>create_None(Date._typeDescriptor()), boxed56 -> {
            Option<Date> _pat_let28_0 = ((Option<Date>)(java.lang.Object)(boxed56));
            return ((Tx)(java.lang.Object)(dafny.Helpers.<Option<Date>, Tx>Let(_pat_let28_0, boxed57 -> {
              Option<Date> _1_dt__update_hdue_h0 = ((Option<Date>)(java.lang.Object)(boxed57));
              return ((Tx)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Tx>Let(Option.<java.math.BigInteger>create_None(dafny.TypeDescriptor.BIG_INTEGER), boxed58 -> {
                Option<java.math.BigInteger> _pat_let29_0 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed58));
                return ((Tx)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Tx>Let(_pat_let29_0, boxed59 -> {
                  Option<java.math.BigInteger> _2_dt__update_htoSource_h0 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed59));
                  return ((Tx)(java.lang.Object)(dafny.Helpers.<Kind, Tx>Let(Kind.create_Correction(), boxed60 -> {
                    Kind _pat_let30_0 = ((Kind)(java.lang.Object)(boxed60));
                    return ((Tx)(java.lang.Object)(dafny.Helpers.<Kind, Tx>Let(_pat_let30_0, boxed61 -> {
                      Kind _3_dt__update_hkind_h0 = ((Kind)(java.lang.Object)(boxed61));
                      return ((Tx)(java.lang.Object)(dafny.Helpers.<Direction, Tx>Let(Direction.create_Expense(), boxed62 -> {
                        Direction _pat_let31_0 = ((Direction)(java.lang.Object)(boxed62));
                        return ((Tx)(java.lang.Object)(dafny.Helpers.<Direction, Tx>Let(_pat_let31_0, boxed63 -> {
                          Direction _4_dt__update_hdirection_h0 = ((Direction)(java.lang.Object)(boxed63));
                          return Tx.create((_0_dt__update__tmp_h0).dtor_id(), (_0_dt__update__tmp_h0).dtor_amount(), _4_dt__update_hdirection_h0, _3_dt__update_hkind_h0, (_0_dt__update__tmp_h0).dtor_source(), _2_dt__update_htoSource_h0, (_0_dt__update__tmp_h0).dtor_loan(), (_0_dt__update__tmp_h0).dtor_category(), (_0_dt__update__tmp_h0).dtor_post(), (_0_dt__update__tmp_h0).dtor_skips(), _1_dt__update_hdue_h0, (_0_dt__update__tmp_h0).dtor_date(), (_0_dt__update__tmp_h0).dtor_paid());
                        }
                        )));
                      }
                      )));
                    }
                    )));
                  }
                  )));
                }
                )));
              }
              )));
            }
            )));
          }
          )));
        }
        )));
      }
      ))));
    } else if (java.util.Objects.equals(__default.Currency(m, ((t).dtor_toSource()).dtor_value()), c)) {
      return dafny.DafnySequence.<Tx> of(Tx._typeDescriptor(), ((Tx)(java.lang.Object)(dafny.Helpers.<Tx, Tx>Let(t, boxed64 -> {
        Tx _pat_let32_0 = ((Tx)(java.lang.Object)(boxed64));
        return ((Tx)(java.lang.Object)(dafny.Helpers.<Tx, Tx>Let(_pat_let32_0, boxed65 -> {
          Tx _5_dt__update__tmp_h1 = ((Tx)(java.lang.Object)(boxed65));
          return ((Tx)(java.lang.Object)(dafny.Helpers.<Option<Date>, Tx>Let(Option.<Date>create_None(Date._typeDescriptor()), boxed66 -> {
            Option<Date> _pat_let33_0 = ((Option<Date>)(java.lang.Object)(boxed66));
            return ((Tx)(java.lang.Object)(dafny.Helpers.<Option<Date>, Tx>Let(_pat_let33_0, boxed67 -> {
              Option<Date> _6_dt__update_hdue_h1 = ((Option<Date>)(java.lang.Object)(boxed67));
              return ((Tx)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Tx>Let(Option.<java.math.BigInteger>create_None(dafny.TypeDescriptor.BIG_INTEGER), boxed68 -> {
                Option<java.math.BigInteger> _pat_let34_0 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed68));
                return ((Tx)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Tx>Let(_pat_let34_0, boxed69 -> {
                  Option<java.math.BigInteger> _7_dt__update_htoSource_h1 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed69));
                  return ((Tx)(java.lang.Object)(dafny.Helpers.<java.math.BigInteger, Tx>Let(((_pat_let_tv0).dtor_toSource()).dtor_value(), boxed70 -> {
                    java.math.BigInteger _pat_let35_0 = ((java.math.BigInteger)(java.lang.Object)(boxed70));
                    return ((Tx)(java.lang.Object)(dafny.Helpers.<java.math.BigInteger, Tx>Let(_pat_let35_0, boxed71 -> {
                      java.math.BigInteger _8_dt__update_hsource_h0 = ((java.math.BigInteger)(java.lang.Object)(boxed71));
                      return ((Tx)(java.lang.Object)(dafny.Helpers.<Kind, Tx>Let(Kind.create_Correction(), boxed72 -> {
                        Kind _pat_let36_0 = ((Kind)(java.lang.Object)(boxed72));
                        return ((Tx)(java.lang.Object)(dafny.Helpers.<Kind, Tx>Let(_pat_let36_0, boxed73 -> {
                          Kind _9_dt__update_hkind_h1 = ((Kind)(java.lang.Object)(boxed73));
                          return ((Tx)(java.lang.Object)(dafny.Helpers.<Direction, Tx>Let(Direction.create_Income(), boxed74 -> {
                            Direction _pat_let37_0 = ((Direction)(java.lang.Object)(boxed74));
                            return ((Tx)(java.lang.Object)(dafny.Helpers.<Direction, Tx>Let(_pat_let37_0, boxed75 -> {
                              Direction _10_dt__update_hdirection_h1 = ((Direction)(java.lang.Object)(boxed75));
                              return ((Tx)(java.lang.Object)(dafny.Helpers.<java.math.BigInteger, Tx>Let(((java.math.BigInteger)(java.lang.Object)(((_pat_let_tv1).dtor_arrived()).get((_pat_let_tv2).dtor_id()))), boxed76 -> {
                                java.math.BigInteger _pat_let38_0 = ((java.math.BigInteger)(java.lang.Object)(boxed76));
                                return ((Tx)(java.lang.Object)(dafny.Helpers.<java.math.BigInteger, Tx>Let(_pat_let38_0, boxed77 -> {
                                  java.math.BigInteger _11_dt__update_hamount_h0 = ((java.math.BigInteger)(java.lang.Object)(boxed77));
                                  return Tx.create((_5_dt__update__tmp_h1).dtor_id(), _11_dt__update_hamount_h0, _10_dt__update_hdirection_h1, _9_dt__update_hkind_h1, _8_dt__update_hsource_h0, _7_dt__update_htoSource_h1, (_5_dt__update__tmp_h1).dtor_loan(), (_5_dt__update__tmp_h1).dtor_category(), (_5_dt__update__tmp_h1).dtor_post(), (_5_dt__update__tmp_h1).dtor_skips(), _6_dt__update_hdue_h1, (_5_dt__update__tmp_h1).dtor_date(), (_5_dt__update__tmp_h1).dtor_paid());
                                }
                                )));
                              }
                              )));
                            }
                            )));
                          }
                          )));
                        }
                        )));
                      }
                      )));
                    }
                    )));
                  }
                  )));
                }
                )));
              }
              )));
            }
            )));
          }
          )));
        }
        )));
      }
      ))));
    } else {
      return dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor());
    }
  }
  public static dafny.DafnySequence<? extends Tx> AllSeen(Priced m, java.math.BigInteger c, dafny.DafnySequence<? extends Tx> txs)
  {
    dafny.DafnySequence<? extends Tx> _0___accumulator = dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor());
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((txs).length())).signum() == 0) {
        return dafny.DafnySequence.<Tx>concatenate(_0___accumulator, dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor()));
      } else {
        _0___accumulator = dafny.DafnySequence.<Tx>concatenate(_0___accumulator, __default.Seen(m, c, ((Tx)(java.lang.Object)((txs).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))));
        Priced _in0 = m;
        java.math.BigInteger _in1 = c;
        dafny.DafnySequence<? extends Tx> _in2 = (txs).drop(java.math.BigInteger.ONE);
        m = _in0;
        c = _in1;
        txs = _in2;
        continue TAIL_CALL_START;
      }
    }
  }
  public static dafny.DafnySequence<? extends Source> SourcesIn(Priced m, java.math.BigInteger c, dafny.DafnySequence<? extends Source> sources)
  {
    dafny.DafnySequence<? extends Source> _0___accumulator = dafny.DafnySequence.<Source> empty(Source._typeDescriptor());
    TAIL_CALL_START: while (true) {
      if ((java.math.BigInteger.valueOf((sources).length())).signum() == 0) {
        return dafny.DafnySequence.<Source>concatenate(_0___accumulator, dafny.DafnySequence.<Source> empty(Source._typeDescriptor()));
      } else {
        _0___accumulator = dafny.DafnySequence.<Source>concatenate(_0___accumulator, ((java.util.Objects.equals(__default.Currency(m, (((Source)(java.lang.Object)((sources).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO)))))).dtor_id()), c)) ? (dafny.DafnySequence.<Source> of(Source._typeDescriptor(), ((Source)(java.lang.Object)((sources).select(dafny.Helpers.toInt((java.math.BigInteger.ZERO))))))) : (dafny.DafnySequence.<Source> empty(Source._typeDescriptor()))));
        Priced _in0 = m;
        java.math.BigInteger _in1 = c;
        dafny.DafnySequence<? extends Source> _in2 = (sources).drop(java.math.BigInteger.ONE);
        m = _in0;
        c = _in1;
        sources = _in2;
        continue TAIL_CALL_START;
      }
    }
  }
  public static Ledger In(Priced m, java.math.BigInteger c)
  {
    return Ledger.create(__default.SourcesIn(m, c, ((m).dtor_l()).dtor_sources()), ((m).dtor_l()).dtor_categories(), ((m).dtor_l()).dtor_budgets(), __default.AllSeen(m, c, ((m).dtor_l()).dtor_txs()));
  }
  public static Option<Priced> IfPriced(Option<Ledger> l, dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> of, dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> arrived)
  {
    if ((l).is_None()) {
      return Option.<Priced>create_None(Priced._typeDescriptor());
    } else {
      Priced _0_m = Priced.create((l).dtor_value(), of, arrived);
      if (((java.util.function.Function<Priced, Boolean>)(_1_m) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf((((_1_m).dtor_l()).dtor_txs()).length())), true, ((_forall_var_0_boxed0) -> {
        java.math.BigInteger _forall_var_0 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_0_boxed0));
        java.math.BigInteger _2_i = (java.math.BigInteger)_forall_var_0;
        return !(((_2_i).signum() != -1) && ((_2_i).compareTo(java.math.BigInteger.valueOf((((_1_m).dtor_l()).dtor_txs()).length())) < 0)) || (__default.CurrencyOk(_1_m, ((Tx)(java.lang.Object)((((_1_m).dtor_l()).dtor_txs()).select(dafny.Helpers.toInt((_2_i)))))));
      }));}).apply(_0_m)) {
        return Option.<Priced>create_Some(Priced._typeDescriptor(), _0_m);
      } else {
        return Option.<Priced>create_None(Priced._typeDescriptor());
      }
    }
  }
  public static dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> Arrivals(Priced m, java.math.BigInteger id, Option<java.math.BigInteger> arrived)
  {
    if ((arrived).is_Some()) {
      return dafny.DafnyMap.<java.math.BigInteger, java.math.BigInteger>update((m).dtor_arrived(), id, (arrived).dtor_value());
    } else {
      return dafny.DafnyMap.<java.math.BigInteger, java.math.BigInteger>subtract((m).dtor_arrived(), dafny.DafnySet.<java.math.BigInteger> of(id));
    }
  }
  public static Option<Priced> AddPriced(Priced m, Tx t, Option<java.math.BigInteger> arrived)
  {
    return __default.IfPriced(__default.AddTx((m).dtor_l(), t), (m).dtor_of(), __default.Arrivals(m, (t).dtor_id(), arrived));
  }
  public static Option<Priced> UpdatePriced(Priced m, Tx t, Option<java.math.BigInteger> arrived)
  {
    return __default.IfPriced(__default.UpdateTx((m).dtor_l(), t), (m).dtor_of(), __default.Arrivals(m, (t).dtor_id(), arrived));
  }
  public static Option<Priced> DeletePriced(Priced m, java.math.BigInteger id)
  {
    return __default.IfPriced(__default.DeleteTx((m).dtor_l(), id), (m).dtor_of(), dafny.DafnyMap.<java.math.BigInteger, java.math.BigInteger>subtract((m).dtor_arrived(), dafny.DafnySet.<java.math.BigInteger> of(id)));
  }
  public static Option<Priced> AddPricedSource(Priced m, Source s, java.math.BigInteger c)
  {
    return __default.IfPriced(__default.AddSource((m).dtor_l(), s), dafny.DafnyMap.<java.math.BigInteger, java.math.BigInteger>update((m).dtor_of(), (s).dtor_id(), c), (m).dtor_arrived());
  }
  public static Option<Priced> UpdatePricedSource(Priced m, Source s, java.math.BigInteger c)
  {
    return __default.IfPriced(__default.UpdateSource((m).dtor_l(), s), dafny.DafnyMap.<java.math.BigInteger, java.math.BigInteger>update((m).dtor_of(), (s).dtor_id(), c), (m).dtor_arrived());
  }
  @Override
  public java.lang.String toString() {
    return "LedgerModel._default";
  }
}
