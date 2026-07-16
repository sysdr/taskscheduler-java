# Task Scheduler — Day 03: ThreadPoolTaskScheduler Deep Dive

**Module:** 1 — Foundations | **Lesson:** 3 of 10
**Prerequisites:** Day 1 & 2 complete. Java 17+, Maven 3.8+.

---

## What you built today

| Component | What it proves |
|---|---|
| Pool 1: `ts-sched-` (size=5) | Drives @Scheduled triggers — small, fast |
| Pool 2: `ts-io-` (core=10, max=50) | IO-bound @Async tasks — large pool |
| Pool 3: `ts-cpu-` (size=CPUs+1) | CPU-bound @Async tasks — sized to hardware |
| `MdcTaskDecorator` | MDC correlation IDs carried into every task thread |
| `PoolMetricsService` | Live active/queued/utilisation per pool |
| Pool sizing calculator | `/api/pool/sizing?tasksPerSecond=2&avgDurationSeconds=3&blockingRatio=4` |
| Graceful shutdown demo | `longRunningTask` — Ctrl+C while running to see it |
| Pool exhaustion demo | `-Dscheduler.exhaust.enabled=true` |

---

## Run without Docker

```bash
mvn clean test
mvn clean package -DskipTests
java -jar target/task-scheduler-day03-1.0.0.jar
open http://localhost:8080
```

## Run with Docker

```bash
docker compose up --build -d
docker compose logs -f app
```

---

## Experiments

### 1. Watch three pools in the dashboard
Open http://localhost:8080. After 30 seconds all three pool cards show activity.
- `ts-sched` runs `fast-heartbeat` and `long-running`
- `ts-io` runs `io-task` (2.5s simulated DB + HTTP)
- `ts-cpu` runs `cpu-task` (tight loop — real CPU)

### 2. Pool sizing calculator
```bash
curl "http://localhost:8080/api/pool/sizing?tasksPerSecond=5&avgDurationSeconds=2&blockingRatio=4"
# Returns: theoreticalMinimum=50, recommendedWithHeadroom=63
```

### 3. Graceful shutdown demo
```bash
java -jar target/task-scheduler-day03-1.0.0.jar &
sleep 12    # wait for longRunningTask to start (fires at t=10s)
kill -15 $! # SIGTERM
# Watch logs: "Awaiting termination..." → task finishes at 15s → "shutdown complete"
```

### 4. Pool exhaustion demo
```bash
java -Dscheduler.exhaust.enabled=true -jar target/task-scheduler-day03-1.0.0.jar
# Watch dashboard: ts-sched utilisation climbs → fast-heartbeat starts late
```

### 5. Thread dump — see named threads
```bash
jps -l         # find PID
jstack <PID> | grep "ts-"
# Output: "ts-sched-1", "ts-io-3", "ts-cpu-2" — immediately identifiable
```

### 6. MDC in logs
```bash
# Look for lines like:
# 09:15:32 [ts-io-3] [io-task] [abc12345] INFO  [IO-TASK] Simulating DB query
#                     ↑ taskName  ↑ executionId (from MdcTaskDecorator)
```

---

## Key endpoints

| Endpoint | Description |
|---|---|
| `GET /` | Live dashboard — pool health gauges, sizing calculator |
| `GET /api/pool/health` | JSON: all pool stats (active/queued/utilisation) |
| `GET /api/pool/sizing` | Pool size calculator — pass tasksPerSecond, avgDurationSeconds, blockingRatio |
| `GET /api/tasks/live` | Live log + summaries |
| `GET /actuator/metrics/executor.active` | Prometheus-style pool metrics |
| `GET /actuator/threaddump` | Full JVM thread dump — see ts-* threads |
| `GET /h2-console` | DB browser — check pool column per task |
