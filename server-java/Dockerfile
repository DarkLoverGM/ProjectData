# Multi-stage Dockerfile for all 5 Java 21 Spring Boot microservices.
# BuildKit executes the `builder` stage ONCE and creates slim 200MB-tuned runtime images per service.

FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

COPY pom.xml .
COPY common-lib/pom.xml common-lib/
COPY contracts/pom.xml contracts/
COPY auth-user-service/pom.xml auth-user-service/
COPY video-service/pom.xml video-service/
COPY payment-service/pom.xml payment-service/
COPY admin-service/pom.xml admin-service/
COPY live-service/pom.xml live-service/

COPY common-lib/src common-lib/src
COPY contracts/src contracts/src
COPY auth-user-service/src auth-user-service/src
COPY video-service/src video-service/src
COPY payment-service/src payment-service/src
COPY admin-service/src admin-service/src
COPY live-service/src live-service/src

RUN --mount=type=cache,target=/root/.m2 \
    mvn -B package -DskipTests

# ------------------------------------------------------------------------------
# Slim Alpine JRE 21 runtime base tuned strictly for 200MB Docker memory limits
# ------------------------------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine AS runtime-base
WORKDIR /app

RUN mkdir -p /app/server/uploads/video /app/server/uploads/thumb /app/server/uploads/avatar /app/server/uploads/banner /app/server/data

# Low-footprint JVM tuning: SerialGC + capped Heap (96m) + capped Metaspace (64m) + C1-only CodeCache (24m)
# Typical steady-state RSS: 115MB - 165MB (safely inside 200MB container limit)
ENV JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -Xms24m -Xmx96m -XX:MaxMetaspaceSize=64m -XX:ReservedCodeCacheSize=24m -XX:MaxDirectMemorySize=16m -Xss256k -XX:+TieredCompilation -XX:TieredStopAtLevel=1 -Djava.security.egd=file:/dev/./urandom"
ENV APP_ROOT_DIR="/app"

# --- 1. auth-user-service ---
FROM runtime-base AS auth-user-service
COPY --from=builder /build/auth-user-service/target/auth-user-service-*.jar /app/app.jar
COPY seed /app/server-java/seed
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# --- 2. video-service ---
FROM runtime-base AS video-service
COPY --from=builder /build/video-service/target/video-service-*.jar /app/app.jar
COPY seed /app/server-java/seed
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# --- 3. payment-service ---
FROM runtime-base AS payment-service
COPY --from=builder /build/payment-service/target/payment-service-*.jar /app/app.jar
COPY seed /app/server-java/seed
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# --- 4. admin-service ---
FROM runtime-base AS admin-service
COPY --from=builder /build/admin-service/target/admin-service-*.jar /app/app.jar
COPY seed /app/server-java/seed
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# --- 5. live-service ---
FROM runtime-base AS live-service
COPY --from=builder /build/live-service/target/live-service-*.jar /app/app.jar
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
