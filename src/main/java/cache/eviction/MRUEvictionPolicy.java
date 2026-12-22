package cache.eviction;

import java.util.LinkedHashSet;

/**
 * Most Recently Used: evicts the newest access first, which suits sequential scans
 * where the item just read is the least likely to be needed again.
 */
public class MRUEvictionPolicy<K> implements EvictionPolicy<K> {

    private final LinkedHashSet<K> order = new LinkedHashSet<>();   // oldest first
    private K newest;

    @Override public void recordAccess(K key) { touch(key); }

    @Override public void recordInsertion(K key) { touch(key); }

    @Override
    public K evict() {
        if (order.isEmpty()) throw new IllegalStateException("Nothing to evict");
        K victim = newest;
        remove(victim);
        return victim;
    }

    @Override
    public void remove(K key) {
        order.remove(key);
        if (key.equals(newest)) {
            newest = null;
            for (K k : order) newest = k;   // O(n), only when the newest key is removed
        }
    }

    private void touch(K key) {
        order.remove(key);
        order.add(key);
        newest = key;
    }
}
