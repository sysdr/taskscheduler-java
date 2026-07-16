package com.taskscheduler.repository;

import com.taskscheduler.model.TaskLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface TaskLogRepository extends JpaRepository<TaskLog, Long> {
    List<TaskLog> findTop60ByOrderByExecutedAtDesc();
    Optional<TaskLog> findFirstByTaskNameOrderByExecutedAtDesc(String taskName);

    @Query("""
        SELECT t.taskName AS name, t.poolName AS poolName,
               COUNT(t) AS total,
               SUM(CASE WHEN t.status='SUCCESS' THEN 1 ELSE 0 END) AS successes,
               AVG(t.durationMs) AS avgDurationMs,
               MAX(t.durationMs) AS maxDurationMs,
               AVG(t.gapFromPreviousMs) AS avgGapMs
        FROM TaskLog t GROUP BY t.taskName, t.poolName ORDER BY t.taskName
    """)
    List<TaskSummary> findTaskSummaries();

    interface TaskSummary {
        String getName(); String getPoolName(); Long getTotal();
        Long getSuccesses(); Double getAvgDurationMs();
        Long getMaxDurationMs(); Double getAvgGapMs();
    }
}
