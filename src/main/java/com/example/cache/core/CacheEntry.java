package com.example.cache.core;

import java.time.Instant;

public final class CacheEntry<V> {
    private final V value;
    private final long expiresAtEpochMs;

    public CacheEntry(V value, long expiresAtEpochMs) {
        this.value = value;
        this.expiresAtEpochMs = expiresAtEpochMs;
    }

    public V getValue() {
        return value;
    }

    public boolean isExpired(long nowEpochMs) {
        return expiresAtEpochMs > 0 && nowEpochMs >= expiresAtEpochMs;
    }

    public long getExpiresAtEpochMs() {
        return expiresAtEpochMs;
    }
}

