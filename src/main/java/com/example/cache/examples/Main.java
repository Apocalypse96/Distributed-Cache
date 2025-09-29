package com.example.cache.examples;

import com.example.cache.CacheFactory;
import com.example.cache.distribution.CacheNode;
import com.example.cache.distribution.ConsistentHashRing;
import com.example.cache.distribution.DistributedCache;
import com.example.cache.distribution.Murmur3Hash;
import com.example.cache.store.InMemoryStore;
import com.example.cache.store.KeyValueStore;
import com.example.cache.strategy.CacheStrategy;
import com.example.cache.strategy.decorators.PrefetchingStrategy;
import com.example.cache.strategy.decorators.RequestCollapsingStrategy;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

public class Main {
    public static void main(String[] args) throws Exception {
        KeyValueStore<String, String> db = new InMemoryStore<>();

        CacheStrategy<String, String> readThrough = CacheFactory.readThrough(db, 2, 2, TimeUnit.SECONDS);
        CacheStrategy<String, String> writeThrough = CacheFactory.writeThrough(db, 2, 5, TimeUnit.SECONDS);
        CacheStrategy<String, String> writeAround = CacheFactory.writeAround(db, 2, 5, TimeUnit.SECONDS);
        CacheStrategy<String, String> writeBehind = CacheFactory.writeBehind(db, 2, 5, TimeUnit.SECONDS, 200);

        writeThrough.put("A", "alpha");
        System.out.println("WT get A: " + writeThrough.get("A").orElse("<miss>"));

        writeAround.put("B", "bravo");
        System.out.println("WA first get B (fill cache): " + writeAround.get("B").orElse("<miss>"));

        Optional<String> rt = readThrough.get("C");
        System.out.println("RT get C before db: " + rt.orElse("<miss>"));
        db.write("C", "charlie");
        System.out.println("RT get C after db: " + readThrough.get("C").orElse("<miss>"));

        writeBehind.put("D", "delta");
        System.out.println("WB immediate get D: " + writeBehind.get("D").orElse("<miss>"));
        Thread.sleep(500);
        System.out.println("WB db has D now: " + db.read("D").orElse("<missing>"));

        if (writeBehind instanceof AutoCloseable c) c.close();

        // Distributed cache example: 3 nodes, replication factor = 2
        CacheStrategy<String, String> baseStrategy = CacheFactory.writeThrough(db, 100, 10, TimeUnit.SECONDS);
        CacheStrategy<String, String> baseStrategy2 = CacheFactory.writeThrough(db, 100, 10, TimeUnit.SECONDS);
        CacheStrategy<String, String> baseStrategy3 = CacheFactory.writeThrough(db, 100, 10, TimeUnit.SECONDS);

        CacheNode<String, String> n1 = new CacheNode<>("node-1", baseStrategy);
        CacheNode<String, String> n2 = new CacheNode<>("node-2", baseStrategy2);
        CacheNode<String, String> n3 = new CacheNode<>("node-3", baseStrategy3);

        ConsistentHashRing<CacheNode<String, String>> ring = new ConsistentHashRing<>(new Murmur3Hash(), 128);
        DistributedCache<String, String> dcache = new DistributedCache<>(ring, 2);
        dcache.addNode(n1);
        dcache.addNode(n2);
        dcache.addNode(n3);

        dcache.put("user:1", "alice");
        dcache.put("user:2", "bob");
        System.out.println("DC get user:1 -> " + dcache.get("user:1").orElse("<miss>"));
        System.out.println("DC get user:2 -> " + dcache.get("user:2").orElse("<miss>"));

        // Decorators: request collapsing + prefetching
        CacheStrategy<String, String> collapsing = new RequestCollapsingStrategy<>(readThrough);
        CacheStrategy<String, String> prefetching = new PrefetchingStrategy<>(collapsing, k -> java.util.List.of(k + ":next"), 2);

        db.write("item:1", "one");
        db.write("item:1:next", "two");
        System.out.println("Prefetch get item:1 -> " + prefetching.get("item:1").orElse("<miss>"));
        // Give prefetch time to run
        Thread.sleep(200);
        System.out.println("Prefetch subsequent get item:1:next -> " + prefetching.get("item:1:next").orElse("<miss>"));
    }
}

