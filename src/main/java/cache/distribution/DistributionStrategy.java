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

    /**
     * Returns up to {@code count} distinct nodes that should hold the key, primary
     * first. By default these are the primary and the nodes that follow it.
     */
    default List<CacheNode<K, V>> getNodes(K key, List<CacheNode<K, V>> nodes, int count) {
        int first = nodes.indexOf(getNode(key, nodes));
        List<CacheNode<K, V>> owners = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(count, nodes.size()); i++) owners.add(nodes.get((first + i) % nodes.size()));
        return owners;
    }
}
