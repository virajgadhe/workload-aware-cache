# CacheMorph

## Workload-Aware Adaptive Cache Replacement for Changing Access Patterns

## Overview

CacheMorph is a Java-based in-memory caching system designed to adapt its replacement strategy to changing data access patterns.

When a cache reaches its capacity, it must remove an existing entry to make room for new data. Traditional policies such as FIFO, LRU and LFU handle this differently, and their effectiveness depends on how the data is accessed.

CacheMorph goes beyond a fixed replacement policy by monitoring access patterns and deciding when a change in strategy is necessary. It also evaluates different replacement policies across multiple workload patterns to understand how their performance varies.

## System Architecture

<p align="center">
  <img src="docs/images/system-architecture.png"
       alt="CacheMorph System Architecture"
       width="900">
</p>

## Motivation

Cache eviction is a practical concern in systems such as [Redis](https://redis.io/docs/latest/develop/reference/eviction/) and [Memcached](https://docs.memcached.org/).

While these systems provide established eviction mechanisms, CacheMorph focuses on a related challenge: adapting replacement strategies to changing workloads without introducing unnecessary policy switches or transition overhead.

## Key Components

- **Cache Engine:** Handles data storage, retrieval and eviction.
- **Replacement Policies:** Implements FIFO, LRU and LFU.
- **Workload Analyzer:** Monitors access patterns using a sliding window.
- **Adaptive Controller:** Decides when to switch replacement policies based on workload characteristics.
- **Performance Analyzer:** Evaluates cache performance and switching overhead.
- **Workload Classifier:** Derives workload characteristics from the observed access profile.
- **Workload Catalog and Benchmark Runner:** Provides deterministic workloads and evaluates replacement policies independently.
- **Dashboard:** Visualizes cache performance metrics, policy switching, workload characteristics and benchmark comparisons.

## Performance Metrics

- Cache hit and miss counts and ratios
- Eviction count
- Request processing time
- Successful and failed policy switch counts
- Policy switching overhead
- Workload characteristics

## Technology Stack

| Component           | Technology        |
| ------------------- | ----------------- |
| Core Implementation | Java 21           |
| Build Tool          | Maven             |
| Testing             | JUnit 5           |
| Dashboard           | Python, Streamlit |
| Visualization       | Plotly            |
| Data Exchange       | JSON              |

The cache engine and adaptive logic are implemented in Java. Python is used for the dashboard and visualization.

## Development Setup

### Prerequisites

- JDK 21
- Apache Maven
- Python 3.12 or compatible version

Verify the installations:

```bash
java -version
mvn -version
python3 --version
```

### Build and Test

Compile the project and run the Java test suite:

```bash
mvn clean test
```

### Run CacheMorph

Execute the Java application:

```bash
mvn exec:java -Dexec.mainClass="io.github.virajgadhe.cachemorph.App"
```

The application executes a changing workload, performs adaptive policy switching, collects performance metrics and exports a JSON report.

The default report location is:

```text
reports/performance-report.json
```

The report directory is generated automatically and is excluded from Git.

### Run Workload Benchmarks

Run independent benchmarks across all five workload types:

```bash
mvn exec:java -Dexec.mainClass="io.github.virajgadhe.cachemorph.App" -Dexec.args="benchmark-workloads"
```

The benchmark runner evaluates FIFO, LRU, LFU and Adaptive against:

- Uniform
- Hot Set
- Highly Skewed
- Sequential Scan
- Changing

Each workload produces a separate JSON report in:

```text
reports/workload-benchmarks/
```

These reports allow the performance of each replacement policy to be compared across different access patterns.

### Run the Controlled Adaptive Evaluation

Run the multi-seed evaluation that freezes the best fixed policy on calibration seeds and reports held-out results:

```bash
mvn exec:java -Dexec.mainClass="io.github.virajgadhe.cachemorph.App" -Dexec.args="evaluate /tmp/cachemorph-evaluation.json"
```

The evaluation uses 10 calibration seeds, 20 held-out seeds, three cache capacities, 50,000 requests per workload and 10 measured repetitions. It reports 95% confidence intervals and compares the adaptive policy against the best fixed policy selected on the calibration set.

On the current held-out workload set, the adaptive policy is within 2 percentage points for 11 of 12 workload/capacity aggregates. The overall mean gap is approximately `-0.35` percentage points (95% CI about `+/- 0.60`). The remaining aggregate is the high-variance phase-changing workload at capacity 512.

### Run the Dashboard

Create and activate a Python virtual environment:

```bash
python3 -m venv venv
source venv/bin/activate
```

Install the dashboard dependencies:

```bash
python -m pip install -r dashboard/requirements.txt
```

Start the Streamlit dashboard:

```bash
streamlit run dashboard/app.py
```

The dashboard reads the JSON reports generated by the Java application and presents the collected results across four sections:

- **Overview:** General cache performance and key metrics.
- **Adaptive Intelligence:** Policy decisions and switching information.
- **Workload Analysis:** Workload characteristics and access patterns.
- **Performance Comparison:** Combined and per-workload benchmark comparisons.

Run CacheMorph before starting the dashboard to generate the latest reports. The dashboard is read-only and does not modify cache behavior or benchmark results

## Project Status

**Core implementation, benchmarking pipeline and Java-to-Python dashboard integration completed.**

Completed:

- FIFO, LRU and LFU replacement policies.
- Cache engine and policy switching.
- Sliding-window workload analysis.
- Workload classification.
- Adaptive policy controller.
- Automatic adaptive policy switching.
- Performance measurement and policy-switching overhead tracking.
- Five deterministic workload profiles.
- Independent benchmarking across all five workloads.
- Controlled multi-seed adaptive evaluation with calibration/held-out separation.
- JSON export for performance, demo history, benchmark results and experimental evaluation.
- Python dashboard with JSON validation and visualization.
- Combined and per-workload performance comparisons.

## References

- [Redis – Key Eviction](https://redis.io/docs/latest/develop/reference/eviction/)
- [Memcached Documentation](https://docs.memcached.org/)
- [ARC – Adaptive Replacement Cache](https://www.usenix.org/conference/fast-03/arc-self-tuning-low-overhead-replacement-cache)
