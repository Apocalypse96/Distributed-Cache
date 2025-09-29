package com.example.cache.core;

import java.util.Optional;

/**
 * Generic cache facade. Read operations are separated from write operations via interfaces
 * to align with ISP, but a combined interface is provided for convenience.
 */
public interface Cache<K, V> extends CacheReader<K, V>, CacheWriter<K, V> {
}

