# CacheMorph – System Architecture

## 1. Overview

CacheMorph is a modular, Java-based in-memory caching system designed to adapt its replacement policy to changing data access patterns.

The architecture separates cache management, replacement policies, workload analysis, adaptive decision-making, benchmarking and performance reporting. The Java application handles cache operations, replacement algorithms, adaptive policy decisions and benchmark execution. The Python dashboard consumes the exported JSON reports and provides performance visualizations.

CacheMorph supports two execution paths: adaptive cache execution using a changing workload, and independent benchmarking of fixed and adaptive strategies across a set of deterministic workloads.

## 2. System Architecture

```mermaid
flowchart TB
    Client["Client Application"] --> API["AdaptiveCache API<br/>get() / put()"]
    API --> Engine["Cache Engine"]

    Engine <-->|Read / write| Storage[("Cache Storage")]
    Engine <-->|Record access / select victim| RP["ReplacementPolicy Interface"]

    subgraph Policies["Replacement Policy Implementations"]
        FIFO["FIFO"]
        LRU["LRU"]
        LFU["LFU"]
    end

    FIFO -.->|"Implements"| RP
    LRU -.->|"Implements"| RP
    LFU -.->|"Implements"| RP

    subgraph Adaptive["Adaptive Integration"]
        Analyzer["Workload Analyzer<br/>Sliding Window"]
        Classifier["Workload Classifier"]
        Controller["Adaptive Controller"]
        Analyzer --> Classifier --> Controller
    end

    Engine -->|"Cache events"| Analyzer
    Controller -->|"Policy-change request"| Engine

    Engine -->|"Request and switch metrics"| Performance["Performance Analyzer"]
    Performance --> PerfExporter["Performance Report JSON Exporter"]
    PerfExporter --> PerfReport["performance-report.json<br/>Schema v1"]

    subgraph Evaluation["Workload Evaluation"]
        Catalog["Workload Catalog<br/>Five deterministic workloads"]
        Runner["Policy Benchmark Runner"]
        Catalog --> Runner
        Runner -->|"FIFO / LRU / LFU / Adaptive"| BenchmarkExporter["Benchmark Results JSON Exporter"]
        BenchmarkExporter --> CombinedBench["benchmark-results.json"]
        BenchmarkExporter --> WorkloadReports["Per-workload JSON reports"]
    end

    Demo["Demo Mode"] --> DemoExporter["Demo History JSON Export"]
    DemoExporter --> DemoReport["demo-history.json"]

    subgraph DashboardLayer["Visualization"]
        Dashboard["Python Streamlit Dashboard"]
    end

    PerfReport --> Dashboard
    CombinedBench --> Dashboard
    WorkloadReports --> Dashboard
    DemoReport --> Dashboard
```

The system has three main flows:

- **Cache operations and policy adaptation:** The Cache Engine handles requests, storage and eviction using the active replacement policy. The Workload Analyzer observes cache events over a sliding window. The Workload Classifier derives workload characteristics, and the Adaptive Controller decides whether a policy change is justified.
- **Benchmarking and reporting:** The Workload Catalog supplies deterministic access patterns to the Policy Benchmark Runner. The runner evaluates FIFO, LRU, LFU and Adaptive against each workload and exports combined and per-workload benchmark results. Demo execution also produces a demo-history report.
- **Dashboard visualization:** The Python dashboard loads the generated performance, demo-history and benchmark JSON reports. It validates the input data and presents the recorded results without executing cache operations or making adaptive decisions.

The Cache Engine applies a requested policy change. Existing cache entries are retained when the replacement policy is rebuilt.

## 3. Core Components

### 3.1 Cache Engine

The Cache Engine manages cache operations and coordinates storage and eviction.

- Handles `get()` and `put()` operations.
- Maintains cache entries and capacity.
- Tracks cache hits and misses.
- Requests eviction when the cache is full.
- Coordinates with the active replacement policy.
- Publishes cache events for workload analysis.
- Reports request metrics to the Performance Analyzer.

### 3.2 Replacement Policies

Replacement policies determine which entry is removed when the cache reaches its capacity. CacheMorph implements three fixed policies:

