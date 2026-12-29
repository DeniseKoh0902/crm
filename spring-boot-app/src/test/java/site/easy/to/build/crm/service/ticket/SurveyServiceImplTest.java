package site.easy.to.build.crm.service.ticket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSurvey;
import site.easy.to.build.crm.repository.TicketRepository;
import site.easy.to.build.crm.repository.TicketSurveyRepository;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Unit tests for Module 3, UC-14 (no database needed). */
class SurveyServiceImplTest {

    private static final int OWNER = 7;
    private static final int OTHER_CUSTOMER = 8;
    private static final String ALREADY_RATED = "You have already rated this ticket.";
    private static final String NOT_RESOLVED = "You can rate the support after your ticket is resolved.";
    private static final String WRONG_RATING = "Please select a rating from 1 to 5 stars.";
    private static final String TOO_LONG = "The comment cannot be longer than 500 characters.";

    private TicketSurveyRepository surveyRepository;
    private Ticket ticket;
    private SurveyServiceImpl service;

    @BeforeEach
    void setUp() {
        surveyRepository = mock(TicketSurveyRepository.class);
        TicketRepository ticketRepository = mock(TicketRepository.class);
        Customer customer = new Customer();
        customer.setCustomerId(OWNER);
        ticket = new Ticket("Printer", "Broken", "resolved", "low", null, null, customer, LocalDateTime.now());
        ticket.setTicketId(5);
        when(ticketRepository.findByTicketId(5)).thenReturn(ticket);
        service = new SurveyServiceImpl(surveyRepository, ticketRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "2", "3", "4", "5"})
    void everyRatingFrom1To5IsSaved(String rating) {
        service.submit(5, OWNER, rating, "  Good help  ");

        TicketSurvey saved = saved();
        assertThat(saved.getTicket()).isSameAs(ticket);
        assertThat(saved.getRating()).isEqualTo(Integer.parseInt(rating));
        assertThat(saved.getComment()).isEqualTo("Good help");
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    void closedTicketCanBeRated() {
        ticket.setStatus("closed");
        service.submit(5, OWNER, "4", null);
        assertThat(saved().getRating()).isEqualTo(4);
    }

    @Test
    void unknownTicketAndWrongCustomerAreDenied() {
        assertThatThrownBy(() -> service.submit(99, OWNER, "4", null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.submit(5, OTHER_CUSTOMER, "4", null)).isInstanceOf(AccessDeniedException.class);
        verify(surveyRepository, never()).saveAndFlush(any());
    }

    @Test
    void ratedTicketCannotBeRatedAgain() {
        alreadyRated();
        assertRejected("4", null, ALREADY_RATED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"open", "assigned", "in-progress", "on-hold", "pending-customer-response", "escalated", "reopened", "archived"})
    void otherStatusesCannotBeRated(String status) {
        ticket.setStatus(status);
        assertThat(service.isReadyToRate(ticket)).isFalse();
        assertRejected("4", null, NOT_RESOLVED);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "0", "6", "-1", "4.5", "abc", "55"})
    void wrongRatingIsRejected(String rating) {
        assertRejected(rating, null, WRONG_RATING);
    }

    /** Every rule is broken at first, then they are repaired one by one. */
    @Test
    void checksRunInTheAgreedOrder() {
        String longComment = "a".repeat(501);
        ticket.setStatus("open");
        alreadyRated();

        assertThatThrownBy(() -> service.submit(5, OTHER_CUSTOMER, "9", longComment)).isInstanceOf(AccessDeniedException.class);
        assertRejected("9", longComment, ALREADY_RATED);
        when(surveyRepository.findByTicketTicketId(5)).thenReturn(null);
        assertRejected("9", longComment, NOT_RESOLVED);
        ticket.setStatus("resolved");
        assertRejected("9", longComment, WRONG_RATING);
        assertRejected("4", longComment, TOO_LONG);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\r\n \r\n"})
    void blankCommentIsSavedAsNull(String comment) {
        service.submit(5, OWNER, "4", comment);
        assertThat(saved().getComment()).isNull();
    }

    @Test
    void commentOf500CharactersIsSavedAnd501IsRejected() {
        assertRejected("4", "a".repeat(501), TOO_LONG);

        service.submit(5, OWNER, "4", "a".repeat(500));
        assertThat(saved().getComment()).hasSize(500);
    }

    @Test
    void lineBreakCountsAsOneCharacter() {
        assertRejected("4", "a".repeat(250) + "\r\n" + "b".repeat(250), TOO_LONG);

        service.submit(5, OWNER, "4", "a".repeat(250) + "\r\n" + "b".repeat(249));
        assertThat(saved().getComment()).hasSize(500).contains("a\nb");
    }

    /** Both submits pass the "not rated yet" check, then the unique key rejects the second one. */
    @Test
    void secondOfTwoSubmitsAtTheSameTimeIsRejected() {
        when(surveyRepository.saveAndFlush(any()))
                .thenAnswer(call -> call.getArgument(0))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry"));

        service.submit(5, OWNER, "5", null);

        assertThatThrownBy(() -> service.submit(5, OWNER, "1", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(ALREADY_RATED);
    }

    @Test
    void averageHasOneDecimalAndRoundsHalfUp() {
        assertThat(service.getAverageText(surveys(4))).isEqualTo("4.0");
        assertThat(service.getAverageText(surveys(4, 4, 5))).isEqualTo("4.3");     // 4.333
        assertThat(service.getAverageText(surveys(5, 5, 4))).isEqualTo("4.7");     // 4.666
        assertThat(service.getAverageText(surveys(4, 4, 4, 5))).isEqualTo("4.3");  // 4.25
    }

    @Test
    void noRatingsHaveNoAverage() {
        assertThat(service.getAverageText(List.of())).isNull();
    }

    @Test
    void starsShowTheRating() {
        assertThat(surveys(4).get(0).getStars()).isEqualTo("\u2605\u2605\u2605\u2605\u2606");
    }

    private void alreadyRated() {
        when(surveyRepository.findByTicketTicketId(5)).thenReturn(new TicketSurvey(ticket, 5, null, LocalDateTime.now()));
    }

    private void assertRejected(String rating, String comment, String message) {
        assertThatThrownBy(() -> service.submit(5, OWNER, rating, comment))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(message);
        verify(surveyRepository, never()).saveAndFlush(any());
    }

    private TicketSurvey saved() {
        ArgumentCaptor<TicketSurvey> saved = ArgumentCaptor.forClass(TicketSurvey.class);
        verify(surveyRepository).saveAndFlush(saved.capture());
        return saved.getValue();
    }

    private List<TicketSurvey> surveys(Integer... ratings) {
        return Arrays.stream(ratings).map(r -> new TicketSurvey(ticket, r, null, LocalDateTime.now())).toList();
    }
}
