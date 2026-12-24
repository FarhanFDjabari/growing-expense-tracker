// Class Grouping
// Dafny class Grouping compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public abstract class Grouping {
  public Grouping() {
  }
  private static final dafny.TypeDescriptor<Grouping> _TYPE = dafny.TypeDescriptor.<Grouping>referenceWithInitializer(Grouping.class, () -> Grouping.Default());
  public static dafny.TypeDescriptor<Grouping> _typeDescriptor() {
    return (dafny.TypeDescriptor<Grouping>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Grouping theDefault = Grouping.create_ByCategory();
  public static Grouping Default() {
    return theDefault;
  }
  public static Grouping create_ByCategory() {
    return new Grouping_ByCategory();
  }
  public static Grouping create_ByPost() {
    return new Grouping_ByPost();
  }
  public boolean is_ByCategory() { return this instanceof Grouping_ByCategory; }
  public boolean is_ByPost() { return this instanceof Grouping_ByPost; }
  public static java.util.ArrayList<Grouping> AllSingletonConstructors() {
    java.util.ArrayList<Grouping> singleton_iterator = new java.util.ArrayList<>();
    singleton_iterator.add(new Grouping_ByCategory());
    singleton_iterator.add(new Grouping_ByPost());
    return singleton_iterator;
  }
}
