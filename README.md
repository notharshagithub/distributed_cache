# Distributed Cache

![CI](https://github.com/notharshagithub/distributed_cache/actions/workflows/ci.yml/badge.svg)

A read-through, write-through cache in plain Java (no dependencies) that spreads
keys over several nodes, in one process or as separate HTTP services, with
consistent hashing, replication, pluggable eviction and TTL.

## How a lookup works

```mermaid
flowchart LR
    C[get key] --> R[Consistent hash ring]
    R --> A[Primary node]
    A -->|hit| V[Return value]
    A -->|miss or unreachable| B[Next replica]
    B -->|hit| V
    B -->|miss| D[(Database, one loader per key)]
    D --> F[Fill replicas] --> V
```

`put` writes the database first, then every replica of the key.

## Features and the reason for each

| Feature | Why |
|---|---|
| Consistent hashing with virtual nodes | Adding a node moves about 1/N of keys instead of most of them |
| Replication | Losing one node does not send its whole key range to the database |
| LRU, LFU, MRU behind one interface | Different access patterns favour different victims |
| TTL | Bounds how long a stale entry can live |
| Striped locks on miss and write | One database load per hot key, and no old value written after a new one |
| Database before cache on write | A failed write is never served from the cache |
| Purge on membership change | A node that regains a key cannot return its old value |

See the [class diagram](docs/class-diagram.md).

## Run it

Requires JDK 17 or newer.

```bash
./build.sh test      # compile with -Werror and run the tests
./build.sh demo      # in-process walkthrough
./build.sh bench     # hit rate against cache size
./build.sh node 7001 # start a cache node: port [capacity] [ttlSeconds]
```

With nodes running, point the coordinator at them:

```java
List<CacheNode<String, String>> nodes = List.of(
        new RemoteCacheNode("localhost:7001"),
        new RemoteCacheNode("localhost:7002"));
var cache = new DistributedCache<>(nodes, new ConsistentHashingStrategy<>(160), database, 2);
```

## Benchmark

2,000,000 lookups over 100,000 keys with a skewed (log-uniform) distribution,
4 in-process LRU nodes, single thread, Intel i7-10610U, JDK 21:

| Total capacity | Share of key space | Hit rate | Million lookups per second |
|---|---|---|---|
| 1,000 | 1% | 48.1% | 0.74 |
| 10,000 | 10% | 72.3% | 0.86 |
| 50,000 | 50% | 90.2% | 0.96 |

Hit rates are reproducible (fixed seed). Throughput is a single run, not JMH, and
excludes network and database latency.

## Limitations

- One coordinator. Several coordinators would not share locks or membership.
- No failure detector: an unreachable node is skipped per request (500 ms timeout)
  and stays in the ring until `removeNode` is called.
- A node that misses a write while unreachable can serve the old value when it
  returns. Set a TTL, or remove and re-add it.
- Node HTTP endpoints have no authentication or TLS; use a private network only.
