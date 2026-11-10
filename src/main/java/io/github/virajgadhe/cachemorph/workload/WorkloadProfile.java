package io.github.virajgadhe.cachemorph.workload;

import java.util.Map;
import java.util.Objects;

public final class WorkloadProfile<K> {

    private final long requestCount;
    private final long readCount;
    private final long writeCount;
    private final long hitCount;
    private final long missCount;
    private final long insertCount;
    private final long updateCount;
    private final Map<K, Long> keyFrequencies;

    public WorkloadProfile(
            long requestCount,
            long readCount,
            long writeCount,
            long hitCount,
            long missCount,
            long insertCount,
            long updateCount,
            Map<K, Long> keyFrequencies) {

        Objects.requireNonNull(
                keyFrequencies,
                "Key frequencies cannot be null");

        requireNonNegative(requestCount, "Request count");
        requireNonNegative(readCount, "Read count");
        requireNonNegative(writeCount, "Write count");
        requireNonNegative(hitCount, "Hit count");
        requireNonNegative(missCount, "Miss count");
        requireNonNegative(insertCount, "Insert count");
        requireNonNegative(updateCount, "Update count");

        long calculatedReadCount = checkedSum(
                hitCount,
                missCount,
                "Read outcome count");

        long calculatedWriteCount = checkedSum(
                insertCount,
                updateCount,
                "Write outcome count");

        if (calculatedReadCount != readCount) {
            throw new IllegalArgumentException(
                    "HIT and MISS counts must add up to the read count");
        }

        if (calculatedWriteCount != writeCount) {
            throw new IllegalArgumentException(
                    "INSERT and UPDATE counts must add up to the write count");
        }

        long calculatedRequestCount = checkedSum(
                readCount,
                writeCount,
                "Request count");

        if (calculatedRequestCount != requestCount) {
            throw new IllegalArgumentException(
                    "Read and write counts must add up to the request count");
        }

        Map<K, Long> frequencyCopy = Map.copyOf(keyFrequencies);

        long frequencyTotal = 0;

        for (Map.Entry<K, Long> entry : frequencyCopy.entrySet()) {

            Long frequency = entry.getValue();

            if (frequency <= 0) {
                throw new IllegalArgumentException(
                        "Key frequencies must be positive");
            }

            frequencyTotal = checkedSum(
                    frequencyTotal,
                    frequency,
                    "Total key frequency");
        }

        if (frequencyTotal != requestCount) {
            throw new IllegalArgumentException(
                    "Key frequencies must add up to the request count");
        }

        this.requestCount = requestCount;
        this.readCount = readCount;
        this.writeCount = writeCount;
        this.hitCount = hitCount;
        this.missCount = missCount;
        this.insertCount = insertCount;
        this.updateCount = updateCount;
        this.keyFrequencies = frequencyCopy;
    }

    public long getRequestCount() {
        return requestCount;
    }

    public long getReadCount() {
        return readCount;
    }

    public long getWriteCount() {
        return writeCount;
    }

    public long getHitCount() {
        return hitCount;
    }

    public long getMissCount() {
        return missCount;
    }

    public long getInsertCount() {
        return insertCount;
    }

    public long getUpdateCount() {
        return updateCount;
    }

    public int getUniqueKeyCount() {
        return keyFrequencies.size();
    }

    public Map<K, Long> getKeyFrequencies() {
        return keyFrequencies;
    }

    public double getReuseRate() {

        if (requestCount == 0) {
            return 0.0;
        }

        return (double) (requestCount - getUniqueKeyCount())
                / requestCount;
    }

    private static void requireNonNegative(long value, String name) {

        if (value < 0) {
            throw new IllegalArgumentException(
                    name + " cannot be negative");
        }
    }

    private static long checkedSum(long first, long second, String name) {

        try {
            return Math.addExact(first, second);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(
                    name + " exceeds the supported numeric range",
                    exception);
        }
    }
}
