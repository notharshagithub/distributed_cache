# Class diagram

```mermaid
classDiagram
  class CacheNode {
    <<interface>>
  }
  class EvictionPolicy {
    <<interface>>
  }
  class DistributionStrategy {
    <<interface>>
  }
  class Database {
    <<interface>>
  }
  CacheNode <|.. LocalCacheNode
  CacheNode <|.. RemoteCacheNode
  RemoteCacheNode ..> CacheNodeServer : HTTP
  CacheNodeServer --> LocalCacheNode
  LocalCacheNode --> EvictionPolicy
  EvictionPolicy <|.. LRUEvictionPolicy
  EvictionPolicy <|.. LFUEvictionPolicy
  EvictionPolicy <|.. MRUEvictionPolicy
  DistributionStrategy <|.. ModuloDistributionStrategy
  DistributionStrategy <|.. ConsistentHashingStrategy
  DistributedCache --> CacheNode : 1..*
  DistributedCache --> DistributionStrategy
  DistributedCache --> Database
```
