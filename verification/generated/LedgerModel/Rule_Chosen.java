// Class Rule_Chosen
// Dafny class Rule_Chosen compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Rule_Chosen extends Rule {
  public Rule_Chosen () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Rule_Chosen o = (Rule_Chosen)other;
    return true;
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 3;
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Rule.Chosen");
    return s.toString();
  }
}
