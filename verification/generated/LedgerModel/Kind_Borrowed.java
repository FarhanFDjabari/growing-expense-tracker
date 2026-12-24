// Class Kind_Borrowed
// Dafny class Kind_Borrowed compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Kind_Borrowed extends Kind {
  public Kind_Borrowed () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Kind_Borrowed o = (Kind_Borrowed)other;
    return true;
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 4;
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Kind.Borrowed");
    return s.toString();
  }
}
