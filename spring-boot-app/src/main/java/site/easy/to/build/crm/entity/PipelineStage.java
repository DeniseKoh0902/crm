package site.easy.to.build.crm.entity;

/**
 * Provisional Sales Pipeline stages. Keep this list central so the group can
 * revise it after agreeing on the sales process.
 */
public enum PipelineStage {
    NEW,
    QUALIFIED,
    PROPOSAL,
    NEGOTIATION,
    WON,
    LOST;

    public static PipelineStage fromValue(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Pipeline stage is required");
        }

        try {
            return PipelineStage.valueOf(value.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported pipeline stage: " + value, exception);
        }
    }
}
