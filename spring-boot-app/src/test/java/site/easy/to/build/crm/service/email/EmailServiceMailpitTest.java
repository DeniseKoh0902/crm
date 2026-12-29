package site.easy.to.build.crm.service.email;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

/**
 * Really sends two emails to Mailpit on localhost:1025 (no Spring context, no database).
 * Runs only when MAIL_TEST is "true". See the emails at http://localhost:8025.
 */
@EnabledIfEnvironmentVariable(named = "MAIL_TEST", matches = "true")
class EmailServiceMailpitTest {

    private EmailService service;

    @BeforeEach
    void setUp() {
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost("localhost");
        mailSender.setPort(1025);
        Properties properties = mailSender.getJavaMailProperties();
        properties.put("mail.smtp.connectiontimeout", "5000");
        properties.put("mail.smtp.timeout", "5000");
        properties.put("mail.smtp.writetimeout", "5000");
        service = new EmailServiceImpl(mailSender, "no-reply@crm.local");
    }

    // An EmailException makes the test fail, so no assert is needed.
    @Test
    void sendsTextEmail() throws EmailException {
        service.sendText("customer@example.com", "CRM text test", "Hello from the CRM.");
    }

    @Test
    void sendsHtmlEmail() throws EmailException {
        service.sendHtml("customer@example.com", "CRM HTML test", "<h1>Hello</h1><p>From the CRM.</p>");
    }
}
