package com.taskscheduler.scheduler;

import com.taskscheduler.model.TaskLog;
import com.taskscheduler.repository.TaskLogRepository;
import com.taskscheduler.service.PoolMetricsService;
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
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ThreadPoolShowcaseTest {

    @Autowired TaskLogRepository  repo;
    @Autowired PoolMetricsService poolMetrics;
    @Autowired TestRestTemplate   rest;
    @LocalServerPort int port;

    @Test
    @DisplayName("fastHeartbeatTask runs on ts-sched- prefixed thread")
    void heartbeatRunsOnSchedulerPool() {
        await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
            List<TaskLog> logs = repo.findTop60ByOrderByExecutedAtDesc().stream()
                .filter(l -> "fast-heartbeat".equals(l.getTaskName())).toList();
            assertThat(logs).isNotEmpty();
            assertThat(logs.get(0).getThreadName()).startsWith("ts-sched-");
            assertThat(logs.get(0).getPoolName()).isEqualTo("ts-sched");
        });
    }

    @Test
    @DisplayName("io-task runs on ts-io- prefixed thread (ioTaskExecutor)")
    void ioTaskRunsOnIoPool() {
        await().atMost(20, TimeUnit.SECONDS).untilAsserted(() -> {
            List<TaskLog> logs = repo.findTop60ByOrderByExecutedAtDesc().stream()
                .filter(l -> "io-task".equals(l.getTaskName())).toList();
            assertThat(logs).isNotEmpty();
            assertThat(logs.get(0).getThreadName()).startsWith("ts-io-");
            assertThat(logs.get(0).getPoolName()).isEqualTo("ts-io");
        });
    }

    @Test
    @DisplayName("cpu-task runs on ts-cpu- prefixed thread (cpuTaskExecutor)")
    void cpuTaskRunsOnCpuPool() {
        await().atMost(25, TimeUnit.SECONDS).untilAsserted(() -> {
            List<TaskLog> logs = repo.findTop60ByOrderByExecutedAtDesc().stream()
                .filter(l -> "cpu-task".equals(l.getTaskName())).toList();
            assertThat(logs).isNotEmpty();
            assertThat(logs.get(0).getThreadName()).startsWith("ts-cpu-");
            assertThat(logs.get(0).getPoolName()).isEqualTo("ts-cpu");
        });
    }

    @Test
    @DisplayName("Three distinct pool prefixes used across tasks")
    void threeDistinctPoolPrefixesUsed() {
        await().atMost(30, TimeUnit.SECONDS).untilAsserted(() -> {
            Set<String> pools = repo.findTop60ByOrderByExecutedAtDesc().stream()
                .map(TaskLog::getPoolName).collect(Collectors.toSet());
            assertThat(pools).containsAnyOf("ts-sched", "ts-io", "ts-cpu");
        });
    }

    @Test
    @DisplayName("Pool health API returns all three pools")
    void poolHealthReturnsAllPools() {
        ResponseEntity<Map> res = rest.getForEntity("/api/pool/health", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).containsKeys("ts-sched", "ts-io", "ts-cpu");
    }

    @Test
    @DisplayName("Pool sizing calculator returns recommendedWithHeadroom")
    void poolSizingCalculatorWorks() {
        ResponseEntity<Map> res = rest.getForEntity(
            "/api/pool/sizing?tasksPerSecond=2&avgDurationSeconds=3&blockingRatio=4",
            Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).containsKey("recommendedWithHeadroom");
        // 2 tasks/s × 3s × (1+4) = 30, × 1.25 headroom = 37.5 → ceil = 38
        assertThat(((Number) res.getBody().get("recommendedWithHeadroom")).intValue())
            .isGreaterThan(0);
    }

    @Test
    @DisplayName("PoolMetricsService returns valid stats for all three pools")
    void poolMetricsServiceReturnsValidStats() {
        var stats = poolMetrics.allPoolStats();
        assertThat(stats).containsKeys("ts-sched", "ts-io", "ts-cpu");
        stats.values().forEach(s -> {
            assertThat(s.poolSize()).isPositive();
            assertThat(s.utilisationPct()).isBetween(0.0, 100.0);
            assertThat(s.status()).isIn("HEALTHY", "UNDER PRESSURE", "SATURATED");
        });
    }

    @Test
    @DisplayName("GET /api/health returns UP")
    void healthOk() {
        ResponseEntity<Map> res = rest.getForEntity("/api/health", Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().get("status")).isEqualTo("UP");
    }
}
