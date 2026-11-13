package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.workload.WorkloadClassification;
import io.github.virajgadhe.cachemorph.workload.WorkloadProfile;

import java.util.Objects;

public record WorkloadProfileHistoryRecord<K>(
        long eventSequence,
        WorkloadProfile<K> profile,
        WorkloadClassification classification) {

    public WorkloadProfileHistoryRecord {
        if (eventSequence <= 0) {
            throw new IllegalArgumentException("Event sequence must be positive");
        }

        Objects.requireNonNull(profile);
        Objects.requireNonNull(classification);
    }
}
