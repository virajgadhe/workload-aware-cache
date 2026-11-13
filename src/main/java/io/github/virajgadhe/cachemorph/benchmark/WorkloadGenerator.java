package io.github.virajgadhe.cachemorph.benchmark;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.IntSupplier;

public final class WorkloadGenerator {

    private WorkloadGenerator() {
    }

    public static List<CacheOperation<String, Integer>> uniformAccess(
            int operationCount,
            int keySpaceSize,
            long seed) {

        validateDimensions(operationCount, keySpaceSize);

        Random random = new Random(seed);

        return generate(
                operationCount,
                keySpaceSize,
                () -> random.nextInt(keySpaceSize));
    }

    public static List<CacheOperation<String, Integer>> hotKeyAccess(
            int operationCount,
            int keySpaceSize,
            int hotKeyCount,
            double hotKeyProbability,
            long seed) {

        validateDimensions(operationCount, keySpaceSize);
        validateHotKeyConfiguration(
                keySpaceSize,
                hotKeyCount,
                hotKeyProbability);

        Random random = new Random(seed);

        return generate(
                operationCount,
                keySpaceSize,
                () -> chooseHotKey(
                        random,
                        keySpaceSize,
                        hotKeyCount,
                        hotKeyProbability));
    }

    public static List<CacheOperation<String, Integer>> sequentialAccess(
            int operationCount,
            int keySpaceSize) {

        validateDimensions(operationCount, keySpaceSize);

        return generate(
                operationCount,
                keySpaceSize,
                new IntSupplier() {
                    private int nextKey;

                    @Override
                    public int getAsInt() {
                        int key = nextKey;
                        nextKey = (nextKey + 1) % keySpaceSize;
                        return key;
                    }
                });
    }

    public static List<CacheOperation<String, Integer>> phaseChangingAccess(
            int operationCount,
            int keySpaceSize,
            double hotKeyProbability,
            long seed) {

        validateDimensions(operationCount, keySpaceSize);

        if (operationCount < 3) {
            throw new IllegalArgumentException(
                    "Phase-changing workload requires at least three operations");
        }

        if (keySpaceSize < 2) {
            throw new IllegalArgumentException(
                    "Phase-changing workload requires at least two keys");
        }

        validateHotKeyConfiguration(
                keySpaceSize,
                1,
                hotKeyProbability);

        Random random = new Random(seed);
        Set<Integer> initializedKeys = new HashSet<>();
        List<CacheOperation<String, Integer>> operations =
                new ArrayList<>(operationCount);

        int uniformPhaseEnd = operationCount / 3;
        int hotKeyPhaseEnd = (int) ((long) operationCount * 2 / 3);

        for (int i = 0; i < operationCount; i++) {

            int keyIndex;

            if (i < uniformPhaseEnd) {
                keyIndex = random.nextInt(keySpaceSize);
            } else if (i < hotKeyPhaseEnd) {
                keyIndex = chooseHotKey(
                        random,
                        keySpaceSize,
                        1,
                        hotKeyProbability);
            } else {
                keyIndex = (i - hotKeyPhaseEnd) % keySpaceSize;
            }

            addAccess(operations, initializedKeys, keyIndex);
        }

        return List.copyOf(operations);
    }

    public static List<CacheOperation<String, Integer>> distinctInserts(
            int operationCount) {

        validateOperationCount(operationCount);

        List<CacheOperation<String, Integer>> operations =
                new ArrayList<>(operationCount);

        for (int i = 0; i < operationCount; i++) {
            operations.add(CacheOperation.put("K" + i, i));
        }

        return List.copyOf(operations);
    }

    public static List<CacheOperation<String, Integer>> coldMisses(
            int operationCount) {

        validateOperationCount(operationCount);

        List<CacheOperation<String, Integer>> operations =
                new ArrayList<>(operationCount);

        for (int i = 0; i < operationCount; i++) {
            operations.add(CacheOperation.get("M" + i));
        }

        return List.copyOf(operations);
    }

    private static List<CacheOperation<String, Integer>> generate(
            int operationCount,
            int keySpaceSize,
            IntSupplier keySelector) {

        Set<Integer> initializedKeys = new HashSet<>();
        List<CacheOperation<String, Integer>> operations =
                new ArrayList<>(operationCount);

        for (int i = 0; i < operationCount; i++) {
            int keyIndex = keySelector.getAsInt();

            if (keyIndex < 0 || keyIndex >= keySpaceSize) {
                throw new IllegalStateException(
                        "Generated key is outside the configured key space");
            }

            addAccess(operations, initializedKeys, keyIndex);
        }

        return List.copyOf(operations);
    }

    private static void addAccess(
            List<CacheOperation<String, Integer>> operations,
            Set<Integer> initializedKeys,
            int keyIndex) {

        String key = "K" + keyIndex;

        if (initializedKeys.add(keyIndex)) {
            operations.add(CacheOperation.put(key, keyIndex));
        } else {
            operations.add(CacheOperation.get(key));
        }
    }

    private static int chooseHotKey(
            Random random,
            int keySpaceSize,
            int hotKeyCount,
            double hotKeyProbability) {

        if (random.nextDouble() < hotKeyProbability) {
            return random.nextInt(hotKeyCount);
        }

        return hotKeyCount
                + random.nextInt(keySpaceSize - hotKeyCount);
    }

    private static void validateDimensions(
            int operationCount,
            int keySpaceSize) {

        validateOperationCount(operationCount);

        if (keySpaceSize <= 0) {
            throw new IllegalArgumentException(
                    "Key space size must be greater than zero");
        }
    }

    private static void validateOperationCount(int operationCount) {

        if (operationCount < 0) {
            throw new IllegalArgumentException(
                    "Operation count cannot be negative");
        }
    }

    private static void validateHotKeyConfiguration(
            int keySpaceSize,
            int hotKeyCount,
            double hotKeyProbability) {

        if (hotKeyCount <= 0 || hotKeyCount >= keySpaceSize) {
            throw new IllegalArgumentException(
                    "Hot key count must be positive and smaller than key space size");
        }

        if (!Double.isFinite(hotKeyProbability)
                || hotKeyProbability < 0.0
                || hotKeyProbability > 1.0) {

            throw new IllegalArgumentException(
                    "Hot key probability must be between 0.0 and 1.0");
        }
    }
}
