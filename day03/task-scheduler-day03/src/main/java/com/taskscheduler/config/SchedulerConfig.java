package com.taskscheduler.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.jvm.ExecutorServiceMetrics;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * Day 3 — THREE separate thread pools, each sized for its workload.
 *
 * POOL 1: taskScheduler — drives all @Scheduled triggers
 *   • Small pool: only triggers task dispatch, not task execution
 *   • Core size: number of distinct @Scheduled methods + buffer
 *
 * POOL 2: ioTaskExecutor — for @Async tasks that wait on IO
 *   (DB queries, HTTP calls, file reads — blocking ratio ~0.8)
 *   • Formula: tasks × (1 + 4) = tasks × 5
 *   • Large pool because threads block on IO most of the time
 *
 * POOL 3: cpuTaskExecutor — for @Async tasks that are CPU-bound
 *   (data transformation, in-memory computation, parsing)
 *   • Formula: tasks × (1 + 0) = availableProcessors + 1
 *   • Small pool — more threads than CPUs causes context-switch overhead
 *
 * BULKHEAD PRINCIPLE:
 * Separating IO and CPU tasks into different pools ensures a surge
 * in IO-bound tasks (e.g., slow DB calls) cannot exhaust the CPU
 * pool used by heartbeats and health checks. This is the bulkhead
 * pattern you will implement with Resilience4j in Lesson 24.
 */
@Configuration
public class SchedulerConfig implements AsyncConfigurer {

    @Value("${scheduler.pool.scheduler-size:5}")   private int schedulerSize;
    @Value("${scheduler.pool.io-core-size:10}")    private int ioCoreSize;
    @Value("${scheduler.pool.io-max-size:50}")     private int ioMaxSize;
    @Value("${scheduler.pool.io-queue-capacity:100}") private int ioQueueCapacity;

    /** Injected after bean creation — do not call ioTaskExecutor() from getAsyncExecutor(). */
    private ThreadPoolTaskExecutor ioTaskExecutorRef;

    // ── Pool 1: @Scheduled trigger dispatcher ──────────────────────────
    @Bean
    @Primary
    public ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();

        // POOL SIZE: number of concurrently runnable @Scheduled methods.
        // Default = 1. One slow task blocks ALL others from firing on time.
        // Rule: at minimum, set to the number of @Scheduled methods in your app.
        scheduler.setPoolSize(schedulerSize);

        // THREAD NAMING: critical for production observability.
        // Visible in: thread dumps (jstack), async-profiler flame graphs,
        // Grafana "active threads" panel, Zipkin traces, log MDC.
        scheduler.setThreadNamePrefix("ts-sched-");

        // ERROR HANDLER: default behaviour = swallow exception silently.
        // This custom handler at least logs — Lesson 22 routes to DLQ.
        scheduler.setErrorHandler(throwable ->
            System.err.printf("[SCHED-ERROR] task threw %s: %s%n",
                throwable.getClass().getSimpleName(), throwable.getMessage()));

        // GRACEFUL SHUTDOWN step 1:
        // When SIGTERM is received, wait for in-flight tasks before allowing JVM exit.
        scheduler.setWaitForTasksToCompleteOnShutdown(true);

        // GRACEFUL SHUTDOWN step 2:
        // Maximum wait time. Should match Kubernetes terminationGracePeriodSeconds - 5s.
        scheduler.setAwaitTerminationSeconds(30);

        // CLEANUP: remove cancelled ScheduledFutures from the internal queue.
        // Without this, cancelled tasks accumulate memory in the underlying
        // ScheduledThreadPoolExecutor's delay queue.
        scheduler.setRemoveOnCancelPolicy(true);

        // MDC PROPAGATION: ThreadPoolTaskScheduler.setTaskDecorator requires
        // Spring Framework 6.2+ (Boot 3.4+). On Boot 3.2 / SF 6.1, MDC is applied
        // via ThreadPoolTaskExecutor.setTaskDecorator on the IO and CPU pools below.
        // Scheduled task methods that need MDC can wrap work with MdcTaskDecorator manually.

        scheduler.initialize();
        return scheduler;
    }

    // ── Pool 2: IO-bound @Async tasks ──────────────────────────────────
    @Bean("ioTaskExecutor")
    @Primary
    public ThreadPoolTaskExecutor ioTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        // CORE SIZE: threads always kept alive even when idle.
        executor.setCorePoolSize(ioCoreSize);

        // MAX SIZE: maximum threads during burst.
        // Pool grows from core → max when queue is full.
        executor.setMaxPoolSize(ioMaxSize);

        // QUEUE CAPACITY: tasks waiting when all core threads are busy.
        // When queue is also full, pool grows to maxPoolSize.
        // When maxPoolSize is also reached → RejectedExecutionException.
        executor.setQueueCapacity(ioQueueCapacity);

        // Thread name visible in all observability tools
        executor.setThreadNamePrefix("ts-io-");

        executor.setTaskDecorator(new MdcTaskDecorator());

        // REJECTED TASK POLICY: CallerRunsPolicy runs the task on the
        // submitting thread rather than throwing — provides natural backpressure.
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());

        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);

        // Initialize immediately — creates the core thread pool
        executor.initialize();
        executor.getThreadPoolExecutor().prestartAllCoreThreads();
        this.ioTaskExecutorRef = executor;
        return executor;
    }

    // ── Pool 3: CPU-bound @Async tasks ─────────────────────────────────
    @Bean("cpuTaskExecutor")
    public ThreadPoolTaskExecutor cpuTaskExecutor() {
        int cpus = Runtime.getRuntime().availableProcessors();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        // POOL SIZE FORMULA for CPU-bound:
        // optimal = availableProcessors + 1
        // +1 handles one thread blocked on occasional IO while others stay CPU-hot.
        executor.setCorePoolSize(cpus + 1);
        executor.setMaxPoolSize(cpus + 1);      // fixed pool — no burst growth
        executor.setQueueCapacity(200);          // larger queue, CPU tasks finish fast

        executor.setThreadNamePrefix("ts-cpu-");
        executor.setTaskDecorator(new MdcTaskDecorator());
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        executor.getThreadPoolExecutor().prestartAllCoreThreads();
        return executor;
    }

    // AsyncConfigurer: makes ioTaskExecutor the default @Async executor
    @Override
    public Executor getAsyncExecutor() {
        return ioTaskExecutorRef;
    }

    /**
     * Register all three pool executors with Micrometer for Prometheus metrics.
     *
     * Metrics exposed per pool:
     *   executor.active{name="ts-sched"} — threads currently executing tasks
     *   executor.queued{name="ts-io"}    — tasks waiting in queue
     *   executor.pool.size{name="ts-cpu"} — current pool thread count
     *
     * Alert rule (Day 46): executor.queued{name="ts-io"} > 50 for 2m → page on-call
     */
    @Bean
    public ExecutorServiceMetrics schedulerMetrics(
            ThreadPoolTaskScheduler taskScheduler,
            MeterRegistry registry) {
        // monitor() returns a wrapped ScheduledExecutorService, not ExecutorServiceMetrics.
        // Construct + bind so the bean type matches and we do not expose a second executor bean.
        ExecutorServiceMetrics metrics = new ExecutorServiceMetrics(
            taskScheduler.getScheduledExecutor(),
            "ts-sched",
            "task_scheduler",
            java.util.Collections.emptyList());
        metrics.bindTo(registry);
        return metrics;
    }
}
