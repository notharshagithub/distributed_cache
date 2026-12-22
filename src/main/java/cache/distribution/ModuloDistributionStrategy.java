package cache.distribution;

import cache.node.CacheNode;
import java.util.List;
import java.util.TreeMap;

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


// ── Consistent Hashing stub — future pluggable strategy ──────────────────────

/**
 * Consistent Hashing distributes keys on a virtual ring.
 * Adding/removing a node only re-routes ~1/N of keys (vs ~all with modulo).
 *
 * Each node is placed at multiple positions on the ring (virtual nodes)
 * for better load balance.
 */
class ConsistentHashingStrategy<K, V> implements DistributionStrategy<K, V> {

    private final int virtualNodes;
    // ring: hash position → CacheNode
    private final TreeMap<Integer, CacheNode<K, V>> ring = new TreeMap<>();

    ConsistentHashingStrategy(int virtualNodes) {
        this.virtualNodes = virtualNodes;
    }

    /** Call after building nodes to populate the ring. */
    public void addNode(CacheNode<K, V> node) {
        for (int i = 0; i < virtualNodes; i++) {
            int hash = (node.getNodeId() + "#" + i).hashCode();
            ring.put(hash, node);
        }
    }

    public void removeNode(CacheNode<K, V> node) {
        for (int i = 0; i < virtualNodes; i++) {
            int hash = (node.getNodeId() + "#" + i).hashCode();
            ring.remove(hash);
        }
    }

    @Override
    public CacheNode<K, V> getNode(K key, List<CacheNode<K, V>> nodes) {
        if (ring.isEmpty()) throw new IllegalStateException("Ring is empty");
        int hash = key.hashCode();
        // Find the first node clockwise from the key's position on the ring
        var entry = ring.ceilingEntry(hash);
        return (entry != null ? entry : ring.firstEntry()).getValue();
    }
}
