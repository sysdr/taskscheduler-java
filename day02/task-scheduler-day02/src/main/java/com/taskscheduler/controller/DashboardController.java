package com.taskscheduler.controller;

import com.taskscheduler.repository.TaskLogRepository;
import com.taskscheduler.scheduler.CronExpressionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Controller
@RequiredArgsConstructor
public class DashboardController {

    private final TaskLogRepository     repo;
    private final CronExpressionService cronService;

    @GetMapping("/")
    public String dashboard(Model model) {
        model.addAttribute("logs",       repo.findTop60ByOrderByExecutedAtDesc());
        model.addAttribute("summaries",  repo.findTaskSummaries());
        model.addAttribute("cheatSheet", cronService.cronCheatSheet());
        return "dashboard";
    }

    /** Live JSON for 5-second auto-refresh */
    @GetMapping("/api/tasks/live")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> live() {
        return ResponseEntity.ok(Map.of(
            "logs",      repo.findTop60ByOrderByExecutedAtDesc(),
            "summaries", repo.findTaskSummaries(),
            "totalRuns", repo.count()
        ));
    }

    /** Cron validator endpoint — powers the dashboard validator widget */
    @PostMapping("/api/cron/validate")
    @ResponseBody
    public ResponseEntity<CronExpressionService.ValidationResult> validateCron(
            @RequestBody Map<String, String> body) {
        String expr = body.getOrDefault("expression", "");
        if (expr.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(cronService.validate(expr));
    }

    /** Cron cheat sheet for the sidebar */
    @GetMapping("/api/cron/cheatsheet")
    @ResponseBody
    public ResponseEntity<?> cheatSheet() {
        return ResponseEntity.ok(cronService.cronCheatSheet());
    }

    /** Health smoke test */
    @GetMapping("/api/health")
    @ResponseBody
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of(
            "status", "UP", "service", "task-scheduler-day02", "version", "1.0.0"));
    }
}
