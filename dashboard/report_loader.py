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


# ---------------------------------------------------------------------------
# Demo History and Benchmark Results validation
# ---------------------------------------------------------------------------

def _parse_additional_document(content, document_name):
    if isinstance(content, bytes):
        try:
            content = content.decode("utf-8")
        except UnicodeDecodeError as error:
            raise ReportValidationError(
                f"{document_name} must use UTF-8 encoding."
            ) from error

    if not isinstance(content, str):
        raise ReportValidationError(
            f"{document_name} content must be a string or UTF-8 bytes."
        )

    try:
        return json.loads(
            content,
            parse_constant=_reject_constant,
            object_pairs_hook=_reject_duplicate_keys
        )
    except json.JSONDecodeError as error:
        raise ReportValidationError(
            f"{document_name} does not contain valid JSON."
        ) from error


def _require_list(value, name):
    if not isinstance(value, list):
        raise ReportValidationError(f"{name} must be a JSON array.")
    return value


def _require_string(data, key, section):
    value = data.get(key)
    if not isinstance(value, str):
        raise ReportValidationError(f"{section}.{key} must be a string.")
    return value


def _require_nullable_string(data, key, section):
    if key not in data:
        raise ReportValidationError(f"{section}.{key} is required.")

    value = data[key]
    if value is not None and not isinstance(value, str):
        raise ReportValidationError(
            f"{section}.{key} must be a string or null."
        )
    return value


def _require_enum(value, allowed, name, nullable=False):
    if nullable and value is None:
        return None

    if not isinstance(value, str) or value not in allowed:
        raise ReportValidationError(
            f"{name} must be one of: {', '.join(sorted(allowed))}."
        )
    return value


POLICY_TYPES = {"FIFO", "LRU", "LFU"}
OPERATION_MIXES = {
    "NO_DATA", "READ_DOMINANT", "WRITE_DOMINANT", "BALANCED"
}
FREQUENCY_DISTRIBUTIONS = {
    "NO_DATA", "SINGLE_KEY", "UNIFORM", "NON_UNIFORM"
}
DECISION_ACTIONS = {
    "RETAINED", "DEFERRED", "SWITCHED", "FAILED", "NO_CANDIDATE"
}
BENCHMARK_STRATEGIES = {"FIFO", "LRU", "LFU", "ADAPTIVE"}


def _validate_classification(classification, section):
    classification = _require_object(classification, section)

    operation_mix = _require_enum(
        classification.get("operationMix"),
        OPERATION_MIXES,
        f"{section}.operationMix"
    )
    frequency_distribution = _require_enum(
        classification.get("frequencyDistribution"),
        FREQUENCY_DISTRIBUTIONS,
        f"{section}.frequencyDistribution"
    )

    reuse_rate = _require_number(
        classification, "reuseRate", section
    )
    concentration = _require_number(
        classification, "frequencyConcentration", section
    )

    if reuse_rate > 1 or concentration > 1:
        raise ReportValidationError(
            f"{section} rates must be between 0 and 1."
        )

    no_operation_data = operation_mix == "NO_DATA"
    no_frequency_data = frequency_distribution == "NO_DATA"

    if no_operation_data != no_frequency_data:
        raise ReportValidationError(
            f"{section} must indicate NO_DATA consistently."
        )

    if no_operation_data and (reuse_rate != 0 or concentration != 0):
        raise ReportValidationError(
            f"{section} rates must be zero when there is no data."
        )

    if frequency_distribution == "SINGLE_KEY" and concentration != 1:
        raise ReportValidationError(
            f"{section} SINGLE_KEY concentration must equal 1."
        )

    return classification


def _validate_cache_entry(entry, section):
    entry = _require_object(entry, section)

    key = _require_string(entry, "key", section)
    if not key:
        raise ReportValidationError(f"{section}.key cannot be empty.")

    _require_object(entry.get("value"), f"{section}.value")

    _require_integer(entry, "accessCount", section)
    _require_integer(entry, "insertionOrder", section)
    _require_integer(entry, "lastAccessOrder", section)

    return key


