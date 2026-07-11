package com.taskscheduler.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Day 2 focus: pool size effect on fixedRate overlap.
 *
 * EXPERIMENT: change scheduler.pool-size in application.yml:
 *
 *   pool-size = 1  →  slowTask blocks ALL other tasks. fixedRate queues, not overlaps.
 *   pool-size = 5  →  slowTask runs concurrently with others. fixedRate CAN overlap.
 *
 * You can see this live in the dashboard: with pool-size=1 and a slow task running,
 * the heartbeat gaps become 12s (task duration) instead of 10s (configured rate).
 */
@Configuration
public class SchedulerConfig {

    @Value("${scheduler.pool-size:5}")
    private int poolSize;

    @Bean
    public ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(poolSize);
        scheduler.setThreadNamePrefix("task-scheduler-");
        scheduler.setErrorHandler(t ->
            System.err.printf("[SCHEDULER-ERROR] %s — %s%n",
                t.getClass().getSimpleName(), t.getMessage()));
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(30);
        scheduler.setRemoveOnCancelPolicy(true);  // Day 2 addition: clean up cancelled tasks
        return scheduler;
    }
}
