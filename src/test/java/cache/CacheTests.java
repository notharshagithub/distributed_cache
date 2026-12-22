package cache;

import cache.distribution.ConsistentHashingStrategy;
import cache.distribution.DistributionStrategy;
import cache.distribution.ModuloDistributionStrategy;
import cache.eviction.EvictionPolicy;
import cache.eviction.LFUEvictionPolicy;
import cache.eviction.MRUEvictionPolicy;
import cache.node.CacheNode;
import cache.node.CacheNodeFactory;

import java.util.List;
import java.util.Optional;

import static cache.TestRunner.check;
import static cache.TestRunner.equal;
import static cache.TestRunner.test;

final class CacheTests {

    static void run() {
        test("LRU node evicts the least recently used key", () -> {
            CacheNode<String, String> node = CacheNodeFactory.<String, String>createLRUNodes(1, 2).get(0);
            node.put("a", "1");
            node.put("b", "2");
            node.get("a");
            node.put("c", "3");
            check(node.containsKey("a") && node.containsKey("c") && !node.containsKey("b"), "b should be gone");
        });

        test("LFU keeps the frequently used key, even after removals", () -> {
            CacheNode<String, String> node = node(new LFUEvictionPolicy<>());
            node.put("a", "1");
            node.put("b", "2");
            node.get("a");
            node.put("c", "3");
            check(node.containsKey("a") && !node.containsKey("b"), "b had the lowest frequency");
            node.remove("c");
            node.put("d", "4");
            node.put("e", "5");
            check(node.containsKey("a") && node.containsKey("e") && !node.containsKey("d"), "d evicted");
        });

        test("MRU evicts the newest access", () -> {
            CacheNode<String, String> node = node(new MRUEvictionPolicy<>());
            node.put("a", "1");
            node.put("b", "2");
            node.get("a");
            node.put("c", "3");
            check(!node.containsKey("a") && node.containsKey("b"), "a was most recent");
        });

        test("miss loads from the database once, then hits", () -> {
            MapDatabase db = new MapDatabase();
            db.rows.put("k", "v");
            DistributedCache<String, String> cache = cache(db, 3, 10);
            equal(Optional.of("v"), cache.get("k"));
            equal(Optional.of("v"), cache.get("k"));
            equal(1, db.reads.get());
        });

        test("failed database write leaves the cache unchanged", () -> {
            MapDatabase db = new MapDatabase();
            DistributedCache<String, String> cache = cache(db, 3, 10);
            cache.put("k", "old");
            db.failWrites = true;
            try {
                cache.put("k", "new");
                check(false, "write should fail");
            } catch (IllegalStateException expected) {
                equal(Optional.of("old"), cache.get("k"));
            }
        });

        test("keys with Integer.MIN_VALUE hash are routable", () -> {
            // "polygenelubricants".hashCode() == Integer.MIN_VALUE
            MapDatabase db = new MapDatabase();
            DistributedCache<String, String> cache = cache(db, 3, 10);
            cache.put("polygenelubricants", "v");
            equal(Optional.of("v"), cache.get("polygenelubricants"));
        });

        test("consistent hashing moves far fewer keys than modulo", () -> {
            double consistent = moved(new ConsistentHashingStrategy<>(160));
            double modulo = moved(new ModuloDistributionStrategy<>());
            check(consistent < 0.30, "consistent moved " + consistent);
            check(modulo > 0.70, "modulo moved " + modulo);
        });

        test("entries expire after their TTL", () -> {
            java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong();
            CacheNode<String, String> node = new cache.node.LocalCacheNode<>("n", 2, new cache.eviction.LRUEvictionPolicy<>(2), 100, now::get);
            node.put("a", "1");
            now.set(99);
            equal(Optional.of("1"), node.get("a"));
            now.set(100);
            equal(Optional.empty(), node.get("a"));
            equal(0, node.size());
        });

        test("concurrent misses for one key load it once", () -> {
            MapDatabase db = new MapDatabase();
            db.rows.put("hot", "v");
            DistributedCache<String, String> cache = cache(db, 3, 10);
            var pool = java.util.concurrent.Executors.newFixedThreadPool(16);
            for (int i = 0; i < 500; i++) pool.submit(() -> cache.get("hot"));
            pool.shutdown();
            check(pool.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS), "timed out");
            equal(1, db.reads.get());
        });

