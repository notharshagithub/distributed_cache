package cache.db;

import java.util.Optional;

/**
 * Abstraction over the backing database.
 *
 * Assumption: database is already available.
 * The DistributedCache depends only on this interface —
 * swap implementations for tests, different databases, etc.
 */
public interface Database<K, V> {

    /** Fetch value by key. Returns empty if key does not exist. */
    Optional<V> get(K key);

    /** Persist a key-value pair to the database. */
    void put(K key, V value);
}


// ── In-memory stub (for testing / demo) ─────────────────────────────────────

class InMemoryDatabase<K, V> implements Database<K, V> {

    private final java.util.Map<K, V> store = new java.util.HashMap<>();

    @Override
    public Optional<V> get(K key) {
        return Optional.ofNullable(store.get(key));
    }

    @Override
    public void put(K key, V value) {
        store.put(key, value);
    }
}
