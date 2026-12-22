package cache;

import cache.db.Database;
import cache.distribution.DistributionStrategy;
import cache.node.CacheNode;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.LongAdder;

/**
 * DistributedCache — the public API and central coordinator.
 *
 * Facade Pattern: callers call get/put here only.
 * They never interact with CacheNode, EvictionPolicy, or DistributionStrategy directly.
 *
 * Responsibilities:
 *   - Route keys to the correct node via DistributionStrategy.
 *   - Handle cache misses: fetch from DB, populate cache.
 *   - Delegate eviction entirely to each node's EvictionPolicy.
 *
 * Assumption: put(key, value) writes to the cache node and the database
 *             (write-through policy). The caller does not manage DB writes separately.
 */
public class DistributedCache<K, V> {

    private final List<CacheNode<K, V>>     nodes;
    private final DistributionStrategy<K, V> strategy;
    private final Database<K, V>             database;
    private final Object[]                   locks = new Object[64];
    private final LongAdder                  hits = new LongAdder();
    private final LongAdder                  misses = new LongAdder();

    public DistributedCache(List<CacheNode<K, V>>     nodes,
                            DistributionStrategy<K, V> strategy,
                            Database<K, V>             database) {
        if (nodes == null || nodes.isEmpty())
            throw new IllegalArgumentException("At least one cache node is required");
        this.nodes    = nodes;
        this.strategy = strategy;
        this.database = database;
        for (int i = 0; i < locks.length; i++) locks[i] = new Object();
    }

    /** Lock stripe for a key: serialises loads and writes of the same key only. */
    private Object lockFor(K key) {
        return locks[Math.floorMod(key.hashCode(), locks.length)];
    }

    /**
     * get(key)
     *
     * Cache hit  → return from cache node.
     * Cache miss → fetch from DB → populate node → return value.
     */
    public Optional<V> get(K key) {
        CacheNode<K, V> node = strategy.getNode(key, nodes);

        Optional<V> cached = node.get(key);
        if (cached.isPresent()) {
            hits.increment();
            return cached;                             // ── cache hit
        }

        // ── cache miss: one thread per key loads; the rest wait and reuse its result
        synchronized (lockFor(key)) {
            Optional<V> loaded = node.get(key);
            if (loaded.isPresent()) {
                hits.increment();
                return loaded;
            }
            misses.increment();
            Optional<V> fromDb = database.get(key);
            fromDb.ifPresent(value -> node.put(key, value)); // populate cache
            return fromDb;
        }
    }

    /**
     * put(key, value)
     *
     * Write-through: writes to both the cache node and the database.
     * If the node is at capacity, its EvictionPolicy decides what to evict.
     */
    public void put(K key, V value) {
        CacheNode<K, V> node = strategy.getNode(key, nodes);
        synchronized (lockFor(key)) {
            database.put(key, value);  // source of truth first: a failed write must not be cached
            node.put(key, value);      // eviction handled inside CacheNode
        }
    }

    /** Lookup counters since creation. A miss is a lookup that went to the database. */
    public CacheStats stats() {
        return new CacheStats(hits.sum(), misses.sum());
    }

    /** Returns the number of cache nodes. */
    public int nodeCount() { return nodes.size(); }

    /** Returns a snapshot of which node owns each key (for debugging). */
    public String routeInfo(K key) {
        CacheNode<K, V> node = strategy.getNode(key, nodes);
        return "key=" + key + " → node=" + node.getNodeId();
    }
}
