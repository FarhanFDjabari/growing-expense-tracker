// Class Cycle
// Dafny class Cycle compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public abstract class Cycle {
  public Cycle() {
  }
  private static final dafny.TypeDescriptor<Cycle> _TYPE = dafny.TypeDescriptor.<Cycle>referenceWithInitializer(Cycle.class, () -> Cycle.Default());
  public static dafny.TypeDescriptor<Cycle> _typeDescriptor() {
    return (dafny.TypeDescriptor<Cycle>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Cycle theDefault = Cycle.create_Monthly();
  public static Cycle Default() {
    return theDefault;
  }
  public static Cycle create_Monthly() {
    return new Cycle_Monthly();
  }
  public static Cycle create_Yearly() {
    return new Cycle_Yearly();
  }
  public static Cycle create_Once() {
    return new Cycle_Once();
  }
  public boolean is_Monthly() { return this instanceof Cycle_Monthly; }
  public boolean is_Yearly() { return this instanceof Cycle_Yearly; }
  public boolean is_Once() { return this instanceof Cycle_Once; }
  public static java.util.ArrayList<Cycle> AllSingletonConstructors() {
    java.util.ArrayList<Cycle> singleton_iterator = new java.util.ArrayList<>();
    singleton_iterator.add(new Cycle_Monthly());
    singleton_iterator.add(new Cycle_Yearly());
    singleton_iterator.add(new Cycle_Once());
    return singleton_iterator;
  }
}
