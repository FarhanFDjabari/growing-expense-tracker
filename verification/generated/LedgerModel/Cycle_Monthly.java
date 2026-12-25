// Class Cycle_Monthly
// Dafny class Cycle_Monthly compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Cycle_Monthly extends Cycle {
  public Cycle_Monthly () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Cycle_Monthly o = (Cycle_Monthly)other;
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
    s.append("LedgerModel.Cycle.Monthly");
    return s.toString();
  }
}
