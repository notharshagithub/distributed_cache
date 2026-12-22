package cache;

import cache.db.Database;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Test database that counts reads and can be told to fail writes. */
final class MapDatabase implements Database<String, String> {
    final Map<String, String> rows = new ConcurrentHashMap<>();
    final AtomicInteger reads = new AtomicInteger();
    volatile boolean failWrites;

    @Override public Optional<String> get(String key) {
        reads.incrementAndGet();
        return Optional.ofNullable(rows.get(key));
    }

    @Override public void put(String key, String value) {
        if (failWrites) throw new IllegalStateException("database unavailable");
        rows.put(key, value);
    }
}
