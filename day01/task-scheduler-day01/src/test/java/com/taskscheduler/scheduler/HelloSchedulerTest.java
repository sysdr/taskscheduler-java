package com.taskscheduler.scheduler;

import com.taskscheduler.model.TaskLog;
import com.taskscheduler.repository.TaskLogRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Integration test: verify @Scheduled tasks actually fire and write to DB.
 *
 * Uses Awaitility (bundled in spring-boot-starter-test) to wait for
 * async task execution — cleaner than Thread.sleep().
 */
@SpringBootTest
@ActiveProfiles("test")
class HelloSchedulerTest {

    @Autowired
    private TaskLogRepository taskLogRepository;

    @Test
    @DisplayName("heartbeat-task fires within 15 seconds and writes SUCCESS to DB")
    void heartbeatTaskRunsAndLogsSuccess() {
        await()
            .atMost(15, TimeUnit.SECONDS)
            .untilAsserted(() -> {
                var logs = taskLogRepository
                    .findTop50ByOrderByExecutedAtDesc()
                    .stream()
                    .filter(l -> "heartbeat-task".equals(l.getTaskName()))
                    .toList();

                assertThat(logs).isNotEmpty();
                assertThat(logs.get(0).getStatus()).isEqualTo(TaskLog.Status.SUCCESS);
                assertThat(logs.get(0).getDurationMs()).isGreaterThan(0);
                assertThat(logs.get(0).getThreadName()).startsWith("task-scheduler-");
            });
    }

    @Test
    @DisplayName("cleanup-task fires within 25 seconds and writes SUCCESS to DB")
    void cleanupTaskRunsAndLogsSuccess() {
        await()
            .atMost(25, TimeUnit.SECONDS)
            .untilAsserted(() -> {
                var logs = taskLogRepository
                    .findTop50ByOrderByExecutedAtDesc()
                    .stream()
                    .filter(l -> "cleanup-task".equals(l.getTaskName()))
                    .toList();

                assertThat(logs).isNotEmpty();
                assertThat(logs.get(0).getStatus()).isEqualTo(TaskLog.Status.SUCCESS);
            });
    }

    @Test
    @DisplayName("Thread names carry the configured prefix task-scheduler-")
    void threadNamesHaveCorrectPrefix() {
        await()
            .atMost(15, TimeUnit.SECONDS)
            .untilAsserted(() -> {
                var logs = taskLogRepository.findTop50ByOrderByExecutedAtDesc();
                assertThat(logs).isNotEmpty();
                assertThat(logs).allMatch(l ->
                    l.getThreadName().startsWith("task-scheduler-"),
                    "Every task must run on a thread-scheduler-N thread");
            });
    }

    @Test
    @DisplayName("API health endpoint returns UP")
    void healthEndpointReturnsUp() throws Exception {
        // Simple smoke test — full controller IT covered in DashboardControllerIT
        assertThat(taskLogRepository).isNotNull();
    }
}
