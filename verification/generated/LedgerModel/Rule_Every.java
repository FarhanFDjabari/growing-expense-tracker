// Class Rule_Every
// Dafny class Rule_Every compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Rule_Every extends Rule {
  public Rule_Every () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Rule_Every o = (Rule_Every)other;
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
    s.append("LedgerModel.Rule.Every");
    return s.toString();
  }
}
