import json
import unittest

from dashboard.report_loader import (
    ReportValidationError,
    load_report,
    load_demo_history,
    load_benchmark_results,
)


def create_valid_report():
    return {
        "schemaVersion": 1,
        "requestMetrics": {
            "requestCount": 10,
            "hitCount": 6,
            "missCount": 2,
            "readHitRatio": 0.75,
            "evictionCount": 3,
            "processingTimeNanos": {
                "total": 1000,
                "average": 100.0,
                "minimum": 50,
                "maximum": 200,
            },
        },
        "policySwitchMetrics": {
            "successfulSwitchCount": 2,
            "failedSwitchCount": 1,
            "successfulSwitchingOverheadNanos": {
                "total": 500,
                "average": 250.0,
            },
            "failedSwitchingOverheadNanos": {
                "total": 120,
                "average": 120.0,
            },
        },
        "latestWorkloadProfile": {
            "requestCount": 4,
            "readCount": 3,
            "writeCount": 1,
            "hitCount": 2,
            "missCount": 1,
            "insertCount": 1,
            "updateCount": 0,
            "uniqueKeyCount": 3,
            "reuseRate": 0.25,
        },
    }


class ReportLoaderTest(unittest.TestCase):

    def test_loads_valid_report(self):
        report = create_valid_report()

        result = load_report(json.dumps(report))

        self.assertEqual(result, report)

    def test_loads_utf8_bytes(self):
        report = create_valid_report()

        result = load_report(
            json.dumps(report).encode("utf-8")
        )

        self.assertEqual(result, report)

    def test_accepts_missing_workload_data_as_null(self):
        report = create_valid_report()
        report["latestWorkloadProfile"] = None

        result = load_report(json.dumps(report))

        self.assertIsNone(result["latestWorkloadProfile"])

    def test_accepts_zero_switch_metrics_with_zero_overhead(self):
        report = create_valid_report()

        report["policySwitchMetrics"] = {
            "successfulSwitchCount": 0,
            "failedSwitchCount": 0,
            "successfulSwitchingOverheadNanos": {
                "total": 0,
                "average": 0.0,
            },
            "failedSwitchingOverheadNanos": {
                "total": 0,
                "average": 0.0,
            },
        }

        result = load_report(json.dumps(report))

        self.assertEqual(result, report)

    def test_rejects_invalid_json(self):
        with self.assertRaises(ReportValidationError):
            load_report('{"schemaVersion": 1,')

    def test_rejects_unsupported_schema_version(self):
        report = create_valid_report()
        report["schemaVersion"] = 2

        with self.assertRaises(ReportValidationError):
            load_report(json.dumps(report))

    def test_rejects_all_unsupported_schema_versions(self):
        for version in (0, 2, 3):
            with self.subTest(version=version):
                report = create_valid_report()
                report["schemaVersion"] = version

                with self.assertRaises(ReportValidationError) as context:
                    load_report(json.dumps(report))

                self.assertIn(
                    "schema version",
                    str(context.exception).lower()
                )

    def test_rejects_missing_workload_profile_field(self):
        report = create_valid_report()
        del report["latestWorkloadProfile"]

        with self.assertRaises(ReportValidationError):
            load_report(json.dumps(report))

    def test_rejects_missing_required_top_level_sections(self):
        required_sections = (
            "schemaVersion",
            "requestMetrics",
            "policySwitchMetrics",
            "latestWorkloadProfile",
        )

        for section in required_sections:
            with self.subTest(section=section):
                report = create_valid_report()
                del report[section]

                with self.assertRaises(ReportValidationError) as context:
                    load_report(json.dumps(report))

                self.assertIn(section, str(context.exception))

    def test_rejects_incorrect_types_for_required_sections(self):
        invalid_sections = (
            ("schemaVersion", "1"),
            ("schemaVersion", 1.0),
            ("requestMetrics", []),
            ("requestMetrics", None),
            ("policySwitchMetrics", "invalid"),
            ("latestWorkloadProfile", []),
        )

        for section, value in invalid_sections:
            with self.subTest(section=section, value=value):
                report = create_valid_report()
                report[section] = value

                with self.assertRaises(ReportValidationError) as context:
                    load_report(json.dumps(report))

                self.assertIn(section, str(context.exception))

    def test_rejects_incorrect_hit_ratio(self):
        report = create_valid_report()
        report["requestMetrics"]["readHitRatio"] = 0.60

        with self.assertRaises(ReportValidationError):
            load_report(json.dumps(report))

    def test_rejects_policy_overhead_without_matching_switch(self):
        for category in ("successful", "failed"):
            with self.subTest(category=category):
                report = create_valid_report()
                metrics = report["policySwitchMetrics"]

                metrics[f"{category}SwitchCount"] = 0
                metrics[f"{category}SwitchingOverheadNanos"] = {
                    "total": 1,
                    "average": 0.0,
                }

                with self.assertRaises(ReportValidationError) as context:
                    load_report(json.dumps(report))

                error_message = str(context.exception)
                self.assertIn(category, error_message)
                self.assertIn("total must be zero", error_message)

    def test_rejects_inconsistent_request_timing(self):
        report = create_valid_report()

        timing = report["requestMetrics"]["processingTimeNanos"]
        timing["minimum"] = 150

        with self.assertRaises(ReportValidationError):
            load_report(json.dumps(report))

    def test_rejects_inconsistent_policy_switch_average(self):
        report = create_valid_report()

        overhead = report["policySwitchMetrics"][
            "successfulSwitchingOverheadNanos"
        ]
        overhead["average"] = 100.0

        with self.assertRaises(ReportValidationError):
            load_report(json.dumps(report))

    def test_rejects_inconsistent_workload_counts(self):
        report = create_valid_report()
        report["latestWorkloadProfile"]["writeCount"] = 2

        with self.assertRaises(ReportValidationError):
            load_report(json.dumps(report))

    def test_rejects_invalid_reuse_rate(self):
        report = create_valid_report()
        report["latestWorkloadProfile"]["reuseRate"] = 0.50

        with self.assertRaises(ReportValidationError):
            load_report(json.dumps(report))

    def test_rejects_boolean_as_integer(self):
        report = create_valid_report()
        report["requestMetrics"]["requestCount"] = True

        with self.assertRaises(ReportValidationError):
            load_report(json.dumps(report))

    def test_rejects_duplicate_json_fields(self):
        content = """
        {
            "schemaVersion": 1,
            "schemaVersion": 2
        }
        """

        with self.assertRaises(ReportValidationError):
            load_report(content)

    def test_rejects_non_standard_json_numbers(self):
        content = """
        {
            "schemaVersion": NaN
        }
        """

        with self.assertRaises(ReportValidationError):
            load_report(content)

    def test_rejects_non_utf8_bytes(self):
        with self.assertRaises(ReportValidationError):
            load_report(b"\xff\xfe\xfa")

    def test_rejects_non_string_content(self):
        with self.assertRaises(ReportValidationError):
            load_report({"schemaVersion": 1})




