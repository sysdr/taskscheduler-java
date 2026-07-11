package com.taskscheduler.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "task_log", indexes = {
    @Index(name = "idx_task_name", columnList = "taskName"),
    @Index(name = "idx_executed_at", columnList = "executedAt")
})
@Getter @Setter @NoArgsConstructor
public class TaskLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false) private String  taskName;
    @Column(nullable = false) private String  triggerType;   // FIXED_RATE | FIXED_DELAY | CRON
    @Column(nullable = false) private String  threadName;
    @Column(nullable = false) private Instant executedAt;
    @Column(nullable = false) private long    durationMs;
    @Column(nullable = false) private long    gapFromPreviousMs; // ms since last run of THIS task
    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private Status  status;
    private String errorMessage;

    public enum Status { SUCCESS, FAILED }

    public TaskLog(String taskName, String triggerType, String threadName,
                   Instant executedAt, long durationMs, long gapFromPreviousMs,
                   Status status, String errorMessage) {
        this.taskName           = taskName;
        this.triggerType        = triggerType;
        this.threadName         = threadName;
        this.executedAt         = executedAt;
        this.durationMs         = durationMs;
        this.gapFromPreviousMs  = gapFromPreviousMs;
        this.status             = status;
        this.errorMessage       = errorMessage;
    }
}
