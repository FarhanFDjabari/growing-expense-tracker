// Class Grouping_ByPost
// Dafny class Grouping_ByPost compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Grouping_ByPost extends Grouping {
  public Grouping_ByPost () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Grouping_ByPost o = (Grouping_ByPost)other;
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
    s.append("LedgerModel.Grouping.ByPost");
    return s.toString();
  }
}
