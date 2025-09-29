# Distributed Cache (Java)

A production-style, SOLID-first distributed cache implemented in Java. It supports TTL expiration, LRU eviction, and multiple caching strategies (read-through, write-through, write-around, write-behind), plus a distribution layer using consistent hashing with virtual nodes and replication.

This document explains the design from 0 → end: the rationale behind each decision, how it maps to code, and how to run/extend it.

## 0. Goals and Non-Goals

- Goals
  - OOP + SOLID adherence (interfaces, composition over inheritance, dependency inversion)
  - Pluggable strategies and policies (open for extension, closed for modification)
  - TTL expiration and LRU eviction
  - Multiple write/read strategies: read-through, write-through, write-around, write-behind
  - Distribution via consistent hashing and replication
  - Clear, testable building blocks
- Non-Goals
  - Persistent durability guarantees beyond demo `InMemoryStore`
  - Network transport, RPC, or real cluster membership (we model nodes in-process)

## 1. Project Initialization

- Build tool: Maven for dependency management and standard layout (`pom.xml`).
- Minimal dependencies: `slf4j` for logging (replace as needed).

```plaintext
/DIstributed Cache
  pom.xml
  src/main/java
    com/example/cache
      core/ ... core interfaces and value types
      eviction/ ... eviction policies
      store/ ... backing store abstractions
      strategy/ ... caching strategies
      distribution/ ... consistent hashing and distributed cache
      examples/Main.java ... runnable demo
```

Why: Maven standardizes structure and enables easy packaging/running. The codebase is organized by responsibility (SRP).

## 2. Core Abstractions (SOLID)

- Interface Segregation: separate read and write interfaces; a convenience `Cache` extends both.
- Dependency Inversion: strategies depend on `KeyValueStore` and `EvictionPolicy` interfaces, not concrete classes.

Classes and interfaces (package `com.example.cache.core`):

```plaintext
+---------------------------+
| CacheReader<K,V>          |
+---------------------------+
| + get(key): Optional<V>   |
+---------------------------+
             ^
             |
+---------------------------+
| CacheWriter<K,V>          |
+---------------------------+
| + put(key, value): void   |
| + invalidate(key): void   |
| + clear(): void           |
+---------------------------+
             ^
             |
+---------------------------+
| Cache<K,V>                |  (convenience: extends both)
+---------------------------+

+---------------------------+
| CacheEntry<V>             |
+---------------------------+
| - value: V                |
| - expiresAtEpochMs: long  |
+---------------------------+
| + getValue(): V           |
| + isExpired(now): boolean |
| + getExpiresAtEpochMs()   |
+---------------------------+
```

Rationale: separates responsibilities and keeps consumers dependent on minimal contracts.

## 3. Eviction Policy and TTL

Eviction lives under `com.example.cache.eviction`:

```plaintext
+---------------------------+
| EvictionPolicy<K>         |
+---------------------------+
| + recordAccess(key)       |
| + evictCandidate(): K     |
| + remove(key)             |
| + clear()                 |
+---------------------------+
             ^
             |
+---------------------------+
| LruEvictionPolicy<K>      |  (LinkedHashMap in access-order)
+---------------------------+
```

- LRU using `LinkedHashMap` in access-order tracks recency. Strategies consult it when capacity is reached.
- TTL is enforced by storing `expiresAtEpochMs` in `CacheEntry`. Each strategy checks `isExpired(now)` on access.

Why: Policy is pluggable (OCP). TTL is stored per-entry keeping expiration logic simple and self-contained.

## 4. Backing Store (DIP)

`com.example.cache.store`:

```plaintext
+---------------------------+
| KeyValueStore<K,V>        |
+---------------------------+
| + read(key): Optional<V>  |
| + write(key, value)       |
| + delete(key)             |
+---------------------------+
             ^
             |
+---------------------------+
| InMemoryStore<K,V>        |
+---------------------------+
```

Why: Strategies work with any storage (DB, Redis, etc.) by swapping the implementation.

## 5. Caching Strategies (Patterns)

`com.example.cache.strategy` provides four strategies. All expose the same interface:

```plaintext
+---------------------------+
| CacheStrategy<K,V>        |
+---------------------------+
| + get(key): Optional<V>   |
| + put(key, value): void   |
| + invalidate(key): void   |
| + clear(): void           |
+---------------------------+
```

Implementations:

