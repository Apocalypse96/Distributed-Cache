package com.example.cache;

import com.example.cache.eviction.EvictionPolicy;
import com.example.cache.eviction.LruEvictionPolicy;
import com.example.cache.store.KeyValueStore;
import com.example.cache.strategy.CacheStrategy;
import com.example.cache.strategy.ReadThroughStrategy;
import com.example.cache.strategy.WriteAroundStrategy;
import com.example.cache.strategy.WriteBehindStrategy;
import com.example.cache.strategy.WriteThroughStrategy;

import java.util.concurrent.TimeUnit;

public final class CacheFactory {
    private CacheFactory() {}

    public static <K, V> CacheStrategy<K, V> readThrough(KeyValueStore<K, V> store, int capacity, long ttl, TimeUnit unit) {
        EvictionPolicy<K> policy = new LruEvictionPolicy<>();
        return new ReadThroughStrategy<>(store, policy, ttl, unit, capacity);
    }

    public static <K, V> CacheStrategy<K, V> writeThrough(KeyValueStore<K, V> store, int capacity, long ttl, TimeUnit unit) {
        EvictionPolicy<K> policy = new LruEvictionPolicy<>();
        return new WriteThroughStrategy<>(store, policy, ttl, unit, capacity);
    }

    public static <K, V> CacheStrategy<K, V> writeAround(KeyValueStore<K, V> store, int capacity, long ttl, TimeUnit unit) {
        EvictionPolicy<K> policy = new LruEvictionPolicy<>();
        return new WriteAroundStrategy<>(store, policy, ttl, unit, capacity);
    }

    public static <K, V> CacheStrategy<K, V> writeBehind(KeyValueStore<K, V> store, int capacity, long ttl, TimeUnit unit, long flushIntervalMs) {
        EvictionPolicy<K> policy = new LruEvictionPolicy<>();
        return new WriteBehindStrategy<>(store, policy, ttl, unit, capacity, flushIntervalMs);
    }
}

