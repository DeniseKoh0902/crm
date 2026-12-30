package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import site.easy.to.build.crm.entity.Lead;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests the status list of the lead forms (Module 2, UC-7) by rendering only its options. */
class LeadStatusOptionsTest {

    // A lead saved as "Scheduled" keeps that spelling, so opening and saving the form does not change the status
    @ParameterizedTest
    @CsvSource({"Scheduled, Scheduled", "scheduled, scheduled", "meeting-to-schedule, meeting-to-schedule",
            "assign-to-sales, assign-to-sales", "archived, archived", "success, success"})
    void updateFormSelectsTheStoredStatus(String stored, String selected) {
        assertThat(selectedValues(render("lead/update-lead", stored))).containsExactly(selected);
    }

    @Test
    void bothFormsOfferScheduled() {
        assertThat(render("lead/update-lead", "archived")).contains("value=\"scheduled\">Scheduled</option>");
        assertThat(render("lead/create-lead", null)).contains("value=\"scheduled\">Scheduled</option>");
    }

    private String render(String template, String status) {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        Lead lead = new Lead();
        lead.setStatus(status);
        Context context = new Context();
        context.setVariable("lead", lead);
        return engine.process(template, Set.of("select#status/option"), context);
    }

    private List<String> selectedValues(String html) {
        return Pattern.compile("<option[^>]*>").matcher(html).results().map(match -> match.group())
                .filter(option -> option.contains("selected"))
                .map(option -> option.replaceAll(".*value=\"([^\"]*)\".*", "$1")).toList();
    }
}
