package com.taskscheduler.controller;

import com.taskscheduler.repository.TaskLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

/**
 * Serves the live dashboard UI (Thymeleaf) and a JSON API for auto-refresh.
 */
@Controller
@RequiredArgsConstructor
public class DashboardController {

    private final TaskLogRepository taskLogRepository;

    /** Renders the dashboard HTML page on first load */
    @GetMapping("/")
    public String dashboard(Model model) {
        model.addAttribute("logs",      taskLogRepository.findTop50ByOrderByExecutedAtDesc());
        model.addAttribute("summaries", taskLogRepository.findTaskSummaries());
        return "dashboard";
    }

    /**
     * JSON endpoint polled by the dashboard every 5 seconds for live updates.
     * Returning both logs and summaries in one call avoids two round-trips.
     */
    @GetMapping("/api/tasks/live")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> liveFeed() {
        return ResponseEntity.ok(Map.of(
            "logs",      taskLogRepository.findTop50ByOrderByExecutedAtDesc(),
            "summaries", taskLogRepository.findTaskSummaries(),
            "totalRuns", taskLogRepository.count()
        ));
    }

    /** Quick health smoke-test for curl verification */
    @GetMapping("/api/health")
    @ResponseBody
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of(
            "status",  "UP",
            "service", "task-scheduler-day01",
            "version", "1.0.0"
        ));
    }
}
