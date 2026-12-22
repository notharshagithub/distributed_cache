package cache.node;

import cache.eviction.EvictionPolicy;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * A single cache node with fixed capacity.
 *
 * Holds a HashMap for O(1) key lookup and delegates ordering
 * decisions entirely to the injected EvictionPolicy.
 *
 * Thread safety: synchronized methods — sufficient for the in-memory LLD scope.
 * Production upgrade: use ConcurrentHashMap + ReadWriteLock per segment.
 */
public class LocalCacheNode<K, V> implements CacheNode<K, V> {

    private record Entry<V>(V value, long expiresAt) {}

    private final int                  capacity;
    private final Map<K, Entry<V>>     store;
    private final long                 ttlMillis;
    private final LongSupplier         clock;
    private final EvictionPolicy<K>    evictionPolicy;
    private final String               nodeId;

    /** A node whose entries never expire. */
    public LocalCacheNode(String nodeId, int capacity, EvictionPolicy<K> evictionPolicy) {
        this(nodeId, capacity, evictionPolicy, 0, System::currentTimeMillis);
    }

    /**
     * @param ttlMillis lifetime of an entry after it is written; 0 disables expiry
     * @param clock     millisecond time source
     */
    public LocalCacheNode(String nodeId, int capacity, EvictionPolicy<K> evictionPolicy,
                     long ttlMillis, LongSupplier clock) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be > 0");
        if (ttlMillis < 0) throw new IllegalArgumentException("ttlMillis must be >= 0");
        this.nodeId         = nodeId;
        this.capacity       = capacity;
        this.evictionPolicy = evictionPolicy;
        this.ttlMillis      = ttlMillis;
        this.clock          = clock;
        this.store          = new HashMap<>(capacity);
    }

    /** Returns the cached value if present and not expired, recording the access. */
    @Override
    public synchronized Optional<V> get(K key) {
        if (!containsKey(key)) return Optional.empty();
        evictionPolicy.recordAccess(key);
        return Optional.of(store.get(key).value());
    }

    /**
     * Stores a key-value pair, restarting its lifetime.
     * If at capacity, evicts one entry first via the eviction policy.
     */
    @Override
    public synchronized void put(K key, V value) {
        Entry<V> entry = new Entry<>(value, ttlMillis == 0 ? Long.MAX_VALUE : clock.getAsLong() + ttlMillis);
        if (store.containsKey(key)) {
            store.put(key, entry);
            evictionPolicy.recordAccess(key);
            return;
        }
        if (store.size() >= capacity) {
            K evictedKey = evictionPolicy.evict();
            store.remove(evictedKey);
        }
        store.put(key, entry);
        evictionPolicy.recordInsertion(key);
    }

    /** True if the key is cached and live; drops it first if it has expired. */
    @Override
    public synchronized boolean containsKey(K key) {
        Entry<V> entry = store.get(key);
        if (entry == null) return false;
        if (clock.getAsLong() >= entry.expiresAt()) {
            remove(key);
            return false;
        }
        return true;
    }

    @Override
    public synchronized void remove(K key) {
        store.remove(key);
        evictionPolicy.remove(key);
    }

    /** Snapshot of the keys currently held. */
    @Override
    public synchronized java.util.List<K> keys() { return java.util.List.copyOf(store.keySet()); }

    @Override
    public String getNodeId() { return nodeId; }
    @Override
    public synchronized int size() { return store.size(); }
    public int    capacity()  { return capacity; }
}
