package site.easy.to.build.crm.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** The rules of a customer segment (Module 1, UC-1). An empty rule matches every customer. */
@Embeddable
public class SegmentCriteria {

    @Column(name = "country")
    private String country;

    @Column(name = "state")
    private String state;

    @Column(name = "city")
    private String city;

    @Column(name = "position")
    private String position;

    public SegmentCriteria() {
    }

    /** Spaces around a value are removed and a blank value is stored as null (no rule). */
    public SegmentCriteria(String country, String state, String city, String position) {
        this.country = clean(country);
        this.state = clean(state);
        this.city = clean(city);
        this.position = clean(position);
    }

    public boolean isEmpty() {
        return country == null && state == null && city == null && position == null;
    }

    /** True if the customer matches every rule that is filled in, ignoring upper and lower case. */
    public boolean matches(Customer customer) {
        return matches(country, customer.getCountry())
                && matches(state, customer.getState())
                && matches(city, customer.getCity())
                && matches(position, customer.getPosition());
    }

    private static boolean matches(String rule, String value) {
        return rule == null || (value != null && rule.equalsIgnoreCase(value.trim()));
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public String getCountry() { return country; }
    public String getState() { return state; }
    public String getCity() { return city; }
    public String getPosition() { return position; }
}
