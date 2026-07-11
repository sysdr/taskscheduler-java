package com.taskscheduler.repository;

import com.taskscheduler.model.TaskLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TaskLogRepository extends JpaRepository<TaskLog, Long> {

    List<TaskLog> findTop60ByOrderByExecutedAtDesc();

    // Latest log for a specific task — used to calculate gap
    Optional<TaskLog> findFirstByTaskNameOrderByExecutedAtDesc(String taskName);

    // Per-task statistics for dashboard summary cards
    @Query("""
        SELECT t.taskName  AS name,
               t.triggerType AS triggerType,
               COUNT(t)    AS total,
               SUM(CASE WHEN t.status='SUCCESS' THEN 1 ELSE 0 END) AS successes,
               SUM(CASE WHEN t.status='FAILED'  THEN 1 ELSE 0 END) AS failures,
               AVG(t.durationMs)        AS avgDurationMs,
               MAX(t.durationMs)        AS maxDurationMs,
               AVG(t.gapFromPreviousMs) AS avgGapMs
        FROM TaskLog t
        GROUP BY t.taskName, t.triggerType
        ORDER BY t.taskName
        """)
    List<TaskSummary> findTaskSummaries();

    interface TaskSummary {
        String getName();
        String getTriggerType();
        Long   getTotal();
        Long   getSuccesses();
        Long   getFailures();
        Double getAvgDurationMs();
        Long   getMaxDurationMs();
        Double getAvgGapMs();
    }
}
