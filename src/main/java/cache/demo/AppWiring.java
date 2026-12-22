package cache.demo;

import cache.DistributedCache;

import cache.db.Database;
import cache.distribution.DistributionStrategy;
import cache.distribution.ModuloDistributionStrategy;
import cache.node.CacheNode;
import cache.node.CacheNodeFactory;

import java.util.List;
import java.util.Optional;

/**
 * AppWiring — shows full assembly and demonstrates get/put flows.
 *
 * Swap any single component (strategy, eviction, db) without touching others.
 */
public class AppWiring {

    public static void main(String[] args) {

        // ── 1. Build 3 LRU cache nodes, capacity 5 each ─────────────────────
        List<CacheNode<String, String>> nodes =
            CacheNodeFactory.createLRUNodes(3, 5);

        // ── 2. Choose distribution strategy ─────────────────────────────────
        //    Swap to ConsistentHashingStrategy to change routing — nothing else changes.
        DistributionStrategy<String, String> strategy = new ModuloDistributionStrategy<>();

        // ── 3. Stub database ─────────────────────────────────────────────────
        Database<String, String> db = new Database<>() {
            private final java.util.Map<String, String> data = new java.util.HashMap<>();
            { data.put("user:1", "Alice"); data.put("user:2", "Bob"); }
            public Optional<String> get(String k) { return Optional.ofNullable(data.get(k)); }
            public void put(String k, String v)    { data.put(k, v); }
        };

        // ── 4. Build the distributed cache ──────────────────────────────────
        DistributedCache<String, String> cache =
            new DistributedCache<>(nodes, strategy, db);

        // ── 5. Demo ──────────────────────────────────────────────────────────
        System.out.println("=== put ===");
        cache.put("session:abc", "token-xyz");   // write-through: node + db
        cache.put("session:def", "token-123");

        System.out.println("=== get (cache hit) ===");
        System.out.println(cache.get("session:abc"));   // Optional[token-xyz]

        System.out.println("=== get (cache miss → loads from DB) ===");
        System.out.println(cache.get("user:1"));        // Optional[Alice] — loaded from DB

        System.out.println("=== get again (now in cache) ===");
        System.out.println(cache.get("user:1"));        // Optional[Alice] — cache hit

        System.out.println("=== key not in cache or DB ===");
        System.out.println(cache.get("unknown:key"));   // Optional.empty

        System.out.println("=== routing info ===");
        System.out.println(cache.routeInfo("session:abc"));
        System.out.println(cache.routeInfo("user:1"));
    }
}
