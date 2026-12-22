package cache.distribution;

import cache.node.CacheNode;
import java.util.List;

/**
 * Modulo-based distribution: hash(key) % numberOfNodes.
 *
 * Simple and fast. Downside: adding/removing a node re-routes ~all keys.
 */
public class ModuloDistributionStrategy<K, V> implements DistributionStrategy<K, V> {

    @Override
    public CacheNode<K, V> getNode(K key, List<CacheNode<K, V>> nodes) {
        if (nodes == null || nodes.isEmpty())
            throw new IllegalStateException("No cache nodes available");

        int index = Math.floorMod(key.hashCode(), nodes.size());
        return nodes.get(index);
    }
}
