// Class Direction_Expense
// Dafny class Direction_Expense compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Direction_Expense extends Direction {
  public Direction_Expense () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Direction_Expense o = (Direction_Expense)other;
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
    s.append("LedgerModel.Direction.Expense");
    return s.toString();
  }
}