| Policy | Eviction Strategy                           |
| ------ | ------------------------------------------- |
| FIFO   | Evicts the earliest inserted entry.         |
| LRU    | Evicts the least recently accessed entry.   |
| LFU    | Evicts the least frequently accessed entry. |

All policies implement the common `ReplacementPolicy` interface, allowing the Cache Engine to use different strategies without changing its cache-operation interface.

### 3.3 Workload Analyzer

The Workload Analyzer observes cache events over a sliding window and builds a profile of recent access patterns.

The profile includes request counts, read/write distribution, hit/miss counts, insert/update counts, unique-key information and reuse characteristics. The Workload Classifier derives workload characteristics from this profile. The adaptive decision logic uses workload concentration and reuse rate when selecting a replacement policy.

Operation mix is recorded as a workload characteristic, but it does not influence policy selection.

### 3.4 Adaptive Controller

The Adaptive Controller evaluates the classified workload and recommends a replacement policy using the configured thresholds.

The default policy-selection rules are:

| Condition                                                                      | Recommendation      |
| ------------------------------------------------------------------------------ | ------------------- |
| No workload data is available                                                  | No candidate policy |
| Workload concentration is greater than or equal to the LFU threshold (`0.08`)  | LFU                 |
| Otherwise, reuse rate is greater than or equal to the LRU threshold (`0.75`)   | LRU                 |
| Neither threshold is reached                                                   | FIFO                |

LFU has priority when both the concentration and reuse-rate conditions qualify. Operation mix is not used to choose the policy. The thresholds are calibrated against the normalized concentration and reuse values produced by the sliding window; the previous `0.50` concentration threshold was above the range observed for skewed windows.

The controller also applies:

- A hysteresis margin (`0.02`) so the active policy can remain selected near a threshold.
- Three consecutive identical recommendations before a policy change.
- A cooldown of four evaluations after a successful switch.
- An eviction-pressure gate that requires at least one eviction between evaluations before switching.
- Evaluation every quarter of a window (`max(1, windowCapacity / 4)`) rather than on every cache event.

### 3.5 Performance Analyzer

The Performance Analyzer records cache-request metrics and policy-switch metrics.

Request metrics include:

- Request count
- Hit and miss counts
- Read hit ratio
- Eviction count
- Request processing time in nanoseconds, including total, average, minimum and maximum values

Policy-switch metrics separately track successful and failed switch counts and their total and average switching overhead in nanoseconds.

Request processing time includes synchronous event-listener processing. Policy-switching overhead is also recorded separately so the cost of policy transitions can be inspected directly.

### 3.6 Workload Catalog and Benchmark Runner

The Workload Catalog provides five deterministic workload profiles:

- Uniform
- Hot Set
- Highly Skewed
- Sequential Scan
- Changing

The Policy Benchmark Runner evaluates FIFO, LRU, LFU and Adaptive against each workload. Each strategy is evaluated independently using the same workload trace for that workload, with a fresh cache state for the run. This allows the results to be compared without carrying cache contents from one strategy's run into another.

The benchmark runner exports benchmark results as JSON. It produces an overall benchmark-results report and a separate report for each workload under `reports/workload-benchmarks/`.

The benchmark results show how each strategy performs for the tested access pattern. They do not assume that the adaptive strategy will outperform every fixed policy on every workload.

### 3.7 Demo History Export

Demo execution records its run history and exports it as JSON. The dashboard uses this report to present demo activity alongside the performance and benchmark results.

### 3.8 Dashboard

The Python dashboard uses Streamlit and Plotly to load and validate the generated JSON reports. It presents the data in four sections:

- **Overview:** General cache performance and key metrics.
- **Adaptive Intelligence:** Adaptive policy decisions and switching information.
- **Workload Analysis:** Workload characteristics and access patterns.
- **Performance Comparison:** Combined and per-workload benchmark comparisons.

The dashboard consumes report data; it does not execute cache operations, replacement policies, benchmark runs or adaptive decisions. It is read-only with respect to the generated reports and cache implementation.

## 4. Policy Switching

A policy change preserves the cache's existing entries rather than clearing the cache. The entries retain the metadata required by the supported policies:

- Insertion order
- Last-access order
- Access frequency

