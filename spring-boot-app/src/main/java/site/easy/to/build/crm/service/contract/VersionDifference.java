package site.easy.to.build.crm.service.contract;

import java.util.Objects;

/** One field of a contract in two versions. */
public record VersionDifference(String field, String first, String second) {

    public boolean isChanged() {
        return !Objects.equals(first, second);
    }
}
