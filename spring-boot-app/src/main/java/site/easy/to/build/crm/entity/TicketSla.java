package site.easy.to.build.crm.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** The SLA deadline of one ticket (Module 3, UC-12 Set SLA Deadline). No row means no deadline. */
@Entity
@Table(name = "ticket_sla")
public class TicketSla {

    @Id
    @Column(name = "ticket_id")
    private int ticketId;       // same id as the ticket, not generated

    @Column(name = "deadline", nullable = false)
    private LocalDateTime deadline;

    public TicketSla() {
    }

    public TicketSla(int ticketId, LocalDateTime deadline) {
        this.ticketId = ticketId;
        this.deadline = deadline;
    }

    public int getTicketId() { return ticketId; }
    public LocalDateTime getDeadline() { return deadline; }
}
