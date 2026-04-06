# Distributed Cache — Class Diagram

```mermaid
classDiagram

  %% ── Eviction ────────────────────────────────────────────────────
  class EvictionPolicy {
    <<interface>>
    + recordAccess(key: K) void
    + recordInsertion(key: K) void
    + evict() K
    + remove(key: K) void
  }

  class LRUEvictionPolicy {
    - orderMap: LinkedHashMap~K, Boolean~
    + recordAccess(key: K) void
    + recordInsertion(key: K) void
    + evict() K
    + remove(key: K) void
  }

  class MRUEvictionPolicy {
    - mostRecent: K
    + recordAccess(key: K) void
    + recordInsertion(key: K) void
    + evict() K
    + remove(key: K) void
  }

  class LFUEvictionPolicy {
    - freqMap: Map~K, Integer~
    - buckets: Map~Integer, LinkedHashSet~
    - minFreq: int
    + recordAccess(key: K) void
    + recordInsertion(key: K) void
    + evict() K
    + remove(key: K) void
  }

  %% ── Cache Node ──────────────────────────────────────────────────
  class CacheNode {
    - nodeId: String
    - capacity: int
    - store: Map~K, V~
    - evictionPolicy: EvictionPolicy~K~
    + get(key: K) Optional~V~
    + put(key: K, value: V) void
    + containsKey(key: K) boolean
    + remove(key: K) void
    + getNodeId() String
    + size() int
    + capacity() int
  }

  class CacheNodeFactory {
    <<static>>
    + createLRUNodes(count: int, capacity: int) List~CacheNode~$
    + createNode(nodeId: String, capacity: int, policy: EvictionPolicy) CacheNode$
  }

  %% ── Distribution ────────────────────────────────────────────────
  class DistributionStrategy {
    <<interface>>
    + getNode(key: K, nodes: List~CacheNode~) CacheNode~K,V~
  }

  class ModuloDistributionStrategy {
    + getNode(key: K, nodes: List~CacheNode~) CacheNode~K,V~
  }

  class ConsistentHashingStrategy {
    - virtualNodes: int
    - ring: TreeMap~Integer, CacheNode~
    + addNode(node: CacheNode) void
    + removeNode(node: CacheNode) void
    + getNode(key: K, nodes: List~CacheNode~) CacheNode~K,V~
  }

  %% ── Database ────────────────────────────────────────────────────
  class Database {
    <<interface>>
    + get(key: K) Optional~V~
    + put(key: K, value: V) void
  }

  class InMemoryDatabase {
    - store: Map~K, V~
    + get(key: K) Optional~V~
    + put(key: K, value: V) void
  }

  %% ── Distributed Cache (Facade) ──────────────────────────────────
  class DistributedCache {
    - nodes: List~CacheNode~K,V~~
    - strategy: DistributionStrategy~K,V~
    - database: Database~K,V~
    + get(key: K) Optional~V~
    + put(key: K, value: V) void
    + nodeCount() int
    + routeInfo(key: K) String
  }

  %% ── Relationships ───────────────────────────────────────────────
  EvictionPolicy <|.. LRUEvictionPolicy          : implements
  EvictionPolicy <|.. MRUEvictionPolicy          : implements
  EvictionPolicy <|.. LFUEvictionPolicy          : implements

  DistributionStrategy <|.. ModuloDistributionStrategy    : implements
  DistributionStrategy <|.. ConsistentHashingStrategy     : implements

  Database <|.. InMemoryDatabase                 : implements

  CacheNode --> EvictionPolicy                   : uses
  CacheNodeFactory ..> CacheNode                 : creates
  CacheNodeFactory ..> EvictionPolicy            : uses

  DistributedCache --> DistributionStrategy      : uses
  DistributedCache --> Database                  : uses
  DistributedCache "1" --> "1..*" CacheNode      : manages
```
