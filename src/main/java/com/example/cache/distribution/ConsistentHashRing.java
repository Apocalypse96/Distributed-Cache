package com.example.cache.distribution;

import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.ArrayList;
import java.util.List;

public class ConsistentHashRing<N> {
    private final HashFunction hashFunction;
    private final NavigableMap<Long, N> ring = new TreeMap<>();
    private final int virtualNodes;

    public ConsistentHashRing(HashFunction hashFunction, int virtualNodes) {
        this.hashFunction = hashFunction;
        this.virtualNodes = Math.max(1, virtualNodes);
    }

    public synchronized void addNode(N node, String nodeId) {
        for (int i = 0; i < virtualNodes; i++) {
            long h = hashFunction.hash(nodeId + "#" + i);
            ring.put(h, node);
        }
    }

    public synchronized void removeNode(String nodeId) {
        for (int i = 0; i < virtualNodes; i++) {
            long h = hashFunction.hash(nodeId + "#" + i);
            ring.remove(h);
        }
    }

    public synchronized N locate(String key) {
        if (ring.isEmpty()) return null;
        long h = hashFunction.hash(key);
        Long k = ring.ceilingKey(h);
        if (k == null) {
            k = ring.firstKey();
        }
        return ring.get(k);
    }

    public synchronized List<N> locateReplicas(String key, int replicaCount) {
        List<N> result = new ArrayList<>();
        if (ring.isEmpty() || replicaCount <= 0) return result;
        long h = hashFunction.hash(key);
        var tail = ring.tailMap(h, true);
        var head = ring.headMap(h, false);
        for (var entry : tail.entrySet()) {
            if (!result.contains(entry.getValue())) result.add(entry.getValue());
            if (result.size() >= replicaCount) return result;
        }
        for (var entry : head.entrySet()) {
            if (!result.contains(entry.getValue())) result.add(entry.getValue());
            if (result.size() >= replicaCount) return result;
        }
        return result;
    }
}

