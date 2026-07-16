package com.taskscheduler.controller;

import com.taskscheduler.repository.TaskLogRepository;
import com.taskscheduler.service.PoolMetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class DashboardController {

    private final TaskLogRepository  repo;
    private final PoolMetricsService poolMetrics;

    @GetMapping("/")
    public String dashboard(Model model) {
        model.addAttribute("logs",      repo.findTop60ByOrderByExecutedAtDesc());
        model.addAttribute("summaries", repo.findTaskSummaries());
        model.addAttribute("pools",     poolMetrics.allPoolStats());
        return "dashboard";
    }

    @GetMapping("/api/tasks/live")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> live() {
        return ResponseEntity.ok(Map.of(
            "logs",      repo.findTop60ByOrderByExecutedAtDesc(),
            "summaries", repo.findTaskSummaries(),
            "pools",     poolMetrics.allPoolStats(),
            "totalRuns", repo.count()
        ));
    }

    @GetMapping("/api/pool/sizing")
    @ResponseBody
    public ResponseEntity<?> sizing(
            @RequestParam(defaultValue = "1.0")  double tasksPerSecond,
            @RequestParam(defaultValue = "2.0")  double avgDurationSeconds,
            @RequestParam(defaultValue = "4.0")  double blockingRatio) {
        return ResponseEntity.ok(
            poolMetrics.sizingFormula(tasksPerSecond, avgDurationSeconds, blockingRatio));
    }

    @GetMapping("/api/pool/health")
    @ResponseBody
    public ResponseEntity<?> poolHealth() {
        return ResponseEntity.ok(poolMetrics.allPoolStats());
    }

    @GetMapping("/api/health")
    @ResponseBody
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of(
            "status", "UP", "service", "task-scheduler-day03", "version", "1.0.0"));
    }
}
