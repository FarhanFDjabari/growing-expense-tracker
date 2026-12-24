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
  public static Date BudgetDateIn(java.math.BigInteger y, java.math.BigInteger m, java.math.BigInteger startDay)
  {
    java.math.BigInteger _0_last = __default.DaysInMonth(y, m);
    return Date.create(y, m, (((startDay).compareTo(_0_last) <= 0) ? (startDay) : (_0_last)));
  }
  public static Date PeriodStart(Date d, java.math.BigInteger startDay)
  {
    Date _0_s = __default.BudgetDateIn((d).dtor_year(), (d).dtor_month(), startDay);
    if (!(__default.Before(d, _0_s))) {
      return _0_s;
    } else if (java.util.Objects.equals((d).dtor_month(), java.math.BigInteger.ONE)) {
      return __default.BudgetDateIn(((d).dtor_year()).subtract(java.math.BigInteger.ONE), java.math.BigInteger.valueOf(12L), startDay);
    } else {
      return __default.BudgetDateIn((d).dtor_year(), ((d).dtor_month()).subtract(java.math.BigInteger.ONE), startDay);
    }
  }
  public static Date PeriodEnd(Date d, java.math.BigInteger startDay)
  {
    Date _0_s = __default.PeriodStart(d, startDay);
    if (java.util.Objects.equals((_0_s).dtor_month(), java.math.BigInteger.valueOf(12L))) {
      return __default.BudgetDateIn(((_0_s).dtor_year()).add(java.math.BigInteger.ONE), java.math.BigInteger.ONE, startDay);
    } else {
      return __default.BudgetDateIn((_0_s).dtor_year(), ((_0_s).dtor_month()).add(java.math.BigInteger.ONE), startDay);
    }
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
    if ((((t).dtor_paid()) && (java.util.Objects.equals((t).dtor_direction(), d))) && ((includeLoans) || (!(__default.IsLoanRelated(t))))) {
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
  public static java.math.BigInteger InBudget(Tx t, java.math.BigInteger post, Date start, Date end, boolean includeLoans)
  {
    if ((java.util.Objects.equals((t).dtor_post(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, post))) && (__default.InRange((t).dtor_date(), start, end))) {
      return __default.Counted(t, Direction.create_Expense(), includeLoans);
    } else {
      return java.math.BigInteger.ZERO;
    }
  }
  public static java.util.function.Function<Tx, java.math.BigInteger> InBudgetOf(java.math.BigInteger post, Date start, Date end, boolean includeLoans)
  {
    return ((dafny.Function4<java.math.BigInteger, Date, Date, Boolean, java.util.function.Function<Tx, java.math.BigInteger>>)(_0_post, _1_start, _2_end, __3_includeLoans0) -> {boolean _3_includeLoans = ((boolean)(java.lang.Object)(__3_includeLoans0));
    return ((java.util.function.Function<Tx, java.math.BigInteger>)(_4_t_boxed0) -> {
      Tx _4_t = ((Tx)(java.lang.Object)(_4_t_boxed0));
      return __default.InBudget(_4_t, _0_post, _1_start, _2_end, _3_includeLoans);
    });}).apply(post, start, end, includeLoans);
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
  public static java.math.BigInteger BudgetSpent(dafny.DafnySequence<? extends Tx> txs, java.math.BigInteger post, Date start, Date end, boolean includeLoans)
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
    return (((((((((((t).dtor_amount()).signum() == 1) && (__default.ValidDate((t).dtor_date()))) && (((t).dtor_paid()) || (java.util.Objects.equals((t).dtor_kind(), Kind.create_Upcoming())))) && ((java.util.Objects.equals((t).dtor_direction(), Direction.create_Transfer())) == (((t).dtor_toSource()).is_Some()))) && (!java.util.Objects.equals((t).dtor_toSource(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, (t).dtor_source())))) && ((java.util.Objects.equals((t).dtor_kind(), Kind.create_Repayment())) == (((t).dtor_loan()).is_Some()))) && (!(java.util.Objects.equals((t).dtor_kind(), Kind.create_Lent())) || (java.util.Objects.equals((t).dtor_direction(), Direction.create_Expense())))) && (!(java.util.Objects.equals((t).dtor_kind(), Kind.create_Borrowed())) || (java.util.Objects.equals((t).dtor_direction(), Direction.create_Income())))) && (!(java.util.Objects.equals((t).dtor_kind(), Kind.create_Repayment())) || (!java.util.Objects.equals((t).dtor_direction(), Direction.create_Transfer())))) && (!(((t).dtor_post()).is_Some()) || (java.util.Objects.equals((t).dtor_direction(), Direction.create_Expense())));
  }
  public static boolean Refs(dafny.DafnySequence<? extends Source> sources, Tx t)
  {
    return (__default.HasSource(sources, (t).dtor_source())) && (!(((t).dtor_toSource()).is_Some()) || (__default.HasSource(sources, ((t).dtor_toSource()).dtor_value())));
  }
  public static boolean Repays(Tx t, Tx loan)
  {
    return (__default.IsLoan(loan)) && ((java.util.Objects.equals((loan).dtor_kind(), Kind.create_Lent())) == (java.util.Objects.equals((t).dtor_direction(), Direction.create_Income())));
  }
  public static boolean LinkOk(dafny.DafnySequence<? extends Tx> txs, Tx t)
  {
    Tx _pat_let_tv0 = t;
    dafny.DafnySequence<? extends Tx> _pat_let_tv1 = txs;
    return !(((t).dtor_loan()).is_Some()) || (((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(__default.Find(txs, ((t).dtor_loan()).dtor_value()), boxed0 -> {
      Option<java.math.BigInteger> _pat_let0_0 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed0));
      return ((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(_pat_let0_0, boxed1 -> {
        Option<java.math.BigInteger> _0_i = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed1));
        return ((_0_i).is_Some()) && (__default.Repays(_pat_let_tv0, ((Tx)(java.lang.Object)((_pat_let_tv1).select(dafny.Helpers.toInt(((_0_i).dtor_value())))))));
      }
      )));
    }
    ))));
  }
  public static boolean TxOk(Ledger l, Tx t)
  {
    return (((__default.Shape(t)) && (__default.Refs((l).dtor_sources(), t))) && (__default.LinkOk((l).dtor_txs(), t))) && (!(__default.IsLoan(t)) || ((__default.Repaid((l).dtor_txs(), (t).dtor_id())).compareTo((t).dtor_amount()) <= 0));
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
  public static boolean Valid(Ledger l) {
    return ((__default.UniqueSources((l).dtor_sources())) && (__default.UniqueTxs((l).dtor_txs()))) && (((java.util.function.Function<Ledger, Boolean>)(_0_l) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf(((_0_l).dtor_txs()).length())), true, ((_forall_var_0_boxed0) -> {
      java.math.BigInteger _forall_var_0 = ((java.math.BigInteger)(java.lang.Object)(_forall_var_0_boxed0));
      java.math.BigInteger _1_i = (java.math.BigInteger)_forall_var_0;
      return !(((_1_i).signum() != -1) && ((_1_i).compareTo(java.math.BigInteger.valueOf(((_0_l).dtor_txs()).length())) < 0)) || (__default.TxOk(_0_l, ((Tx)(java.lang.Object)(((_0_l).dtor_txs()).select(dafny.Helpers.toInt((_1_i)))))));
    }));}).apply(l));
  }
  public static Option<Ledger> AddSource(Ledger l, Source s)
  {
    if (__default.HasSource((l).dtor_sources(), (s).dtor_id())) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), Ledger.create(dafny.DafnySequence.<Source>concatenate((l).dtor_sources(), dafny.DafnySequence.<Source> of(Source._typeDescriptor(), s)), (l).dtor_txs()));
    }
  }
  public static boolean Uses(Tx t, java.math.BigInteger s)
  {
    return (java.util.Objects.equals((t).dtor_source(), s)) || (java.util.Objects.equals((t).dtor_toSource(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, s)));
  }
  public static Option<Ledger> DeleteSource(Ledger l, java.math.BigInteger id)
  {
    if ((!(__default.HasSource((l).dtor_sources(), id))) || (((dafny.Function2<Ledger, java.math.BigInteger, Boolean>)(_0_l, _1_id) -> {return dafny.Helpers.Quantifier(dafny.Helpers.IntegerRange(java.math.BigInteger.ZERO, java.math.BigInteger.valueOf(((_0_l).dtor_txs()).length())), false, ((_exists_var_0_boxed0) -> {
      java.math.BigInteger _exists_var_0 = ((java.math.BigInteger)(java.lang.Object)(_exists_var_0_boxed0));
      java.math.BigInteger _2_i = (java.math.BigInteger)_exists_var_0;
      return (((_2_i).signum() != -1) && ((_2_i).compareTo(java.math.BigInteger.valueOf(((_0_l).dtor_txs()).length())) < 0)) && (__default.Uses(((Tx)(java.lang.Object)(((_0_l).dtor_txs()).select(dafny.Helpers.toInt((_2_i))))), _1_id));
    }));}).apply(l, id))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), Ledger.create(__default.WithoutSource((l).dtor_sources(), id), (l).dtor_txs()));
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
  public static boolean RepaymentFits(dafny.DafnySequence<? extends Tx> txs, Tx t, java.math.BigInteger already)
  {
    Tx _pat_let_tv0 = t;
    dafny.DafnySequence<? extends Tx> _pat_let_tv1 = txs;
    dafny.DafnySequence<? extends Tx> _pat_let_tv2 = txs;
    Tx _pat_let_tv3 = t;
    java.math.BigInteger _pat_let_tv4 = already;
    Tx _pat_let_tv5 = t;
    dafny.DafnySequence<? extends Tx> _pat_let_tv6 = txs;
    return !(((t).dtor_loan()).is_Some()) || (((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(__default.Find(txs, ((t).dtor_loan()).dtor_value()), boxed2 -> {
      Option<java.math.BigInteger> _pat_let1_0 = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed2));
      return ((boolean)(java.lang.Object)(dafny.Helpers.<Option<java.math.BigInteger>, Boolean>Let(_pat_let1_0, boxed3 -> {
        Option<java.math.BigInteger> _0_i = ((Option<java.math.BigInteger>)(java.lang.Object)(boxed3));
        return (((_0_i).is_Some()) && (__default.Repays(_pat_let_tv0, ((Tx)(java.lang.Object)((_pat_let_tv1).select(dafny.Helpers.toInt(((_0_i).dtor_value())))))))) && ((((__default.Repaid(_pat_let_tv2, ((_pat_let_tv3).dtor_loan()).dtor_value())).subtract(_pat_let_tv4)).add((_pat_let_tv5).dtor_amount())).compareTo((((Tx)(java.lang.Object)((_pat_let_tv6).select(dafny.Helpers.toInt(((_0_i).dtor_value())))))).dtor_amount()) <= 0);
      }
      )));
    }
    ))));
  }
  public static Option<Ledger> AddTx(Ledger l, Tx t)
  {
    if (((((__default.Find((l).dtor_txs(), (t).dtor_id())).is_Some()) || (!(__default.Shape(t)))) || (!(__default.Refs((l).dtor_sources(), t)))) || (!(__default.RepaymentFits((l).dtor_txs(), t, java.math.BigInteger.ZERO)))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), Ledger.create((l).dtor_sources(), dafny.DafnySequence.<Tx>concatenate((l).dtor_txs(), dafny.DafnySequence.<Tx> of(Tx._typeDescriptor(), t))));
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
    Option<java.math.BigInteger> _0_i = __default.Find((l).dtor_txs(), (t).dtor_id());
    if (((((_0_i).is_None()) || (!(__default.Shape(t)))) || (!(__default.Refs((l).dtor_sources(), t)))) || (java.util.Objects.equals((t).dtor_loan(), Option.<java.math.BigInteger>create_Some(dafny.TypeDescriptor.BIG_INTEGER, (t).dtor_id())))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      Tx _1_prev = ((Tx)(java.lang.Object)(((l).dtor_txs()).select(dafny.Helpers.toInt(((_0_i).dtor_value())))));
      if ((__default.HasRepayments((l).dtor_txs(), (t).dtor_id())) && ((!java.util.Objects.equals((t).dtor_kind(), (_1_prev).dtor_kind())) || ((__default.Repaid((l).dtor_txs(), (t).dtor_id())).compareTo((t).dtor_amount()) > 0))) {
        return Option.<Ledger>create_None(Ledger._typeDescriptor());
      } else if (!(__default.RepaymentFits((l).dtor_txs(), t, ((java.util.Objects.equals((_1_prev).dtor_loan(), (t).dtor_loan())) ? ((_1_prev).dtor_amount()) : (java.math.BigInteger.ZERO))))) {
        return Option.<Ledger>create_None(Ledger._typeDescriptor());
      } else {
        return Option.<Ledger>create_Some(Ledger._typeDescriptor(), Ledger.create((l).dtor_sources(), dafny.DafnySequence.<Tx>update((l).dtor_txs(), dafny.Helpers.toInt(((_0_i).dtor_value())), t)));
      }
    }
  }
  public static Option<Ledger> DeleteTx(Ledger l, java.math.BigInteger id)
  {
    Option<java.math.BigInteger> _0_i = __default.Find((l).dtor_txs(), id);
    if (((_0_i).is_None()) || (__default.HasRepayments((l).dtor_txs(), id))) {
      return Option.<Ledger>create_None(Ledger._typeDescriptor());
    } else {
      return Option.<Ledger>create_Some(Ledger._typeDescriptor(), Ledger.create((l).dtor_sources(), dafny.DafnySequence.<Tx>concatenate(((l).dtor_txs()).take((_0_i).dtor_value()), ((l).dtor_txs()).drop(((_0_i).dtor_value()).add(java.math.BigInteger.ONE)))));
    }
  }
  @Override
  public java.lang.String toString() {
    return "LedgerModel._default";
  }
}
