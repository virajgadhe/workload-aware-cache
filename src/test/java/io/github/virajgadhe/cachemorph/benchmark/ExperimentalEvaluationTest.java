package io.github.virajgadhe.cachemorph.benchmark;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ExperimentalEvaluationTest {

    @Test
    void freezesBestFixedPolicyBeforeHeldOutEvaluation(@TempDir Path tempDir)
            throws Exception {

        ExperimentalEvaluation.Config config =
                new ExperimentalEvaluation.Config(
                        2_000,
                        200,
                        20,
                        0.80,
                        50,
                        List.of(16),
                        List.of(1L, 2L, 3L),
                        List.of(101L, 102L, 103L),
                        0,
                        1,
                        0.50,
                        0.50,
                        2,
                        0.02,
                        2,
                        2,
                        0,
                        0.05);

        ExperimentalEvaluation evaluation = new ExperimentalEvaluation();

        ExperimentalEvaluation.Report report = evaluation.evaluate(config);

        assertEquals(
                ExperimentalEvaluation.SCHEMA_VERSION,
                report.schemaVersion());

        assertEquals(4, report.frozenBaseline().size());
        assertEquals(12, report.calibration().combinations().size());
        assertEquals(12, report.heldOut().combinations().size());
        assertEquals(4, report.heldOut().aggregates().size());
        assertEquals(4, report.conclusion().totalAggregates());

        for (ExperimentalEvaluation.AggregateReport aggregate
                : report.heldOut().aggregates()) {
            assertEquals(3, aggregate.sampleCount());
            assertEquals(3, aggregate.seedGaps().size());
            assertEquals(3, aggregate.totalSeeds());
        }

        Path output = tempDir.resolve("evaluation.json");
        evaluation.writeTo(output, report);

        String json = Files.readString(output);

        assertTrue(json.contains("\"schemaVersion\""));
        assertTrue(json.contains("\"frozenBaseline\""));
        assertTrue(json.contains("\"heldOut\""));
        assertTrue(json.contains("\"conclusion\""));
    }
}
