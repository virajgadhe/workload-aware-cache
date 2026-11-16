from pathlib import Path

import plotly.express as px
import plotly.graph_objects as go
import streamlit as st

try:
    from report_loader import (
        ReportValidationError,
        load_report,
        load_demo_history,
        load_benchmark_results,
    )
except ModuleNotFoundError:
    from dashboard.report_loader import (
        ReportValidationError,
        load_report,
        load_demo_history,
        load_benchmark_results,
    )


st.set_page_config(
    page_title="CacheMorph",
    page_icon="",
    layout="wide",
)

ROOT = Path(__file__).resolve().parent.parent
REPORTS = ROOT / "reports"

WORKLOAD_BENCHMARK_FILES = {
    "Uniform": "uniform.json",
    "Hot Set": "hot-set.json",
    "Highly Skewed": "highly-skewed.json",
    "Sequential Scan": "sequential-scan.json",
    "Changing": "changing.json",
}


def format_duration(nanoseconds):
    if nanoseconds < 1_000:
        return f"{nanoseconds:.0f} ns"
    if nanoseconds < 1_000_000:
        return f"{nanoseconds / 1_000:.2f} µs"
    if nanoseconds < 1_000_000_000:
        return f"{nanoseconds / 1_000_000:.3f} ms"
    return f"{nanoseconds / 1_000_000_000:.3f} s"


def load_document(filename, loader):
    path = REPORTS / filename

    if not path.is_file():
        return None, f"{filename} was not found."

    try:
        return loader(path.read_bytes()), None
    except ReportValidationError as error:
        return None, f"{filename}: {error}"
    except OSError as error:
        return None, f"{filename}: unable to read file: {error}"


def show_table(rows, height=350):
    if rows:
        st.dataframe(
            rows,
            width="stretch",
            hide_index=True,
            height=height,
        )
    else:
        st.info("No records are available.")


def display_overview(report, demo):
    st.header("Overview")
    st.caption(
        "Current cache state and cumulative request metrics from the "
        "Java performance report and demo history."
    )

    metrics = report["requestMetrics"] if report else None
    policy_metrics = report["policySwitchMetrics"] if report else None

    columns = st.columns(4)

    columns[0].metric(
        "Total Requests",
        f"{metrics['requestCount']:,}" if metrics else "N/A",
    )

    columns[1].metric(
        "GET Hit Ratio",
        f"{metrics['readHitRatio']:.2%}" if metrics else "N/A",
    )

    columns[2].metric(
        "Active Policy",
        demo["activePolicy"] if demo else "N/A",
    )

    if demo:
        occupancy = demo["cacheOccupancy"]
        capacity = demo["cacheCapacity"]
        columns[3].metric(
            "Cache Occupancy",
            f"{occupancy} / {capacity}",
            f"{occupancy / capacity:.0%} utilized",
        )
    else:
        columns[3].metric("Cache Occupancy", "N/A")

    st.divider()

    st.subheader("Request and Eviction Metrics")

    if metrics:
        timing = metrics["processingTimeNanos"]

        columns = st.columns(4)
        columns[0].metric("GET Hits", f"{metrics['hitCount']:,}")
        columns[1].metric("GET Misses", f"{metrics['missCount']:,}")
        columns[2].metric("Evictions", f"{metrics['evictionCount']:,}")
        columns[3].metric(
            "Average Request Processing",
            format_duration(timing["average"]),
        )

        st.caption(
            f"Total processing time: {format_duration(timing['total'])} "
            f"| Minimum: {format_duration(timing['minimum'])} "
            f"| Maximum: {format_duration(timing['maximum'])}"
        )
    else:
        st.info("The cumulative performance report is unavailable.")

    if policy_metrics:
        successful = policy_metrics["successfulSwitchCount"]
        failed = policy_metrics["failedSwitchCount"]

        columns = st.columns(3)
        columns[0].metric("Successful Policy Switches", successful)
        columns[1].metric("Failed Policy Switches", failed)
        columns[2].metric(
            "Average Successful Switch Overhead",
            format_duration(
                policy_metrics["successfulSwitchingOverheadNanos"]["average"]
            ) if successful else "N/A",
        )

    st.divider()
    st.subheader("Current Cache Contents")

    if demo:
        snapshot_rows = []

        for entry in sorted(
            demo["cacheSnapshot"],
            key=lambda item: item["insertionOrder"],
        ):
            product = entry["value"]
            snapshot_rows.append({
                "Key": entry["key"],
                "Product": product.get("name", "Unknown"),
                "Category": product.get("category", "Unknown"),
                "Price": (
                    f"₹{product['price']:,.2f}"
                    if isinstance(product.get("price"), (int, float))
                    else "N/A"
                ),
                "Access Count": entry["accessCount"],
                "Insertion Order": entry["insertionOrder"],
                "Last Access Order": entry["lastAccessOrder"],
            })

        show_table(snapshot_rows, height=320)
    else:
        st.info("Demo history is unavailable.")

    st.divider()
    st.subheader("Recent Evictions")

    if demo and demo["evictionHistory"]:
        recent = []

        for event in reversed(demo["evictionHistory"][-10:]):
            evicted = event["evictedEntry"]["value"]
            inserted = event["insertedValue"]

            recent.append({
                "Event": event["eventSequence"],
                "Evicted Key": event["evictedEntry"]["key"],
                "Evicted Product": evicted.get("name", "Unknown"),
                "Inserted Key": event["insertedKey"],
                "Inserted Product": inserted.get("name", "Unknown"),
                "Active Policy": event["activePolicy"],
            })

        show_table(recent, height=300)
    elif demo:
        st.info("No evictions have been recorded.")
    else:
        st.info("Demo history is unavailable.")


