package com.example.cache.core;

public interface CacheWriter<K, V> {
    void put(K key, V value);
    void invalidate(K key);
    void clear();
}

