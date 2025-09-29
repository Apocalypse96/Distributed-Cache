package com.example.cache.strategy;

import com.example.cache.core.CacheEntry;
import com.example.cache.eviction.EvictionPolicy;
import com.example.cache.store.KeyValueStore;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class WriteBehindStrategy<K, V> implements CacheStrategy<K, V>, AutoCloseable {
    private final Map<K, CacheEntry<V>> cache;
    private final EvictionPolicy<K> evictionPolicy;
    private final KeyValueStore<K, V> backingStore;
    private final long ttlMs;
    private final int capacity;
    private final BlockingQueue<Map.Entry<K, V>> writeQueue = new LinkedBlockingQueue<>();
    private final Thread worker;
    private volatile boolean running = true;

    public WriteBehindStrategy(KeyValueStore<K, V> backingStore, EvictionPolicy<K> evictionPolicy, long ttl, TimeUnit unit, int capacity, long flushIntervalMs) {
        this.cache = new HashMap<>();
        this.evictionPolicy = evictionPolicy;
        this.backingStore = backingStore;
        this.ttlMs = unit.toMillis(ttl);
        this.capacity = capacity;
        this.worker = new Thread(() -> runWorker(flushIntervalMs), "write-behind-worker");
        this.worker.setDaemon(true);
        this.worker.start();
    }

    private void runWorker(long flushIntervalMs) {
        while (running) {
            try {
                Map.Entry<K, V> job = writeQueue.poll(flushIntervalMs, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (job != null) {
                    backingStore.write(job.getKey(), job.getValue());
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        // drain remaining
        Map.Entry<K, V> job;
        while ((job = writeQueue.poll()) != null) {
            backingStore.write(job.getKey(), job.getValue());
        }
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
        value.ifPresent(v -> putInternal(key, v, now, false));
        return value;
    }

    @Override
    public synchronized void put(K key, V value) {
        long now = System.currentTimeMillis();
        putInternal(key, value, now, true);
    }

    private void putInternal(K key, V value, long now, boolean enqueueWrite) {
        if (cache.size() >= capacity) {
            K victim = evictionPolicy.evictCandidate();
            if (victim != null) {
                cache.remove(victim);
                evictionPolicy.remove(victim);
            }
        }
        cache.put(key, new CacheEntry<>(value, ttlMs > 0 ? now + ttlMs : 0));
        evictionPolicy.recordAccess(key);
        if (enqueueWrite) {
            writeQueue.offer(new java.util.AbstractMap.SimpleEntry<>(key, value));
        }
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

    @Override
    public void close() {
        running = false;
        worker.interrupt();
    }
}