def create_valid_demo_history():
    classification = {
        "operationMix": "BALANCED",
        "frequencyDistribution": "SINGLE_KEY",
        "reuseRate": 0.5,
        "frequencyConcentration": 1.0,
    }

    return {
        "schemaVersion": 1,
        "cacheCapacity": 2,
        "cacheOccupancy": 1,
        "activePolicy": "FIFO",
        "cacheSnapshot": [
            {
                "key": "P001",
                "value": {
                    "id": "P001",
                    "name": "Test Product",
                    "category": "Test",
                    "price": 100.0,
                },
                "accessCount": 2,
                "insertionOrder": 1,
                "lastAccessOrder": 2,
            }
        ],
        "evictionHistory": [
            {
                "eventSequence": 4,
                "evictedEntry": {
                    "key": "P002",
                    "value": {"id": "P002", "name": "Old Product"},
                    "accessCount": 1,
                    "insertionOrder": 1,
                    "lastAccessOrder": 1,
                },
                "insertedKey": "P003",
                "insertedValue": {"id": "P003", "name": "New Product"},
                "activePolicy": "FIFO",
            }
        ],
        "workloadProfileHistory": [
            {
                "eventSequence": 5,
                "profile": {
                    "requestCount": 2,
                    "readCount": 1,
                    "writeCount": 1,
                    "hitCount": 1,
                    "missCount": 0,
                    "insertCount": 1,
                    "updateCount": 0,
                    "uniqueKeyCount": 1,
                    "reuseRate": 0.5,
                    "keyFrequencies": {"P001": 2},
                },
                "classification": classification.copy(),
            }
        ],
        "adaptiveDecisionHistory": [
            {
                "eventSequence": 5,
                "classification": classification.copy(),
                "recommendedPolicy": "FIFO",
                "consecutiveRecommendationCount": 0,
                "action": "RETAINED",
                "activePolicyBefore": "FIFO",
                "activePolicyAfter": "FIFO",
                "switchingDurationNanos": 0,
                "explanation": "The current policy remains suitable.",
                "failureType": None,
                "failureMessage": None,
            }
        ],
    }


