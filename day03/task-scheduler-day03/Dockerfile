FROM eclipse-temurin:17-jdk-alpine AS builder
WORKDIR /workspace
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn dependency:go-offline -q 2>/dev/null || true
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn clean package -DskipTests -q

FROM eclipse-temurin:17-jre-alpine
RUN addgroup -S scheduler && adduser -S scheduler -G scheduler
WORKDIR /app
COPY --from=builder /workspace/target/task-scheduler-day03-*.jar app.jar
RUN chown scheduler:scheduler app.jar
USER scheduler
EXPOSE 8080
HEALTHCHECK --interval=20s --timeout=5s --start-period=35s --retries=3 \
  CMD wget -qO- http://localhost:8080/api/health || exit 1
ENTRYPOINT ["java","-XX:+UseContainerSupport","-XX:MaxRAMPercentage=75.0","-jar","app.jar"]
