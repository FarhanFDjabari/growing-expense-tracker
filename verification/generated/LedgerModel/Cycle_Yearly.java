// Class Cycle_Yearly
// Dafny class Cycle_Yearly compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Cycle_Yearly extends Cycle {
  public Cycle_Yearly () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Cycle_Yearly o = (Cycle_Yearly)other;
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
    s.append("LedgerModel.Cycle.Yearly");
    return s.toString();
  }
}
