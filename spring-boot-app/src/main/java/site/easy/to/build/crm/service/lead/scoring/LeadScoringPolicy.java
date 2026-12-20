package site.easy.to.build.crm.service.lead.scoring;

import java.time.Duration;

/**
 * Central place for adjusting the approved Lead Priority Score weights and
 * activity windows. The maximum possible score is 100.
 */
public final class LeadScoringPolicy {
    public static final int MAX_SCORE = 100;

    public static final int SCHEDULED_STATUS_POINTS = 40;
    public static final int MEETING_TO_SCHEDULE_STATUS_POINTS = 30;
    public static final int ASSIGN_TO_SALES_STATUS_POINTS = 20;

    public static final int PHONE_POINTS = 15;
    public static final int CUSTOMER_EMAIL_POINTS = 15;

    public static final int ACTIVITY_WITHIN_7_DAYS_POINTS = 30;
    public static final int ACTIVITY_8_TO_30_DAYS_POINTS = 20;
    public static final int ACTIVITY_31_TO_90_DAYS_POINTS = 10;

    public static final Duration RECENT_ACTIVITY_WINDOW = Duration.ofDays(7);
    public static final Duration ACTIVITY_30_DAY_WINDOW = Duration.ofDays(30);
    public static final Duration ACTIVITY_90_DAY_WINDOW = Duration.ofDays(90);

    private LeadScoringPolicy() {
    }
}
