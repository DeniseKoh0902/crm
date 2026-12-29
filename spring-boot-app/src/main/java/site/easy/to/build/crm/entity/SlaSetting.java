package site.easy.to.build.crm.entity;

import jakarta.persistence.*;

/** SLA hours of one ticket priority (Module 3, UC-12 Set SLA Deadline). */
@Entity
@Table(name = "sla_setting")
public class SlaSetting {

    @Id
    @Column(name = "priority", length = 50)
    private String priority;

    @Column(name = "hours", nullable = false)
    private int hours;

    public SlaSetting() {
    }

    public SlaSetting(String priority, int hours) {
        this.priority = priority;
        this.hours = hours;
    }

    public String getPriority() { return priority; }
    public int getHours() { return hours; }
}
