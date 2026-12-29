package site.easy.to.build.crm.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** The customer's rating of one ticket (Module 3, UC-14 Submit Satisfaction Survey). Read-only once saved. */
@Entity
@Table(name = "ticket_survey")
public class TicketSurvey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @OneToOne
    @JoinColumn(name = "ticket_id", nullable = false, unique = true)
    private Ticket ticket;

    @Column(name = "rating", nullable = false)
    private int rating;             // 1 to 5

    @Column(name = "comment", length = 500)
    private String comment;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public TicketSurvey() {
    }

    public TicketSurvey(Ticket ticket, int rating, String comment, LocalDateTime createdAt) {
        this.ticket = ticket;
        this.rating = rating;
        this.comment = comment;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Ticket getTicket() { return ticket; }
    public int getRating() { return rating; }
    public String getComment() { return comment; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    /** Five star symbols for the pages: filled ones for the rating, empty ones for the rest. */
    public String getStars() {
        return "\u2605".repeat(rating) + "\u2606".repeat(5 - rating);
    }
}