def build_policy_timeline(decisions):
    sequences = [item["eventSequence"] for item in decisions]
    active_policies = [item["activePolicyAfter"] for item in decisions]

    hover_text = []
    for item in decisions:
        classification = item["classification"]
        hover_text.append(
            f"Event: {item['eventSequence']}<br>"
            f"Active policy: {item['activePolicyAfter']}<br>"
            f"Action: {item['action']}<br>"
            f"Recommended: {item['recommendedPolicy'] or 'No candidate'}<br>"
            f"Operation mix: {classification['operationMix']}<br>"
            f"Frequency distribution: "
            f"{classification['frequencyDistribution']}<br>"
            f"Reuse rate: {classification['reuseRate']:.2%}"
        )

    figure = go.Figure()

    figure.add_trace(go.Scatter(
        x=sequences,
        y=active_policies,
        mode="lines",
        line_shape="hv",
        name="Active policy",
        text=hover_text,
        hovertemplate="%{text}<extra></extra>",
    ))

    switches = [
        item for item in decisions if item["action"] == "SWITCHED"
    ]

    if switches:
        switch_text = [
            (
                f"Event: {item['eventSequence']}<br>"
                f"{item['activePolicyBefore']} → "
                f"{item['activePolicyAfter']}<br>"
                f"Switch duration: "
                f"{format_duration(item['switchingDurationNanos'])}"
            )
            for item in switches
        ]

        figure.add_trace(go.Scatter(
            x=[item["eventSequence"] for item in switches],
            y=[item["activePolicyAfter"] for item in switches],
            mode="markers",
            name="Successful switch",
            marker={"symbol": "diamond", "size": 11},
            text=switch_text,
            hovertemplate="%{text}<extra></extra>",
        ))

    figure.update_layout(
        title="Active Replacement Policy Over the Demo",
        xaxis_title="Event Sequence",
        yaxis_title="Active Policy",
        yaxis={
            "categoryorder": "array",
            "categoryarray": ["FIFO", "LRU", "LFU"],
        },
        hovermode="closest",
        legend_title="Event",
    )

    return figure


def display_adaptive_intelligence(demo):
    st.header("Adaptive Intelligence")
    st.caption(
        "Controller recommendations, decisions and actual policy "
        "transitions recorded during Demo Mode."
    )

    if not demo:
        st.info("Demo history is unavailable.")
        return

    decisions = demo["adaptiveDecisionHistory"]

    if not decisions:
        st.info("No adaptive decisions have been recorded.")
        return

    action_counts = {}
    for item in decisions:
        action = item["action"]
        action_counts[action] = action_counts.get(action, 0) + 1

    columns = st.columns(5)
    columns[0].metric("Evaluations", f"{len(decisions):,}")
    columns[1].metric("Successful Switches", action_counts.get("SWITCHED", 0))
    columns[2].metric("Retained", action_counts.get("RETAINED", 0))
    columns[3].metric("Deferred", action_counts.get("DEFERRED", 0))
    columns[4].metric(
        "Failed / No Candidate",
        action_counts.get("FAILED", 0) + action_counts.get("NO_CANDIDATE", 0),
    )

    st.plotly_chart(
        build_policy_timeline(decisions),
        width="stretch",
    )

    st.divider()
    st.subheader("Complete Decision History")
    st.caption(
        "Every recorded controller evaluation is shown in chronological "
        "order. A recommendation does not necessarily mean a policy switch."
    )

    rows = []

    for item in decisions:
        classification = item["classification"]

        rows.append({
            "Event": item["eventSequence"],
            "Operation Mix": classification["operationMix"],
            "Frequency Distribution": classification["frequencyDistribution"],
            "Reuse Rate": f"{classification['reuseRate']:.2%}",
            "Frequency Concentration": (
                f"{classification['frequencyConcentration']:.2%}"
            ),
            "Recommended Policy": item["recommendedPolicy"] or "None",
            "Consecutive Recommendations": (
                item["consecutiveRecommendationCount"]
            ),
            "Action": item["action"],
            "Policy Before": item["activePolicyBefore"],
            "Policy After": item["activePolicyAfter"],
            "Switch Duration": format_duration(
                item["switchingDurationNanos"]
            ),
            "Explanation": item["explanation"],
            "Failure Type": item["failureType"] or "",
            "Failure Message": item["failureMessage"] or "",
        })

    show_table(rows, height=520)


