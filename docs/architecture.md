# CacheMorph – System Architecture

## 1. Overview

CacheMorph is a modular, Java-based in-memory caching system designed to adapt its replacement policy to changing data access patterns.

The architecture separates cache management, replacement policies, workload analysis, adaptive decision-making and performance reporting. The Java application handles all cache operations, replacement algorithms and adaptive policy decisions. The Python dashboard consumes the exported JSON report and provides performance visualizations.

## 2. System Architecture

```mermaid
flowchart TB
    Client["Client Application"] --> API["AdaptiveCache API<br/>get() / put()"]
    API --> Engine["Cache Engine"]

    Engine <--> |"Read / write"| Storage[("Cache Storage")]
    Engine <--> |"Record access / select victim"| RP["ReplacementPolicy Interface"]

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

        Analyzer --> Classifier
        Classifier --> Controller
    end

    Engine -->|"Cache events"| Analyzer
    Controller -->|"Policy-change request"| Engine

    Engine -->|"Request and switch metrics"| Performance["Performance Analyzer"]
    Performance --> Exporter["JSON Exporter"]
    Exporter --> Report["Schema-v1 JSON Report"]
    Report --> Dashboard["Python Streamlit Dashboard"]
```

The system has two main flows:

- **Cache operations:** The Cache Engine handles requests, storage and eviction using the active replacement policy.
- **Policy adaptation:** The Workload Analyzer observes cache events over a sliding window. The Workload Classifier derives workload characteristics, and the Adaptive Controller decides whether a policy change is justified.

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

Replacement policies determine which entry is removed when the cache reaches its capacity. CacheMorph implements three policies:

| Policy | Eviction Strategy |
| --- | --- |
| FIFO | Evicts the earliest inserted entry. |
| LRU | Evicts the least recently accessed entry. |
| LFU | Evicts the least frequently accessed entry. |

All policies implement the common `ReplacementPolicy` interface, allowing the Cache Engine to use different strategies without changing its cache-operation interface.

### 3.3 Workload Analyzer

The Workload Analyzer observes cache events over a sliding window and builds a profile of recent access patterns.

The profile includes request counts, read/write distribution, hit/miss counts, insert/update counts, unique-key information and reuse characteristics. The Workload Classifier derives workload characteristics from this profile. The adaptive decision logic uses workload concentration and reuse rate when selecting a replacement policy.

Operation mix is recorded as a workload characteristic, but it does not influence policy selection.

### 3.4 Adaptive Controller

The Adaptive Controller evaluates the classified workload and recommends a replacement policy using the configured thresholds.

The default policy-selection rules are:

| Condition | Recommendation |
| --- | --- |
| No workload data is available | No candidate policy |
| Workload concentration is greater than or equal to the LFU threshold (`0.50`) | LFU |
| Otherwise, reuse rate is greater than or equal to the LRU threshold (`0.50`) | LRU |
| Neither threshold is reached | FIFO |

LFU has priority when both the concentration and reuse-rate conditions qualify. Operation mix is not used to choose the policy.

To reduce unnecessary switches caused by temporary workload fluctuations, the controller requires **three consecutive identical recommendations** before requesting a policy change.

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

### 3.6 Dashboard

The Python dashboard uses Streamlit and Plotly to load and validate the exported JSON report and visualize request metrics, policy-switching metrics and workload characteristics.

The dashboard consumes report data; it does not execute cache operations, replacement policies or adaptive decisions.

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

The Java application handles cache operations, replacement, workload analysis, adaptive decisions and performance measurement. The JSON exporter writes the report, and the Python dashboard reads that report for visualization.

```text
Java CacheMorph Application
          |
          v
Performance Analyzer
          |
          v
Schema-v1 JSON Report
          |
          v
Python Streamlit Dashboard
          |
          v
Performance and Workload Visualizations
```

## 7. JSON Export Contract

The Java application exports performance reports in JSON format. The JSON report is the interface between the Java application and the Python dashboard.

The schema-v1 report contains four top-level fields:

- `schemaVersion`: Version of the report format. The current version is `1`.
- `requestMetrics`: Cache request statistics and processing-time metrics.
- `policySwitchMetrics`: Successful and failed policy switches and their switching overhead.
- `latestWorkloadProfile`: The most recently recorded workload profile, or `null` when no profile is available.

### 7.1 JSON Structure

The following example illustrates the report structure. Values are illustrative.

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

### 7.2 Metric Definitions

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

### 7.3 Export Behaviour

The `PerformanceReportJsonExporter` converts a `PerformanceReport` into a JSON string or writes it to a UTF-8 encoded file.

The export follows these rules:

- `schemaVersion` identifies the JSON format version. The current version is `1`.
- Individual cache keys and key-frequency mappings are not exported.
- `latestWorkloadProfile` is `null` when no workload profile is available.
- Performance metrics are cumulative, whereas `latestWorkloadProfile` represents the latest recorded profile. Their request counts may differ.
- The Python report loader validates the report structure and rejects unsupported schema versions.

## 8. Design Considerations

- **Modularity:** Cache management, replacement policies and adaptive logic remain separate components.
- **State preservation:** Existing cache entries are retained during policy transitions.
- **Adaptation stability:** Consecutive identical recommendations reduce unnecessary policy changes.
- **Observable overhead:** Request processing time and policy-switching overhead are recorded as separate metrics.
- **Report compatibility:** The Java exporter and Python dashboard share the versioned JSON contract.

## 9. Project Status

The core Java cache implementation, adaptive policy-selection flow, performance reporting and Python dashboard integration are implemented.

Comparative benchmarking of the adaptive approach against fixed FIFO, LRU and LFU policies remains future work.
