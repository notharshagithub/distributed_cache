package cache.bench;

import cache.DistributedCache;
import cache.db.Database;
import cache.distribution.ConsistentHashingStrategy;
import cache.node.CacheNodeFactory;

import java.util.Optional;
import java.util.Random;

/** Single-threaded hit rate under a skewed workload, for several cache sizes. */
public final class Benchmark {

    private static final int KEYS = 100_000;
    private static final int LOOKUPS = 2_000_000;

    private Benchmark() {}

    public static void main(String[] args) {
        Database<String, String> database = new Database<>() {
            @Override public Optional<String> get(String key) { return Optional.of("value"); }
            @Override public void put(String key, String value) {}
        };
        System.out.printf("%,d lookups over %,d keys, 4 nodes, LRU%n", LOOKUPS, KEYS);
        for (int perNode : new int[] {250, 2_500, 12_500}) {
            var cache = new DistributedCache<>(CacheNodeFactory.<String, String>createLRUNodes(4, perNode),
                    new ConsistentHashingStrategy<>(160), database);
            Random random = new Random(42);
            long start = System.nanoTime();
            for (int i = 0; i < LOOKUPS; i++) {
                // log-uniform keys: a few are very popular, most are rare
                cache.get("key-" + (int) Math.pow(KEYS, random.nextDouble()));
            }
            double seconds = (System.nanoTime() - start) / 1e9;
            System.out.printf("capacity %6d (%4.1f%% of keys): hit rate %4.1f%%, %.2f M lookups/s%n",
                    perNode * 4, 100.0 * perNode * 4 / KEYS, 100 * cache.stats().hitRate(), LOOKUPS / seconds / 1e6);
        }
    }
}