def _validate_demo_workload_profile(profile, section):
    profile = _require_object(profile, section)

    requests = _require_integer(profile, "requestCount", section)
    reads = _require_integer(profile, "readCount", section)
    writes = _require_integer(profile, "writeCount", section)
    hits = _require_integer(profile, "hitCount", section)
    misses = _require_integer(profile, "missCount", section)
    inserts = _require_integer(profile, "insertCount", section)
    updates = _require_integer(profile, "updateCount", section)
    unique_keys = _require_integer(
        profile, "uniqueKeyCount", section, maximum=JAVA_INT_MAX
    )
    reuse_rate = _require_number(profile, "reuseRate", section)

    if reads + writes != requests:
        raise ReportValidationError(
            f"{section} read and write counts must equal request count."
        )

    if hits + misses != reads:
        raise ReportValidationError(
            f"{section} hit and miss counts must equal read count."
        )

    if inserts + updates != writes:
        raise ReportValidationError(
            f"{section} insert and update counts must equal write count."
        )

    frequencies = _require_object(
        profile.get("keyFrequencies"),
        f"{section}.keyFrequencies"
    )

    frequency_total = 0

    for key, count in frequencies.items():
        if not isinstance(key, str) or not key:
            raise ReportValidationError(
                f"{section}.keyFrequencies contains an invalid key."
            )

        if (
            isinstance(count, bool)
            or not isinstance(count, int)
            or count <= 0
            or count > JAVA_LONG_MAX
        ):
            raise ReportValidationError(
                f"{section}.keyFrequencies values must be positive integers."
            )

        frequency_total += count

    if len(frequencies) != unique_keys:
        raise ReportValidationError(
            f"{section} uniqueKeyCount does not match keyFrequencies."
        )

    if frequency_total != requests:
        raise ReportValidationError(
            f"{section} key frequencies must sum to requestCount."
        )

    if unique_keys > requests:
        raise ReportValidationError(
            f"{section} uniqueKeyCount cannot exceed requestCount."
        )

    if requests == 0 and unique_keys != 0:
        raise ReportValidationError(
            f"{section} cannot have unique keys with no requests."
        )

    if requests > 0 and unique_keys == 0:
        raise ReportValidationError(
            f"{section} must have a key when requests are present."
        )

    if reuse_rate > 1:
        raise ReportValidationError(
            f"{section}.reuseRate must be between 0 and 1."
        )

    expected_reuse = (
        (requests - unique_keys) / requests if requests else 0.0
    )

    if not isclose(reuse_rate, expected_reuse, rel_tol=1e-9, abs_tol=1e-9):
        raise ReportValidationError(
            f"{section}.reuseRate is inconsistent with its key count."
        )

    return profile


