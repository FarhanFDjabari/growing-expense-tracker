// Class Kind_Default
// Dafny class Kind_Default compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Kind_Default extends Kind {
  public Kind_Default () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Kind_Default o = (Kind_Default)other;
    return true;
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 0;
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Kind.Default");
    return s.toString();
  }
}
