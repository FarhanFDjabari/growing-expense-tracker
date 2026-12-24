// Class Date
// Dafny class Date compiled into Java
package LedgerModel;

@SuppressWarnings({"unchecked", "deprecation"})
public class Date {
  public java.math.BigInteger _year;
  public java.math.BigInteger _month;
  public java.math.BigInteger _day;
  public Date (java.math.BigInteger year, java.math.BigInteger month, java.math.BigInteger day) {
    this._year = year;
    this._month = month;
    this._day = day;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) return true;
    if (other == null) return false;
    if (getClass() != other.getClass()) return false;
    Date o = (Date)other;
    return true && java.util.Objects.equals(this._year, o._year) && java.util.Objects.equals(this._month, o._month) && java.util.Objects.equals(this._day, o._day);
  }
  @Override
  public int hashCode() {
    long hash = 5381;
    hash = ((hash << 5) + hash) + 0;
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._year);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._month);
    hash = ((hash << 5) + hash) + java.util.Objects.hashCode(this._day);
    return (int)hash;
  }

  @Override
  public String toString() {
    StringBuilder s = new StringBuilder();
    s.append("LedgerModel.Date.Date");
    s.append("(");
    s.append(dafny.Helpers.toString(this._year));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._month));
    s.append(", ");
    s.append(dafny.Helpers.toString(this._day));
    s.append(")");
    return s.toString();
  }
  private static final dafny.TypeDescriptor<Date> _TYPE = dafny.TypeDescriptor.<Date>referenceWithInitializer(Date.class, () -> Date.Default());
  public static dafny.TypeDescriptor<Date> _typeDescriptor() {
    return (dafny.TypeDescriptor<Date>) (dafny.TypeDescriptor<?>) _TYPE;
  }

  private static final Date theDefault = Date.create(java.math.BigInteger.ZERO, java.math.BigInteger.ZERO, java.math.BigInteger.ZERO);
  public static Date Default() {
    return theDefault;
  }
  public static Date create(java.math.BigInteger year, java.math.BigInteger month, java.math.BigInteger day) {
    return new Date(year, month, day);
  }
  public static Date create_Date(java.math.BigInteger year, java.math.BigInteger month, java.math.BigInteger day) {
    return create(year, month, day);
  }
  public boolean is_Date() { return true; }
  public java.math.BigInteger dtor_year() {
    return this._year;
  }
  public java.math.BigInteger dtor_month() {
    return this._month;
  }
  public java.math.BigInteger dtor_day() {
    return this._day;
  }
}
