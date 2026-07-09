package com.taskscheduler;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Day 1 — Task Scheduler: Intro & Spring Boot Scaffold
 *
 * @EnableScheduling activates Spring's scheduling infrastructure.
 * It registers a ThreadPoolTaskScheduler bean and scans every
 * @Scheduled-annotated method at startup.
 *
 * What you'll build today:
 *  • Three @Scheduled tasks (fixedRate / fixedDelay / cron)
 *  • H2-backed TaskLog that records every execution
 *  • Live Thymeleaf dashboard that auto-refreshes every 5 seconds
 *  • /actuator/health and /actuator/metrics endpoints
 */
@SpringBootApplication
@EnableScheduling
public class Day01Application {
    public static void main(String[] args) {
        SpringApplication.run(Day01Application.class, args);
    }
}
