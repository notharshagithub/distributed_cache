package cache.distribution;

import cache.node.CacheNode;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.TreeMap;

/**
 * Consistent hashing with virtual nodes. Adding or removing one of N nodes moves
 * about 1/N of the keys, compared with most of them under modulo routing.
 *
 * <p>The ring is rebuilt only when the node list changes and is then immutable,
 * so lookups are safe from any thread.
 */
public class ConsistentHashingStrategy<K, V> implements DistributionStrategy<K, V> {

    private record Ring<K, V>(List<String> ids, TreeMap<Long, CacheNode<K, V>> points) {}

    private final int virtualNodes;
    private volatile Ring<K, V> ring;

    public ConsistentHashingStrategy(int virtualNodes) {
        if (virtualNodes <= 0) throw new IllegalArgumentException("virtualNodes must be > 0");
        this.virtualNodes = virtualNodes;
    }

    @Override
    public CacheNode<K, V> getNode(K key, List<CacheNode<K, V>> nodes) {
        if (nodes == null || nodes.isEmpty()) throw new IllegalStateException("No cache nodes available");
        var entry = ringFor(nodes).points().ceilingEntry(hash(key.toString()));
        return entry != null ? entry.getValue() : ringFor(nodes).points().firstEntry().getValue();
    }

    /** Replicas are the next distinct nodes clockwise, so a lost primary's keys fail over to them. */
    @Override
    public List<CacheNode<K, V>> getNodes(K key, List<CacheNode<K, V>> nodes, int count) {
        if (nodes == null || nodes.isEmpty()) throw new IllegalStateException("No cache nodes available");
        TreeMap<Long, CacheNode<K, V>> points = ringFor(nodes).points();
        long position = hash(key.toString());
        java.util.LinkedHashSet<CacheNode<K, V>> owners = new java.util.LinkedHashSet<>();
        int wanted = Math.min(count, nodes.size());
        for (var part : List.of(points.tailMap(position, true), points.headMap(position, false))) {
            for (CacheNode<K, V> node : part.values()) {
                if (owners.size() == wanted) break;
                owners.add(node);
            }
        }
        return List.copyOf(owners);
    }

    private Ring<K, V> ringFor(List<CacheNode<K, V>> nodes) {
        List<String> ids = nodes.stream().map(CacheNode::getNodeId).toList();
        Ring<K, V> current = ring;
        if (current == null || !current.ids().equals(ids)) {
            TreeMap<Long, CacheNode<K, V>> points = new TreeMap<>();
            for (CacheNode<K, V> node : nodes) {
                for (int i = 0; i < virtualNodes; i++) points.put(hash(node.getNodeId() + "#" + i), node);
            }
            current = new Ring<>(ids, points);
            ring = current;
        }
        return current;
    }

    private static long hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
