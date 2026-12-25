// Class Kind
// Dafny class Kind compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public abstract class Kind {
  public Kind() {
  }
  private static final dafny.TypeDescriptor<Kind> _TYPE = dafny.TypeDescriptor.<Kind>referenceWithInitializer(Kind.class, () -> Kind.Default());
  public static dafny.TypeDescriptor<Kind> _typeDescriptor() {
    return (dafny.TypeDescriptor<Kind>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Kind theDefault = Kind.create_Default();
  public static Kind Default() {
    return theDefault;
  }
  public static Kind create_Default() {
    return new Kind_Default();
  }
  public static Kind create_Upcoming() {
    return new Kind_Upcoming();
  }
  public static Kind create_Subscription() {
    return new Kind_Subscription();
  }
  public static Kind create_Repeating() {
    return new Kind_Repeating();
  }
  public static Kind create_Lent() {
    return new Kind_Lent();
  }
  public static Kind create_Borrowed() {
    return new Kind_Borrowed();
  }
  public static Kind create_Repayment() {
    return new Kind_Repayment();
  }
  public static Kind create_Correction() {
    return new Kind_Correction();
  }
  public boolean is_Default() { return this instanceof Kind_Default; }
  public boolean is_Upcoming() { return this instanceof Kind_Upcoming; }
  public boolean is_Subscription() { return this instanceof Kind_Subscription; }
  public boolean is_Repeating() { return this instanceof Kind_Repeating; }
  public boolean is_Lent() { return this instanceof Kind_Lent; }
  public boolean is_Borrowed() { return this instanceof Kind_Borrowed; }
  public boolean is_Repayment() { return this instanceof Kind_Repayment; }
  public boolean is_Correction() { return this instanceof Kind_Correction; }
  public static java.util.ArrayList<Kind> AllSingletonConstructors() {
    java.util.ArrayList<Kind> singleton_iterator = new java.util.ArrayList<>();
    singleton_iterator.add(new Kind_Default());
    singleton_iterator.add(new Kind_Upcoming());
    singleton_iterator.add(new Kind_Subscription());
    singleton_iterator.add(new Kind_Repeating());
    singleton_iterator.add(new Kind_Lent());
    singleton_iterator.add(new Kind_Borrowed());
    singleton_iterator.add(new Kind_Repayment());
    singleton_iterator.add(new Kind_Correction());
    return singleton_iterator;
  }
}
