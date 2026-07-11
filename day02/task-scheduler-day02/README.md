# Task Scheduler — Day 02: @Scheduled Deep Dive

**Course:** Hands-on System Design with Java Spring Boot: Task Scheduler  
**Module:** 1 — Foundations | **Lesson:** 2 of 10  
**Prerequisites:** Java 17+, Maven 3.8+, Docker (optional)

---

## What you built today

| Component | What it demonstrates |
|---|---|
| `pollingTask` | `fixedRate` normal case — config-driven interval |
| `slowRateTask` | `fixedRate` overlap proof — 8s task, 5s rate |
| `maintenanceTask` | `fixedDelay` normal case — guaranteed 12s gap |
| `slowDelayTask` | `fixedDelay` drift proof — effective 13s frequency |
| `minuteReportTask` | `cron` every minute — Spring 6-field format |
| `businessHoursTask` | `cron` complex — config-driven, UTC zone, special chars |
| `CronExpressionService` | Validates & describes cron in English, next 5 times |
| `gapFromPreviousMs` | New TaskLog column — proves drift & overlap live |

---

## Run without Docker

```bash
# Run tests
mvn clean test

# Build
mvn clean package -DskipTests

# Start (H2 in-memory, zero config)
java -jar target/task-scheduler-day02-1.0.0.jar
```

## Run with Docker

```bash
docker compose up --build -d
docker compose logs -f app
docker compose down
```

---

## Verify — 6 experiments

```bash
# 1. Health check
curl http://localhost:8080/api/health

# 2. All tasks registered (should show fixedRate + fixedDelay + cron sections)
curl http://localhost:8080/actuator/scheduledtasks | python3 -m json.tool

# 3. Validate Spring 6-field cron
curl -s -X POST http://localhost:8080/api/cron/validate \
  -H "Content-Type: application/json" \
  -d '{"expression":"0 0 9 * * MON-FRI"}' | python3 -m json.tool
# Expected: valid=true, SPRING (6-field), English description, 5 next times

# 4. Detect Unix 5-field format
curl -s -X POST http://localhost:8080/api/cron/validate \
  -H "Content-Type: application/json" \
  -d '{"expression":"*/5 * * * *"}' | python3 -m json.tool
# Expected: valid=true, UNIX (5-field) detected

# 5. Live dashboard: http://localhost:8080
#    → Watch "Avg Gap ms" column — slow-delay-task should show ~13000ms
#    → slow-rate-task should show ~5000ms (pool=5) or ~8000ms (pool=1)

# 6. H2 Overlap proof (after 60s): http://localhost:8080/h2-console
#    JDBC URL: jdbc:h2:mem:taskscheduler | sa | (blank)
SELECT task_name, thread_name,
       FORMATDATETIME(executed_at, 'HH:mm:ss') as fired_at,
       duration_ms, gap_from_previous_ms
FROM task_log
WHERE task_name IN ('slow-rate-task', 'slow-delay-task')
ORDER BY executed_at DESC LIMIT 20;
```

---

## Pool-size experiment

Edit `application.yml`:
```yaml
scheduler:
  pool-size: 1    # change from 5 to 1
```
Restart. Watch `slow-rate-task` gaps climb from ~5000ms to ~8000ms in the dashboard.
This is the thread pool exhaustion pattern — invisible in single-task systems, catastrophic at scale.

## Disable the slow tasks

```yaml
scheduler:
  slow-rate:
    enabled: false   # disables slowRateTask entirely
```

---

## Key endpoints

| Endpoint | Description |
|---|---|
| `GET /` | Live dashboard — gap vs duration chart, cron validator |
| `GET /api/tasks/live` | JSON: logs + summaries + total |
| `POST /api/cron/validate` | Validate any cron expression |
| `GET /api/cron/cheatsheet` | 9 common Spring cron expressions |
| `GET /api/health` | Service health |
| `GET /actuator/scheduledtasks` | All registered @Scheduled tasks |
| `GET /h2-console` | In-memory DB browser |

---

## What changes in Day 3

Day 3 covers `ThreadPoolTaskScheduler` in depth:
- The exact pool-sizing formula for IO-bound vs CPU-bound tasks
- How thread naming becomes critical in async-profiler flame graphs
- The 4-step graceful shutdown sequence and why SIGKILL mid-task corrupts data
