package cache.distribution;

import cache.node.CacheNode;
import java.util.List;

/**
 * Strategy interface for deciding which CacheNode stores a given key.
 *
 * Pluggable: swap modulo-hashing for consistent hashing by implementing this.
 * The DistributedCache depends only on this interface, never on a concrete class.
 */
public interface DistributionStrategy<K, V> {

    /**
     * Returns the node responsible for the given key.
     *
     * @param key   the cache key to route
     * @param nodes the current list of available cache nodes
     */
    CacheNode<K, V> getNode(K key, List<CacheNode<K, V>> nodes);
}