```plaintext
+---------------------------+      +---------------------------+
| ReadThroughStrategy       |      | WriteThroughStrategy      |
+---------------------------+      +---------------------------+
| get: read cache; miss ->  |      | put: write to store then  |
| store, fill cache         |      | update cache              |
+---------------------------+      +---------------------------+

+---------------------------+      +---------------------------+
| WriteAroundStrategy       |      | WriteBehindStrategy       |
+---------------------------+      +---------------------------+
| put: write store only;    |      | put: update cache, enqueue|
| next read fills cache     |      | async write to store      |
+---------------------------+      +---------------------------+
```

- Capacity and TTL are enforced inside each strategy using `CacheEntry` and `EvictionPolicy`.
- `WriteBehindStrategy` uses a background thread with a queue to flush to the store (asynchronous write-back).

Why: Patterns match common caching models and are interchangeable via the strategy interface (OCP, DIP).

## 6. Distribution Layer (Partitioning + Replication)

We add consistent hashing with virtual nodes and a simple replicated `DistributedCache` wrapper.

`com.example.cache.distribution`:

```plaintext
+---------------------------+
| HashFunction              |
+---------------------------+
| + hash(key): long         |
+---------------------------+
             ^
             |
+---------------------------+
| Murmur3Hash               |
+---------------------------+

+---------------------------+          +------------------------------+
| ConsistentHashRing<N>     |<>------->| NavigableMap<Long, N> ring   |
+---------------------------+          +------------------------------+
| + addNode(node,id)        |
| + removeNode(id)          |
| + locate(key): N          |
| + locateReplicas(key, n)  |
+---------------------------+

+---------------------------+
| CacheNode<K,V>            |
+---------------------------+
| - nodeId: String          |
| - localCache: Strategy    |
| delegates to local cache  |
+---------------------------+

+---------------------------+
| DistributedCache<K,V>     |
+---------------------------+
| - ring: ConsistentHashRing|
| - replicationFactor: int  |
| + get/put/invalidate      |
|   -> route to replicas    |
+---------------------------+
```

- Partitioning: keys map to a position on the ring; the next node clockwise is the primary.
- Replication: writes fan out synchronously to `replicationFactor` nodes; reads try primary then replicas.
- Virtual nodes smooth distribution and reduce key movement when nodes change.

Why: Consistent hashing minimizes rebalancing (OCP to plug different hash functions). Replication improves availability.

## 7. Thread Safety and Concurrency

- Strategy maps are guarded by `synchronized` for simplicity and clarity. `LruEvictionPolicy` is synchronized.
- `InMemoryStore` uses `ConcurrentHashMap`.
- `WriteBehindStrategy` uses a daemon worker thread and a `LinkedBlockingQueue`.

Trade-offs: Simplicity over maximal throughput. For high concurrency, replace synchronized blocks with striped locks or concurrent structures.

## 8. Extensibility

- Add a new eviction policy by implementing `EvictionPolicy` (e.g., LFU).
- Swap the backing store with JDBC/Redis by implementing `KeyValueStore`.
- Per-node strategy can vary (e.g., some nodes `writeThrough`, others `writeBehind`).
- Add quorum reads/writes in `DistributedCache` for stronger consistency guarantees.

## 9. How to Run

Maven (recommended):

```bash
mvn -q clean package
java -cp target/distributed-cache-1.0.0.jar com.example.cache.examples.Main
```

No Maven (javac):

```bash
find src/main/java -name "*.java" > sources.txt
mkdir -p target/classes
javac -d target/classes @sources.txt
jar --create --file target/distributed-cache-1.0.0.jar -C target/classes .
java -cp target/distributed-cache-1.0.0.jar com.example.cache.examples.Main
```

## 10. Code Walkthrough Highlights

- Factory helpers: `com.example.cache.CacheFactory` to quickly build strategies with LRU + TTL.
- Example: `com.example.cache.examples.Main` demonstrates all strategies and a 3-node distributed cache (replication=2).

### Example snippets

```java
// Local strategies
KeyValueStore<String, String> db = new InMemoryStore<>();
var readThrough = CacheFactory.readThrough(db, 100, 10, TimeUnit.SECONDS);
var writeThrough = CacheFactory.writeThrough(db, 100, 10, TimeUnit.SECONDS);
var writeAround = CacheFactory.writeAround(db, 100, 10, TimeUnit.SECONDS);
var writeBehind = CacheFactory.writeBehind(db, 100, 10, TimeUnit.SECONDS, 200);
```

```java
// Distributed setup
var ring = new ConsistentHashRing<CacheNode<String, String>>(new Murmur3Hash(), 128);
var dcache = new DistributedCache<String, String>(ring, 2);
dcache.addNode(new CacheNode<>("node-1", CacheFactory.writeThrough(db, 100, 10, TimeUnit.SECONDS)));
dcache.addNode(new CacheNode<>("node-2", CacheFactory.writeThrough(db, 100, 10, TimeUnit.SECONDS)));
dcache.addNode(new CacheNode<>("node-3", CacheFactory.writeThrough(db, 100, 10, TimeUnit.SECONDS)));
```

