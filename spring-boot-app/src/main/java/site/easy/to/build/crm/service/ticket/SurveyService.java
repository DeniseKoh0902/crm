package site.easy.to.build.crm.service.ticket;

import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSurvey;

import java.util.List;

/** Module 3, UC-14 Submit Satisfaction Survey. */
public interface SurveyService {

    String NOT_RESOLVED_MESSAGE = "You can rate the support after your ticket is resolved.";

    /**
     * Saves the rating of a ticket. A ticket can be rated only once.
     * @param rating the number of stars from the form, "1" to "5"
     * @param comment optional, at most 500 characters
     * @throws org.springframework.security.access.AccessDeniedException if it is not the customer's ticket
     * @throws IllegalArgumentException if it is not allowed; the message can be shown to the user
     */
    void submit(int ticketId, int customerId, String rating, String comment);

    /** The rating of a ticket, or null if it is not rated yet. */
    TicketSurvey getSurvey(int ticketId);

    /** True for resolved and closed tickets. */
    boolean isReadyToRate(Ticket ticket);

    /** All ratings, newest first. */
    List<TicketSurvey> getAllSurveys();

    /** The average rating with one decimal, e.g. "4.3", or null if there are no ratings. */
    String getAverageText(List<TicketSurvey> surveys);
}
