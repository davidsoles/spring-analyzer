package io.github.davidsoles.springanalyzer;

import io.github.davidsoles.springanalyzer.common.OutputFormat;
import io.github.davidsoles.springanalyzer.common.ProjectScanner;
import io.github.davidsoles.springanalyzer.common.Renderer;
import io.github.davidsoles.springanalyzer.common.ScanOptions;
import io.github.davidsoles.springanalyzer.common.ScanResult;
import io.github.davidsoles.springanalyzer.schedule.ScheduledTaskInfo;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduledTaskExtractorTest {

    private final Path root = Path.of("src/test/resources/fixtures/scheduled")
            .toAbsolutePath()
            .normalize();

    @Test
    void extractsScheduledTasks() throws IOException {
        ScanResult result = scan();

        assertTrue(result.schedulingEnabled());
        assertEquals(7, result.scheduledTaskCount());
        assertEquals(5, result.scheduledClassCount());
        assertEquals(10, result.filesScanned());
        assertTrue(result.warnings().isEmpty(), () -> String.join("\n", result.warnings()));
    }

    @Test
    void resolvesCronConstantsAndZone() throws IOException {
        ScheduledTaskInfo cleanup = find(scan(), "CleanupJob#cleanup");

        assertEquals("com.example.scheduled.CleanupJob", cleanup.classFqn());
        assertEquals("com.example.scheduled.CleanupJob", cleanup.declaredIn());
        assertEquals("cleanup", cleanup.methodName());
        assertEquals("Scheduled", cleanup.annotation());
        assertEquals("cron", cleanup.scheduleType());
        assertEquals("0 0 2 * * *", cleanup.cron());
        assertEquals("Europe/Madrid", cleanup.zone());
        assertEquals("src/main/java/com/example/scheduled/CleanupJob.java", cleanup.file());
        assertTrue(cleanup.line() > 0);
        assertTrue(cleanup.methodLine() > 0);
    }

    @Test
    void supportsFixedRateAndStringDelay() throws IOException {
        ScanResult result = scan();

        ScheduledTaskInfo generate = find(result, "ReportJob#generate");
        assertEquals("fixed-rate", generate.scheduleType());
        assertEquals("5000", generate.fixedRate());
        assertEquals("1000", generate.initialDelay());
        assertEquals("MILLISECONDS", generate.timeUnit());

        ScheduledTaskInfo refresh = find(result, "ReportJob#refresh");
        assertEquals("fixed-delay", refresh.scheduleType());
        assertEquals("30000", refresh.fixedDelay());
        assertEquals("", refresh.timeUnit());
    }

    @Test
    void supportsSchedulesContainer() throws IOException {
        List<ScheduledTaskInfo> tasks = findAll(scan(), "MultipleJobs#run");

        assertEquals(2, tasks.size());
        assertTrue(tasks.stream().allMatch(task -> task.annotation().equals("Schedules")));
        assertTrue(tasks.stream().anyMatch(task ->
                task.scheduleType().equals("cron") && task.cron().equals("0 */5 * * * *")));
        assertTrue(tasks.stream().anyMatch(task ->
                task.scheduleType().equals("fixed-delay") && task.fixedDelay().equals("60000")));
    }

    @Test
    void supportsComposedAnnotations() throws IOException {
        ScheduledTaskInfo tick = find(scan(), "CustomJob#tick");

        assertEquals("EveryMinute", tick.annotation());
        assertEquals("cron", tick.scheduleType());
        assertEquals("0 * * * * *", tick.cron());
    }

    @Test
    void attributesInheritedTasksToConcreteClasses() throws IOException {
        ScheduledTaskInfo base = find(scan(), "ChildJob#base");

        assertEquals("com.example.scheduled.ChildJob", base.classFqn());
        assertEquals("com.example.scheduled.AbstractBaseJob", base.declaredIn());
        assertEquals("base", base.methodName());
        assertTrue(base.file().endsWith("AbstractBaseJob.java"));
    }

    @Test
    void skipsPrivateAndStaticMethods() throws IOException {
        ScanResult result = scan();

        assertTrue(findAll(result, "NotScheduledJob#hidden").isEmpty());
        assertTrue(findAll(result, "NotScheduledJob#staticJob").isEmpty());
        assertTrue(findAll(result, "NotScheduledJob#plain").isEmpty());
    }

    @Test
    void rendersScheduledTasksInTableCsvAndJson() throws IOException {
        ScanResult result = scan();

        String table = Renderer.render(result, OutputFormat.TABLE, false, true);
        assertTrue(table.contains("HANDLER"));
        assertTrue(table.contains("CleanupJob#cleanup"));
        assertTrue(table.contains("scheduled tasks"));
        assertTrue(table.contains("scheduling enabled"));

        String csv = Renderer.render(result, OutputFormat.CSV, false, true);
        assertTrue(csv.startsWith("handler,class_fqn,method,"));
        assertTrue(csv.contains("\"CleanupJob#cleanup\""));
        assertTrue(csv.contains("\"cron\""));

        String json = Renderer.render(result, OutputFormat.JSON);
        assertTrue(json.contains("\"schemaVersion\": 3"));
        assertTrue(json.contains("\"schedulingEnabled\": true"));
        assertTrue(json.contains("\"scheduledTasks\": ["));
        assertTrue(json.contains("\"scheduleType\": \"cron\""));
        assertTrue(json.contains("\"handler\": \"CleanupJob#cleanup\""));
    }

    private ScanResult scan() throws IOException {
        return new ProjectScanner().scan(root, ScanOptions.defaults());
    }

    private static ScheduledTaskInfo find(ScanResult result, String handler) {
        return findAll(result, handler).stream()
                .findFirst()
                .orElseThrow(() -> new AssertionError("Scheduled task not found: " + handler));
    }

    private static List<ScheduledTaskInfo> findAll(ScanResult result, String handler) {
        return result.scheduledTasks().stream()
                .filter(task -> task.handler().equals(handler))
                .toList();
    }
}
