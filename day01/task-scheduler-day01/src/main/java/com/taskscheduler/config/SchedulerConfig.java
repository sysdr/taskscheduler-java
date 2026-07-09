package com.taskscheduler.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Production-grade scheduler configuration.
 *
 * Why override the default?
 *  • Default pool size = 1 → tasks queue up and block each other
 *  • No thread naming → impossible to debug from thread dumps
 *  • No error handler → silent failures in production
 *
 * This config gives every task its own thread name prefix so you can
 * immediately identify which task is stuck in a thread dump or profiler.
 */
@Configuration
public class SchedulerConfig {

    @Bean
    public ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();

        // Pool size: number of tasks that can run concurrently.
        // Day 1 has 3 tasks — set to 5 to leave headroom.
        scheduler.setPoolSize(5);

        // Thread naming: visible in thread dumps, Grafana, async-profiler.
        scheduler.setThreadNamePrefix("task-scheduler-");

        // Don't swallow exceptions — log them explicitly.
        scheduler.setErrorHandler(t ->
            System.err.printf("[SCHEDULER ERROR] %s: %s%n",
                t.getClass().getSimpleName(), t.getMessage()));

        // Graceful shutdown: wait for running tasks to finish (up to 30 sec).
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(30);

        return scheduler;
    }
}
