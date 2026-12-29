package site.easy.to.build.crm.service.email;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Unit tests for the shared email service (no mail server needed). */
class EmailServiceImplTest {

    private static final String FROM = "no-reply@crm.local";
    private static final String TO = "customer@example.com";

    private JavaMailSender mailSender;
    private EmailServiceImpl service;

    @BeforeEach
    void setUp() {
        mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        service = new EmailServiceImpl(mailSender, FROM);
    }

    @Test
    void textEmailIsSentAsPlainTextInUtf8() throws Exception {
        service.sendText(TO, "Ticket update", "Harga: 5 € 你好");

        MimeMessage message = sentMessage();
        assertThat(message.getContentType()).startsWith("text/plain").contains("UTF-8");
        assertThat(message.getContent()).isEqualTo("Harga: 5 € 你好");
    }

    @Test
    void htmlEmailIsSentAsHtmlInUtf8() throws Exception {
        service.sendHtml(TO, "Ticket update", "<p>Hello</p>");

        MimeMessage message = sentMessage();
        assertThat(message.getContentType()).startsWith("text/html").contains("UTF-8");
        assertThat(message.getContent()).isEqualTo("<p>Hello</p>");
    }

    @Test
    void senderReceiverAndSubjectAreCorrect() throws Exception {
        service.sendText(TO, "Ticket update", "Hello");

        MimeMessage message = sentMessage();
        assertThat(message.getFrom()).extracting(Object::toString).containsExactly(FROM);
        assertThat(message.getRecipients(Message.RecipientType.TO)).extracting(Object::toString).containsExactly(TO);
        assertThat(message.getSubject()).isEqualTo("Ticket update");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void blankAddressIsRejected(String to) {
        assertThatThrownBy(() -> service.sendText(to, "Ticket update", "Hello"))
                .isInstanceOf(EmailException.class)
                .hasMessage("The email address is missing.");
        verifyNothingSent();
    }

    @ParameterizedTest
    @ValueSource(strings = {"customer@", "@example.com", "two words@example.com", "a@example.com, b@example.com"})
    void invalidAddressIsRejected(String to) {
        assertThatThrownBy(() -> service.sendText(to, "Ticket update", "Hello"))
                .isInstanceOf(EmailException.class)
                .hasMessage("The email address is not valid: " + to);
        verifyNothingSent();
    }

    @Test
    void addressWithoutDomainIsRejected() {
        assertThatThrownBy(() -> service.sendText("abc", "Ticket update", "Hello"))
                .isInstanceOf(EmailException.class)
                .hasMessage("The email address is not valid: abc");
        verifyNothingSent();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\r\n"})
    void blankSubjectIsRejected(String subject) {
        assertThatThrownBy(() -> service.sendText(TO, subject, "Hello"))
                .isInstanceOf(EmailException.class)
                .hasMessage("The email subject is missing.");
        verifyNothingSent();
    }

    @Test
    void missingBodyIsRejected() {
        assertThatThrownBy(() -> service.sendHtml(TO, "Ticket update", null))
                .isInstanceOf(EmailException.class)
                .hasMessage("The email body is missing.");
        verifyNothingSent();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ticket\r\nupdate", "Ticket\nupdate", "Ticket\rupdate"})
    void lineBreakInSubjectBecomesOneSpace(String subject) throws Exception {
        service.sendText(TO, subject, "Hello");

        assertThat(sentMessage().getSubject()).isEqualTo("Ticket update");
    }

    @Test
    void mailServerErrorKeepsReasonAndCause() {
        MailSendException error = new MailSendException("Mail server connection failed");
        doThrow(error).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> service.sendText(TO, "Ticket update", "Hello"))
                .isInstanceOf(EmailException.class)
                .hasMessage("Email could not be sent: Mail server connection failed")
                .hasCause(error);
    }

    /** A wrong app.mail.from value gives a MessagingException, not a MailException. */
    @Test
    void messagingErrorIsAlsoAnEmailException() {
        EmailServiceImpl wrongSender = new EmailServiceImpl(mailSender, "not valid@");

        Throwable thrown = catchThrowable(() -> wrongSender.sendText(TO, "Ticket update", "Hello"));

        assertThat(thrown).isInstanceOf(EmailException.class).hasCauseInstanceOf(MessagingException.class);
        verifyNothingSent();
    }

    @Test
    void longReasonIsCutTo255Characters() {
        doThrow(new MailSendException("x".repeat(500))).when(mailSender).send(any(MimeMessage.class));

        Throwable thrown = catchThrowable(() -> service.sendText(TO, "Ticket update", "Hello"));

        assertThat(thrown).isInstanceOf(EmailException.class);
        assertThat(thrown.getMessage()).hasSize(255);
    }

    private MimeMessage sentMessage() throws Exception {
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(1)).send(sent.capture());
        MimeMessage message = sent.getValue();
        message.saveChanges(); // the real mail sender does this, it fills in the content type
        return message;
    }

    private void verifyNothingSent() {
        verify(mailSender, never()).send(any(MimeMessage.class));
    }
}
