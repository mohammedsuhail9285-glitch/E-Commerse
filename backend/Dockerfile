# syntax=docker/dockerfile:1

FROM maven:3.9.16-eclipse-temurin-25 AS build
WORKDIR /workspace

COPY pom.xml ./pom.xml
RUN mvn -B -q dependency:resolve

COPY src ./src
RUN mvn -B -DskipTests clean package \
    && cp target/ecommerce-backend-0.0.1-SNAPSHOT.jar /workspace/app.jar

FROM eclipse-temurin:25-jre-noble AS runtime
WORKDIR /app

RUN groupadd --system appgroup \
    && useradd --system --gid appgroup --create-home appuser

COPY --from=build --chown=appuser:appgroup /workspace/app.jar /app/app.jar

USER appuser

ENV SPRING_PROFILES_ACTIVE=prod \
    SERVER_PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
