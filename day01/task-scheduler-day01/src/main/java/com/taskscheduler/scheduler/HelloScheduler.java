package com.taskscheduler.scheduler;

import com.taskscheduler.model.TaskLog;
import com.taskscheduler.repository.TaskLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Three @Scheduled tasks demonstrating the three core trigger types.
 *
 * ┌──────────────┬────────────────────────────────────────────────────┐
 * │ fixedRate    │ Fires every N ms from the START of the last run.   │
 * │              │ Overlaps if a run takes longer than the interval.  │
 * ├──────────────┼────────────────────────────────────────────────────┤
 * │ fixedDelay   │ Fires N ms after the END of the last run.          │
 * │              │ Never overlaps. Safer for single-threaded work.    │
 * ├──────────────┼────────────────────────────────────────────────────┤
 * │ cron         │ Fires on a calendar expression (6-part Spring cron)│
 * │              │ Best for human-aligned schedules ("every minute").  │
 * └──────────────┴────────────────────────────────────────────────────┘
 *
 * Production insight: fixedRate is dangerous without a pool size > 1.
 * If Task A takes 15 s but fires every 10 s, the thread pool exhausts.
 * You'll see this failure in every Task Scheduler at scale — Lesson 3
 * covers the exact pool sizing formula.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HelloScheduler {

    private final TaskLogRepository taskLogRepository;

    /**
     * Task 1 — fixedRate: fires every 10 seconds from application start.
     * Simulates a "heartbeat" or "polling" task.
     */
    @Scheduled(fixedRate = 10_000)
    public void heartbeatTask() {
        long start = System.currentTimeMillis();
        String thread = Thread.currentThread().getName();
        log.info("[HEARTBEAT] Running on thread: {}", thread);

        try {
            // Simulate lightweight work (status check, cache warm, etc.)
            Thread.sleep(200);
            long duration = System.currentTimeMillis() - start;

            taskLogRepository.save(new TaskLog(
                "heartbeat-task", thread,
                Instant.now(), duration,
                TaskLog.Status.SUCCESS, null));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            taskLogRepository.save(new TaskLog(
                "heartbeat-task", thread,
                Instant.now(), System.currentTimeMillis() - start,
                TaskLog.Status.FAILED, e.getMessage()));
        }
    }

    /**
     * Task 2 — fixedDelay: fires 15 seconds AFTER the previous run ends.
     * Simulates a "cleanup" or "maintenance" task that must not overlap.
     */
    @Scheduled(fixedDelay = 15_000, initialDelay = 5_000)
    public void cleanupTask() {
        long start = System.currentTimeMillis();
        String thread = Thread.currentThread().getName();
        log.info("[CLEANUP] Running on thread: {}", thread);

        try {
            // Simulate moderate work (sweep expired records, flush buffers, etc.)
            Thread.sleep(500);
            long duration = System.currentTimeMillis() - start;

            taskLogRepository.save(new TaskLog(
                "cleanup-task", thread,
                Instant.now(), duration,
                TaskLog.Status.SUCCESS, null));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            taskLogRepository.save(new TaskLog(
                "cleanup-task", thread,
                Instant.now(), System.currentTimeMillis() - start,
                TaskLog.Status.FAILED, e.getMessage()));
        }
    }

    /**
     * Task 3 — cron: fires every minute at second 0.
     * Simulates a "report generation" or "batch aggregation" task.
     *
     * Spring cron format: second minute hour day-of-month month day-of-week
     * "0 * * * * *" = every minute, at second 0
     */
    @Scheduled(cron = "0 * * * * *")
    public void reportTask() {
        long start = System.currentTimeMillis();
        String thread = Thread.currentThread().getName();
        log.info("[REPORT] Running on thread: {}", thread);

        try {
            // Simulate heavier work (aggregation, DB scan, report build, etc.)
            Thread.sleep(800);
            long duration = System.currentTimeMillis() - start;

            taskLogRepository.save(new TaskLog(
                "report-task", thread,
                Instant.now(), duration,
                TaskLog.Status.SUCCESS, null));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            taskLogRepository.save(new TaskLog(
                "report-task", thread,
                Instant.now(), System.currentTimeMillis() - start,
                TaskLog.Status.FAILED, e.getMessage()));
        }
    }
}