def validate_demo_history(history):
    history = _require_object(history, "DemoHistory")

    version = _require_integer(
        history, "schemaVersion", "DemoHistory", maximum=JAVA_INT_MAX
    )
    if version != 1:
        raise ReportValidationError(
            f"Unsupported demo history schema version: {version}."
        )

    capacity = _require_integer(
        history, "cacheCapacity", "DemoHistory", maximum=JAVA_INT_MAX
    )
    occupancy = _require_integer(
        history, "cacheOccupancy", "DemoHistory", maximum=JAVA_INT_MAX
    )

    if capacity == 0 or occupancy > capacity:
        raise ReportValidationError(
            "DemoHistory cache occupancy must not exceed positive capacity."
        )

    active_policy = _require_enum(
        history.get("activePolicy"),
        POLICY_TYPES,
        "DemoHistory.activePolicy"
    )

    snapshot = _require_list(
        history.get("cacheSnapshot"), "DemoHistory.cacheSnapshot"
    )

    if len(snapshot) != occupancy:
        raise ReportValidationError(
            "DemoHistory cache occupancy does not match cacheSnapshot."
        )

    snapshot_keys = set()
    for index, entry in enumerate(snapshot):
        key = _validate_cache_entry(
            entry, f"cacheSnapshot[{index}]"
        )
        if key in snapshot_keys:
            raise ReportValidationError(
                "DemoHistory cacheSnapshot contains duplicate keys."
            )
        snapshot_keys.add(key)

    evictions = _require_list(
        history.get("evictionHistory"), "DemoHistory.evictionHistory"
    )

    previous_sequence = 0
    for index, eviction in enumerate(evictions):
        section = f"evictionHistory[{index}]"
        eviction = _require_object(eviction, section)

        sequence = _require_integer(
            eviction, "eventSequence", section
        )
        if sequence == 0 or sequence <= previous_sequence:
            raise ReportValidationError(
                "Eviction event sequences must be positive and increasing."
            )
        previous_sequence = sequence

        _validate_cache_entry(
            eviction.get("evictedEntry"), f"{section}.evictedEntry"
        )

        inserted_key = _require_string(
            eviction, "insertedKey", section
        )
        if not inserted_key:
            raise ReportValidationError(
                f"{section}.insertedKey cannot be empty."
            )

        _require_object(
            eviction.get("insertedValue"), f"{section}.insertedValue"
        )
        _require_enum(
            eviction.get("activePolicy"),
            POLICY_TYPES,
            f"{section}.activePolicy"
        )

    workload_history = _require_list(
        history.get("workloadProfileHistory"),
        "DemoHistory.workloadProfileHistory"
    )

    workload_sequences = []
    for index, record in enumerate(workload_history):
        section = f"workloadProfileHistory[{index}]"
        record = _require_object(record, section)

        sequence = _require_integer(record, "eventSequence", section)
        if sequence == 0 or (
            workload_sequences and sequence <= workload_sequences[-1]
        ):
            raise ReportValidationError(
                "Workload profile event sequences must be positive and increasing."
            )
        workload_sequences.append(sequence)

        profile = _validate_demo_workload_profile(
            record.get("profile"), f"{section}.profile"
        )
        classification = _validate_classification(
            record.get("classification"), f"{section}.classification"
        )

        if not isclose(
            profile["reuseRate"],
            classification["reuseRate"],
            rel_tol=1e-9,
            abs_tol=1e-9
        ):
            raise ReportValidationError(
                f"{section} classification reuseRate is inconsistent."
            )

    decisions = _require_list(
        history.get("adaptiveDecisionHistory"),
        "DemoHistory.adaptiveDecisionHistory"
    )

    decision_sequences = []
    for index, decision in enumerate(decisions):
        section = f"adaptiveDecisionHistory[{index}]"
        decision = _require_object(decision, section)

        sequence = _require_integer(decision, "eventSequence", section)
        if sequence == 0 or (
            decision_sequences and sequence <= decision_sequences[-1]
        ):
            raise ReportValidationError(
                "Decision event sequences must be positive and increasing."
            )
        decision_sequences.append(sequence)

        _validate_classification(
            decision.get("classification"), f"{section}.classification"
        )

        recommendation = _require_enum(
            decision.get("recommendedPolicy"),
            POLICY_TYPES,
            f"{section}.recommendedPolicy",
            nullable=True
        )

        _require_integer(
            decision,
            "consecutiveRecommendationCount",
            section,
            maximum=JAVA_INT_MAX
        )
        _require_integer(decision, "switchingDurationNanos", section)

        action = _require_enum(
            decision.get("action"),
            DECISION_ACTIONS,
            f"{section}.action"
        )
        before = _require_enum(
            decision.get("activePolicyBefore"),
            POLICY_TYPES,
            f"{section}.activePolicyBefore"
        )
        after = _require_enum(
            decision.get("activePolicyAfter"),
            POLICY_TYPES,
            f"{section}.activePolicyAfter"
        )

        _require_string(decision, "explanation", section)
        failure_type = _require_nullable_string(
            decision, "failureType", section
        )
        _require_nullable_string(decision, "failureMessage", section)

        if (action == "NO_CANDIDATE") != (recommendation is None):
            raise ReportValidationError(
                f"{section} recommendation and NO_CANDIDATE action disagree."
            )

        if action == "FAILED" and failure_type is None:
            raise ReportValidationError(
                f"{section} failed decision requires failureType."
            )

        if action == "SWITCHED":
            if recommendation is None or after != recommendation or before == after:
                raise ReportValidationError(
                    f"{section} contains an inconsistent successful switch."
                )
        elif before != after:
            raise ReportValidationError(
                f"{section} changed policy without a successful switch."
            )

    if workload_sequences != decision_sequences:
        raise ReportValidationError(
            "Workload profile and adaptive decision sequences do not match."
        )

    if decisions and decisions[-1]["activePolicyAfter"] != active_policy:
        raise ReportValidationError(
            "DemoHistory activePolicy does not match the last decision."
        )


def load_demo_history(content):
    """Parse and validate a CacheMorph demo-history JSON document."""
    history = _parse_additional_document(content, "DemoHistory")
    validate_demo_history(history)
    return history


def _validate_benchmark_timing(timing, section, trace_request_count,
                                expected_sample_count):
    timing = _require_object(timing, section)

    sample_count = _require_integer(
        timing, "sampleCount", section, maximum=JAVA_INT_MAX
    )
    samples = _require_list(
        timing.get("executionTimeSamplesNanos"),
        f"{section}.executionTimeSamplesNanos"
    )

    if sample_count == 0 or sample_count != expected_sample_count:
        raise ReportValidationError(
            f"{section}.sampleCount does not match measurement rounds."
        )

    if len(samples) != sample_count:
        raise ReportValidationError(
            f"{section} sampleCount does not match its sample array."
        )

    for sample in samples:
        if (
            isinstance(sample, bool)
            or not isinstance(sample, int)
            or sample <= 0
            or sample > JAVA_LONG_MAX
        ):
            raise ReportValidationError(
                f"{section} execution-time samples must be positive integers."
            )

    mean = _require_number(
        timing, "meanExecutionTimeNanos", section
    )
    median_value = _require_number(
        timing, "medianExecutionTimeNanos", section
    )
    minimum = _require_integer(
        timing, "minimumExecutionTimeNanos", section
    )
    maximum = _require_integer(
        timing, "maximumExecutionTimeNanos", section
    )
    throughput = _require_number(
        timing, "throughputOperationsPerSecond", section
    )

    ordered = sorted(samples)
    expected_mean = sum(samples) / sample_count
    middle = sample_count // 2
    if sample_count % 2:
        expected_median = float(ordered[middle])
    else:
        expected_median = (
            ordered[middle - 1] + ordered[middle]
        ) / 2

    if not isclose(mean, expected_mean, rel_tol=1e-9, abs_tol=1e-9):
        raise ReportValidationError(
            f"{section}.meanExecutionTimeNanos is inconsistent."
        )

    if not isclose(
        median_value, expected_median, rel_tol=1e-9, abs_tol=1e-9
    ):
        raise ReportValidationError(
            f"{section}.medianExecutionTimeNanos is inconsistent."
        )

    if minimum != min(samples) or maximum != max(samples):
        raise ReportValidationError(
            f"{section} minimum or maximum does not match its samples."
        )

    if mean <= 0:
        raise ReportValidationError(
            f"{section} mean execution time must be positive."
        )

    expected_throughput = (
        trace_request_count * 1_000_000_000 / median_value
    )
    if not isclose(
        throughput,
        expected_throughput,
        rel_tol=1e-9,
        abs_tol=1e-9
    ):
        raise ReportValidationError(
            f"{section}.throughputOperationsPerSecond is inconsistent."
        )


