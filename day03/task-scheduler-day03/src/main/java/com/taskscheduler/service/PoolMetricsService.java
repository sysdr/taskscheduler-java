package com.taskscheduler.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * Exposes live thread pool health metrics for the dashboard.
 *
 * In production these same metrics are scraped by Prometheus
 * and displayed in Grafana (Lesson 42). Today we render them
 * in the Thymeleaf dashboard for immediate visibility.
 *
 * KEY METRICS TO WATCH:
 *   active / poolSize    → utilisation ratio. Above 0.8 → near exhaustion.
 *   queued               → tasks waiting. Any non-zero value = pool pressure.
 *   completedTaskCount   → total tasks successfully processed.
 *
 * ALERT THRESHOLDS (you will configure these in Lesson 46):
 *   active == poolSize for 60s → pool saturated  → scale up or reduce load
 *   queued > 10               → queue growing   → investigate blocking tasks
 */
@Service
public class PoolMetricsService {

    private final ThreadPoolTaskScheduler scheduler;
    private final ThreadPoolTaskExecutor  ioExecutor;
    private final ThreadPoolTaskExecutor  cpuExecutor;

    public PoolMetricsService(
            ThreadPoolTaskScheduler taskScheduler,
            @Qualifier("ioTaskExecutor")  ThreadPoolTaskExecutor ioTaskExecutor,
            @Qualifier("cpuTaskExecutor") ThreadPoolTaskExecutor cpuTaskExecutor) {
        this.scheduler   = taskScheduler;
        this.ioExecutor  = ioTaskExecutor;
        this.cpuExecutor = cpuTaskExecutor;
    }

    public record PoolStats(
        String  name,
        int     poolSize,
        int     activeCount,
        long    queuedCount,
        long    completedCount,
        double  utilisationPct,
        String  status          // HEALTHY / UNDER PRESSURE / SATURATED
    ) {}

    public Map<String, PoolStats> allPoolStats() {
        Map<String, PoolStats> stats = new LinkedHashMap<>();
        stats.put("ts-sched",  fromScheduler());
        stats.put("ts-io",     fromExecutor("ts-io",  ioExecutor));
        stats.put("ts-cpu",    fromExecutor("ts-cpu", cpuExecutor));
        return stats;
    }

    private PoolStats fromScheduler() {
        var executor = (ThreadPoolExecutor) scheduler.getScheduledExecutor();
        int    pool    = executor.getPoolSize();
        int    active  = executor.getActiveCount();
        long   queued  = executor.getQueue().size();
        long   done    = executor.getCompletedTaskCount();
        double util    = pool == 0 ? 0 : (active * 100.0 / pool);
        return new PoolStats("ts-sched", pool, active, queued, done,
            Math.round(util * 10) / 10.0, healthStatus(util, queued));
    }

    private PoolStats fromExecutor(String name, ThreadPoolTaskExecutor exec) {
        var underlying = exec.getThreadPoolExecutor();
        int    pool    = underlying.getPoolSize();
        int    active  = underlying.getActiveCount();
        long   queued  = underlying.getQueue().size();
        long   done    = underlying.getCompletedTaskCount();
        double util    = pool == 0 ? 0 : (active * 100.0 / pool);
        return new PoolStats(name, pool, active, queued, done,
            Math.round(util * 10) / 10.0, healthStatus(util, queued));
    }

    private String healthStatus(double util, long queued) {
        if (queued > 10 || util >= 90) return "SATURATED";
        if (queued > 0  || util >= 70) return "UNDER PRESSURE";
        return "HEALTHY";
    }

    /** Pool sizing formula exposed as API — educational endpoint */
    public Map<String, Object> sizingFormula(double tasksPerSecond,
                                              double avgDurationSeconds,
                                              double blockingRatio) {
        double theoreticalPool = tasksPerSecond * avgDurationSeconds * (1 + blockingRatio);
        double recommended     = theoreticalPool * 1.25;  // 25% headroom
        return Map.of(
            "formula",           "tasks/s × avg_duration_s × (1 + blocking_ratio)",
            "tasksPerSecond",    tasksPerSecond,
            "avgDurationSeconds", avgDurationSeconds,
            "blockingRatio",     blockingRatio,
            "blockingRatioNote", "0=pure CPU, 4=80% IO wait, 9=90% IO wait",
            "theoreticalMinimum", Math.ceil(theoreticalPool),
            "recommendedWithHeadroom", Math.ceil(recommended),
            "headroomNote",       "25% above theoretical — absorbs short bursts"
        );
    }
}