## 11. Design Choices Recap

- Interfaces first (ISP, DIP) enable plug-and-play strategies/policies/stores.
- Strategies encapsulate TTL + eviction and differ only in get/put behavior.
- Consistent hashing with virtual nodes yields smooth rebalancing and even spread.
- Replication gives availability; synchronous fan-out keeps semantics simple.

## 12. Next Steps (Production Hardening)

- Networking, RPC, and discovery for real multi-process nodes (gossip/raft, etc.)
- Quorum and versioning (vector clocks) for tunable consistency
- Write-behind durability (WAL) and batching
- Metrics: hit/miss, latencies, queue depths
- Expiration sweeper and near-cache invalidation/pub-sub

## 13. Additional Features: Request Collapsing and Prefetching

- Request Collapsing (`RequestCollapsingStrategy`): coalesces concurrent `get(key)` calls; only one underlying fetch occurs, and all waiters receive the same result.
- Prefetching (`PrefetchingStrategy`): after a successful `get(key)`, asynchronously fetch related keys from a `neighborProvider` (e.g., `X -> [X+1]`).

Example:

```java
CacheStrategy<String, String> collapsing = new RequestCollapsingStrategy<>(readThrough);
CacheStrategy<String, String> prefetching = new PrefetchingStrategy<>(collapsing, k -> List.of(k + ":next"), 2);
```

## 14. UML (Mermaid) – Low-Level Design

```mermaid
classDiagram
    direction TB

    class CacheReader~K,V~ {
        <<interface>>
        +Optional~V~ get(K key)
    }
    class CacheWriter~K,V~ {
        <<interface>>
        +void put(K,V)
        +void invalidate(K)
        +void clear()
    }
    class Cache~K,V~ {
        <<interface>>
    }
    CacheReader <|-- Cache
    CacheWriter <|-- Cache

    class CacheEntry~V~ {
        -V value
        -long expiresAtEpochMs
        +V getValue()
        +boolean isExpired(long now)
        +long getExpiresAtEpochMs()
    }

    class EvictionPolicy~K~ {
        <<interface>>
        +void recordAccess(K)
        +K evictCandidate()
        +void remove(K)
        +void clear()
    }
    class LruEvictionPolicy~K~
    EvictionPolicy <|.. LruEvictionPolicy

    class KeyValueStore~K,V~ {
        <<interface>>
        +Optional~V~ read(K)
        +void write(K,V)
        +void delete(K)
    }
    class InMemoryStore~K,V~
    KeyValueStore <|.. InMemoryStore

    class CacheStrategy~K,V~ {
        <<interface>>
        +Optional~V~ get(K)
        +void put(K,V)
        +void invalidate(K)
        +void clear()
    }

    class ReadThroughStrategy~K,V~
    class WriteThroughStrategy~K,V~
    class WriteAroundStrategy~K,V~
    class WriteBehindStrategy~K,V~

    CacheStrategy <|.. ReadThroughStrategy
    CacheStrategy <|.. WriteThroughStrategy
    CacheStrategy <|.. WriteAroundStrategy
    CacheStrategy <|.. WriteBehindStrategy

    class RequestCollapsingStrategy~K,V~
    class PrefetchingStrategy~K,V~
    CacheStrategy <|.. RequestCollapsingStrategy
    CacheStrategy <|.. PrefetchingStrategy
    RequestCollapsingStrategy --> CacheStrategy : delegates
    PrefetchingStrategy --> CacheStrategy : delegates

    class HashFunction {
        <<interface>>
        +long hash(String)
    }
    class Murmur3Hash
    HashFunction <|.. Murmur3Hash

    class ConsistentHashRing~N~ {
        -NavigableMap~Long,N~ ring
        +void addNode(N,String)
        +void removeNode(String)
        +N locate(String)
        +List~N~ locateReplicas(String,int)
    }

    class CacheNode~K,V~ {
        -String nodeId
        -CacheStrategy~K,V~ localCache
    }

    class DistributedCache~K,V~ {
        -ConsistentHashRing~CacheNode~ ring
        -int replicationFactor
        +Optional~V~ get(K)
        +void put(K,V)
        +void invalidate(K)
        +void clear()
    }

    DistributedCache --> ConsistentHashRing
    ConsistentHashRing --> CacheNode
    CacheNode --> CacheStrategy
```

---

This implementation is intentionally modular so you can evolve each part independently while preserving the SOLID contract boundaries.
