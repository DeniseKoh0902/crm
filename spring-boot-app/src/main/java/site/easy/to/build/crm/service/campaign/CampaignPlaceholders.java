package site.easy.to.build.crm.service.campaign;

import org.springframework.web.util.HtmlUtils;
import site.easy.to.build.crm.entity.Customer;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fills {{name}}, {{email}}, {{city}} and {{country}} in a template with one customer's details. */
public final class CampaignPlaceholders {

    public static final List<String> ALLOWED = List.of("name", "email", "city", "country");

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([^{}]*?)\\s*}}");

    private CampaignPlaceholders() {
    }

    /** The first placeholder that is not allowed, or null if all are. */
    public static String findUnknown(String html) {
        Matcher matcher = PLACEHOLDER.matcher(html == null ? "" : html);
        while (matcher.find()) {
            if (!ALLOWED.contains(matcher.group(1))) {
                return matcher.group(1);
            }
        }
        return null;
    }

    /** Values are escaped, so a customer's name cannot add HTML to the email. Missing values become empty. */
    public static String fill(String html, Customer customer) {
        return PLACEHOLDER.matcher(html == null ? "" : html).replaceAll(match -> {
            String value = switch (match.group(1)) {
                case "name" -> customer.getName();
                case "email" -> customer.getEmail();
                case "city" -> customer.getCity();
                case "country" -> customer.getCountry();
                default -> throw new IllegalArgumentException("Unknown placeholder: " + match.group(1));
            };
            return Matcher.quoteReplacement(value == null ? "" : HtmlUtils.htmlEscape(value, "UTF-8"));
        });
    }
}
