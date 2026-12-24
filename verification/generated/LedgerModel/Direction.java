// Class Direction
// Dafny class Direction compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public abstract class Direction {
  public Direction() {
  }
  private static final dafny.TypeDescriptor<Direction> _TYPE = dafny.TypeDescriptor.<Direction>referenceWithInitializer(Direction.class, () -> Direction.Default());
  public static dafny.TypeDescriptor<Direction> _typeDescriptor() {
    return (dafny.TypeDescriptor<Direction>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Direction theDefault = Direction.create_Income();
  public static Direction Default() {
    return theDefault;
  }
  public static Direction create_Income() {
    return new Direction_Income();
  }
  public static Direction create_Expense() {
    return new Direction_Expense();
  }
  public static Direction create_Transfer() {
    return new Direction_Transfer();
  }
  public boolean is_Income() { return this instanceof Direction_Income; }
  public boolean is_Expense() { return this instanceof Direction_Expense; }
  public boolean is_Transfer() { return this instanceof Direction_Transfer; }
  public static java.util.ArrayList<Direction> AllSingletonConstructors() {
    java.util.ArrayList<Direction> singleton_iterator = new java.util.ArrayList<>();
    singleton_iterator.add(new Direction_Income());
    singleton_iterator.add(new Direction_Expense());
    singleton_iterator.add(new Direction_Transfer());
    return singleton_iterator;
  }
}
