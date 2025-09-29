package com.example.cache.strategy.decorators;

import com.example.cache.strategy.CacheStrategy;

import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * Decorator that prefetches related keys after a successful get.
 * Example: after fetching key X, also prefetch X+1, etc.
 */
public class PrefetchingStrategy<K, V> implements CacheStrategy<K, V>, AutoCloseable {
    private final CacheStrategy<K, V> delegate;
    private final Function<K, Collection<K>> neighborProvider;
    private final ExecutorService executor;

    public PrefetchingStrategy(CacheStrategy<K, V> delegate,
                               Function<K, Collection<K>> neighborProvider,
                               int prefetchThreads) {
        this.delegate = delegate;
        this.neighborProvider = neighborProvider;
        this.executor = Executors.newFixedThreadPool(Math.max(1, prefetchThreads));
    }

    @Override
    public Optional<V> get(K key) {
        Optional<V> value = delegate.get(key);
        if (value.isPresent()) {
            var neighbors = neighborProvider.apply(key);
            if (neighbors != null) {
                for (K n : neighbors) {
                    executor.submit(() -> delegate.get(n));
                }
            }
        }
        return value;
    }

    @Override
    public void put(K key, V value) {
        delegate.put(key, value);
    }

    @Override
    public void invalidate(K key) {
        delegate.invalidate(key);
    }

    @Override
    public void clear() {
        delegate.clear();
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}

