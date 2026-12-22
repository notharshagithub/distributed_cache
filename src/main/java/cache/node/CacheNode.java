package cache.node;

import java.util.List;
import java.util.Optional;

/** One cache server, either in this process or reached over the network. */
public interface CacheNode<K, V> {
    Optional<V> get(K key);
    void put(K key, V value);
    void remove(K key);
    boolean containsKey(K key);
    List<K> keys();
    int size();
    String getNodeId();
}
