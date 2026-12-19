# syntax=docker/dockerfile:1.7
FROM maven:3.9.11-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace

COPY pom.xml .
COPY platform-common/pom.xml platform-common/
COPY discovery-server/pom.xml discovery-server/
COPY api-gateway/pom.xml api-gateway/
COPY tenant-identity-service/pom.xml tenant-identity-service/
COPY catalog-staff-service/pom.xml catalog-staff-service/
COPY booking-service/pom.xml booking-service/

COPY discovery-server/src discovery-server/src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -pl discovery-server -am package -DskipTests && \
    java -Djarmode=tools -jar discovery-server/target/*.jar extract --layers --launcher --destination /workspace/extracted

RUN jlink \
    --add-modules java.base,java.logging,java.xml,java.sql,java.naming,java.desktop,java.management,java.security.jgss,java.security.sasl,java.instrument,java.net.http,jdk.unsupported,jdk.crypto.ec,jdk.management \
    --strip-debug \
    --no-man-pages \
    --no-header-files \
    --compress=zip-6 \
    --output /javaruntime

FROM alpine:3.21
RUN apk add --no-cache ca-certificates libstdc++ tzdata && \
    addgroup -S app && adduser -S app -G app
ENV JAVA_HOME=/opt/java/openjdk
ENV PATH="${JAVA_HOME}/bin:${PATH}"
COPY --from=builder /javaruntime $JAVA_HOME
USER app
WORKDIR /app
COPY --from=builder /workspace/extracted/dependencies/ ./
COPY --from=builder /workspace/extracted/spring-boot-loader/ ./
COPY --from=builder /workspace/extracted/snapshot-dependencies/ ./
COPY --from=builder /workspace/extracted/application/ ./
EXPOSE 8761
HEALTHCHECK --interval=3s --timeout=3s --start-period=5s --retries=20 CMD wget -qO- http://localhost:8761/actuator/health > /dev/null || exit 1
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -XX:+ExitOnOutOfMemoryError $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
