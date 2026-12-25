// Class Rule
// Dafny class Rule compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public abstract class Rule {
  public Rule() {
  }
  private static final dafny.TypeDescriptor<Rule> _TYPE = dafny.TypeDescriptor.<Rule>referenceWithInitializer(Rule.class, () -> Rule.Default());
  public static dafny.TypeDescriptor<Rule> _typeDescriptor() {
    return (dafny.TypeDescriptor<Rule>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Rule theDefault = Rule.create_Every();
  public static Rule Default() {
    return theDefault;
  }
  public static Rule create_Every() {
    return new Rule_Every();
  }
  public static Rule create_Only(dafny.DafnySequence<? extends java.math.BigInteger> ids) {
    return new Rule_Only(ids);
  }
  public static Rule create_Except(dafny.DafnySequence<? extends java.math.BigInteger> ids) {
    return new Rule_Except(ids);
  }
  public static Rule create_Chosen() {
    return new Rule_Chosen();
  }
  public boolean is_Every() { return this instanceof Rule_Every; }
  public boolean is_Only() { return this instanceof Rule_Only; }
  public boolean is_Except() { return this instanceof Rule_Except; }
  public boolean is_Chosen() { return this instanceof Rule_Chosen; }
  public dafny.DafnySequence<? extends java.math.BigInteger> dtor_ids() {
    Rule d = this;
    if (d instanceof Rule_Only) { return ((Rule_Only)d)._ids; }
    return ((Rule_Except)d)._ids;
  }
}
