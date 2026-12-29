package site.easy.to.build.crm.service.email;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
public class EmailServiceImpl implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailServiceImpl.class);

    /** Keeps the reason short enough for a normal VARCHAR(255) column. */
    private static final int MAX_REASON = 255;

    private final JavaMailSender mailSender;
    private final String from;

    // The default sender is here because Maven uses the @ sign for filtering in application.properties.
    public EmailServiceImpl(JavaMailSender mailSender, @Value("${app.mail.from:no-reply@crm.local}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void sendText(String to, String subject, String text) throws EmailException {
        send(to, subject, text, false);
    }

    @Override
    public void sendHtml(String to, String subject, String html) throws EmailException {
        send(to, subject, html, true);
    }

    private void send(String to, String subject, String body, boolean isHtml) throws EmailException {
        String cleanTo = toOneLine(to);
        String cleanSubject = toOneLine(subject);
        try {
            checkInput(cleanTo, cleanSubject, body);

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(from);
            helper.setTo(cleanTo);
            helper.setSubject(cleanSubject);
            helper.setText(body, isHtml);
            mailSender.send(message);

            log.info("Email sent to {}, subject \"{}\"", cleanTo, cleanSubject);
        } catch (EmailException e) {
            logFailure(cleanTo, cleanSubject, e.getMessage());
            throw e;
        } catch (MailException | MessagingException e) {
            String reason = shortReason("Email could not be sent: " + e.getMessage());
            logFailure(cleanTo, cleanSubject, reason);
            throw new EmailException(reason, e);
        }
    }

    private static void checkInput(String to, String subject, String body) throws EmailException {
        if (to.isEmpty()) {
            throw new EmailException("The email address is missing.");
        }
        try {
            // Strict mode: also rejects an address without a domain, or two addresses in one string.
            new InternetAddress(to, true);
        } catch (AddressException e) {
            throw new EmailException(shortReason("The email address is not valid: " + to), e);
        }
        if (subject.isEmpty()) {
            throw new EmailException("The email subject is missing.");
        }
        if (body == null) {
            throw new EmailException("The email body is missing.");
        }
    }

    // The body is never logged, because it may contain private information.
    private static void logFailure(String to, String subject, String reason) {
        log.warn("Email to {} failed, subject \"{}\": {}", to, subject, reason);
    }

    /** Replaces line breaks with a space, so nobody can add extra email headers or log lines. */
    private static String toOneLine(String s) {
        return s == null ? "" : s.replaceAll("[\\r\\n]+", " ").trim();
    }

    private static String shortReason(String reason) {
        return reason.length() <= MAX_REASON ? reason : reason.substring(0, MAX_REASON);
    }
}
