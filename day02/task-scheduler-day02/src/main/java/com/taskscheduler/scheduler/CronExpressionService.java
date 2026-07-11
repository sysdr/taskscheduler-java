package com.taskscheduler.scheduler;

import com.cronutils.descriptor.CronDescriptor;
import com.cronutils.model.Cron;
import com.cronutils.model.CronType;
import com.cronutils.model.definition.CronDefinitionBuilder;
import com.cronutils.model.time.ExecutionTime;
import com.cronutils.parser.CronParser;
import org.springframework.stereotype.Service;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Validates cron expressions and describes them in plain English.
 *
 * Day 2 insight: validate cron at task-creation time, not at first execution.
 * A typo in a cron expression silently fires 0 times — no error, no warning.
 * This service powers the /api/cron/validate endpoint exposed via the dashboard.
 */
@Service
public class CronExpressionService {

    private final CronParser     springParser;
    private final CronParser     unixParser;
    private final CronDescriptor descriptor;

    public CronExpressionService() {
        this.springParser = new CronParser(
            CronDefinitionBuilder.instanceDefinitionFor(CronType.SPRING));
        this.unixParser   = new CronParser(
            CronDefinitionBuilder.instanceDefinitionFor(CronType.UNIX));
        this.descriptor   = CronDescriptor.instance(Locale.ENGLISH);
    }

    public record ValidationResult(
        boolean valid,
        String  description,
        String  errorMessage,
        List<String> nextExecutions,
        String  formatDetected   // "SPRING (6-field)" or "UNIX (5-field)"
    ) {}

    public ValidationResult validate(String expression) {
        // Try Spring format first (6 fields), then Unix (5 fields)
        for (var entry : Map.of("SPRING (6-field)", springParser,
                                "UNIX (5-field)",   unixParser).entrySet()) {
            try {
                Cron cron = entry.getValue().parse(expression);
                cron.validate();

                String description = descriptor.describe(cron);
                List<String> next  = nextExecutions(cron, 5);

                return new ValidationResult(
                    true, description, null, next, entry.getKey());

            } catch (IllegalArgumentException ignored) {
                // try next format
            }
        }
        return new ValidationResult(
            false, null,
            "Invalid cron expression. Spring format: second minute hour day month weekday (6 fields). " +
            "Unix format: minute hour day month weekday (5 fields).",
            List.of(), "UNKNOWN");
    }

    private List<String> nextExecutions(Cron cron, int count) {
        ExecutionTime et    = ExecutionTime.forCron(cron);
        ZonedDateTime now   = ZonedDateTime.now();
        DateTimeFormatter f = DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss yyyy z");
        List<String> result = new ArrayList<>();
        ZonedDateTime next  = now;
        for (int i = 0; i < count; i++) {
            next = et.nextExecution(next).orElse(null);
            if (next == null) break;
            result.add(next.format(f));
        }
        return result;
    }

    /**
     * Common Spring cron cheat-sheet returned to the dashboard.
     */
    public List<Map<String, String>> cronCheatSheet() {
        return List.of(
            Map.of("expression","0 * * * * *",
                   "description","Every minute at second :00",
                   "unix_equiv","* * * * *"),
            Map.of("expression","0 */5 * * * *",
                   "description","Every 5 minutes",
                   "unix_equiv","*/5 * * * *"),
            Map.of("expression","0 0 * * * *",
                   "description","Every hour at :00:00",
                   "unix_equiv","0 * * * *"),
            Map.of("expression","0 0 9 * * MON-FRI",
                   "description","9:00 AM Monday–Friday",
                   "unix_equiv","0 9 * * 1-5"),
            Map.of("expression","0 0 0 * * *",
                   "description","Midnight every day",
                   "unix_equiv","0 0 * * *"),
            Map.of("expression","0 0 0 1 * *",
                   "description","First day of every month at midnight",
                   "unix_equiv","0 0 1 * *"),
            Map.of("expression","0 0 0 L * *",
                   "description","Last day of every month (Spring only — L not in Unix cron)",
                   "unix_equiv","N/A"),
            Map.of("expression","0 0 9 ? * #1",
                   "description","First Monday of every month at 9 AM (# = nth weekday)",
                   "unix_equiv","N/A — Spring-only"),
            Map.of("expression","0 0 12 15W * *",
                   "description","Nearest weekday to the 15th of each month at noon (W = weekday)",
                   "unix_equiv","N/A — Spring-only")
        );
    }
}
