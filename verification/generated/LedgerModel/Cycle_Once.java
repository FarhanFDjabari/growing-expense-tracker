// Class Cycle_Once
// Dafny class Cycle_Once compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Cycle_Once extends Cycle {
  public Cycle_Once () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Cycle_Once o = (Cycle_Once)other;
    return true;
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 2;
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Cycle.Once");
    return s.toString();
  }
}
