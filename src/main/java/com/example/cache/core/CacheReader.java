package com.example.cache.core;

import java.util.Optional;

public interface CacheReader<K, V> {
    Optional<V> get(K key);
}

