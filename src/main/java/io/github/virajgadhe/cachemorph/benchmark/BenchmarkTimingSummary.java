package io.github.virajgadhe.cachemorph.benchmark;

import java.util.List;
import java.util.Objects;

public final class BenchmarkTimingSummary {

    private final List<Long> executionTimeSamplesNanos;

    public BenchmarkTimingSummary(List<Long> executionTimeSamplesNanos) {

        Objects.requireNonNull(
                executionTimeSamplesNanos,
                "Execution time samples cannot be null");

        if (executionTimeSamplesNanos.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one execution time sample is required");
        }

        for (Long sample : executionTimeSamplesNanos) {
            if (sample == null || sample < 0) {
                throw new IllegalArgumentException(
                        "Execution time samples cannot be null or negative");
            }
        }

        this.executionTimeSamplesNanos = List.copyOf(executionTimeSamplesNanos);
    }

    public List<Long> getExecutionTimeSamplesNanos() {
        return executionTimeSamplesNanos;
    }

    public int getSampleCount() {
        return executionTimeSamplesNanos.size();
    }

    public double getMeanExecutionTimeNanos() {
        return executionTimeSamplesNanos.stream()
                .mapToDouble(Long::doubleValue)
                .average()
                .orElseThrow();
    }

    public double getMedianExecutionTimeNanos() {

        long[] sortedSamples = executionTimeSamplesNanos.stream()
                .mapToLong(Long::longValue)
                .sorted()
                .toArray();

        int middle = sortedSamples.length / 2;

        if (sortedSamples.length % 2 == 1) {
            return sortedSamples[middle];
        }

        return ((double) sortedSamples[middle - 1]
                + sortedSamples[middle]) / 2.0;
    }

    public long getMinimumExecutionTimeNanos() {
        return executionTimeSamplesNanos.stream()
                .mapToLong(Long::longValue)
                .min()
                .orElseThrow();
    }

    public long getMaximumExecutionTimeNanos() {
        return executionTimeSamplesNanos.stream()
                .mapToLong(Long::longValue)
                .max()
                .orElseThrow();
    }
}
