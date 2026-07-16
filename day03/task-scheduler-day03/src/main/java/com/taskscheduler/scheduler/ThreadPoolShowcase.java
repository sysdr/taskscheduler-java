package com.taskscheduler.scheduler;

import com.taskscheduler.model.TaskLog;
import com.taskscheduler.repository.TaskLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Day 3 — Tasks across three pools, demonstrating:
 *
 *  1. POOL ROUTING: each task explicitly routes to its correct pool.
 *     Fast tasks → scheduler pool.
 *     IO-bound tasks → ioTaskExecutor (large pool, high blocking ratio).
 *     CPU-bound tasks → cpuTaskExecutor (small pool = CPU count + 1).
 *
 *  2. MDC PROPAGATION: every task gets a unique executionId in MDC.
 *     The TaskDecorator carries it from the trigger thread to the pool thread.
 *     Check the log output — each line carries [executionId=xxx].
 *
 *  3. POOL EXHAUSTION DEMO: exhaustTask floods the scheduler pool.
 *     When enabled, watch executor.active climb to pool-size in the dashboard.
 *     Other tasks START LATE — visible in gapFromPreviousMs column.
 *
 *  4. GRACEFUL SHUTDOWN: longRunningTask takes 15 seconds.
 *     Stop the app with Ctrl+C. Watch the logs:
 *       "Awaiting termination of ThreadPoolTaskScheduler 'taskScheduler'"
 *       ... 15 seconds pass ...
 *       "ThreadPoolTaskScheduler 'taskScheduler' shutdown complete"
 *     The JVM waits for the task to finish. Without graceful shutdown,
 *     the task is killed mid-write — potentially corrupting your data.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ThreadPoolShowcase {

    private final TaskLogRepository repo;
    private final AsyncTaskWorker   asyncWorker;

    private final AtomicLong lastFastTime    = new AtomicLong(0);
    private final AtomicLong lastLongTime    = new AtomicLong(0);
    private final AtomicLong lastExhaustTime = new AtomicLong(0);

    // ── TASK 1: Fast heartbeat — stays on scheduler pool ────────────────
    @Scheduled(fixedRate = 8_000, initialDelay = 1_000)
    public void fastHeartbeatTask() {
        String execId = UUID.randomUUID().toString().substring(0, 8);
        MDC.put("executionId", execId);
        MDC.put("taskName", "fast-heartbeat");
        run("fast-heartbeat", "ts-sched", lastFastTime, () -> {
            log.info("[HEARTBEAT] tick on pool=ts-sched execId={}", execId);
            Thread.sleep(80);   // very fast — stays on scheduler pool safely
        });
    }

    // ── TASK 2: IO-bound task — routes to ioTaskExecutor ────────────────
    // Trigger stays on ts-sched; heavy work runs on AsyncTaskWorker via proxy
    // so @Async("ioTaskExecutor") is honoured (same-class @Async is ignored).
    @Scheduled(fixedRate = 12_000, initialDelay = 2_000)
    public void ioTaskTrigger() {
        asyncWorker.doIoWork();
    }

    // ── TASK 3: CPU-bound task — routes to cpuTaskExecutor ──────────────
    @Scheduled(fixedRate = 15_000, initialDelay = 3_000)
    public void cpuTaskTrigger() {
        asyncWorker.doCpuWork();
    }

    // ── TASK 4: Long-running task — demonstrates graceful shutdown ───────
    // THIS IS THE GRACEFUL SHUTDOWN DEMO:
    // 1. Wait for this task to start (check logs)
    // 2. Immediately press Ctrl+C
    // 3. Watch logs: Spring waits 30s for this task to finish
    // 4. "Awaiting termination..." → task completes → "shutdown complete"
    @Scheduled(fixedDelay = 60_000, initialDelay = 10_000)
    public void longRunningTask() {
        String execId = UUID.randomUUID().toString().substring(0, 8);
        MDC.put("executionId", execId);
        MDC.put("taskName", "long-running");
        run("long-running", "ts-sched", lastLongTime, () -> {
            log.info("[LONG] Starting 15-second task — SIGTERM now to see graceful shutdown");
            for (int i = 1; i <= 15; i++) {
                Thread.sleep(1_000);
                log.info("[LONG] Progress: {}/15 seconds elapsed", i);
            }
            log.info("[LONG] Completed — no data corruption because shutdown waited");
        });
    }

    // ── TASK 5: Pool exhaustion demo — controlled flooding ───────────────
    // Enabled via: scheduler.exhaust.enabled=true in application.yml
    // When running: watch executor.active in dashboard climb to pool-size
    // fastHeartbeatTask will show increased gapFromPreviousMs (starts late)
    @Scheduled(fixedRate = 2_000, initialDelay = 20_000)
    public void poolExhaustionDemoTask() {
        boolean enabled = Boolean.parseBoolean(
            System.getProperty("scheduler.exhaust.enabled", "false"));
        if (!enabled) return;

        run("exhaust-demo", "ts-sched", lastExhaustTime, () -> {
            log.warn("[EXHAUST] Holding pool thread for 6s — watch other tasks delay!");
            Thread.sleep(6_000);
        });
    }

    // ── Shared runner ────────────────────────────────────────────────────
    private void run(String name, String poolName,
                     AtomicLong lastHolder, InterruptibleTask work) {
        long start    = System.currentTimeMillis();
        long prev     = lastHolder.getAndSet(start);
        long gap      = (prev == 0) ? 0 : (start - prev);
        String thread = Thread.currentThread().getName();
        try {
            work.execute();
            repo.save(new TaskLog(name, poolName, thread,
                Instant.now(), System.currentTimeMillis() - start, gap,
                TaskLog.Status.SUCCESS, null));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            repo.save(new TaskLog(name, poolName, thread,
                Instant.now(), System.currentTimeMillis() - start, gap,
                TaskLog.Status.FAILED, "Interrupted"));
        } catch (Exception e) {
            repo.save(new TaskLog(name, poolName, thread,
                Instant.now(), System.currentTimeMillis() - start, gap,
                TaskLog.Status.FAILED, e.getMessage()));
            log.error("[{}] error: {}", name, e.getMessage());
        } finally {
            MDC.clear();
        }
    }

    @FunctionalInterface
    interface InterruptibleTask { void execute() throws InterruptedException; }
}
