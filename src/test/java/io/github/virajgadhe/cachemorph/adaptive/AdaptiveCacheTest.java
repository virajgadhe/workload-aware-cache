package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AdaptiveCacheTest {

    @Test
    void switchesPolicyWhenWorkloadWindowBecomesFull() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                4,
                4,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 1));

        cache.put("A", 10);

        assertEquals(
                ReplacementPolicyType.FIFO,
                cache.getActivePolicyType());

        cache.put("A", 10);
        cache.put("A", 10);

        // The workload window is not full yet.
        assertEquals(
                ReplacementPolicyType.FIFO,
                cache.getActivePolicyType());

        // The fourth request completes a single-key workload window.
        cache.put("A", 10);

        assertEquals(
                ReplacementPolicyType.LFU,
                cache.getActivePolicyType());

        assertEquals(
                4,
                cache.getCurrentWorkloadProfile().getRequestCount());

        assertEquals(
                1,
                cache.getCurrentWorkloadProfile().getUniqueKeyCount());
    }

    @Test
    void preservesExistingEntriesAfterAdaptivePolicySwitch() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                4,
                4,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 1));

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);
        cache.put("D", 40);

        // Change the access pattern to repeatedly access key A.
        cache.get("A");
        cache.get("A");
        cache.get("A");
        cache.get("A");

        assertEquals(
                ReplacementPolicyType.LFU,
                cache.getActivePolicyType());

        // Existing cache entries must survive the policy transition.
        assertEquals(10, cache.get("A").orElseThrow());
        assertEquals(20, cache.get("B").orElseThrow());
        assertEquals(30, cache.get("C").orElseThrow());
        assertEquals(40, cache.get("D").orElseThrow());
    }
}
