// Class Rule_Only
// Dafny class Rule_Only compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Rule_Only extends Rule {
  public dafny.DafnySequence<? extends java.math.BigInteger> _ids;
  public Rule_Only (dafny.DafnySequence<? extends java.math.BigInteger> ids) {
    super();
    this._ids = ids;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Rule_Only o = (Rule_Only)other;
    return true && java.util.Objects.equals(this._ids, o._ids);
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 1;
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._ids);
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Rule.Only");
    s.append("(");
    s.append(dafny.Helpers.toString(this._ids));
    s.append(")");
    return s.toString();
  }
}
