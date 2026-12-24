// Class Direction_Transfer
// Dafny class Direction_Transfer compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Direction_Transfer extends Direction {
  public Direction_Transfer () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Direction_Transfer o = (Direction_Transfer)other;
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
    s.append("LedgerModel.Direction.Transfer");
    return s.toString();
  }
}
