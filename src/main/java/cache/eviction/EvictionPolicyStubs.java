package cache.eviction;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * Stubs for future eviction policies.
 * Implementing EvictionPolicy is all that is required to plug in a new policy.
 */

// ── MRU (Most Recently Used) ─────────────────────────────────────────────────
class MRUEvictionPolicy<K> implements EvictionPolicy<K> {
    /*
     * Evicts the key that was accessed most recently.
     * Useful when the most recent entry is the least likely to be reused
     * (e.g. sequential scan patterns).
     */
    private K mostRecent;

    @Override public void recordAccess(K key)    { mostRecent = key; }
    @Override public void recordInsertion(K key) { mostRecent = key; }
    @Override public K    evict()                { return mostRecent; }
    @Override public void remove(K key)          { if (key.equals(mostRecent)) mostRecent = null; }
}

// ── LFU (Least Frequently Used) ─────────────────────────────────────────────
class LFUEvictionPolicy<K> implements EvictionPolicy<K> {
    /*
     * Evicts the key with the lowest access frequency.
     * Ties broken by recency (LRU among equal-frequency keys).
     *
     * Full O(1) LFU uses a doubly-linked bucket list (omitted here — stub only).
     */
    private final Map<K, Integer>           freqMap  = new HashMap<>();
    private final Map<Integer, LinkedHashSet<K>> buckets = new HashMap<>();
    private int minFreq = 0;

    @Override
    public void recordAccess(K key) {
        int f = freqMap.getOrDefault(key, 0);
        freqMap.put(key, f + 1);
        if (buckets.containsKey(f)) buckets.get(f).remove(key);
        buckets.computeIfAbsent(f + 1, x -> new LinkedHashSet<>()).add(key);
        if (f == minFreq && buckets.getOrDefault(f, new LinkedHashSet<>()).isEmpty()) minFreq++;
    }

    @Override
    public void recordInsertion(K key) {
        freqMap.put(key, 1);
        buckets.computeIfAbsent(1, x -> new LinkedHashSet<>()).add(key);
        minFreq = 1;
    }

    @Override
    public K evict() {
        LinkedHashSet<K> minBucket = buckets.get(minFreq);
        K lfu = minBucket.iterator().next();
        minBucket.remove(lfu);
        freqMap.remove(lfu);
        return lfu;
    }

    @Override
    public void remove(K key) {
        int f = freqMap.getOrDefault(key, 0);
        freqMap.remove(key);
        if (buckets.containsKey(f)) buckets.get(f).remove(key);
    }
}
