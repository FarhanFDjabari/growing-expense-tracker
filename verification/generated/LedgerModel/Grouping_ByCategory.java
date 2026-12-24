// Class Grouping_ByCategory
// Dafny class Grouping_ByCategory compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Grouping_ByCategory extends Grouping {
  public Grouping_ByCategory () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Grouping_ByCategory o = (Grouping_ByCategory)other;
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
    s.append("LedgerModel.Grouping.ByCategory");
    return s.toString();
  }
}
