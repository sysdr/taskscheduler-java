package com.taskscheduler.scheduler;

import com.taskscheduler.model.TaskLog;
import com.taskscheduler.repository.TaskLogRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ScheduledTaskShowcaseTest {

    @Autowired TaskLogRepository repo;
    @Autowired TestRestTemplate  rest;
    @LocalServerPort int port;

    // ── Task execution tests ──────────────────────────────────────

    @Test
    @DisplayName("pollingTask fires within 15s and stores FIXED_RATE triggerType")
    void pollingTaskFiresAndStoresCorrectTriggerType() {
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
            List<TaskLog> logs = repo.findTop60ByOrderByExecutedAtDesc().stream()
                .filter(l -> "polling-task".equals(l.getTaskName()))
                .toList();
            assertThat(logs).isNotEmpty();
            assertThat(logs.get(0).getTriggerType()).isEqualTo("FIXED_RATE");
            assertThat(logs.get(0).getStatus()).isEqualTo(TaskLog.Status.SUCCESS);
        });
    }

    @Test
    @DisplayName("maintenanceTask fires within 20s and stores FIXED_DELAY triggerType")
    void maintenanceTaskStoresFixedDelayType() {
        await().atMost(20, TimeUnit.SECONDS).untilAsserted(() -> {
            List<TaskLog> logs = repo.findTop60ByOrderByExecutedAtDesc().stream()
                .filter(l -> "maintenance-task".equals(l.getTaskName()))
                .toList();
            assertThat(logs).isNotEmpty();
            assertThat(logs.get(0).getTriggerType()).isEqualTo("FIXED_DELAY");
        });
    }

    @Test
    @DisplayName("gapFromPreviousMs is populated on second execution")
    void gapFromPreviousMsIsRecorded() {
        await().atMost(30, TimeUnit.SECONDS).untilAsserted(() -> {
            List<TaskLog> logs = repo.findTop60ByOrderByExecutedAtDesc().stream()
                .filter(l -> "polling-task".equals(l.getTaskName()))
                .toList();
            // Need at least 2 runs to have a gap
            assertThat(logs.size()).isGreaterThanOrEqualTo(2);
            // Second run (index 0 = most recent) should have a positive gap
            assertThat(logs.get(0).getGapFromPreviousMs()).isPositive();
        });
    }

    @Test
    @DisplayName("Thread names carry configured prefix task-scheduler-")
    void threadNamesHaveCorrectPrefix() {
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
            List<TaskLog> logs = repo.findTop60ByOrderByExecutedAtDesc();
            assertThat(logs).isNotEmpty();
            assertThat(logs).allMatch(l -> l.getThreadName().startsWith("task-scheduler-"));
        });
    }

    @Test
    @DisplayName("slowRateTask and pollingTask run on different threads (pool > 1)")
    void differentTasksUsePooledThreads() {
        await().atMost(20, TimeUnit.SECONDS).untilAsserted(() -> {
            List<String> threads = repo.findTop60ByOrderByExecutedAtDesc()
                .stream().map(TaskLog::getThreadName).distinct().toList();
            // With pool-size=5 and 4 active tasks, at least 2 distinct threads used
            assertThat(threads.size()).isGreaterThanOrEqualTo(2);
        });
    }

    // ── Cron validator API tests ──────────────────────────────────

    @Test
    @DisplayName("POST /api/cron/validate — valid Spring 6-field expression")
    void cronValidatorAcceptsValidSpringExpression() {
        ResponseEntity<Map> res = rest.postForEntity(
            "/api/cron/validate",
            Map.of("expression", "0 * * * * *"),
            Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).containsKey("valid");
        assertThat(res.getBody().get("valid")).isEqualTo(true);
        assertThat(res.getBody().get("description").toString()).isNotBlank();
        assertThat((List<?>) res.getBody().get("nextExecutions")).hasSize(5);
    }

    @Test
    @DisplayName("POST /api/cron/validate — invalid expression returns valid=false")
    void cronValidatorRejectsInvalidExpression() {
        ResponseEntity<Map> res = rest.postForEntity(
            "/api/cron/validate",
            Map.of("expression", "not-a-cron"),
            Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("valid")).isEqualTo(false);
        assertThat(res.getBody().get("errorMessage").toString()).isNotBlank();
    }

    @Test
    @DisplayName("POST /api/cron/validate — Unix 5-field expression detected")
    void cronValidatorDetectsUnixFormat() {
        ResponseEntity<Map> res = rest.postForEntity(
            "/api/cron/validate",
            Map.of("expression", "*/5 * * * *"),
            Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("valid")).isEqualTo(true);
        assertThat(res.getBody().get("formatDetected").toString()).contains("UNIX");
    }

    @Test
    @DisplayName("GET /api/cron/cheatsheet returns 9 expressions")
    void cheatSheetReturns9Entries() {
        ResponseEntity<List> res = rest.getForEntity("/api/cron/cheatsheet", List.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).hasSize(9);
    }

    // ── Dashboard & health API tests ──────────────────────────────

    @Test
    @DisplayName("GET /api/health returns UP")
    void healthEndpointReturnsUp() {
        ResponseEntity<Map> res = rest.getForEntity("/api/health", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("status")).isEqualTo("UP");
    }

    @Test
    @DisplayName("GET /api/tasks/live returns non-empty logs after tasks fire")
    void liveFeedReturnsData() {
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
            ResponseEntity<Map> res = rest.getForEntity("/api/tasks/live", Map.class);
            assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat((Integer) res.getBody().get("totalRuns")).isPositive();
        });
    }

    @Test
    @DisplayName("GET /actuator/scheduledtasks lists all registered tasks")
    void actuatorScheduledTasksListsTasks() {
        ResponseEntity<Map> res = rest.getForEntity("/actuator/scheduledtasks", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        // fixedRate and fixedDelay tasks appear in 'fixedRate' or 'fixedDelay' arrays
        Map<?, ?> body = res.getBody();
        assertThat(List.of("fixedRate", "fixedDelay", "cron", "custom"))
            .anyMatch(body::containsKey);
    }
}