def create_valid_benchmark_results():
    request_metrics = {
        "requestCount": 2,
        "hitCount": 1,
        "missCount": 1,
        "readHitRatio": 0.5,
        "evictionCount": 0,
        "processingTimeNanos": {
            "total": 300,
            "average": 150.0,
            "minimum": 100,
            "maximum": 200,
        },
    }

    policy_metrics = {
        "successfulSwitchCount": 0,
        "failedSwitchCount": 0,
        "successfulSwitchingOverheadNanos": {
            "total": 0,
            "average": 0.0,
        },
        "failedSwitchingOverheadNanos": {
            "total": 0,
            "average": 0.0,
        },
    }

    median = 150.0

    timing = {
        "sampleCount": 2,
        "executionTimeSamplesNanos": [100, 200],
        "meanExecutionTimeNanos": 150.0,
        "medianExecutionTimeNanos": median,
        "minimumExecutionTimeNanos": 100,
        "maximumExecutionTimeNanos": 200,
        "throughputOperationsPerSecond": 2 * 1_000_000_000 / median,
    }

    strategies = []

    for strategy in ("FIFO", "LRU", "LFU", "ADAPTIVE"):
        strategies.append({
            "strategy": strategy,
            "finalPolicyType": "FIFO" if strategy == "ADAPTIVE" else strategy,
            "requestMetrics": request_metrics.copy(),
            "policySwitchMetrics": policy_metrics.copy(),
            "timing": timing.copy(),
        })

    return {
        "schemaVersion": 1,
        "metadata": {
            "cacheCapacity": 2,
            "traceRequestCount": 2,
            "initialCacheState": "EMPTY",
            "identicalTraceForAllStrategies": True,
            "warmupRounds": 3,
            "measurementRounds": 2,
        },
        "strategies": strategies,
    }


