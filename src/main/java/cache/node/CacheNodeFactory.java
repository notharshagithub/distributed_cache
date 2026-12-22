package cache.node;

import cache.eviction.EvictionPolicy;
import cache.eviction.LRUEvictionPolicy;

import java.util.ArrayList;
import java.util.List;

/**
 * Factory for creating CacheNode instances.
 *
 * Centralises node construction so callers don't need to wire
 * EvictionPolicy manually for standard setups.
 */
public class CacheNodeFactory {

    /**
     * Creates N LRU-backed cache nodes, each with the given capacity.
     */
    public static <K, V> List<CacheNode<K, V>> createLRUNodes(int count, int capacityPerNode) {
        List<CacheNode<K, V>> nodes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            EvictionPolicy<K> policy = new LRUEvictionPolicy<>(capacityPerNode);
            nodes.add(new LocalCacheNode<>("node-" + i, capacityPerNode, policy));
        }
        return nodes;
    }

    /**
     * Creates a single node with a custom eviction policy.
     * Use this when plugging in LFU, MRU, etc.
     */
    public static <K, V> CacheNode<K, V> createNode(String nodeId,
                                                      int capacity,
                                                      EvictionPolicy<K> policy) {
        return new LocalCacheNode<>(nodeId, capacity, policy);
    }
}
