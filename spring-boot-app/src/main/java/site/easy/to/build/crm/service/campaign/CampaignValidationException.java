package site.easy.to.build.crm.service.campaign;

import java.util.Map;

/** The form is not valid. Holds one message for each wrong field, so the page can show it beside the field. */
public class CampaignValidationException extends RuntimeException {

    private final Map<String, String> errors;

    public CampaignValidationException(Map<String, String> errors) {
        super(String.join(" ", errors.values()));
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> getErrors() { return errors; }
}