class AdditionalDocumentLoaderTest(unittest.TestCase):

    def test_loads_valid_demo_history(self):
        history = create_valid_demo_history()

        result = load_demo_history(json.dumps(history))

        self.assertEqual(result, history)

    def test_loads_demo_history_from_utf8_bytes(self):
        history = create_valid_demo_history()

        result = load_demo_history(json.dumps(history).encode("utf-8"))

        self.assertEqual(result, history)

    def test_accepts_no_candidate_decision(self):
        history = create_valid_demo_history()

        no_data = {
            "operationMix": "NO_DATA",
            "frequencyDistribution": "NO_DATA",
            "reuseRate": 0.0,
            "frequencyConcentration": 0.0,
        }

        history["workloadProfileHistory"][0]["profile"] = {
            "requestCount": 0,
            "readCount": 0,
            "writeCount": 0,
            "hitCount": 0,
            "missCount": 0,
            "insertCount": 0,
            "updateCount": 0,
            "uniqueKeyCount": 0,
            "reuseRate": 0.0,
            "keyFrequencies": {},
        }

        history["workloadProfileHistory"][0]["classification"] = no_data.copy()

        decision = history["adaptiveDecisionHistory"][0]
        decision["classification"] = no_data.copy()
        decision["recommendedPolicy"] = None
        decision["action"] = "NO_CANDIDATE"

        result = load_demo_history(json.dumps(history))

        self.assertIsNone(
            result["adaptiveDecisionHistory"][0]["recommendedPolicy"]
        )

    def test_rejects_invalid_demo_decision_action(self):
        history = create_valid_demo_history()
        history["adaptiveDecisionHistory"][0]["action"] = "INVALID"

        with self.assertRaises(ReportValidationError):
            load_demo_history(json.dumps(history))

    def test_rejects_mismatched_demo_event_sequences(self):
        history = create_valid_demo_history()
        history["adaptiveDecisionHistory"][0]["eventSequence"] = 6

        with self.assertRaises(ReportValidationError):
            load_demo_history(json.dumps(history))

    def test_rejects_inconsistent_demo_cache_occupancy(self):
        history = create_valid_demo_history()
        history["cacheOccupancy"] = 2

        with self.assertRaises(ReportValidationError):
            load_demo_history(json.dumps(history))

    def test_rejects_duplicate_json_fields_in_demo_history(self):
        content = '{"schemaVersion": 1, "schemaVersion": 1}'

        with self.assertRaises(ReportValidationError):
            load_demo_history(content)

    def test_loads_valid_benchmark_results(self):
        results = create_valid_benchmark_results()

        loaded = load_benchmark_results(json.dumps(results))

        self.assertEqual(loaded, results)

    def test_loads_benchmark_results_from_utf8_bytes(self):
        results = create_valid_benchmark_results()

        loaded = load_benchmark_results(
            json.dumps(results).encode("utf-8")
        )

        self.assertEqual(loaded, results)

    def test_rejects_benchmark_with_inconsistent_throughput(self):
        results = create_valid_benchmark_results()
        results["strategies"][0]["timing"][
            "throughputOperationsPerSecond"
        ] += 1

        with self.assertRaises(ReportValidationError):
            load_benchmark_results(json.dumps(results))

    def test_rejects_benchmark_with_inconsistent_timing_samples(self):
        results = create_valid_benchmark_results()
        results["strategies"][0]["timing"]["meanExecutionTimeNanos"] = 175.0

        with self.assertRaises(ReportValidationError):
            load_benchmark_results(json.dumps(results))

    def test_rejects_benchmark_with_different_trace_length(self):
        results = create_valid_benchmark_results()
        results["metadata"]["traceRequestCount"] = 3

        with self.assertRaises(ReportValidationError):
            load_benchmark_results(json.dumps(results))

    def test_rejects_benchmark_missing_a_strategy(self):
        results = create_valid_benchmark_results()
        results["strategies"].pop()

        with self.assertRaises(ReportValidationError):
            load_benchmark_results(json.dumps(results))

    def test_rejects_duplicate_benchmark_strategies(self):
        results = create_valid_benchmark_results()
        results["strategies"][1]["strategy"] = "FIFO"

        with self.assertRaises(ReportValidationError):
            load_benchmark_results(json.dumps(results))

    def test_rejects_non_utf8_demo_history(self):
        with self.assertRaises(ReportValidationError):
            load_demo_history(b"\xff\xfe")

    def test_rejects_non_string_benchmark_content(self):
        with self.assertRaises(ReportValidationError):
            load_benchmark_results({"schemaVersion": 1})


if __name__ == "__main__":
    unittest.main()
