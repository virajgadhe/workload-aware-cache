import streamlit as st
import plotly.express as px

from report_loader import load_report, ReportValidationError

from pathlib import Path


st.set_page_config(
    page_title="CacheMorph Dashboard",
    layout="wide"
)


def format_duration(nanoseconds):
    if nanoseconds < 1_000:
        return f"{nanoseconds:.0f} ns"

    if nanoseconds < 1_000_000:
        return f"{nanoseconds / 1_000:.2f} µs"

    if nanoseconds < 1_000_000_000:
        return f"{nanoseconds / 1_000_000:.3f} ms"

    return f"{nanoseconds / 1_000_000_000:.3f} s"


def display_request_metrics(metrics):
    st.subheader("Cache Performance")

    columns = st.columns(4)

    columns[0].metric(
        "Total Requests",
        f"{metrics['requestCount']:,}"
    )

    columns[1].metric(
        "Read Hit Ratio",
        f"{metrics['readHitRatio']:.1%}"
    )

    columns[2].metric(
        "Evictions",
        f"{metrics['evictionCount']:,}"
    )

    timing = metrics["processingTimeNanos"]

    columns[3].metric(
        "Average Processing Time",
        format_duration(timing["average"])
    )

    st.caption(
        f"Hits: {metrics['hitCount']:,} | "
        f"Misses: {metrics['missCount']:,}"
    )

    st.divider()

    st.subheader("Request Analysis")

    chart_col1, chart_col2 = st.columns(2)

    hits = metrics["hitCount"]
    misses = metrics["missCount"]

    with chart_col1:
        if hits + misses > 0:
            figure = px.pie(
                names=["Hits", "Misses"],
                values=[hits, misses],
                hole=0.55,
                title="GET Request Outcomes"
            )

            st.plotly_chart(
                figure,
                width="stretch"
            )
        else:
            st.info("No GET request data is available.")

    with chart_col2:
        figure = px.bar(
            x=["Minimum", "Average", "Maximum"],
            y=[
                timing["minimum"],
                timing["average"],
                timing["maximum"]
            ],
            labels={
                "x": "Processing Time",
                "y": "Nanoseconds"
            },
            title="Request Processing Time"
        )

        st.plotly_chart(
            figure,
            width="stretch"
        )

    timing_columns = st.columns(2)

    timing_columns[0].metric(
        "Total Processing Time",
        format_duration(timing["total"])
    )

    timing_columns[1].metric(
        "Minimum / Maximum",
        f"{format_duration(timing['minimum'])} / "
        f"{format_duration(timing['maximum'])}"
    )


def display_policy_metrics(metrics):
    st.divider()
    st.subheader("Adaptive Policy Performance")

    successful = metrics["successfulSwitchCount"]
    failed = metrics["failedSwitchCount"]

    columns = st.columns(2)

    columns[0].metric("Successful Switches", successful)
    columns[1].metric("Failed Switches", failed)

    chart_col1, chart_col2 = st.columns(2)

    with chart_col1:
        figure = px.bar(
            x=["Successful", "Failed"],
            y=[successful, failed],
            labels={
                "x": "Switch Result",
                "y": "Number of Switches"
            },
            title="Policy Switch Outcomes"
        )

        st.plotly_chart(figure, width="stretch")

    successful_overhead = metrics[
        "successfulSwitchingOverheadNanos"
    ]

    failed_overhead = metrics[
        "failedSwitchingOverheadNanos"
    ]

    overhead_labels = []
    overhead_values = []

    if successful > 0:
        overhead_labels.append("Successful")
        overhead_values.append(successful_overhead["average"])

    if failed > 0:
        overhead_labels.append("Failed")
        overhead_values.append(failed_overhead["average"])

    with chart_col2:
        if overhead_labels:
            figure = px.bar(
                x=overhead_labels,
                y=overhead_values,
                labels={
                    "x": "Switch Result",
                    "y": "Average Overhead (ns)"
                },
                title="Average Policy Switching Overhead"
            )

            st.plotly_chart(figure, width="stretch")
        else:
            st.info("No policy switch attempts were recorded.")

    overhead_columns = st.columns(2)

    overhead_columns[0].metric(
        "Average Successful Switching Overhead",
        format_duration(successful_overhead["average"])
        if successful > 0 else "N/A"
    )

    overhead_columns[1].metric(
        "Average Failed Switching Overhead",
        format_duration(failed_overhead["average"])
        if failed > 0 else "N/A"
    )

    if failed == 0:
        st.caption("No failed policy switches were recorded.")

def display_workload_profile(profile):
    st.divider()
    st.subheader("Workload Analysis")

    if profile is None:
        st.info("No workload profile is available in this report.")
        return

    st.caption(
        "The metrics below describe the latest recorded observation "
        "window, not the full run. Its request count may differ from "
        "the cumulative performance metrics."
    )

    columns = st.columns(4)

    columns[0].metric(
        "Workload Requests",
        f"{profile['requestCount']:,}"
    )

    columns[1].metric(
        "Unique Keys",
        f"{profile['uniqueKeyCount']:,}"
    )

    columns[2].metric(
        "Reuse Rate",
        f"{profile['reuseRate']:.1%}"
    )

    columns[3].metric(
        "Read Hit Count",
        f"{profile['hitCount']:,}"
    )

    chart_col1, chart_col2 = st.columns(2)

    with chart_col1:
        figure = px.bar(
            x=["Reads", "Writes"],
            y=[
                profile["readCount"],
                profile["writeCount"]
            ],
            labels={
                "x": "Operation",
                "y": "Number of Requests"
            },
            title="Workload Operation Mix"
        )

        st.plotly_chart(figure, width="stretch")

    with chart_col2:
        write_count = (
            profile["insertCount"] + profile["updateCount"]
        )

        if write_count > 0:
            figure = px.bar(
                x=["Inserts", "Updates"],
                y=[
                    profile["insertCount"],
                    profile["updateCount"]
                ],
                labels={
                    "x": "Write Operation",
                    "y": "Number of Requests"
                },
                title="Write Operation Distribution"
            )

            st.plotly_chart(figure, width="stretch")
        else:
            st.info(
                "No write operations occurred in the latest "
                "workload window."
            )

def main():
    st.title("CacheMorph")
    st.subheader("Performance Dashboard")

    st.write(
        "Analyze cache performance, replacement policy "
        "switching and workload characteristics."
    )

    report_path = (
        Path(__file__).resolve().parent.parent
        / "reports"
        / "performance-report.json"
    )

    if not report_path.is_file():
        st.warning("No performance report found.")

        st.code(
            "mvn exec:java "
            '-Dexec.mainClass="io.github.virajgadhe.cachemorph.App"'
        )

        st.info(
            "Run the Java application to generate the performance report."
        )
        return

    try:
        report = load_report(report_path.read_bytes())

    except ReportValidationError as error:
        st.error(f"Invalid performance report: {error}")
        return

    except OSError as error:
        st.error(f"Unable to read performance report: {error}")
        return

    st.success("Java performance report loaded successfully.")

    st.caption(
        f"Report: {report_path.relative_to(report_path.parents[1])} "
        f"| Schema version: {report['schemaVersion']}"
    )

    st.divider()

    display_request_metrics(report["requestMetrics"])
    display_policy_metrics(report["policySwitchMetrics"])
    display_workload_profile(report["latestWorkloadProfile"])


if __name__ == "__main__":
    main()
