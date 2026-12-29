package site.easy.to.build.crm.service.email;

/** Sends emails for all modules. Save your change first, then send. */
public interface EmailService {

    void sendText(String to, String subject, String text) throws EmailException;

    void sendHtml(String to, String subject, String html) throws EmailException;
}
