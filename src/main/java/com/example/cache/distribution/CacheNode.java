package com.example.cache.distribution;

import com.example.cache.strategy.CacheStrategy;

import java.util.Optional;

public class CacheNode<K, V> implements CacheStrategy<K, V> {
    private final String nodeId;
    private final CacheStrategy<K, V> localCache;

    public CacheNode(String nodeId, CacheStrategy<K, V> localCache) {
        this.nodeId = nodeId;
        this.localCache = localCache;
    }

    public String getNodeId() {
        return nodeId;
    }

    @Override
    public Optional<V> get(K key) {
        return localCache.get(key);
    }

    @Override
    public void put(K key, V value) {
        localCache.put(key, value);
    }

    @Override
    public void invalidate(K key) {
        localCache.invalidate(key);
    }

    @Override
    public void clear() {
        localCache.clear();
    }
}

