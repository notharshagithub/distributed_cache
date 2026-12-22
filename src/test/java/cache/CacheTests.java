package cache;

import cache.distribution.ModuloDistributionStrategy;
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

        test("put writes through to the database", () -> {
            MapDatabase db = new MapDatabase();
            cache(db, 3, 10).put("k", "v");
            equal("v", db.rows.get("k"));
        });
    }

    static DistributedCache<String, String> cache(MapDatabase db, int nodes, int capacity) {
        List<CacheNode<String, String>> list = CacheNodeFactory.createLRUNodes(nodes, capacity);
        return new DistributedCache<>(list, new ModuloDistributionStrategy<>(), db);
    }
}
