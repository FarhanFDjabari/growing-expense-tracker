// Class Budget
// Dafny class Budget compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Budget {
  public java.math.BigInteger _id;
  public java.math.BigInteger _limit;
  public Rule _rule;
  public Option<dafny.DafnySequence<? extends java.math.BigInteger>> _accounts;
  public Cycle _cycle;
  public Date _start;
  public Option<Date> _end;
  public Budget (java.math.BigInteger id, java.math.BigInteger limit, Rule rule, Option<dafny.DafnySequence<? extends java.math.BigInteger>> accounts, Cycle cycle, Date start, Option<Date> end) {
    this._id = id;
    this._limit = limit;
    this._rule = rule;
    this._accounts = accounts;
    this._cycle = cycle;
    this._start = start;
    this._end = end;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Budget o = (Budget)other;
    return true && java.util.Objects.equals(this._id, o._id) && java.util.Objects.equals(this._limit, o._limit) && java.util.Objects.equals(this._rule, o._rule) && java.util.Objects.equals(this._accounts, o._accounts) && java.util.Objects.equals(this._cycle, o._cycle) && java.util.Objects.equals(this._start, o._start) && java.util.Objects.equals(this._end, o._end);
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 0;
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._id);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._limit);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._rule);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._accounts);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._cycle);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._start);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._end);
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Budget.Budget");
    s.append("(");
    s.append(dafny.Helpers.toString(this._id));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._limit));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._rule));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._accounts));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._cycle));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._start));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._end));
    s.append(")");
    return s.toString();
  }
  private static final dafny.TypeDescriptor<Budget> _TYPE = dafny.TypeDescriptor.<Budget>referenceWithInitializer(Budget.class, () -> Budget.Default());
  public static dafny.TypeDescriptor<Budget> _typeDescriptor() {
    return (dafny.TypeDescriptor<Budget>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Budget theDefault = Budget.create(java.math.BigInteger.ZERO, java.math.BigInteger.ZERO, Rule.Default(), Option.<dafny.DafnySequence<? extends java.math.BigInteger>>Default(dafny.DafnySequence.<java.math.BigInteger>_typeDescriptor(dafny.TypeDescriptor.BIG_INTEGER)), Cycle.Default(), Date.Default(), Option.<Date>Default(Date._typeDescriptor()));
  public static Budget Default() {
    return theDefault;
  }
  public static Budget create(java.math.BigInteger id, java.math.BigInteger limit, Rule rule, Option<dafny.DafnySequence<? extends java.math.BigInteger>> accounts, Cycle cycle, Date start, Option<Date> end) {
    return new Budget(id, limit, rule, accounts, cycle, start, end);
  }
  public static Budget create_Budget(java.math.BigInteger id, java.math.BigInteger limit, Rule rule, Option<dafny.DafnySequence<? extends java.math.BigInteger>> accounts, Cycle cycle, Date start, Option<Date> end) {
    return create(id, limit, rule, accounts, cycle, start, end);
  }
  public boolean is_Budget() { return true; }
  public java.math.BigInteger dtor_id() {
    return this._id;
  }
  public java.math.BigInteger dtor_limit() {
    return this._limit;
  }
  public Rule dtor_rule() {
    return this._rule;
  }
  public Option<dafny.DafnySequence<? extends java.math.BigInteger>> dtor_accounts() {
    return this._accounts;
  }
  public Cycle dtor_cycle() {
    return this._cycle;
  }
  public Date dtor_start() {
    return this._start;
  }
  public Option<Date> dtor_end() {
    return this._end;
  }
}
