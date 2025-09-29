package com.example.cache.strategy;

import java.util.Optional;

public interface CacheStrategy<K, V> {
    Optional<V> get(K key);
    void put(K key, V value);
    void invalidate(K key);
    void clear();
}

