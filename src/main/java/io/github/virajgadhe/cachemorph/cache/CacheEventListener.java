package io.github.virajgadhe.cachemorph.cache;

@FunctionalInterface
public interface CacheEventListener<K> {
    void onEvent(CacheEvent<K> event);
}
