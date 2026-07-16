package com.taskscheduler;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Day 3 — ThreadPoolTaskScheduler Deep Dive
 *
 * What you'll learn today:
 *  • Why pool-size=1 (the default) silently breaks multi-task schedulers
 *  • The blocking-ratio formula for sizing pools correctly
 *  • Three separate thread pools — scheduler / io-executor / cpu-executor
 *  • TaskDecorator: propagate MDC correlation IDs into every task thread
 *  • The 4-step graceful shutdown sequence — what happens at each step
 *  • Pool health metrics: active, queued, pool-size — live in the dashboard
 *  • How to read a thread dump and identify a stuck scheduler thread
 */
@SpringBootApplication
@EnableScheduling
@EnableAsync
public class Day03Application {
    public static void main(String[] args) {
        SpringApplication.run(Day03Application.class, args);
    }
}
