package site.easy.to.build.crm.service.ticket;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSurvey;
import site.easy.to.build.crm.repository.TicketRepository;
import site.easy.to.build.crm.repository.TicketSurveyRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

@Service
public class SurveyServiceImpl implements SurveyService {

    private static final int MAX_COMMENT = 500;
    private static final String ALREADY_RATED = "You have already rated this ticket.";

    private final TicketSurveyRepository surveyRepository;
    private final TicketRepository ticketRepository;

    public SurveyServiceImpl(TicketSurveyRepository surveyRepository, TicketRepository ticketRepository) {
        this.surveyRepository = surveyRepository;
        this.ticketRepository = ticketRepository;
    }

    @Override
    public void submit(int ticketId, int customerId, String rating, String comment) {
        Ticket ticket = ticketRepository.findByTicketId(ticketId);
        if (ticket == null || ticket.getCustomer() == null
                || !Objects.equals(ticket.getCustomer().getCustomerId(), customerId)) {
            throw new AccessDeniedException("This ticket does not belong to the customer.");
        }
        if (getSurvey(ticketId) != null) {
            throw new IllegalArgumentException(ALREADY_RATED);
        }
        if (!isReadyToRate(ticket)) {
            throw new IllegalArgumentException(NOT_RESOLVED_MESSAGE);
        }
        if (rating == null || !rating.matches("[1-5]")) {
            throw new IllegalArgumentException("Please select a rating from 1 to 5 stars.");
        }
        String cleanComment = cleanComment(comment);

        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        try {
            surveyRepository.saveAndFlush(new TicketSurvey(ticket, Integer.parseInt(rating), cleanComment, now));
        } catch (DataIntegrityViolationException e) {
            // Two submits at the same time: the unique key let only the first one in
            throw new IllegalArgumentException(ALREADY_RATED, e);
        }
    }

    @Override
    public TicketSurvey getSurvey(int ticketId) {
        return surveyRepository.findByTicketTicketId(ticketId);
    }

    @Override
    public boolean isReadyToRate(Ticket ticket) {
        return "resolved".equals(ticket.getStatus()) || "closed".equals(ticket.getStatus());
    }

    @Override
    public List<TicketSurvey> getAllSurveys() {
        return surveyRepository.findAllByOrderByCreatedAtDescIdDesc();
    }

    @Override
    public String getAverageText(List<TicketSurvey> surveys) {
        if (surveys.isEmpty()) {
            return null;
        }
        int total = surveys.stream().mapToInt(TicketSurvey::getRating).sum();
        return BigDecimal.valueOf(total)
                .divide(BigDecimal.valueOf(surveys.size()), 1, RoundingMode.HALF_UP)
                .toString();
    }

    private static String cleanComment(String comment) {
        if (comment == null) {
            return null;
        }
        // A form sends a line break as two characters, but the browser counts it as one
        String clean = comment.replace("\r\n", "\n").trim();
        if (clean.isEmpty()) {
            return null;
        }
        if (clean.length() > MAX_COMMENT) {
            throw new IllegalArgumentException("The comment cannot be longer than " + MAX_COMMENT + " characters.");
        }
        return clean;
    }
}
