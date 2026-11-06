# CacheMorph

**Workload-Aware Adaptive Cache Replacement for Changing Access Patterns**

## Overview

CacheMorph is a Java-based in-memory caching system designed to adapt its replacement strategy to changing data access patterns.

When a cache reaches its capacity, it must remove an existing entry to make room for new data. Traditional policies such as FIFO, LRU and LFU handle this differently, and their effectiveness depends on how the data is accessed.

CacheMorph aims to go beyond a fixed replacement policy by monitoring access patterns and deciding when a change in strategy is actually necessary.

## Motivation

Cache eviction is a practical concern in systems such as [Redis](https://redis.io/docs/latest/develop/reference/eviction/) and [Memcached](https://docs.memcached.org/).

While these systems provide established eviction mechanisms, CacheMorph focuses on a related challenge: adapting replacement strategies to changing workloads without introducing unnecessary policy switches or transition overhead.

## Key Components

- **Cache Engine:** Handles data storage, retrieval and eviction.
- **Replacement Policies:** Implements FIFO, LRU and LFU.
- **Workload Analyzer:** Monitors access patterns and identifies changes.
- **Adaptive Controller:** Decides when to switch replacement policies.
- **Performance Analyzer:** Evaluates cache performance and switching overhead.
- **Dashboard:** Visualizes cache activity and performance comparisons.

## Performance Metrics

- Cache hit and miss ratios
- Eviction count
- Request processing time
- Policy switch count
- Switching overhead

## Technology Stack

| Component | Technology |
|---|---|
| Core Implementation | Java 21 |
| Build Tool | Maven |
| Testing | JUnit 5 |
| Dashboard | Python, Streamlit |
| Visualization | Plotly |
| Data Exchange | JSON |

The cache engine and adaptive logic will be implemented in Java. Python will be used for the dashboard and visualization.

## Development Setup

### Prerequisites
- JDK 21
- Apache Maven

Verify the installations:

```bash
java -version
mvn -version
```

### Build
Compile the project:

```bash
mvn clean compile
```

### Run
Execute the application:

```bash
java -cp target/classes io.github.virajgadhe.cachemorph.App
```

## Project Status

**Under Development**

## References

- [Redis – Key Eviction](https://redis.io/docs/latest/develop/reference/eviction/)
- [Memcached Documentation](https://docs.memcached.org/)
- [ARC – Adaptive Replacement Cache](https://www.usenix.org/conference/fast-03/arc-self-tuning-low-overhead-replacement-cache)
