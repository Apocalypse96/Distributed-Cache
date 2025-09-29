package com.example.cache.distribution;

import com.example.cache.strategy.CacheStrategy;

import java.util.*;

/**
 * Routes operations to nodes using consistent hashing, with configurable replication factor.
 * Primary node handles reads; writes go to all replicas for simple synchronous consistency.
 */
public class DistributedCache<K, V> implements CacheStrategy<K, V> {
    private final ConsistentHashRing<CacheNode<K, V>> ring;
    private final Map<String, CacheNode<K, V>> nodeIdToNode = new HashMap<>();
    private final int replicationFactor;

    public DistributedCache(ConsistentHashRing<CacheNode<K, V>> ring, int replicationFactor) {
        this.ring = ring;
        this.replicationFactor = Math.max(1, replicationFactor);
    }

    public synchronized void addNode(CacheNode<K, V> node) {
        nodeIdToNode.put(node.getNodeId(), node);
        ring.addNode(node, node.getNodeId());
    }

    public synchronized void removeNode(String nodeId) {
        nodeIdToNode.remove(nodeId);
        ring.removeNode(nodeId);
    }

    private List<CacheNode<K, V>> replicasForKey(K key) {
        String skey = String.valueOf(key);
        return ring.locateReplicas(skey, replicationFactor);
    }

    @Override
    public Optional<V> get(K key) {
        List<CacheNode<K, V>> replicas = replicasForKey(key);
        if (replicas.isEmpty()) return Optional.empty();
        // Read from primary first, fallback to others if miss
        Optional<V> value = replicas.get(0).get(key);
        if (value.isPresent()) return value;
        for (int i = 1; i < replicas.size(); i++) {
            value = replicas.get(i).get(key);
            if (value.isPresent()) return value;
        }
        return Optional.empty();
    }

    @Override
    public void put(K key, V value) {
        List<CacheNode<K, V>> replicas = replicasForKey(key);
        for (CacheNode<K, V> node : replicas) {
            node.put(key, value);
        }
    }

    @Override
    public void invalidate(K key) {
        List<CacheNode<K, V>> replicas = replicasForKey(key);
        for (CacheNode<K, V> node : replicas) {
            node.invalidate(key);
        }
    }

    @Override
    public void clear() {
        for (CacheNode<K, V> node : nodeIdToNode.values()) {
            node.clear();
        }
    }
}

