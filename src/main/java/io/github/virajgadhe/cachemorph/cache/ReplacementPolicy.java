package io.github.virajgadhe.cachemorph.cache;

import java.util.Collection;
import java.util.Optional;

public interface ReplacementPolicy<K, V> {

    // Identifies the replacement policy.
    ReplacementPolicyType getType();

    // Register a newly inserted cache entry.
    void onInsert(CacheEntry<K, V> entry);

    // Update policy state after an existing entry is accessed.
    void onAccess(CacheEntry<K, V> entry);

    // Remove an entry from the policy's internal state.
    void onRemove(CacheEntry<K, V> entry);

    // Identify the entry to evict.
    Optional<CacheEntry<K, V>> selectVictim();

    // Rebuild policy state using entries already in the cache.
    void rebuild(Collection<CacheEntry<K, V>> entries);
}
