package com.example.cache.eviction;

public interface EvictionPolicy<K> {
    void recordAccess(K key);
    K evictCandidate();
    void remove(K key);
    void clear();
}

