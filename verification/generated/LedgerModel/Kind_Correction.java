// Class Kind_Correction
// Dafny class Kind_Correction compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Kind_Correction extends Kind {
  public Kind_Correction () {
    super();
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Kind_Correction o = (Kind_Correction)other;
    return true;
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 7;
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Kind.Correction");
    return s.toString();
  }
}
