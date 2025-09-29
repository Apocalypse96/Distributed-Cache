package com.example.cache.strategy;

import com.example.cache.core.CacheEntry;
import com.example.cache.eviction.EvictionPolicy;
import com.example.cache.store.KeyValueStore;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

public class WriteAroundStrategy<K, V> implements CacheStrategy<K, V> {
    private final Map<K, CacheEntry<V>> cache;
    private final EvictionPolicy<K> evictionPolicy;
    private final KeyValueStore<K, V> backingStore;
    private final long ttlMs;
    private final int capacity;

    public WriteAroundStrategy(KeyValueStore<K, V> backingStore, EvictionPolicy<K> evictionPolicy, long ttl, TimeUnit unit, int capacity) {
        this.cache = new HashMap<>();
        this.evictionPolicy = evictionPolicy;
        this.backingStore = backingStore;
        this.ttlMs = unit.toMillis(ttl);
        this.capacity = capacity;
    }

    @Override
    public synchronized Optional<V> get(K key) {
        long now = System.currentTimeMillis();
        CacheEntry<V> entry = cache.get(key);
        if (entry != null && !entry.isExpired(now)) {
            evictionPolicy.recordAccess(key);
            return Optional.ofNullable(entry.getValue());
        }
        Optional<V> value = backingStore.read(key);
        value.ifPresent(v -> putInternal(key, v, now));
        return value;
    }

    @Override
    public synchronized void put(K key, V value) {
        // write-around: write only to store, skip cache
        backingStore.write(key, value);
        invalidate(key);
    }

    private void putInternal(K key, V value, long now) {
        if (cache.size() >= capacity) {
            K victim = evictionPolicy.evictCandidate();
            if (victim != null) {
                cache.remove(victim);
                evictionPolicy.remove(victim);
            }
        }
        cache.put(key, new CacheEntry<>(value, ttlMs > 0 ? now + ttlMs : 0));
        evictionPolicy.recordAccess(key);
    }

    @Override
    public synchronized void invalidate(K key) {
        cache.remove(key);
        evictionPolicy.remove(key);
    }

    @Override
    public synchronized void clear() {
        cache.clear();
        evictionPolicy.clear();
    }
}

