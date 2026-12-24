# syntax=docker/dockerfile:1.7
# Dockerfile dùng chung cho mọi module Java.
#   docker build --build-arg MODULE=services/order-service .
#
# Build NHANH: stage "build" KHÔNG phụ thuộc ARG MODULE nên khi `docker compose up --build`
# build 19 image cùng lúc, BuildKit chỉ chạy Maven MỘT lần cho cả reactor (shared + 19 module),
# mỗi image chỉ copy jar của mình. ~/.m2 nằm trong cache mount nên lần sau không tải lại thư viện.
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml ./
COPY shared ./shared
COPY infrastructure ./infrastructure
COPY services ./services
# Giới hạn RAM khi build (tránh tràn RAM máy): 2 luồng, heap Maven 1GB
ENV MAVEN_OPTS="-Xmx1g -XX:+UseSerialGC"
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -T 2 package -DskipTests \
 && mkdir -p /out \
 && for pom in shared/*/pom.xml infrastructure/*/pom.xml services/*/pom.xml; do \
      dir=$(dirname "$pom"); \
      for jar in "$dir"/target/*.jar; do \
        if [ -f "$jar" ]; then mkdir -p "/out/$dir" && cp "$jar" "/out/$dir/app.jar"; fi; \
      done; \
    done

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app
RUN useradd --system --uid 1001 app && mkdir -p /app/uploads && chown app /app/uploads
ENV JAVA_OPTS="-Xmx128m -Xss256k -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
USER app
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]

# ARG MODULE đặt SAU các stage dùng chung -> chỉ lớp cuối (copy jar) khác nhau giữa các service.
FROM runtime
ARG MODULE
COPY --from=build /out/${MODULE}/app.jar /app/app.jar
