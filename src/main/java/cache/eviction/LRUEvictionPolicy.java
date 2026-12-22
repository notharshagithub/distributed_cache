package cache.eviction;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Least Recently Used eviction policy.
 *
 * Uses a LinkedHashMap in access-order mode.
 * The head of the map is always the least recently used key.
 *
 * Time complexity: O(1) for recordAccess, recordInsertion, evict, remove.
 */
public class LRUEvictionPolicy<K> implements EvictionPolicy<K> {

    // access-order=true: get() moves entry to tail automatically
    private final LinkedHashMap<K, Boolean> orderMap;

    public LRUEvictionPolicy(int capacity) {
        this.orderMap = new LinkedHashMap<>(capacity, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, Boolean> eldest) {
                return false; // eviction is driven by CacheNode, not here
            }
        };
    }

    @Override
    public void recordAccess(K key) {
        // LinkedHashMap access-order moves key to tail on get()
        orderMap.get(key);
    }

    @Override
    public void recordInsertion(K key) {
        orderMap.put(key, Boolean.TRUE);
    }

    @Override
    public K evict() {
        if (orderMap.isEmpty()) throw new IllegalStateException("Nothing to evict");
        K lru = orderMap.entrySet().iterator().next().getKey();
        orderMap.remove(lru);
        return lru;
    }

    @Override
    public void remove(K key) {
        orderMap.remove(key);
    }
}