When a policy change is requested:

1. The Adaptive Controller sends the selected policy to the Cache Engine.
2. The Cache Engine initializes the new policy using the existing cache entries and their metadata.
3. The new policy rebuilds its internal state.
4. The Cache Engine activates the new policy after the rebuild succeeds.

If rebuilding the new policy fails, the requested policy is not activated and the existing active policy remains in use. Successful and failed switches are tracked separately, and their overhead is measured in nanoseconds.

## 5. Request Processing

### Get Operation

1. The Cache Engine searches for the requested key.
2. On a hit, it returns the value and updates the entry's access metadata.
3. On a miss, it records the miss.
4. The cache event is published for workload analysis, and request metrics are recorded.

### Put Operation

1. The Cache Engine checks whether the key already exists.
2. If it exists, the stored value is updated.
3. Otherwise, the available cache capacity is checked.
4. If the cache is full, the active policy selects an entry for eviction.
5. The selected entry is removed and the new entry is inserted.
6. The cache event is published for workload analysis, and request metrics are recorded.

The Workload Analyzer evaluates cache events over its sliding window. The Adaptive Controller uses the resulting workload characteristics and its consecutive-recommendation requirement to decide whether to request a policy change.

## 6. Data Flow

The Java application handles cache operations, replacement, workload analysis, adaptive decisions and performance measurement. It also runs deterministic workload benchmarks and exports the resulting reports. The Python dashboard reads the generated JSON files for visualization.

```text
Adaptive Cache Execution

Cache Engine
     |
     +----> Workload Analyzer
     |             |
     |             v
     |      Workload Classifier
     |             |
     |             v
     |      Adaptive Controller
     |             |
     |             +----> Cache Engine (policy-change request)
     |
     v
Performance Analyzer
     |
     v
performance-report.json

Workload Benchmark Execution

Workload Catalog
     |
     v
Policy Benchmark Runner
     |
     +----> FIFO
     +----> LRU
     +----> LFU
     +----> Adaptive
     |
     v
Benchmark JSON Export
     |
     +----> benchmark-results.json
     +----> reports/workload-benchmarks/*.json

Demo Execution

Demo Mode
     |
     v
Demo History JSON Export
     |
     v
demo-history.json

All generated reports
     |
     v
Python Streamlit Dashboard
     |
     v
Overview, Adaptive Intelligence,
Workload Analysis and Performance Comparison
```

## 7. JSON Export Contract

JSON reports are the interface between the Java application and the Python dashboard. The application exports separate artifacts for normal performance reporting, demo history and benchmark results.

### 7.1 Performance Report: Schema v1

The existing performance report uses schema version `1` and contains four top-level fields:

- `schemaVersion`: Version of the report format. The current version is `1`.
- `requestMetrics`: Cache request statistics and processing-time metrics.
- `policySwitchMetrics`: Successful and failed policy switches and their switching overhead.
- `latestWorkloadProfile`: The most recently recorded workload profile, or `null` when no profile is available.

The schema-v1 performance report remains the report used for the regular adaptive cache execution. The additional demo and benchmark reports do not replace this report.

#### JSON Structure

The following example illustrates the performance report structure. Values are illustrative.

```json
{
  "schemaVersion": 1,
  "requestMetrics": {
    "requestCount": 100,
    "hitCount": 60,
    "missCount": 20,
    "readHitRatio": 0.75,
    "evictionCount": 10,
    "processingTimeNanos": {
      "total": 5000000,
      "average": 50000.0,
      "minimum": 1000,
      "maximum": 150000
    }
  },
  "policySwitchMetrics": {
    "successfulSwitchCount": 3,
    "failedSwitchCount": 1,
    "successfulSwitchingOverheadNanos": {
      "total": 900000,
      "average": 300000.0
    },
    "failedSwitchingOverheadNanos": {
      "total": 200000,
      "average": 200000.0
    }
  },
  "latestWorkloadProfile": {
    "requestCount": 100,
    "readCount": 80,
    "writeCount": 20,
    "hitCount": 60,
    "missCount": 20,
    "insertCount": 12,
    "updateCount": 8,
    "uniqueKeyCount": 15,
    "reuseRate": 0.85
  }
}
```

