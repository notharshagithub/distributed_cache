package cache;

import cache.db.Database;
import cache.distribution.DistributionStrategy;
import cache.node.CacheNode;

import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Read-through, write-through cache spread over several nodes, with optional
 * replication. Callers use this class only.
 */
public class DistributedCache<K, V> {

    private final List<CacheNode<K, V>>      nodes;
    private final DistributionStrategy<K, V> strategy;
    private final Database<K, V>             database;
    private final int                        replicas;
    private final Object[]                   locks = new Object[64];
    /** Reads and writes share it; changing the node list takes it exclusively. */
    private final ReadWriteLock              membership = new ReentrantReadWriteLock();
    private final LongAdder                  hits = new LongAdder();
    private final LongAdder                  misses = new LongAdder();

    public DistributedCache(List<CacheNode<K, V>> nodes,
                            DistributionStrategy<K, V> strategy,
                            Database<K, V> database) {
        this(nodes, strategy, database, 1);
    }

    /** @param replicas number of nodes that hold each key */
    public DistributedCache(List<CacheNode<K, V>> nodes,
                            DistributionStrategy<K, V> strategy,
                            Database<K, V> database,
                            int replicas) {
        if (nodes == null || nodes.isEmpty())
            throw new IllegalArgumentException("At least one cache node is required");
        if (replicas < 1) throw new IllegalArgumentException("replicas must be >= 1");
        this.nodes    = new CopyOnWriteArrayList<>(nodes);
        this.strategy = strategy;
        this.database = database;
        this.replicas = replicas;
        for (int i = 0; i < locks.length; i++) locks[i] = new Object();
    }

    /** Returns the value from the first replica holding it, else loads it from the database. */
    public Optional<V> get(K key) {
        membership.readLock().lock();
        try {
            List<CacheNode<K, V>> owners = owners(key);
            Optional<V> cached = firstCached(key, owners);
            if (cached.isPresent()) {
                hits.increment();
                return cached;
            }
            // one thread per key loads; the rest wait and reuse its result
            synchronized (lockFor(key)) {
                Optional<V> loaded = firstCached(key, owners);
                if (loaded.isPresent()) {
                    hits.increment();
                    return loaded;
                }
                misses.increment();
                Optional<V> fromDb = database.get(key);
                fromDb.ifPresent(value -> owners.forEach(node -> tryNode(() -> node.put(key, value))));
                return fromDb;
            }
        } finally {
            membership.readLock().unlock();
        }
    }

    /** Writes the database first, then every replica. */
    public void put(K key, V value) {
        membership.readLock().lock();
        try {
            synchronized (lockFor(key)) {
                database.put(key, value);
                owners(key).forEach(node -> tryNode(() -> node.put(key, value)));
            }
        } finally {
            membership.readLock().unlock();
        }
    }

    public void addNode(CacheNode<K, V> node) {
        membership.writeLock().lock();
        try {
            if (nodes.stream().anyMatch(n -> n.getNodeId().equals(node.getNodeId())))
                throw new IllegalArgumentException("Duplicate node id: " + node.getNodeId());
            nodes.add(node);
            purgeMisplacedKeys();
        } finally {
            membership.writeLock().unlock();
        }
    }

    public void removeNode(String nodeId) {
        membership.writeLock().lock();
        try {
            if (nodes.size() == 1 && nodes.get(0).getNodeId().equals(nodeId))
                throw new IllegalStateException("Cannot remove the last node");
            nodes.removeIf(n -> n.getNodeId().equals(nodeId));
            purgeMisplacedKeys();
        } finally {
            membership.writeLock().unlock();
        }
    }

    /**
     * Drops keys from nodes that no longer own them. Without this, a node that
     * later regains a key would serve the value from before it lost it.
     */
    private void purgeMisplacedKeys() {
        for (CacheNode<K, V> node : nodes) {
            tryNode(() -> {
                for (K key : node.keys()) {
                    if (!owners(key).contains(node)) node.remove(key);
                }
            });
        }
    }

    private List<CacheNode<K, V>> owners(K key) {
        return strategy.getNodes(key, nodes, replicas);
    }

    private Optional<V> firstCached(K key, List<CacheNode<K, V>> owners) {
        for (CacheNode<K, V> node : owners) {
            try {
                Optional<V> value = node.get(key);
                if (value.isPresent()) return value;
            } catch (UncheckedIOException unreachable) {
                // try the next replica, then the database
            }
        }
        return Optional.empty();
    }

    /** A node that cannot be reached is skipped: the database remains correct. */
    private static void tryNode(Runnable action) {
        try {
            action.run();
        } catch (UncheckedIOException unreachable) {
            // its copy expires through TTL; see README limitations
        }
    }

    /** Lock stripe for a key: serialises loads and writes of the same key only. */
    private Object lockFor(K key) {
        return locks[Math.floorMod(key.hashCode(), locks.length)];
    }

    /** Lookup counters since creation. A miss is a lookup that went to the database. */
    public CacheStats stats() {
        return new CacheStats(hits.sum(), misses.sum());
    }

    /** Returns the number of cache nodes. */
    public int nodeCount() { return nodes.size(); }

    /** Describes which node is primary for a key (for debugging). */
    public String routeInfo(K key) {
        return "key=" + key + " → node=" + strategy.getNode(key, nodes).getNodeId();
    }
}
