// Class Ledger
// Dafny class Ledger compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Ledger {
  public dafny.DafnySequence<? extends Source> _sources;
  public dafny.DafnySequence<? extends Tx> _txs;
  public Ledger (dafny.DafnySequence<? extends Source> sources, dafny.DafnySequence<? extends Tx> txs) {
    this._sources = sources;
    this._txs = txs;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Ledger o = (Ledger)other;
    return true && java.util.Objects.equals(this._sources, o._sources) && java.util.Objects.equals(this._txs, o._txs);
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 0;
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._sources);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._txs);
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Ledger.Ledger");
    s.append("(");
    s.append(dafny.Helpers.toString(this._sources));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._txs));
    s.append(")");
    return s.toString();
  }
  private static final dafny.TypeDescriptor<Ledger> _TYPE = dafny.TypeDescriptor.<Ledger>referenceWithInitializer(Ledger.class, () -> Ledger.Default());
  public static dafny.TypeDescriptor<Ledger> _typeDescriptor() {
    return (dafny.TypeDescriptor<Ledger>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Ledger theDefault = Ledger.create(dafny.DafnySequence.<Source> empty(Source._typeDescriptor()), dafny.DafnySequence.<Tx> empty(Tx._typeDescriptor()));
  public static Ledger Default() {
    return theDefault;
  }
  public static Ledger create(dafny.DafnySequence<? extends Source> sources, dafny.DafnySequence<? extends Tx> txs) {
    return new Ledger(sources, txs);
  }
  public static Ledger create_Ledger(dafny.DafnySequence<? extends Source> sources, dafny.DafnySequence<? extends Tx> txs) {
    return create(sources, txs);
  }
  public boolean is_Ledger() { return true; }
  public dafny.DafnySequence<? extends Source> dtor_sources() {
    return this._sources;
  }
  public dafny.DafnySequence<? extends Tx> dtor_txs() {
    return this._txs;
  }
}
