package io.github.virajgadhe.cachemorph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AppTest {

    @TempDir
    Path tempDir;

    @Test
    void applicationStartupPrintsApplicationNameAndExportsReport()
            throws IOException {

        PrintStream originalOut = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        Path reportPath = tempDir.resolve("performance-report.json");

        try (PrintStream capture = new PrintStream(
                output, true, StandardCharsets.UTF_8)) {

            System.setOut(capture);

            App.main(new String[] { reportPath.toString() });

        } finally {
            System.setOut(originalOut);
        }

        String consoleOutput = output.toString(StandardCharsets.UTF_8);

        assertTrue(
                consoleOutput.contains("CacheMorph"),
                "Application should display its name during startup");

        assertTrue(
                Files.exists(reportPath),
                "Application should export a performance report");

        String report = Files.readString(reportPath);

        assertTrue(
                report.contains("requestMetrics"),
                "Exported report should contain request metrics");
    }
}
