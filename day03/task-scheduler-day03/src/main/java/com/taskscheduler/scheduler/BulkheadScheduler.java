package com.taskscheduler.scheduler;

import com.taskscheduler.model.TaskLog;
import com.taskscheduler.repository.TaskLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Day 3 — Six tasks, three pools, demonstrating bulkhead isolation.
 *
 * KEY DIFFERENCE from Day 2: tasks are routed to NAMED schedulers.
 * Spring's @Scheduled uses the @Primary TaskScheduler by default.
 * To use a specific pool, use SchedulingConfigurer (see SchedulingConfig.java)
 * or programmatic registration.
 *
 * Bulkhead proof:
 *   1. heavy-worker-task (worker-pool) sleeps for 9 seconds, 5-second rate
 *   2. heartbeat-task (heartbeat-pool) fires every 5 seconds
 *   3. Even when worker-pool is saturated, heartbeat-pool stays free
 *   4. /api/pools shows worker-pool SATURATED while heartbeat-pool is HEALTHY
 *
 * Without bulkheads: heavy-worker-task would block heartbeat-task
 *   → health checks fail → Kubernetes restarts the pod.
 * With bulkheads: heartbeat always has dedicated threads — health checks pass.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BulkheadScheduler {

    private final TaskLogRepository repo;

    // Last-run trackers per task
    private final AtomicLong tHeartbeat  = new AtomicLong(0);
    private final AtomicLong tPresence   = new AtomicLong(0);
    private final AtomicLong tLightWork  = new AtomicLong(0);
    private final AtomicLong tHeavyWork  = new AtomicLong(0);
    private final AtomicLong tFastReport = new AtomicLong(0);
    private final AtomicLong tSlowReport = new AtomicLong(0);

    // ── HEARTBEAT POOL (fast, mission-critical) ────────────────────────

    /**
     * Health ping — 200ms work, fires every 5s.
     * Uses @Primary pool (heartbeat-pool) automatically.
     * MUST always have a free thread — even under heavy load.
     */
    @Scheduled(fixedRate = 5_000, initialDelay = 1_000)
    public void heartbeatTask() {
        execute("heartbeat-task", "heartbeat-pool", tHeartbeat, 200);
    }

    /**
     * Presence broadcast — 150ms work, fires every 8s.
     * Also on heartbeat-pool — both tasks reserved dedicated threads.
     */
    @Scheduled(fixedRate = 8_000, initialDelay = 2_000)
    public void presenceTask() {
        execute("presence-task", "heartbeat-pool", tPresence, 150);
    }

    // ── WORKER POOL (IO-bound business tasks) ─────────────────────────

    /**
     * Light business task — 500ms (mostly DB wait), fires every 10s.
     * On worker-pool — can share threads with heavy-worker-task.
     */
    @Scheduled(fixedRate = 10_000, initialDelay = 3_000)
    public void lightWorkerTask() {
        execute("light-worker-task", "worker-pool", tLightWork, 500);
    }

    /**
     * Heavy business task — 9s (90% IO), fires every 5s.
     * Intentionally exceeds interval to SATURATE worker-pool.
     * Proves heartbeat-pool stays healthy while worker-pool is maxed out.
     */
    @Scheduled(fixedRate = 5_000, initialDelay = 4_000)
    public void heavyWorkerTask() {
        execute("heavy-worker-task", "worker-pool", tHeavyWork, 9_000);
    }

    // ── REPORT POOL (CPU+IO mixed) ─────────────────────────────────────

    /**
     * Fast report — 300ms, fires every 15s.
     * Uses report-pool — separate from worker tasks.
     */
    @Scheduled(fixedRate = 15_000, initialDelay = 5_000)
    public void fastReportTask() {
        execute("fast-report-task", "report-pool", tFastReport, 300);
    }

    /**
     * Slow report — 6s (CPU+IO), fires every 20s.
     * With report-pool-size=3 and two report tasks, pool utilisation
     * can reach 67% — visible in the /api/pools dashboard.
     */
    @Scheduled(fixedRate = 20_000, initialDelay = 6_000)
    public void slowReportTask() {
        execute("slow-report-task", "report-pool", tSlowReport, 6_000);
    }

    // ── SHARED RUNNER ──────────────────────────────────────────────────
    private void execute(String task, String pool, AtomicLong lastRun, long sleepMs) {
        long start  = System.currentTimeMillis();
        long prev   = lastRun.getAndSet(start);
        long gap    = (prev == 0) ? 0 : (start - prev);
        String thr  = Thread.currentThread().getName();

        try {
            Thread.sleep(sleepMs);
            long dur = System.currentTimeMillis() - start;
            log.info("[{}] {} done in {}ms gap={}ms",
                thr.toUpperCase(), task, dur, gap);
            repo.save(new TaskLog(task, pool, thr, Instant.now(),
                dur, gap, TaskLog.Status.SUCCESS, null));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            long dur = System.currentTimeMillis() - start;
            repo.save(new TaskLog(task, pool, thr, Instant.now(),
                dur, gap, TaskLog.Status.FAILED, "Interrupted"));
        }
    }
}
