# Task Scheduler — Day 01: Intro & Spring Boot Scaffold

**Course:** Hands-on System Design with Java Spring Boot: Task Scheduler  
**Module:** 1 — Foundations  
**Prerequisites:** See [requirements.txt](requirements.txt) — Java 17+ JDK, Maven 3.8+, Docker (optional)

---

## What you built today

| Component | What it does |
|---|---|
| `@EnableScheduling` | Activates Spring's scheduling infrastructure |
| `ThreadPoolTaskScheduler` | Custom 5-thread pool with named threads |
| `HelloScheduler` | 3 tasks: fixedRate · fixedDelay · cron |
| `TaskLog` (H2) | Persists every execution with duration + status |
| `DashboardController` | REST API + Thymeleaf live dashboard |
| `/actuator/*` | Health, metrics, scheduledtasks endpoints |

---

## Prerequisites

Ensure you have a **full JDK** (not JRE-only). Verify with:

```bash
java -version    # should be 17+
javac -version   # must work — confirms JDK is installed
mvn -version
```

If `mvn clean test` fails with `release version 17 not supported`, point Maven at a JDK:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
```

---

## Run without Docker

```bash
# 1. Run tests
mvn clean test

# 2. Build
mvn clean package -DskipTests

# 3. Start (H2 in-memory — zero config needed)
java -jar target/task-scheduler-day01-1.0.0.jar
```

Or start directly with Maven:

```bash
mvn spring-boot:run
```

---

## Run with Docker

```bash
# Build and start
docker compose up --build -d

# Watch logs
docker compose logs -f app

# Stop
docker compose down
```

---

## Stop & cleanup

Use the included cleanup script to stop all services and remove build artifacts:

```bash
chmod +x cleanup.sh   # first time only
./cleanup.sh
```

This script will:

- Stop Docker Compose services for this project
- Stop and remove the `task-scheduler-day01` container
- Kill any running local Java process for this app
- Remove the `target/` build directory
- Prune unused Docker containers, images, volumes, and networks

---

## Verify — 5 checks

```bash
# 1. Health
curl http://localhost:8080/api/health
# Expected: {"status":"UP","service":"task-scheduler-day01","version":"1.0.0"}

# 2. Live task feed (wait 15 seconds for tasks to fire)
curl http://localhost:8080/api/tasks/live | python3 -m json.tool

# 3. Actuator health (detailed)
curl http://localhost:8080/actuator/health

# 4. Scheduled tasks list
curl http://localhost:8080/actuator/scheduledtasks

# 5. UI Dashboard
open http://localhost:8080
# You should see the live dashboard auto-refresh every 5 seconds
# with execution counts climbing for all 3 tasks

# 6. H2 Console (dev only)
open http://localhost:8080/h2-console
# JDBC URL: jdbc:h2:mem:taskscheduler
# Username: sa  |  Password: (blank)
# Run: SELECT * FROM TASK_LOG ORDER BY EXECUTED_AT DESC LIMIT 20;
```

---

## Success criteria

After 2 minutes of running, you should see:

- `heartbeat-task`: ~12 executions (fires every 10 s)
- `cleanup-task`:   ~4 executions  (fires every 15 s after end)
- `report-task`:    ~2 executions  (fires at :00 of each minute)
- All executions: `status = SUCCESS`
- All thread names: `task-scheduler-1`, `task-scheduler-2`, etc.
- Dashboard: three coloured bars in the chart, table filling with rows

---

## Key endpoints

| Endpoint | Description |
|---|---|
| `GET /` | Live dashboard UI |
| `GET /api/tasks/live` | JSON: logs + summaries + total count |
| `GET /api/health` | Service health check |
| `GET /actuator/health` | Spring actuator health (detailed) |
| `GET /actuator/scheduledtasks` | All registered @Scheduled tasks |
| `GET /actuator/metrics` | JVM + custom metrics |
| `GET /h2-console` | In-memory DB browser (dev only) |

---

## Project files

| File | Purpose |
|---|---|
| `requirements.txt` | System/tool prerequisites |
| `cleanup.sh` | Stop services and clean Docker + build artifacts |
| `.gitignore` | Excludes `target/`, IDE files, secrets |
| `docker-compose.yml` | Container orchestration |
| `Dockerfile` | Multi-stage container build |

---

## What changes in Day 2

Day 2 dives deep into `fixedRate` vs `fixedDelay` vs `cron` — covering
the edge cases that catch engineers in production:
- What happens when `fixedRate` overlaps itself
- Why `fixedDelay` can drift under load
- The 6-part Spring cron format vs Unix cron (they differ)