def display_workload_analysis(demo):
    st.header("Workload Analysis")
    st.caption(
        "Sliding-window observations collected during the adaptive demo."
    )

    if not demo:
        st.info("Demo history is unavailable.")
        return

    history = demo["workloadProfileHistory"]

    if not history:
        st.info("No workload profile observations are available.")
        return

    latest = history[-1]
    profile = latest["profile"]
    classification = latest["classification"]

    columns = st.columns(4)
    columns[0].metric("Window Requests", f"{profile['requestCount']:,}")
    columns[1].metric("Unique Keys", f"{profile['uniqueKeyCount']:,}")
    columns[2].metric("Reuse Rate", f"{profile['reuseRate']:.2%}")
    columns[3].metric(
        "Frequency Concentration",
        f"{classification['frequencyConcentration']:.2%}",
    )

    columns = st.columns(4)
    columns[0].metric("Reads", f"{profile['readCount']:,}")
    columns[1].metric("Writes", f"{profile['writeCount']:,}")
    columns[2].metric("Hits", f"{profile['hitCount']:,}")
    columns[3].metric("Misses", f"{profile['missCount']:,}")

    st.caption(
        f"Latest observation: event {latest['eventSequence']} "
        f"| Operation mix: {classification['operationMix']} "
        f"| Frequency distribution: "
        f"{classification['frequencyDistribution']}"
    )

    st.divider()
    st.subheader("Workload Trends Across Observation Windows")

    sequences = [item["eventSequence"] for item in history]
    reuse_rates = [
        item["profile"]["reuseRate"] for item in history
    ]
    concentrations = [
        item["classification"]["frequencyConcentration"]
        for item in history
    ]

    trend = go.Figure()
    trend.add_trace(go.Scatter(
        x=sequences,
        y=reuse_rates,
        mode="lines",
        name="Reuse rate",
    ))
    trend.add_trace(go.Scatter(
        x=sequences,
        y=concentrations,
        mode="lines",
        name="Frequency concentration",
    ))
    trend.update_layout(
        title="Reuse Rate and Frequency Concentration",
        xaxis_title="Event Sequence",
        yaxis_title="Rate",
        yaxis={"range": [0, 1], "tickformat": ".0%"},
        hovermode="x unified",
    )

    st.plotly_chart(trend, width="stretch")

    unique_figure = go.Figure()
    unique_figure.add_trace(go.Scatter(
        x=sequences,
        y=[item["profile"]["uniqueKeyCount"] for item in history],
        mode="lines",
        name="Unique keys",
    ))
    unique_figure.update_layout(
        title="Unique Keys per Observation Window",
        xaxis_title="Event Sequence",
        yaxis_title="Unique Keys",
    )
    st.plotly_chart(unique_figure, width="stretch")

    st.divider()
    st.subheader("Latest Window: Operation Distribution")

    columns = st.columns(2)

    with columns[0]:
        operation_figure = px.pie(
            names=["Reads", "Writes"],
            values=[profile["readCount"], profile["writeCount"]],
            hole=0.55,
            title="Read / Write Mix",
        )
        st.plotly_chart(operation_figure, width="stretch")

    with columns[1]:
        distribution = profile["keyFrequencies"]
        top_keys = sorted(
            distribution.items(),
            key=lambda item: item[1],
            reverse=True,
        )[:10]

        if top_keys:
            frequency_figure = px.bar(
                x=[item[0] for item in top_keys],
                y=[item[1] for item in top_keys],
                labels={"x": "Cache Key", "y": "Requests"},
                title="Most Frequently Requested Keys",
            )
            st.plotly_chart(frequency_figure, width="stretch")
        else:
            st.info("No key-frequency data is available.")

    st.caption(
        "These are overlapping observation windows, not independent "
        "workloads. Reuse rate measures repeated keys within a window; "
        "it is not a measure of temporal locality."
    )


