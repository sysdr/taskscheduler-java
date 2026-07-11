package com.taskscheduler.scheduler;

import com.taskscheduler.model.TaskLog;
import com.taskscheduler.repository.TaskLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Day 2 — Six tasks demonstrating every edge case of @Scheduled.
 *
 * ┌─────────────────────────────────────────────────────────────────────┐
 * │  TASK          │ TRIGGER     │ INTERVAL │ DURATION │ KEY LESSON     │
 * ├─────────────────────────────────────────────────────────────────────┤
 * │ pollingTask    │ fixedRate   │ 10s      │ ~100ms   │ Normal case    │
 * │ slowRateTask   │ fixedRate   │ 5s       │ ~8s      │ OVERLAP demo   │
 * │ maintenanceTask│ fixedDelay  │ 12s      │ ~500ms   │ Gap guarantee  │
 * │ slowDelayTask  │ fixedDelay  │ 5s       │ ~8s      │ Drift demo     │
 * │ minuteReport   │ cron        │ * min    │ ~200ms   │ Calendar align │
 * │ businessTask   │ cron        │ complex  │ ~300ms   │ Special chars  │
 * └─────────────────────────────────────────────────────────────────────┘
 *
 * OVERLAP EXPERIMENT (pool-size=5):
 *   Start the app. In H2 console run:
 *   SELECT task_name, thread_name, executed_at, duration_ms
 *   FROM task_log WHERE task_name='slow-rate-task' ORDER BY executed_at DESC;
 *
 *   You'll see multiple rows with OVERLAPPING executed_at windows because
 *   fixedRate fires from START of last run, and 8s task < 5s interval means
 *   next fire is IMMEDIATE after previous finishes. With pool > 1, runs overlap.
 *
 * QUEUE EXPERIMENT (pool-size=1):
 *   Change scheduler.pool-size=1 in application.yml and restart.
 *   Same query will show tasks queuing — gaps stretch to 8s+ even though
 *   fixedRate is 5s. The single thread is always busy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTaskShowcase {

    private final TaskLogRepository repo;

    // Track last run time per task to compute gap
    private final AtomicLong lastPollingTime     = new AtomicLong(0);
    private final AtomicLong lastSlowRateTime    = new AtomicLong(0);
    private final AtomicLong lastMaintenanceTime = new AtomicLong(0);
    private final AtomicLong lastSlowDelayTime   = new AtomicLong(0);
    private final AtomicLong lastMinuteReportTime= new AtomicLong(0);
    private final AtomicLong lastBusinessTime    = new AtomicLong(0);

    // ── Config-driven interval (no redeploy needed to change!) ────────
    @Value("${scheduler.polling.rate-ms:10000}")
    private long pollingRateMs;

    // ─────────────────────────────────────────────────────────────────
    // TASK 1 — fixedRate, fast (normal case)
    // Demonstrates: regular cadence, no overlap risk with short duration
    // ─────────────────────────────────────────────────────────────────
    @Scheduled(fixedRateString = "${scheduler.polling.rate-ms:10000}",
               initialDelay   = 2_000)
    public void pollingTask() {
        run("polling-task", "FIXED_RATE", lastPollingTime, () -> {
            log.info("[POLL] Checking for work — thread: {}",
                Thread.currentThread().getName());
            Thread.sleep(100);  // fast — simulates a DB poll
        });
    }

    // ─────────────────────────────────────────────────────────────────
    // TASK 2 — fixedRate, SLOW (overlap demo)
    // Duration (8s) > interval (5s) → overlaps with pool > 1
    //                               → queues  with pool = 1
    // ─────────────────────────────────────────────────────────────────
    @Scheduled(fixedRate = 5_000, initialDelay = 3_000)
    @ConditionalOnProperty(name = "scheduler.slow-rate.enabled", havingValue = "true", matchIfMissing = true)
    public void slowRateTask() {
        run("slow-rate-task", "FIXED_RATE", lastSlowRateTime, () -> {
            log.info("[SLOW-RATE] Starting 8s task — thread: {}",
                Thread.currentThread().getName());
            Thread.sleep(8_000);  // LONGER than fixedRate=5s → proves overlap
        });
    }

    // ─────────────────────────────────────────────────────────────────
    // TASK 3 — fixedDelay, fast (normal case)
    // Demonstrates: guaranteed 12s gap AFTER completion. Never overlaps.
    // ─────────────────────────────────────────────────────────────────
    @Scheduled(fixedDelay = 12_000, initialDelay = 4_000)
    public void maintenanceTask() {
        run("maintenance-task", "FIXED_DELAY", lastMaintenanceTime, () -> {
            log.info("[MAINT] Running maintenance — thread: {}",
                Thread.currentThread().getName());
            Thread.sleep(500);
        });
    }

    // ─────────────────────────────────────────────────────────────────
    // TASK 4 — fixedDelay, SLOW (drift demo)
    // Duration (8s) + delay (5s) = effective 13s frequency.
    // fixedDelay always waits for completion — effective rate slows down.
    // ─────────────────────────────────────────────────────────────────
    @Scheduled(fixedDelay = 5_000, initialDelay = 5_000)
    public void slowDelayTask() {
        run("slow-delay-task", "FIXED_DELAY", lastSlowDelayTime, () -> {
            log.info("[SLOW-DELAY] 8s task with 5s delay after — effective 13s freq — thread: {}",
                Thread.currentThread().getName());
            Thread.sleep(8_000);
        });
    }

    // ─────────────────────────────────────────────────────────────────
    // TASK 5 — cron, every minute
    // Spring cron FORMAT: second minute hour day-of-month month day-of-week
    //                     ↑ NOTE the SECONDS field — Unix cron has no seconds
    // "0 * * * * *" = at second 0 of every minute
    // ─────────────────────────────────────────────────────────────────
    @Scheduled(cron = "0 * * * * *")
    public void minuteReportTask() {
        run("minute-report-task", "CRON", lastMinuteReportTime, () -> {
            log.info("[CRON-MIN] Minute report — thread: {}",
                Thread.currentThread().getName());
            Thread.sleep(200);
        });
    }

    // ─────────────────────────────────────────────────────────────────
    // TASK 6 — cron, complex expression with special characters
    //
    // "0 0/30 9-17 * * MON-FRI"
    //  │ │    │    │ │ └─ weekdays only
    //  │ │    │    │ └─── every month
    //  │ │    │    └───── every day-of-month
    //  │ │    └────────── hours 9–17 (9 AM to 5 PM)
    //  │ └─────────────── every 30 minutes starting at :00
    //  └───────────────── at second 0
    //
    // = fires at 9:00, 9:30, 10:00 ... 17:00 Monday–Friday
    //
    // In a dev environment (usually not 9-5 Mon-Fri when you're testing),
    // this won't fire — which is itself a useful lesson.
    // ─────────────────────────────────────────────────────────────────
    @Scheduled(cron = "${scheduler.business.cron:0 0/30 9-17 * * MON-FRI}",
               zone = "UTC")   // ← always specify timezone. Default = JVM default = dangerous.
    public void businessHoursTask() {
        run("business-hours-task", "CRON", lastBusinessTime, () -> {
            log.info("[CRON-BIZ] Business hours task — thread: {}",
                Thread.currentThread().getName());
            Thread.sleep(300);
        });
    }

    // ─────────────────────────────────────────────────────────────────
    // SHARED RUNNER — captures timing, saves TaskLog, handles interrupts
    // ─────────────────────────────────────────────────────────────────
    private void run(String name, String triggerType,
                     AtomicLong lastRunHolder, InterruptibleTask work) {
        long start = System.currentTimeMillis();
        long prev  = lastRunHolder.getAndSet(start);
        long gap   = (prev == 0) ? 0 : (start - prev);
        String thread = Thread.currentThread().getName();

        try {
            work.execute();
            long duration = System.currentTimeMillis() - start;
            repo.save(new TaskLog(name, triggerType, thread,
                Instant.now(), duration, gap, TaskLog.Status.SUCCESS, null));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();           // always restore flag
            long duration = System.currentTimeMillis() - start;
            repo.save(new TaskLog(name, triggerType, thread,
                Instant.now(), duration, gap, TaskLog.Status.FAILED, "Interrupted"));

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - start;
            repo.save(new TaskLog(name, triggerType, thread,
                Instant.now(), duration, gap, TaskLog.Status.FAILED, e.getMessage()));
            log.error("[{}] Failed: {}", name, e.getMessage(), e);
        }
    }

    @FunctionalInterface
    interface InterruptibleTask {
        void execute() throws InterruptedException;
    }
}
