package com.taskscheduler;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Day 2 — @Scheduled Deep Dive
 *
 * What you'll learn today:
 *  • fixedRate: when it overlaps vs queues (pool size is the difference)
 *  • fixedDelay: guaranteed gap after completion — never overlaps itself
 *  • cron: Spring's 6-part format vs Unix 5-part, special characters L/W/#
 *  • How to make intervals config-driven (no redeploy to change a schedule)
 *  • How to conditionally enable/disable tasks via properties
 *  • The overlap proof: watch two tasks collide in the H2 console
 */
@SpringBootApplication
@EnableScheduling
public class Day02Application {
    public static void main(String[] args) {
        SpringApplication.run(Day02Application.class, args);
    }
}
