package site.easy.to.build.crm.entity;

/** Module 2: the six stages of a lead in the sales pipeline. */
public enum PipelineStage {
    NEW, QUALIFIED, PROPOSAL, NEGOTIATION, WON, LOST;

    /** Open leads are still being worked on. WON and LOST are outcomes. */
    public boolean isOpen() {
        return this != WON && this != LOST;
    }
}