def display_performance_comparison(benchmark, workload_benchmarks):
    st.header("Performance Comparison")
    st.caption(
        "Measured comparison of FIFO, LRU, LFU and adaptive replacement "
        "using the same request trace and an initially empty cache."
    )

    if not benchmark:
        st.info("Benchmark results are unavailable.")
        return

    metadata = benchmark["metadata"]
    results = benchmark["strategies"]

    columns = st.columns(4)
    columns[0].metric("Cache Capacity", metadata["cacheCapacity"])
    columns[1].metric("Requests per Strategy", f"{metadata['traceRequestCount']:,}")
    columns[2].metric("Warm-up Rounds", metadata["warmupRounds"])
    columns[3].metric("Measured Rounds", metadata["measurementRounds"])

    st.caption(
        f"Initial cache: {metadata['initialCacheState']} "
        f"| Identical trace for all strategies: "
        f"{'Yes' if metadata['identicalTraceForAllStrategies'] else 'No'}"
    )

    rows = []

    for result in results:
        request = result["requestMetrics"]
        policy = result["policySwitchMetrics"]
        timing = result["timing"]

        rows.append({
            "Strategy": result["strategy"],
            "Final Policy": result["finalPolicyType"],
            "GET Hit Ratio": f"{request['readHitRatio']:.2%}",
            "Hits": request["hitCount"],
            "Misses": request["missCount"],
            "Evictions": request["evictionCount"],
            "Median Execution": format_duration(
                timing["medianExecutionTimeNanos"]
            ),
            "Mean Execution": format_duration(
                timing["meanExecutionTimeNanos"]
            ),
            "Min Execution": format_duration(
                timing["minimumExecutionTimeNanos"]
            ),
            "Max Execution": format_duration(
                timing["maximumExecutionTimeNanos"]
            ),
            "Throughput (ops/s)": round(
                timing["throughputOperationsPerSecond"]
            ),
            "Successful Switches": policy["successfulSwitchCount"],
            "Failed Switches": policy["failedSwitchCount"],
            "Avg Successful Switch Overhead": (
                format_duration(
                    policy["successfulSwitchingOverheadNanos"]["average"]
                )
                if policy["successfulSwitchCount"]
                else "N/A"
            ),
        })

    st.subheader("Strategy Metrics")
    show_table(rows, height=260)

    st.divider()
    st.subheader("Read Hit Ratio")

    hit_figure = px.bar(
        x=[item["strategy"] for item in results],
        y=[item["requestMetrics"]["readHitRatio"] for item in results],
        labels={"x": "Strategy", "y": "Read Hit Ratio"},
        text=[
            f"{item['requestMetrics']['readHitRatio']:.2%}"
            for item in results
        ],
    )
    hit_figure.update_yaxes(tickformat=".0%", range=[0, 1])
    st.plotly_chart(hit_figure, width="stretch")

    st.subheader("End-to-End Execution Time")

    timing_figure = go.Figure()

    for item in results:
        timing = item["timing"]
        median = timing["medianExecutionTimeNanos"]

        timing_figure.add_trace(go.Bar(
            name=item["strategy"],
            x=[item["strategy"]],
            y=[median],
            error_y={
                "type": "data",
                "symmetric": False,
                "array": [timing["maximumExecutionTimeNanos"] - median],
                "arrayminus": [
                    median - timing["minimumExecutionTimeNanos"]
                ],
            },
            hovertemplate=(
                "%{x}<br>Median: %{y:,.0f} ns"
                "<extra></extra>"
            ),
        ))

    timing_figure.update_layout(
        xaxis_title="Strategy",
        yaxis_title="Execution Time (ns)",
        showlegend=False,
    )
    st.plotly_chart(timing_figure, width="stretch")

    st.caption(
        "Execution time is measured across repeated benchmark runs. "
        "The bars show median execution time; error bars show the observed "
        "minimum-to-maximum range. Request processing time is a separate "
        "metric and is reported in the table only through the Java export."
    )

    st.info(
        "The comparison above uses one shared combined trace. "
        "The workload-level results below are separate experiments."
    )

    st.divider()
    display_workload_benchmark_comparison(workload_benchmarks)


