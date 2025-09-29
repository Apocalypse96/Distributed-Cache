package com.example.cache.store;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryStore<K, V> implements KeyValueStore<K, V> {
    private final Map<K, V> map = new ConcurrentHashMap<>();

    @Override
    public Optional<V> read(K key) {
        return Optional.ofNullable(map.get(key));
    }

    @Override
    public void write(K key, V value) {
        map.put(key, value);
    }

    @Override
    public void delete(K key) {
        map.remove(key);
    }
}

