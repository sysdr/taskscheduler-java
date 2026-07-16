package com.taskscheduler.scheduler;

import com.taskscheduler.model.TaskLog;
import com.taskscheduler.repository.TaskLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Separate bean so {@code @Async} is invoked through the Spring proxy.
 * Calling {@code @Async} methods on the same class (self-invocation) bypasses
 * the proxy and runs synchronously on the caller thread (ts-sched).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AsyncTaskWorker {

    private final TaskLogRepository repo;

    private final AtomicLong lastIoTime  = new AtomicLong(0);
    private final AtomicLong lastCpuTime = new AtomicLong(0);

    @Async("ioTaskExecutor")
    public void doIoWork() {
        String execId = UUID.randomUUID().toString().substring(0, 8);
        MDC.put("executionId", execId);
        MDC.put("taskName", "io-task");
        run("io-task", "ts-io", lastIoTime, () -> {
            log.info("[IO-TASK] Simulating DB query + HTTP call on pool=ts-io execId={}", execId);
            Thread.sleep(2_500);
        });
    }

    @Async("cpuTaskExecutor")
    public void doCpuWork() {
        String execId = UUID.randomUUID().toString().substring(0, 8);
        MDC.put("executionId", execId);
        MDC.put("taskName", "cpu-task");
        run("cpu-task", "ts-cpu", lastCpuTime, () -> {
            log.info("[CPU-TASK] Computing on pool=ts-cpu execId={}", execId);
            long result = 0;
            for (long i = 0; i < 50_000_000L; i++) result += i;
            log.info("[CPU-TASK] computed sum={}", result);
        });
    }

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
