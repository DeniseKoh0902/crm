package site.easy.to.build.crm.entity;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit tests for the Module 2 fields of a lead (no database needed). */
class LeadTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void newLeadStartsAsNewWithNoScore() {
        Lead lead = new Lead();

        assertThat(lead.getPipelineStage()).isEqualTo(PipelineStage.NEW);
        assertThat(lead.getLeadScore()).isZero();
        assertThat(lead.getScoreUpdatedAt()).isNull();
        assertThat(lead.getLostReason()).isNull();
    }

    @Test
    void estimatedValueAndCloseDateAreOptional() {
        assertThat(messagesFor(null)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "0.01", "1500.5", "9999999999.99"})
    void estimatedValueAcceptsValidAmounts(String value) {
        assertThat(messagesFor(new BigDecimal(value))).isEmpty();
    }

    @Test
    void estimatedValueRejectsNegativeAmount() {
        assertThat(messagesFor(new BigDecimal("-0.01")))
                .containsExactly("Estimated Value must be 0.00 or more");
    }

    @ParameterizedTest
    @ValueSource(strings = {"10000000000", "10000000000.00", "1.001"})
    void estimatedValueRejectsTooManyDigits(String value) {
        assertThat(messagesFor(new BigDecimal(value)))
                .containsExactly("Estimated Value can have at most 10 digits before the decimal point and 2 after");
    }

    private List<String> messagesFor(BigDecimal estimatedValue) {
        Lead lead = new Lead();
        lead.setName("Website project");
        lead.setStatus("assign-to-sales");
        lead.setEstimatedValue(estimatedValue);
        return validator.validate(lead).stream().map(ConstraintViolation::getMessage).toList();
    }
}
