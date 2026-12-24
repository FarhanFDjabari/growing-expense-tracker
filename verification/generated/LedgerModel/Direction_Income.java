// Class Direction_Income
// Dafny class Direction_Income compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Direction_Income extends Direction {
  public Direction_Income () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Direction_Income o = (Direction_Income)other;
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
    s.append("LedgerModel.Direction.Income");
    return s.toString();
  }
}
