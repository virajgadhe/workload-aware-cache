import json
from math import isclose, isfinite


JAVA_LONG_MAX = 2**63 - 1
JAVA_INT_MAX = 2**31 - 1


class ReportValidationError(ValueError):
    """Raised when a CacheMorph performance report is invalid."""


def _require_object(value, name):
    if not isinstance(value, dict):
        raise ReportValidationError(
            f"{name} must be a JSON object."
        )

    return value


def _require_integer(data, key, section, maximum=JAVA_LONG_MAX):
    value = data.get(key)

    if (
        isinstance(value, bool)
        or not isinstance(value, int)
        or value < 0
        or value > maximum
    ):
        raise ReportValidationError(
            f"{section}.{key} must be a valid non-negative integer."
        )

    return value


def _require_number(data, key, section):
    value = data.get(key)

    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise ReportValidationError(
            f"{section}.{key} must be a finite, non-negative number."
        )

    try:
        numeric_value = float(value)
    except (OverflowError, ValueError):
        raise ReportValidationError(
            f"{section}.{key} must be a finite, non-negative number."
        )

    if not isfinite(numeric_value) or numeric_value < 0:
        raise ReportValidationError(
            f"{section}.{key} must be a finite, non-negative number."
        )

    return numeric_value


def _validate_average(total, count, average, name):
    expected = total / count if count else 0.0

    if not isclose(
        average,
        expected,
        rel_tol=1e-9,
        abs_tol=1e-9
    ):
        raise ReportValidationError(
            f"{name} contains an inconsistent average."
        )


def _validate_request_timing(
    requests,
    total,
    minimum,
    maximum
):
    if requests == 0:

        if total != 0 or minimum != 0 or maximum != 0:
            raise ReportValidationError(
                "Request timings must be zero when there are no requests."
            )

        return

    if minimum > maximum or maximum > total:
        raise ReportValidationError(
            "Request timing values are inconsistent."
        )

    if requests == 1:

        if minimum != total or maximum != total:
            raise ReportValidationError(
                "For one request, minimum and maximum must equal total."
            )

        return

    if minimum == maximum:

        if total // requests != minimum or total % requests != 0:
            raise ReportValidationError(
                "Request timings are inconsistent with the request count."
            )

        return

    other_count = requests - 1

    minimum_required_average = (
        total - maximum
    ) // other_count

    if minimum > minimum_required_average:
        raise ReportValidationError(
            "Total processing time is too small for the reported minimum "
            "and maximum."
        )

    remaining = total - minimum

    maximum_required_average = (
        remaining + other_count - 1
    ) // other_count

    if maximum < maximum_required_average:
        raise ReportValidationError(
            "Total processing time is too large for the reported minimum "
            "and maximum."
        )


def _validate_request_metrics(data):
    section = "requestMetrics"

    requests = _require_integer(data, "requestCount", section)
    hits = _require_integer(data, "hitCount", section)
    misses = _require_integer(data, "missCount", section)

    _require_integer(data, "evictionCount", section)

    if hits > requests or misses > requests - hits:
        raise ReportValidationError(
            "Hit and miss counts cannot exceed request count."
        )

    hit_ratio = _require_number(
        data,
        "readHitRatio",
        section
    )

    if hit_ratio > 1:
        raise ReportValidationError(
            "readHitRatio must be between 0 and 1."
        )

    read_requests = hits + misses

    expected_ratio = (
        hits / read_requests if read_requests else 0.0
    )

    if not isclose(
        hit_ratio,
        expected_ratio,
        rel_tol=1e-9,
        abs_tol=1e-9
    ):
        raise ReportValidationError(
            "readHitRatio does not match the hit and miss counts."
        )

    timing = _require_object(
        data.get("processingTimeNanos"),
        f"{section}.processingTimeNanos"
    )

    total = _require_integer(timing, "total", section)
    minimum = _require_integer(timing, "minimum", section)
    maximum = _require_integer(timing, "maximum", section)
    average = _require_number(timing, "average", section)

    _validate_average(
        total,
        requests,
        average,
        f"{section}.processingTimeNanos"
    )

    _validate_request_timing(
        requests,
        total,
        minimum,
        maximum
    )


def _validate_policy_metrics(data):
    section = "policySwitchMetrics"

    for category in ("successful", "failed"):

        count = _require_integer(
            data,
            f"{category}SwitchCount",
            section
        )

        overhead = _require_object(
            data.get(
                f"{category}SwitchingOverheadNanos"
            ),
            f"{section}.{category}SwitchingOverheadNanos"
        )

        total = _require_integer(
            overhead,
            "total",
            section
        )

        average = _require_number(
            overhead,
            "average",
            section
        )

        if count == 0 and total != 0:
            raise ReportValidationError(
                f"{section}.{category}SwitchingOverheadNanos.total must be "
                f"zero when {category}SwitchCount is zero."
            )

        _validate_average(
            total,
            count,
            average,
            f"{section}.{category}SwitchingOverheadNanos"
        )


