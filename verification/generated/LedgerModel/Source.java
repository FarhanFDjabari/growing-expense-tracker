// Class Source
// Dafny class Source compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Source {
  public java.math.BigInteger _id;
  public java.math.BigInteger _opening;
  public Source (java.math.BigInteger id, java.math.BigInteger opening) {
    this._id = id;
    this._opening = opening;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Source o = (Source)other;
    return true && java.util.Objects.equals(this._id, o._id) && java.util.Objects.equals(this._opening, o._opening);
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 0;
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._id);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._opening);
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Source.Source");
    s.append("(");
    s.append(dafny.Helpers.toString(this._id));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._opening));
    s.append(")");
    return s.toString();
  }
  private static final dafny.TypeDescriptor<Source> _TYPE = dafny.TypeDescriptor.<Source>referenceWithInitializer(Source.class, () -> Source.Default());
  public static dafny.TypeDescriptor<Source> _typeDescriptor() {
    return (dafny.TypeDescriptor<Source>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Source theDefault = Source.create(java.math.BigInteger.ZERO, java.math.BigInteger.ZERO);
  public static Source Default() {
    return theDefault;
  }
  public static Source create(java.math.BigInteger id, java.math.BigInteger opening) {
    return new Source(id, opening);
  }
  public static Source create_Source(java.math.BigInteger id, java.math.BigInteger opening) {
    return create(id, opening);
  }
  public boolean is_Source() { return true; }
  public java.math.BigInteger dtor_id() {
    return this._id;
  }
  public java.math.BigInteger dtor_opening() {
    return this._opening;
  }
}
