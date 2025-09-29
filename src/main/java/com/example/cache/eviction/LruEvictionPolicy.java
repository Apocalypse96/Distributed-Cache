package com.example.cache.eviction;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Simple access-order LRU policy using LinkedHashMap. Not thread-safe by itself.
 */
public class LruEvictionPolicy<K> implements EvictionPolicy<K> {
    private final LinkedHashMap<K, Boolean> order = new LinkedHashMap<>(16, 0.75f, true);

    @Override
    public synchronized void recordAccess(K key) {
        order.put(key, Boolean.TRUE);
    }

    @Override
    public synchronized K evictCandidate() {
        for (Map.Entry<K, Boolean> e : order.entrySet()) {
            return e.getKey();
        }
        return null;
    }

    @Override
    public synchronized void remove(K key) {
        order.remove(key);
    }

    @Override
    public synchronized void clear() {
        order.clear();
    }
}