def _validate_workload_profile(profile):

    if profile is None:
        return

    section = "latestWorkloadProfile"

    profile = _require_object(
        profile,
        section
    )

    requests = _require_integer(
        profile,
        "requestCount",
        section
    )

    reads = _require_integer(
        profile,
        "readCount",
        section
    )

    writes = _require_integer(
        profile,
        "writeCount",
        section
    )

    hits = _require_integer(
        profile,
        "hitCount",
        section
    )

    misses = _require_integer(
        profile,
        "missCount",
        section
    )

    inserts = _require_integer(
        profile,
        "insertCount",
        section
    )

    updates = _require_integer(
        profile,
        "updateCount",
        section
    )

    unique_keys = _require_integer(
        profile,
        "uniqueKeyCount",
        section,
        maximum=JAVA_INT_MAX
    )

    reuse_rate = _require_number(
        profile,
        "reuseRate",
        section
    )

    if reads + writes != requests:
        raise ReportValidationError(
            "Workload read and write counts must equal request count."
        )

    if hits + misses != reads:
        raise ReportValidationError(
            "Workload hit and miss counts must equal read count."
        )

    if inserts + updates != writes:
        raise ReportValidationError(
            "Workload insert and update counts must equal write count."
        )

    if unique_keys > requests:
        raise ReportValidationError(
            "Unique key count cannot exceed request count."
        )

    if requests == 0 and unique_keys != 0:
        raise ReportValidationError(
            "An empty workload cannot contain unique keys."
        )

    if requests > 0 and unique_keys == 0:
        raise ReportValidationError(
            "A non-empty workload must contain at least one unique key."
        )

    if reuse_rate > 1:
        raise ReportValidationError(
            "Workload reuse rate must be between 0 and 1."
        )

    expected_reuse = (
        (requests - unique_keys) / requests
        if requests
        else 0.0
    )

    if not isclose(
        reuse_rate,
        expected_reuse,
        rel_tol=1e-9,
        abs_tol=1e-9
    ):
        raise ReportValidationError(
            "Workload reuse rate is inconsistent."
        )


def validate_report(report):
    """
    Validate the structure and metric consistency of a CacheMorph report.
    """

    report = _require_object(
        report,
        "Report"
    )

    version = _require_integer(
        report,
        "schemaVersion",
        "Report",
        maximum=JAVA_INT_MAX
    )

    if version != 1:
        raise ReportValidationError(
            f"Unsupported report schema version: {version}."
        )

    request_metrics = _require_object(
        report.get("requestMetrics"),
        "requestMetrics"
    )

    policy_metrics = _require_object(
        report.get("policySwitchMetrics"),
        "policySwitchMetrics"
    )

    if "latestWorkloadProfile" not in report:
        raise ReportValidationError(
            "Report.latestWorkloadProfile is required."
        )

    _validate_request_metrics(request_metrics)

    _validate_policy_metrics(policy_metrics)

    _validate_workload_profile(
        report["latestWorkloadProfile"]
    )


def _reject_constant(value):
    raise ReportValidationError(
        f"Invalid JSON numeric constant: {value}."
    )


def _reject_duplicate_keys(pairs):
    result = {}

    for key, value in pairs:

        if key in result:
            raise ReportValidationError(
                f"Duplicate JSON field: {key}."
            )

        result[key] = value

    return result


def load_report(content):
    """
    Parse and validate a CacheMorph JSON performance report.

    Args:
        content: JSON string or UTF-8 encoded bytes.

    Returns:
        Validated report as a Python dictionary.

    Raises:
        ReportValidationError: If the JSON or report structure is invalid.
    """

    if isinstance(content, bytes):

        try:
            content = content.decode("utf-8")

        except UnicodeDecodeError as error:
            raise ReportValidationError(
                "Report file must use UTF-8 encoding."
            ) from error

    if not isinstance(content, str):
        raise ReportValidationError(
            "Report content must be a string or UTF-8 bytes."
        )

    try:
        report = json.loads(
            content,
            parse_constant=_reject_constant,
            object_pairs_hook=_reject_duplicate_keys
        )

    except json.JSONDecodeError as error:
        raise ReportValidationError(
            "The uploaded file does not contain valid JSON."
        ) from error

    validate_report(report)

    return report
