package site.easy.to.build.crm.service.email;

/** The message is a short reason that can be saved or logged. */
public class EmailException extends Exception {

    public EmailException(String reason) {
        super(reason);
    }

    public EmailException(String reason, Throwable cause) {
        super(reason, cause);
    }
}
