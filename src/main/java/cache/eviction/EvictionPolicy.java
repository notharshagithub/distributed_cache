package cache.eviction;

/**
 * Strategy interface for cache eviction policies.
 *
 * Pluggable: swap LRU for LFU or MRU by implementing this interface.
 * Each CacheNode holds one EvictionPolicy instance.
 */
public interface EvictionPolicy<K> {

    /** Called on every get — records access for ordering decisions. */
    void recordAccess(K key);

    /** Called on every put — records insertion. */
    void recordInsertion(K key);

    /** Returns the key that should be evicted next. */
    K evict();

    /** Removes a key from the policy's internal tracking. */
    void remove(K key);
}
