package site.easy.to.build.crm.osgi.api;

import java.util.Objects;

/** Small immutable demo DTO, deliberately independent of the CRM's JPA entities. */
public record PipelineLeadSnapshot(String name, String stage) {
    public PipelineLeadSnapshot {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(stage, "stage");
    }
}
