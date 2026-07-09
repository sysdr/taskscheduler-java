package com.taskscheduler.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Records every task execution — success or failure.
 * This is the simplest possible persistence layer.
 * By Day 7 this becomes a full TaskDefinition + TaskExecution model.
 */
@Entity
@Table(name = "task_log")
@Getter @Setter @NoArgsConstructor
public class TaskLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String taskName;

    @Column(nullable = false)
    private String threadName;

    @Column(nullable = false)
    private Instant executedAt;

    @Column(nullable = false)
    private long durationMs;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    private String errorMessage;

    public enum Status { SUCCESS, FAILED }

    public TaskLog(String taskName, String threadName,
                   Instant executedAt, long durationMs,
                   Status status, String errorMessage) {
        this.taskName    = taskName;
        this.threadName  = threadName;
        this.executedAt  = executedAt;
        this.durationMs  = durationMs;
        this.status      = status;
        this.errorMessage = errorMessage;
    }
}