### 7.2 Additional JSON Reports

In addition to `performance-report.json`, the application generates:

| Report                                             | Purpose                                                                |
| -------------------------------------------------- | ---------------------------------------------------------------------- |
| `demo-history.json`                                | Stores demo run history for the dashboard.                             |
| `benchmark-results.json`                           | Stores the combined benchmark results used for performance comparison. |
| `reports/workload-benchmarks/uniform.json`         | Benchmark results for the Uniform workload.                            |
| `reports/workload-benchmarks/hot-set.json`         | Benchmark results for the Hot Set workload.                            |
| `reports/workload-benchmarks/highly-skewed.json`   | Benchmark results for the Highly Skewed workload.                      |
| `reports/workload-benchmarks/sequential-scan.json` | Benchmark results for the Sequential Scan workload.                    |
| `reports/workload-benchmarks/changing.json`        | Benchmark results for the Changing workload.                           |

The Python report loader validates the supported report structures before the dashboard uses the data. The workload reports allow each access pattern to be inspected separately, while the combined benchmark report provides an overall comparison.

### 7.3 Metric Definitions

- `requestCount`: Total number of cache requests recorded by the Performance Analyzer.
- `hitCount`: Number of successful GET requests.
- `missCount`: Number of unsuccessful GET requests.
- `readHitRatio`: Ratio of cache hits to total GET requests.
- `evictionCount`: Total number of evicted entries.
- `processingTimeNanos`: Total, average, minimum and maximum request processing times in nanoseconds.
- `successfulSwitchCount`: Number of successful replacement-policy switches.
- `failedSwitchCount`: Number of failed replacement-policy switches.
- `successfulSwitchingOverheadNanos`: Total and average time spent on successful switches.
- `failedSwitchingOverheadNanos`: Total and average time spent on failed switches.

The read hit ratio is calculated as:

```text
hitCount / (hitCount + missCount)
```

The workload profile contains the request count, read/write distribution, hit/miss counts, insert/update counts, unique-key count and reuse rate for the latest recorded profile.

### 7.4 Export Behaviour

The `PerformanceReportJsonExporter` converts a `PerformanceReport` into a JSON string or writes it to a UTF-8 encoded file.

The performance export follows these rules:

- `schemaVersion` identifies the JSON format version. The current version is `1`.
- Individual cache keys and key-frequency mappings are not exported.
- `latestWorkloadProfile` is `null` when no workload profile is available.
- Performance metrics are cumulative, whereas `latestWorkloadProfile` represents the latest recorded profile. Their request counts may differ.
- The Python report loader validates the report structure and rejects unsupported schema versions or invalid report data.

The benchmark and demo-history reports are validated separately by the Python dashboard loader.

## 8. Design Considerations

- **Modularity:** Cache management, replacement policies, adaptive logic and benchmarking remain separate components.
- **State preservation:** Existing cache entries are retained during policy transitions.
- **Adaptation stability:** Consecutive identical recommendations reduce unnecessary policy changes.
- **Comparable evaluation:** Each policy is evaluated independently against the same workload trace for a given workload.
- **Observable overhead:** Request processing time and policy-switching overhead are recorded as separate metrics.
- **Report compatibility:** The existing schema-v1 performance report is retained while demo-history and benchmark reports support the expanded dashboard.
- **Read-only visualization:** The dashboard displays exported data and does not change cache behavior or benchmark results.

## 9. Project Status

The core Java cache implementation, adaptive policy-selection flow, performance reporting, workload benchmarking and Python dashboard integration are implemented.

Completed:

- FIFO, LRU and LFU replacement policies.
- Cache engine and policy switching with cache-state preservation.
- Sliding-window workload analysis and workload classification.
- Adaptive policy controller with consecutive-recommendation checks.
- Performance measurement and policy-switching overhead tracking.
- JSON performance report export using the existing schema-v1 contract.
- Demo-history JSON export and validation.
- Five deterministic workload profiles.
- Independent benchmarking of FIFO, LRU, LFU and Adaptive across all five workloads.
- Combined and per-workload benchmark JSON reports.
- Four-section Streamlit dashboard with JSON validation and visualization.
