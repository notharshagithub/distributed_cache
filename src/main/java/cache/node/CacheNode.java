package cache.node;

import cache.eviction.EvictionPolicy;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A single cache node with fixed capacity.
 *
 * Holds a HashMap for O(1) key lookup and delegates ordering
 * decisions entirely to the injected EvictionPolicy.
 *
 * Thread safety: synchronized methods — sufficient for the in-memory LLD scope.
 * Production upgrade: use ConcurrentHashMap + ReadWriteLock per segment.
 */
public class CacheNode<K, V> {

    private final int                  capacity;
    private final Map<K, V>            store;
    private final EvictionPolicy<K>    evictionPolicy;
    private final String               nodeId;

    public CacheNode(String nodeId, int capacity, EvictionPolicy<K> evictionPolicy) {
        this.nodeId         = nodeId;
        this.capacity       = capacity;
        this.evictionPolicy = evictionPolicy;
        this.store          = new HashMap<>(capacity);
    }

    /** Returns the cached value if present, recording the access. */
    public synchronized Optional<V> get(K key) {
        if (!store.containsKey(key)) return Optional.empty();
        evictionPolicy.recordAccess(key);
        return Optional.of(store.get(key));
    }

    /**
     * Stores a key-value pair.
     * If at capacity, evicts one entry first via the eviction policy.
     */
    public synchronized void put(K key, V value) {
        if (store.containsKey(key)) {
            store.put(key, value);
            evictionPolicy.recordAccess(key);
            return;
        }
        if (store.size() >= capacity) {
            K evictedKey = evictionPolicy.evict();
            store.remove(evictedKey);
        }
        store.put(key, value);
        evictionPolicy.recordInsertion(key);
    }

    public synchronized boolean containsKey(K key) {
        return store.containsKey(key);
    }

    public synchronized void remove(K key) {
        store.remove(key);
        evictionPolicy.remove(key);
    }

    public String getNodeId() { return nodeId; }
    public synchronized int size() { return store.size(); }
    public int    capacity()  { return capacity; }
}
