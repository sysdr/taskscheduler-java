package com.taskscheduler.repository;

import com.taskscheduler.model.TaskLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
public interface TaskLogRepository extends JpaRepository<TaskLog, Long> {

    // Most recent 50 executions for the dashboard table
    List<TaskLog> findTop50ByOrderByExecutedAtDesc();

    // Per-task execution counts for the summary cards
    @Query("SELECT t.taskName as name, COUNT(t) as total, " +
           "SUM(CASE WHEN t.status = 'SUCCESS' THEN 1 ELSE 0 END) as successes, " +
           "SUM(CASE WHEN t.status = 'FAILED'  THEN 1 ELSE 0 END) as failures, " +
           "AVG(t.durationMs) as avgDurationMs " +
           "FROM TaskLog t GROUP BY t.taskName")
    List<TaskSummary> findTaskSummaries();

    interface TaskSummary {
        String getName();
        Long   getTotal();
        Long   getSuccesses();
        Long   getFailures();
        Double getAvgDurationMs();
    }
}
