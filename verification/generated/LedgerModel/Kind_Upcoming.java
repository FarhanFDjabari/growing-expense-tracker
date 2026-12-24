// Class Kind_Upcoming
// Dafny class Kind_Upcoming compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Kind_Upcoming extends Kind {
  public Kind_Upcoming () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Kind_Upcoming o = (Kind_Upcoming)other;
    return true;
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 1;
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Kind.Upcoming");
    return s.toString();
  }
}