        test("stats count hits and misses", () -> {
            MapDatabase db = new MapDatabase();
            db.rows.put("k", "v");
            DistributedCache<String, String> cache = cache(db, 3, 10);
            cache.get("k");
            cache.get("k");
            cache.get("k");
            cache.get("k");
            equal(new CacheStats(3, 1), cache.stats());
            equal(0.75, cache.stats().hitRate());
        });

        test("replicas serve a key after its primary is removed", () -> {
            MapDatabase db = new MapDatabase();
            List<CacheNode<String, String>> nodes = CacheNodeFactory.createLRUNodes(3, 100);
            var strategy = new ConsistentHashingStrategy<String, String>(100);
            var cache = new DistributedCache<>(nodes, strategy, db, 2);
            cache.put("k", "v");
            cache.removeNode(strategy.getNode("k", nodes).getNodeId());
            equal(Optional.of("v"), cache.get("k"));
            equal(0, db.reads.get());
        });

        test("membership changes never expose a stale value", () -> {
            MapDatabase db = new MapDatabase();
            var strategy = new ModuloDistributionStrategy<String, String>();
            List<CacheNode<String, String>> nodes = CacheNodeFactory.createLRUNodes(3, 100);
            var cache = new DistributedCache<>(nodes.subList(0, 2), strategy, db);
            for (int i = 0; i < 20; i++) cache.put("k" + i, "old");
            cache.addNode(nodes.get(2));
            for (int i = 0; i < 20; i++) cache.put("k" + i, "new");
            cache.removeNode("node-2");
            for (int i = 0; i < 20; i++) equal(Optional.of("new"), cache.get("k" + i));
        });

        test("remote nodes work over HTTP and fail over when one dies", () -> {
            MapDatabase db = new MapDatabase();
            var a = new cache.node.CacheNodeServer(0, CacheNodeFactory.<String, String>createLRUNodes(1, 10).get(0));
            var b = new cache.node.CacheNodeServer(0, CacheNodeFactory.<String, String>createLRUNodes(1, 10).get(0));
            try {
                List<CacheNode<String, String>> nodes = List.of(
                        new cache.node.RemoteCacheNode("localhost:" + a.port()),
                        new cache.node.RemoteCacheNode("localhost:" + b.port()));
                var cache = new DistributedCache<>(nodes, new ConsistentHashingStrategy<>(50), db, 2);
                String key = "user 1&x=/é";
                cache.put(key, "Alice\nline two");
                equal(Optional.of("Alice\nline two"), cache.get(key));
                equal(List.of(key), nodes.get(0).keys());
                a.close();
                equal(Optional.of("Alice\nline two"), cache.get(key));
                equal(0, db.reads.get());
                b.close();
                equal(Optional.of("Alice\nline two"), cache.get(key));
                equal(1, db.reads.get());
            } finally {
                a.close();
                b.close();
            }
        });

        test("put writes through to the database", () -> {
            MapDatabase db = new MapDatabase();
            cache(db, 3, 10).put("k", "v");
            equal("v", db.rows.get("k"));
        });
    }

    /** Fraction of 10,000 keys that change owner when a fifth node joins four. */
    static double moved(DistributionStrategy<String, String> strategy) {
        List<CacheNode<String, String>> five = CacheNodeFactory.createLRUNodes(5, 1);
        List<CacheNode<String, String>> four = five.subList(0, 4);
        int moved = 0;
        for (int i = 0; i < 10_000; i++) {
            if (strategy.getNode("key" + i, four) != strategy.getNode("key" + i, five)) moved++;
        }
        return moved / 10_000.0;
    }

    static CacheNode<String, String> node(EvictionPolicy<String> policy) {
        return CacheNodeFactory.createNode("n", 2, policy);
    }

    static DistributedCache<String, String> cache(MapDatabase db, int nodes, int capacity) {
        List<CacheNode<String, String>> list = CacheNodeFactory.createLRUNodes(nodes, capacity);
        return new DistributedCache<>(list, new ModuloDistributionStrategy<>(), db);
    }
}
