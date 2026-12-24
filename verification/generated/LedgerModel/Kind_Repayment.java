// Class Kind_Repayment
// Dafny class Kind_Repayment compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Kind_Repayment extends Kind {
  public Kind_Repayment () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Kind_Repayment o = (Kind_Repayment)other;
    return true;
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 6;
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Kind.Repayment");
    return s.toString();
  }
}
