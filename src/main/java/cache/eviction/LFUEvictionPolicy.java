package cache.eviction;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.TreeMap;

/**
 * Least Frequently Used, breaking ties by least recent use.
 * Operations are O(log f), where f is the number of distinct frequencies.
 */
public class LFUEvictionPolicy<K> implements EvictionPolicy<K> {

    private final Map<K, Integer> frequency = new HashMap<>();
    private final TreeMap<Integer, LinkedHashSet<K>> buckets = new TreeMap<>();

    @Override
    public void recordAccess(K key) {
        Integer current = frequency.get(key);
        if (current == null) return;
        removeFromBucket(current, key);
        add(key, current + 1);
    }

    @Override
    public void recordInsertion(K key) {
        remove(key);
        add(key, 1);
    }

    @Override
    public K evict() {
        if (buckets.isEmpty()) throw new IllegalStateException("Nothing to evict");
        K victim = buckets.firstEntry().getValue().iterator().next();
        remove(victim);
        return victim;
    }

    @Override
    public void remove(K key) {
        Integer current = frequency.remove(key);
        if (current != null) removeFromBucket(current, key);
    }

    private void add(K key, int count) {
        frequency.put(key, count);
        buckets.computeIfAbsent(count, c -> new LinkedHashSet<>()).add(key);
    }

    private void removeFromBucket(int count, K key) {
        LinkedHashSet<K> bucket = buckets.get(count);
        bucket.remove(key);
        if (bucket.isEmpty()) buckets.remove(count);
    }
}
