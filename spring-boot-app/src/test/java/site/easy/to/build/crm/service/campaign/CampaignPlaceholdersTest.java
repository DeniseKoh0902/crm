package site.easy.to.build.crm.service.campaign;

import org.junit.jupiter.api.Test;
import site.easy.to.build.crm.entity.Customer;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit tests for filling template placeholders, UC-21 step 7. */
class CampaignPlaceholdersTest {

    @Test
    void fillsEveryAllowedPlaceholder() {
        assertThat(CampaignPlaceholders.fill("Hi {{name}} ({{ email }}), {{city}}, {{country}}", customer("Ali", "KL")))
                .isEqualTo("Hi Ali (ali@example.com), KL, Malaysia");
    }

    @Test
    void missingValueBecomesEmpty() {
        assertThat(CampaignPlaceholders.fill("[{{city}}]", customer("Ali", null))).isEqualTo("[]");
    }

    @Test
    void customerDetailsCannotAddHtmlOrBreakTheReplacement() {
        assertThat(CampaignPlaceholders.fill("{{name}}", customer("<script>$1\\</script>", null)))
                .isEqualTo("&lt;script&gt;$1\\&lt;/script&gt;");
    }

    @Test
    void findsTheFirstUnknownPlaceholder() {
        assertThat(CampaignPlaceholders.findUnknown("{{name}} {{xyz}} {{abc}}")).isEqualTo("xyz");
        assertThat(CampaignPlaceholders.findUnknown("<style>a{b:c}</style>{{name}}")).isNull();
        assertThat(CampaignPlaceholders.findUnknown(null)).isNull();
    }

    private static Customer customer(String name, String city) {
        Customer c = new Customer();
        c.setName(name);
        c.setEmail("ali@example.com");
        c.setCity(city);
        c.setCountry("Malaysia");
        return c;
    }
}
