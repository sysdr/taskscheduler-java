package com.taskscheduler.config;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

import java.util.Map;

/**
 * TaskDecorator: copies the MDC context from the submitting thread
 * into the task thread before execution, and restores it after.
 *
 * WHY THIS MATTERS:
 * Without this decorator, log lines from inside @Scheduled tasks have
 * no correlation ID — you cannot link them to the request that triggered them,
 * or to each other across async boundaries.
 *
 * HOW IT WORKS:
 * The submitting thread (e.g., a REST controller) sets MDC values.
 * When the task is submitted to the pool, the pool thread has a CLEAN MDC —
 * different thread, different context. TaskDecorator bridges this gap.
 *
 *   Submitting thread MDC: { requestId="abc123", userId="42" }
 *   Pool thread MDC (without decorator): {}   ← empty!
 *   Pool thread MDC (with decorator):    { requestId="abc123", userId="42" } ✓
 *
 * You will use this in Lesson 44 (Structured Logging) to ensure every log
 * line from every task carries a traceId and taskName automatically.
 */
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        // Capture the MDC snapshot from the SUBMITTING thread
        Map<String, String> contextMap = MDC.getCopyOfContextMap();

        return () -> {
            try {
                // Restore MDC on the POOL thread before the task runs
                if (contextMap != null) {
                    MDC.setContextMap(contextMap);
                }
                runnable.run();
            } finally {
                // ALWAYS clear MDC after task — threads are reused from the pool
                // Leaving stale MDC causes previous task's context to bleed into next task
                MDC.clear();
            }
        };
    }
}
