import json
import unittest

from dashboard.report_loader import (
    ReportValidationError,
    load_report,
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


if __name__ == "__main__":
    unittest.main()
