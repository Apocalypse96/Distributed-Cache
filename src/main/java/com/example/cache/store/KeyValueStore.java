package com.example.cache.store;

import java.util.Optional;

public interface KeyValueStore<K, V> {
    Optional<V> read(K key);
    void write(K key, V value);
    void delete(K key);
}

