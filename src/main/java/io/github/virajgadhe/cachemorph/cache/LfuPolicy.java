package io.github.virajgadhe.cachemorph.cache;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

public final class LfuPolicy<K, V> implements ReplacementPolicy<K, V> {

    private final TreeMap<Long, LinkedHashSet<CacheEntry<K, V>>>
            frequencyBuckets;

    private final Map<K, Long> frequencies;

    public LfuPolicy() {

        frequencyBuckets = new TreeMap<>();
        frequencies = new HashMap<>();
    }

    @Override
    public void onInsert(CacheEntry<K, V> entry) {

        Objects.requireNonNull(entry, "Entry cannot be null");

        if (frequencies.containsKey(entry.getKey())) {
            throw new IllegalArgumentException(
                    "Entry already exists in LFU policy"
            );
        }

        long frequency = entry.getAccessCount();

        frequencyBuckets
                .computeIfAbsent(
                        frequency,
                        key -> new LinkedHashSet<>()
                )
                .add(entry);

        frequencies.put(entry.getKey(), frequency);
    }

    @Override
    public void onAccess(CacheEntry<K, V> entry) {

        Objects.requireNonNull(entry, "Entry cannot be null");

        Long previousFrequency = frequencies.get(entry.getKey());

        if (previousFrequency == null) {
            throw new IllegalStateException(
                    "Entry is not registered in LFU policy"
            );
        }

        long currentFrequency = entry.getAccessCount();

        if (currentFrequency <= previousFrequency) {
            throw new IllegalStateException(
                    "Entry frequency has not increased"
            );
        }

        LinkedHashSet<CacheEntry<K, V>> previousBucket =
                frequencyBuckets.get(previousFrequency);

        if (previousBucket == null || !previousBucket.remove(entry)) {
            throw new IllegalStateException(
                    "Entry is not registered in its frequency bucket"
            );
        }

        if (previousBucket.isEmpty()) {
            frequencyBuckets.remove(previousFrequency);
        }

        // Move the entry to its updated frequency bucket.
        frequencyBuckets
                .computeIfAbsent(
                        currentFrequency,
                        key -> new LinkedHashSet<>()
                )
                .add(entry);

        frequencies.put(entry.getKey(), currentFrequency);
    }

    @Override
    public void onRemove(CacheEntry<K, V> entry) {

        Objects.requireNonNull(entry, "Entry cannot be null");

        Long frequency = frequencies.get(entry.getKey());

        if (frequency == null) {
            throw new IllegalStateException(
                    "Entry is not registered in LFU policy"
            );
        }

        LinkedHashSet<CacheEntry<K, V>> bucket =
                frequencyBuckets.get(frequency);

        if (bucket == null || !bucket.remove(entry)) {
            throw new IllegalStateException(
                    "Entry is not registered in its frequency bucket"
            );
        }

        if (bucket.isEmpty()) {
            frequencyBuckets.remove(frequency);
        }

        frequencies.remove(entry.getKey());
    }

    @Override
    public Optional<CacheEntry<K, V>> selectVictim() {

        if (frequencyBuckets.isEmpty()) {
            return Optional.empty();
        }

        // The first bucket contains the lowest frequency.
        LinkedHashSet<CacheEntry<K, V>> leastFrequentBucket =
                frequencyBuckets.firstEntry().getValue();

        // The first entry is the least recently used
        // among entries with the same frequency.
        return Optional.of(
                leastFrequentBucket.iterator().next()
        );
    }

    @Override
    public void rebuild(Collection<CacheEntry<K, V>> entries) {

        Objects.requireNonNull(entries, "Entries cannot be null");

        List<CacheEntry<K, V>> orderedEntries =
                new ArrayList<>(entries);

        Set<K> keys = new HashSet<>();

        // Validate entries before modifying existing policy state.
        for (CacheEntry<K, V> entry : orderedEntries) {

            Objects.requireNonNull(entry, "Entry cannot be null");

            if (!keys.add(entry.getKey())) {
                throw new IllegalArgumentException(
                        "Duplicate cache entry key"
                );
            }
        }

        // Restore LRU order within each frequency bucket.
        orderedEntries.sort(
                Comparator.comparingLong(
                        (CacheEntry<K, V> entry) ->
                                entry.getLastAccessOrder()
                ).thenComparingLong(
                        entry -> entry.getInsertionOrder()
                )
        );

        frequencyBuckets.clear();
        frequencies.clear();

        // Reconstruct frequency buckets using existing metadata.
        for (CacheEntry<K, V> entry : orderedEntries) {

            long frequency = entry.getAccessCount();

            frequencyBuckets
                    .computeIfAbsent(
                            frequency,
                            key -> new LinkedHashSet<>()
                    )
                    .add(entry);

            frequencies.put(entry.getKey(), frequency);
        }
    }
}
