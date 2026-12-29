package site.easy.to.build.crm.service.lead;

/** Gives every lead a score from 0 to 100, so staff can start with the most promising leads (UC-7). */
public interface LeadScoringService {

    /**
     * Calculates the score of one lead, saves it with the time, and returns it.
     * @throws java.util.NoSuchElementException if the lead does not exist
     */
    int calculateScore(int leadId);

    /** Recalculates all leads of a customer. Used when the phone or email that the leads use may have changed. */
    void recalculateForCustomer(int customerId);

    /**
     * Recalculates the next 100 leads after the given lead ID. Start with 0.
     * @return the last lead ID of this batch, or 0 when there are no more leads
     */
    int refreshBatch(int afterLeadId);
}
