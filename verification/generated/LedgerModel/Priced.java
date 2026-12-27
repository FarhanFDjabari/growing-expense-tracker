// Class Priced
// Dafny class Priced compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Priced {
  public Ledger _l;
  public dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> _of;
  public dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> _arrived;
  public Priced (Ledger l, dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> of, dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> arrived) {
    this._l = l;
    this._of = of;
    this._arrived = arrived;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Priced o = (Priced)other;
    return true && java.util.Objects.equals(this._l, o._l) && java.util.Objects.equals(this._of, o._of) && java.util.Objects.equals(this._arrived, o._arrived);
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 0;
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._l);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._of);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._arrived);
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Priced.Priced");
    s.append("(");
    s.append(dafny.Helpers.toString(this._l));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._of));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._arrived));
    s.append(")");
    return s.toString();
  }
  private static final dafny.TypeDescriptor<Priced> _TYPE = dafny.TypeDescriptor.<Priced>referenceWithInitializer(Priced.class, () -> Priced.Default());
  public static dafny.TypeDescriptor<Priced> _typeDescriptor() {
    return (dafny.TypeDescriptor<Priced>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Priced theDefault = Priced.create(Ledger.Default(), dafny.DafnyMap.<java.math.BigInteger,java.math.BigInteger> empty(), dafny.DafnyMap.<java.math.BigInteger,java.math.BigInteger> empty());
  public static Priced Default() {
    return theDefault;
  }
  public static Priced create(Ledger l, dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> of, dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> arrived) {
    return new Priced(l, of, arrived);
  }
  public static Priced create_Priced(Ledger l, dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> of, dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> arrived) {
    return create(l, of, arrived);
  }
  public boolean is_Priced() { return true; }
  public Ledger dtor_l() {
    return this._l;
  }
  public dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> dtor_of() {
    return this._of;
  }
  public dafny.DafnyMap<? extends java.math.BigInteger, ? extends java.math.BigInteger> dtor_arrived() {
    return this._arrived;
  }
}