def display_workload_benchmark_comparison(workload_benchmarks):
    st.subheader("Per-Workload Strategy Comparison")

    if not workload_benchmarks:
        st.warning(
            "No per-workload benchmark reports are available. "
            "Run benchmark-workloads to generate them."
        )
        return

    rows = []
    hit_ratios = []
    median_times = []

    for workload, document in workload_benchmarks.items():
        request_count = document["metadata"]["traceRequestCount"]

        for result in document["strategies"]:
            metrics = result["requestMetrics"]
            timing = result["timing"]

            rows.append({
                "Workload": workload,
                "Requests": request_count,
                "Strategy": result["strategy"],
                "GET Hit Ratio": f"{metrics['readHitRatio']:.2%}",
                "Hits": metrics["hitCount"],
                "Misses": metrics["missCount"],
                "Evictions": metrics["evictionCount"],
                "Median Execution": format_duration(
                    timing["medianExecutionTimeNanos"]
                ),
                "Mean Execution": format_duration(
                    timing["meanExecutionTimeNanos"]
                ),
                "Throughput (ops/s)": round(
                    timing["throughputOperationsPerSecond"]
                ),
            })

            hit_ratios.append({
                "Workload": workload,
                "Strategy": result["strategy"],
                "Hit Ratio": metrics["readHitRatio"],
            })

            median_times.append({
                "Workload": workload,
                "Strategy": result["strategy"],
                "Median Execution (ns)": (
                    timing["medianExecutionTimeNanos"]
                ),
            })

    show_table(rows, height=570)

    st.markdown("#### GET Hit Ratio by Workload")

    hit_figure = px.bar(
        hit_ratios,
        x="Workload",
        y="Hit Ratio",
        color="Strategy",
        barmode="group",
        labels={"Hit Ratio": "GET Hit Ratio"},
    )
    hit_figure.update_yaxes(
        tickformat=".0%",
        range=[0, 1],
    )
    st.plotly_chart(hit_figure, width="stretch")

    st.markdown("#### Median Execution Time by Workload")

    timing_figure = px.bar(
        median_times,
        x="Workload",
        y="Median Execution (ns)",
        color="Strategy",
        barmode="group",
        log_y=True,
    )
    timing_figure.update_layout(
        yaxis_title="Median Execution Time (ns, logarithmic scale)",
    )
    st.plotly_chart(timing_figure, width="stretch")

    st.caption(
        "Each workload is benchmarked independently. Within each workload, "
        "all four strategies replay the same trace from an empty cache. "
        "Execution times are medians from repeated measurements; the "
        "logarithmic axis makes differences across timing scales readable."
    )


def main():
    st.title("CacheMorph")
    st.caption(
        "Adaptive cache replacement policy — runtime behavior, "
        "workload observations and benchmark results."
    )

    report, report_error = load_document(
        "performance-report.json", load_report
    )
    demo, demo_error = load_document(
        "demo-history.json", load_demo_history
    )
    benchmark, benchmark_error = load_document(
        "benchmark-results.json", load_benchmark_results
    )

    workload_benchmarks = {}
    workload_errors = {}

    for label, filename in WORKLOAD_BENCHMARK_FILES.items():
        document, error = load_document(
            Path("workload-benchmarks") / filename,
            load_benchmark_results,
        )

        if document is not None:
            workload_benchmarks[label] = document
        else:
            workload_errors[label] = error

    with st.sidebar:
        st.subheader("Data Sources")

        for label, data, error in (
            ("Performance Report", report, report_error),
            ("Demo History", demo, demo_error),
            ("Benchmark Results", benchmark, benchmark_error),
        ):
            if error:
                st.warning(f"{label}: unavailable")
                st.caption(error)
            elif data is not None:
                st.success(f"{label}: loaded")

        with st.expander("Per-workload benchmark files"):
            for label in WORKLOAD_BENCHMARK_FILES:
                if label in workload_benchmarks:
                    st.success(f"{label}: loaded")
                else:
                    st.warning(f"{label}: unavailable")
                    st.caption(workload_errors[label])

        st.divider()
        st.caption("Read-only view of Java-generated JSON exports.")

    tabs = st.tabs([
        "Overview",
        "Adaptive Intelligence",
        "Workload Analysis",
        "Performance Comparison",
    ])

    with tabs[0]:
        display_overview(report, demo)

    with tabs[1]:
        display_adaptive_intelligence(demo)

    with tabs[2]:
        display_workload_analysis(demo)

    with tabs[3]:
        display_performance_comparison(
            benchmark,
            workload_benchmarks,
        )


if __name__ == "__main__":
    main()
