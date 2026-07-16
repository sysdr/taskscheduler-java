package com.taskscheduler.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;

@Entity
@Table(name = "task_log")
@Getter @Setter @NoArgsConstructor
public class TaskLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private String  taskName;
    @Column(nullable = false) private String  poolName;      // which pool ran this
    @Column(nullable = false) private String  threadName;
    @Column(nullable = false) private Instant executedAt;
    @Column(nullable = false) private long    durationMs;
    @Column(nullable = false) private long    gapFromPreviousMs;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false) private Status  status;
    private String errorMessage;
    public enum Status { SUCCESS, FAILED }

    public TaskLog(String taskName, String poolName, String threadName,
                   Instant executedAt, long durationMs, long gapMs,
                   Status status, String errorMessage) {
        this.taskName = taskName; this.poolName = poolName;
        this.threadName = threadName; this.executedAt = executedAt;
        this.durationMs = durationMs; this.gapFromPreviousMs = gapMs;
        this.status = status; this.errorMessage = errorMessage;
    }
}
