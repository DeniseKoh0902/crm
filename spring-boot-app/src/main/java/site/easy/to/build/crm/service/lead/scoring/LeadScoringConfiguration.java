package site.easy.to.build.crm.service.lead.scoring;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class LeadScoringConfiguration {
    @Bean
    public Clock leadScoringClock() {
        return Clock.systemDefaultZone();
    }
}
