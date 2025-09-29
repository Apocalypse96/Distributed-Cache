package com.example.cache.strategy.decorators;

import com.example.cache.strategy.CacheStrategy;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Decorator that collapses concurrent get(key) calls so that only one underlying
 * fetch executes; all waiters share the same result.
 */
public class RequestCollapsingStrategy<K, V> implements CacheStrategy<K, V> {
    private final CacheStrategy<K, V> delegate;
    private final ConcurrentMap<K, CompletableFuture<Optional<V>>> inFlight = new ConcurrentHashMap<>();

    public RequestCollapsingStrategy(CacheStrategy<K, V> delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<V> get(K key) {
        CompletableFuture<Optional<V>> future = inFlight.computeIfAbsent(key, k -> {
            CompletableFuture<Optional<V>> f = new CompletableFuture<>();
            try {
                Optional<V> result = delegate.get(k);
                f.complete(result);
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
            return f;
        });
        try {
            Optional<V> res = future.join();
            // Clean up the in-flight map after completion for this key
            inFlight.remove(key, future);
            return res;
        } catch (RuntimeException e) {
            inFlight.remove(key, future);
            throw e;
        }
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
}

