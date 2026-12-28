// Class Tx
// Dafny class Tx compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Tx {
  public java.math.BigInteger _id;
  public java.math.BigInteger _amount;
  public Direction _direction;
  public Kind _kind;
  public java.math.BigInteger _source;
  public Option<java.math.BigInteger> _toSource;
  public Option<java.math.BigInteger> _loan;
  public Option<java.math.BigInteger> _category;
  public Option<java.math.BigInteger> _post;
  public dafny.DafnySequence<? extends java.math.BigInteger> _skips;
  public Option<Date> _due;
  public Date _date;
  public boolean _paid;
  public Tx (java.math.BigInteger id, java.math.BigInteger amount, Direction direction, Kind kind, java.math.BigInteger source, Option<java.math.BigInteger> toSource, Option<java.math.BigInteger> loan, Option<java.math.BigInteger> category, Option<java.math.BigInteger> post, dafny.DafnySequence<? extends java.math.BigInteger> skips, Option<Date> due, Date date, boolean paid) {
    this._id = id;
    this._amount = amount;
    this._direction = direction;
    this._kind = kind;
    this._source = source;
    this._toSource = toSource;
    this._loan = loan;
    this._category = category;
    this._post = post;
    this._skips = skips;
    this._due = due;
    this._date = date;
    this._paid = paid;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Tx o = (Tx)other;
    return true && java.util.Objects.equals(this._id, o._id) && java.util.Objects.equals(this._amount, o._amount) && java.util.Objects.equals(this._direction, o._direction) && java.util.Objects.equals(this._kind, o._kind) && java.util.Objects.equals(this._source, o._source) && java.util.Objects.equals(this._toSource, o._toSource) && java.util.Objects.equals(this._loan, o._loan) && java.util.Objects.equals(this._category, o._category) && java.util.Objects.equals(this._post, o._post) && java.util.Objects.equals(this._skips, o._skips) && java.util.Objects.equals(this._due, o._due) && java.util.Objects.equals(this._date, o._date) && this._paid == o._paid;
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 0;
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._id);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._amount);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._direction);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._kind);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._source);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._toSource);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._loan);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._category);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._post);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._skips);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._due);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._date);
    hash = ((hash << 5) + hash) + Boolean.hashCode(this._paid);
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Tx.Tx");
    s.append("(");
    s.append(dafny.Helpers.toString(this._id));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._amount));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._direction));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._kind));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._source));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._toSource));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._loan));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._category));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._post));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._skips));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._due));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._date));
    s.append(", ");
    s.append(this._paid);
    s.append(")");
    return s.toString();
  }
  private static final dafny.TypeDescriptor<Tx> _TYPE = dafny.TypeDescriptor.<Tx>referenceWithInitializer(Tx.class, () -> Tx.Default());
  public static dafny.TypeDescriptor<Tx> _typeDescriptor() {
    return (dafny.TypeDescriptor<Tx>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Tx theDefault = Tx.create(java.math.BigInteger.ZERO, java.math.BigInteger.ZERO, Direction.Default(), Kind.Default(), java.math.BigInteger.ZERO, Option.<java.math.BigInteger>Default(dafny.TypeDescriptor.BIG_INTEGER), Option.<java.math.BigInteger>Default(dafny.TypeDescriptor.BIG_INTEGER), Option.<java.math.BigInteger>Default(dafny.TypeDescriptor.BIG_INTEGER), Option.<java.math.BigInteger>Default(dafny.TypeDescriptor.BIG_INTEGER), dafny.DafnySequence.<java.math.BigInteger> empty(dafny.TypeDescriptor.BIG_INTEGER), Option.<Date>Default(Date._typeDescriptor()), Date.Default(), false);
  public static Tx Default() {
    return theDefault;
  }
  public static Tx create(java.math.BigInteger id, java.math.BigInteger amount, Direction direction, Kind kind, java.math.BigInteger source, Option<java.math.BigInteger> toSource, Option<java.math.BigInteger> loan, Option<java.math.BigInteger> category, Option<java.math.BigInteger> post, dafny.DafnySequence<? extends java.math.BigInteger> skips, Option<Date> due, Date date, boolean paid) {
    return new Tx(id, amount, direction, kind, source, toSource, loan, category, post, skips, due, date, paid);
  }
  public static Tx create_Tx(java.math.BigInteger id, java.math.BigInteger amount, Direction direction, Kind kind, java.math.BigInteger source, Option<java.math.BigInteger> toSource, Option<java.math.BigInteger> loan, Option<java.math.BigInteger> category, Option<java.math.BigInteger> post, dafny.DafnySequence<? extends java.math.BigInteger> skips, Option<Date> due, Date date, boolean paid) {
    return create(id, amount, direction, kind, source, toSource, loan, category, post, skips, due, date, paid);
  }
  public boolean is_Tx() { return true; }
  public java.math.BigInteger dtor_id() {
    return this._id;
  }
  public java.math.BigInteger dtor_amount() {
    return this._amount;
  }
  public Direction dtor_direction() {
    return this._direction;
  }
  public Kind dtor_kind() {
    return this._kind;
  }
  public java.math.BigInteger dtor_source() {
    return this._source;
  }
  public Option<java.math.BigInteger> dtor_toSource() {
    return this._toSource;
  }
  public Option<java.math.BigInteger> dtor_loan() {
    return this._loan;
  }
  public Option<java.math.BigInteger> dtor_category() {
    return this._category;
  }
  public Option<java.math.BigInteger> dtor_post() {
    return this._post;
  }
  public dafny.DafnySequence<? extends java.math.BigInteger> dtor_skips() {
    return this._skips;
  }
  public Option<Date> dtor_due() {
    return this._due;
  }
  public Date dtor_date() {
    return this._date;
  }
  public boolean dtor_paid() {
    return this._paid;
  }
}
