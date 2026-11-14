package io.github.virajgadhe.cachemorph.performance;

import io.github.virajgadhe.cachemorph.adaptive.AdaptiveCache;
import io.github.virajgadhe.cachemorph.adaptive.AdaptiveControllerConfig;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.product.Product;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DemoHistoryJsonExporterTest {

    private final DemoHistoryJsonExporter exporter =
            new DemoHistoryJsonExporter();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void exportsActualDemoHistory() throws Exception {

        AdaptiveCache<String, Product> cache = createCacheWithHistory();

        JsonNode root = objectMapper.readTree(exporter.toJson(cache));

        assertEquals(1, root.get("schemaVersion").asInt());
        assertEquals(2, root.get("cacheCapacity").asInt());
        assertEquals(2, root.get("cacheOccupancy").asInt());
        assertNotNull(root.get("activePolicy"));

        JsonNode snapshot = root.get("cacheSnapshot");

        assertEquals(2, snapshot.size());
        assertNotNull(snapshot.get(0).get("value").get("id"));
        assertNotNull(snapshot.get(0).get("value").get("price"));
        assertNotNull(snapshot.get(0).get("accessCount"));
        assertNotNull(snapshot.get(0).get("insertionOrder"));

        JsonNode evictions = root.get("evictionHistory");

        assertTrue(evictions.size() > 0);
        assertEquals(4, evictions.get(0).get("eventSequence").asLong());
        assertNotNull(evictions.get(0).get("evictedEntry"));
        assertNotNull(evictions.get(0).get("insertedKey"));
        assertNotNull(evictions.get(0).get("activePolicy"));

        JsonNode workloadHistory = root.get("workloadProfileHistory");

        assertTrue(workloadHistory.size() > 0);
        assertNotNull(workloadHistory.get(0).get("eventSequence"));
        assertNotNull(workloadHistory.get(0).get("profile").get("requestCount"));
        assertNotNull(workloadHistory.get(0).get("profile").get("keyFrequencies"));
        assertNotNull(workloadHistory.get(0).get("classification").get("operationMix"));

        JsonNode decisionHistory = root.get("adaptiveDecisionHistory");

        assertTrue(decisionHistory.size() > 0);
        assertNotNull(decisionHistory.get(0).get("eventSequence"));
        assertNotNull(decisionHistory.get(0).get("action"));
        assertNotNull(decisionHistory.get(0).get("activePolicyBefore"));
        assertNotNull(decisionHistory.get(0).get("activePolicyAfter"));
        assertNotNull(decisionHistory.get(0).get("switchingDurationNanos"));
    }

    @Test
    void writesHistoryToJsonFile(@TempDir Path temporaryDirectory)
            throws Exception {

        AdaptiveCache<String, Product> cache = createCacheWithHistory();

        Path outputFile = temporaryDirectory.resolve("demo-history.json");

        exporter.writeTo(outputFile, cache);

        assertTrue(Files.exists(outputFile));

        JsonNode root = objectMapper.readTree(
                Files.readString(outputFile));

        assertEquals(1, root.get("schemaVersion").asInt());
        assertEquals(2, root.get("cacheCapacity").asInt());
        assertTrue(root.get("adaptiveDecisionHistory").size() > 0);
    }

    @Test
    void exportsEmptyHistoryWhenTracingIsDisabled() throws Exception {

        AdaptiveCache<String, Product> cache = new AdaptiveCache<>(
                2,
                2,
                new FifoPolicy<>());

        cache.put("A", product("A"));
        cache.put("B", product("B"));
        cache.put("C", product("C"));

        JsonNode root = objectMapper.readTree(exporter.toJson(cache));

        assertEquals(2, root.get("cacheSnapshot").size());
        assertEquals(0, root.get("evictionHistory").size());
        assertEquals(0, root.get("workloadProfileHistory").size());
        assertEquals(0, root.get("adaptiveDecisionHistory").size());
    }

    @Test
    void rejectsNullCache() {

        assertThrows(
                NullPointerException.class,
                () -> exporter.toJson(null));
    }

    @Test
    void rejectsNullPath() {

        AdaptiveCache<String, Product> cache = createCacheWithHistory();

        assertThrows(
                NullPointerException.class,
                () -> exporter.writeTo(null, cache));
    }

    private AdaptiveCache<String, Product> createCacheWithHistory() {

        AdaptiveCache<String, Product> cache = new AdaptiveCache<>(
                2,
                2,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 3),
                true);

        cache.put("A", product("A"));
        cache.put("B", product("B"));
        cache.get("A");
        cache.put("C", product("C"));
        cache.get("C");
        cache.get("missing");

        return cache;
    }

    private Product product(String id) {
        return new Product(
                id,
                "Product " + id,
                "Test",
                new BigDecimal("10.00"));
    }
}
