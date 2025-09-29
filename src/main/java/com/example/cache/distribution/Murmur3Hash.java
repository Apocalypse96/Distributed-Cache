package com.example.cache.distribution;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Simple Murmur3 32-bit variant for ring hashing; result widened to long unsigned space.
 */
public class Murmur3Hash implements HashFunction {
    @Override
    public long hash(String key) {
        byte[] data = key.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int seed = 0x9747b28c;
        int m = 0x5bd1e995;
        int r = 24;

        int length = data.length;
        int h = seed ^ length;
        int len_4 = length >> 2;

        ByteBuffer buffer = ByteBuffer.wrap(data);
        buffer.order(ByteOrder.LITTLE_ENDIAN);

        for (int i = 0; i < len_4; i++) {
            int k = buffer.getInt(i * 4);
            k *= m;
            k ^= k >>> r;
            k *= m;
            h *= m;
            h ^= k;
        }

        int idx = len_4 * 4;
        int remaining = length - idx;
        if (remaining == 3) {
            h ^= (buffer.get(idx + 2) & 0xFF) << 16;
            h ^= (buffer.get(idx + 1) & 0xFF) << 8;
            h ^= (buffer.get(idx) & 0xFF);
            h *= m;
        } else if (remaining == 2) {
            h ^= (buffer.get(idx + 1) & 0xFF) << 8;
            h ^= (buffer.get(idx) & 0xFF);
            h *= m;
        } else if (remaining == 1) {
            h ^= (buffer.get(idx) & 0xFF);
            h *= m;
        }

        h ^= h >>> 13;
        h *= m;
        h ^= h >>> 15;

        return Integer.toUnsignedLong(h);
    }
}

