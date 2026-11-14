package io.github.virajgadhe.cachemorph.performance;

import io.github.virajgadhe.cachemorph.adaptive.AdaptiveCache;
import io.github.virajgadhe.cachemorph.adaptive.AdaptiveDecisionRecord;
import io.github.virajgadhe.cachemorph.adaptive.WorkloadProfileHistoryRecord;
import io.github.virajgadhe.cachemorph.cache.CacheEntrySnapshot;
import io.github.virajgadhe.cachemorph.cache.CacheEvictionRecord;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification;
import io.github.virajgadhe.cachemorph.workload.WorkloadProfile;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Exports the actual adaptive demo history as a separate JSON document.
 */
public final class DemoHistoryJsonExporter {

    private static final int SCHEMA_VERSION = 1;

    private final ObjectMapper objectMapper;

    public DemoHistoryJsonExporter() {
        this.objectMapper = new ObjectMapper();
    }

    public String toJson(AdaptiveCache<?, ?> cache) {

        Objects.requireNonNull(
                cache,
                "Adaptive cache cannot be null");

        ExportDocument document = createDocument(cache);

        return objectMapper.writeValueAsString(document);
    }

    public void writeTo(
            Path path,
            AdaptiveCache<?, ?> cache) throws IOException {

        Objects.requireNonNull(
                path,
                "Output path cannot be null");

        String json = toJson(cache);

        Files.writeString(
                path,
                json,
                StandardCharsets.UTF_8);
    }

    private ExportDocument createDocument(AdaptiveCache<?, ?> cache) {

        List<CacheEntryMetrics> cacheSnapshot = cache
                .getCacheSnapshot()
                .stream()
                .map(this::createCacheEntryMetrics)
                .toList();

        List<EvictionMetrics> evictionHistory = cache
                .getEvictionHistory()
                .stream()
                .map(this::createEvictionMetrics)
                .toList();

        List<WorkloadProfileHistoryMetrics> workloadHistory = cache
                .getWorkloadProfileHistory()
                .stream()
                .map(this::createWorkloadProfileHistoryMetrics)
                .toList();

        List<AdaptiveDecisionMetrics> decisionHistory = cache
                .getAdaptiveDecisionHistory()
                .stream()
                .map(this::createDecisionMetrics)
                .toList();

        return new ExportDocument(
                SCHEMA_VERSION,
                cache.capacity(),
                cache.size(),
                cache.getActivePolicyType(),
                cacheSnapshot,
                evictionHistory,
                workloadHistory,
                decisionHistory);
    }

    private CacheEntryMetrics createCacheEntryMetrics(
            CacheEntrySnapshot<?, ?> entry) {

        return new CacheEntryMetrics(
                entry.key(),
                entry.value(),
                entry.accessCount(),
                entry.insertionOrder(),
                entry.lastAccessOrder());
    }

    private EvictionMetrics createEvictionMetrics(
            CacheEvictionRecord<?, ?> eviction) {

        return new EvictionMetrics(
                eviction.eventSequence(),
                createCacheEntryMetrics(eviction.evictedEntry()),
                eviction.insertedKey(),
                eviction.insertedValue(),
                eviction.activePolicy());
    }

    private WorkloadProfileHistoryMetrics createWorkloadProfileHistoryMetrics(
            WorkloadProfileHistoryRecord<?> historyRecord) {

        WorkloadProfile<?> profile = historyRecord.profile();

        WorkloadProfileMetrics profileMetrics = new WorkloadProfileMetrics(
                profile.getRequestCount(),
                profile.getReadCount(),
                profile.getWriteCount(),
                profile.getHitCount(),
                profile.getMissCount(),
                profile.getInsertCount(),
                profile.getUpdateCount(),
                profile.getUniqueKeyCount(),
                profile.getReuseRate(),
                profile.getKeyFrequencies());

        return new WorkloadProfileHistoryMetrics(
                historyRecord.eventSequence(),
                profileMetrics,
                createClassificationMetrics(historyRecord.classification()));
    }

    private AdaptiveDecisionMetrics createDecisionMetrics(
            AdaptiveDecisionRecord decision) {

        return new AdaptiveDecisionMetrics(
                decision.eventSequence(),
                createClassificationMetrics(decision.classification()),
                decision.recommendedPolicy().orElse(null),
                decision.consecutiveRecommendationCount(),
                decision.action(),
                decision.activePolicyBefore(),
                decision.activePolicyAfter(),
                decision.switchingDurationNanos(),
                decision.explanation(),
                decision.failureType().orElse(null),
                decision.failureMessage().orElse(null));
    }

    private ClassificationMetrics createClassificationMetrics(
            WorkloadClassification classification) {

        return new ClassificationMetrics(
                classification.getOperationMix(),
                classification.getFrequencyDistribution(),
                classification.getReuseRate(),
                classification.getFrequencyConcentration());
    }

    private record ExportDocument(
            int schemaVersion,
            int cacheCapacity,
            int cacheOccupancy,
            ReplacementPolicyType activePolicy,
            List<CacheEntryMetrics> cacheSnapshot,
            List<EvictionMetrics> evictionHistory,
            List<WorkloadProfileHistoryMetrics> workloadProfileHistory,
            List<AdaptiveDecisionMetrics> adaptiveDecisionHistory) {
    }

    private record CacheEntryMetrics(
            Object key,
            Object value,
            long accessCount,
            long insertionOrder,
            long lastAccessOrder) {
    }

    private record EvictionMetrics(
            long eventSequence,
            CacheEntryMetrics evictedEntry,
            Object insertedKey,
            Object insertedValue,
            ReplacementPolicyType activePolicy) {
    }

    private record WorkloadProfileHistoryMetrics(
            long eventSequence,
            WorkloadProfileMetrics profile,
            ClassificationMetrics classification) {
    }

    private record WorkloadProfileMetrics(
            long requestCount,
            long readCount,
            long writeCount,
            long hitCount,
            long missCount,
            long insertCount,
            long updateCount,
            int uniqueKeyCount,
            double reuseRate,
            Map<?, Long> keyFrequencies) {
    }

    private record ClassificationMetrics(
            WorkloadClassification.OperationMix operationMix,
            WorkloadClassification.FrequencyDistribution frequencyDistribution,
            double reuseRate,
            double frequencyConcentration) {
    }

    private record AdaptiveDecisionMetrics(
            long eventSequence,
            ClassificationMetrics classification,
            ReplacementPolicyType recommendedPolicy,
            int consecutiveRecommendationCount,
            AdaptiveDecisionRecord.Action action,
            ReplacementPolicyType activePolicyBefore,
            ReplacementPolicyType activePolicyAfter,
            long switchingDurationNanos,
            String explanation,
            String failureType,
            String failureMessage) {
    }
}