def validate_benchmark_results(results):
    results = _require_object(results, "BenchmarkResults")

    version = _require_integer(
        results, "schemaVersion", "BenchmarkResults", maximum=JAVA_INT_MAX
    )
    if version != 1:
        raise ReportValidationError(
            f"Unsupported benchmark results schema version: {version}."
        )

    metadata = _require_object(
        results.get("metadata"), "BenchmarkResults.metadata"
    )

    capacity = _require_integer(
        metadata, "cacheCapacity", "metadata", maximum=JAVA_INT_MAX
    )
    trace_count = _require_integer(
        metadata, "traceRequestCount", "metadata"
    )
    warmup_rounds = _require_integer(
        metadata, "warmupRounds", "metadata", maximum=JAVA_INT_MAX
    )
    measurement_rounds = _require_integer(
        metadata, "measurementRounds", "metadata", maximum=JAVA_INT_MAX
    )

    if capacity == 0 or trace_count == 0 or measurement_rounds == 0:
        raise ReportValidationError(
            "Benchmark capacity, trace size and measurement rounds must be positive."
        )

    initial_state = _require_string(
        metadata, "initialCacheState", "metadata"
    )
    if initial_state != "EMPTY":
        raise ReportValidationError(
            "Benchmark initialCacheState must be EMPTY."
        )

    identical_trace = metadata.get("identicalTraceForAllStrategies")
    if not isinstance(identical_trace, bool) or not identical_trace:
        raise ReportValidationError(
            "Benchmark must use an identical trace for every strategy."
        )

    strategies = _require_list(
        results.get("strategies"), "BenchmarkResults.strategies"
    )

    found_strategies = set()
    for index, result in enumerate(strategies):
        section = f"strategies[{index}]"
        result = _require_object(result, section)

        strategy = _require_enum(
            result.get("strategy"),
            BENCHMARK_STRATEGIES,
            f"{section}.strategy"
        )

        if strategy in found_strategies:
            raise ReportValidationError(
                f"Benchmark contains duplicate strategy: {strategy}."
            )
        found_strategies.add(strategy)

        final_policy = _require_enum(
            result.get("finalPolicyType"),
            POLICY_TYPES,
            f"{section}.finalPolicyType"
        )

        if strategy != "ADAPTIVE" and final_policy != strategy:
            raise ReportValidationError(
                f"{section} finalPolicyType does not match its strategy."
            )

        request_metrics = _require_object(
            result.get("requestMetrics"), f"{section}.requestMetrics"
        )
        _validate_request_metrics(request_metrics)

        if request_metrics["requestCount"] != trace_count:
            raise ReportValidationError(
                f"{section} requestCount does not match traceRequestCount."
            )

        policy_metrics = _require_object(
            result.get("policySwitchMetrics"),
            f"{section}.policySwitchMetrics"
        )
        _validate_policy_metrics(policy_metrics)

        _validate_benchmark_timing(
            result.get("timing"),
            f"{section}.timing",
            trace_count,
            measurement_rounds
        )

    if found_strategies != BENCHMARK_STRATEGIES:
        missing = BENCHMARK_STRATEGIES - found_strategies
        raise ReportValidationError(
            f"Benchmark is missing strategies: {', '.join(sorted(missing))}."
        )


def load_benchmark_results(content):
    """Parse and validate a CacheMorph benchmark-results JSON document."""
    results = _parse_additional_document(content, "BenchmarkResults")
    validate_benchmark_results(results)
    return results
