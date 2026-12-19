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

COPY platform-common/src platform-common/src
COPY tenant-identity-service/src tenant-identity-service/src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -pl tenant-identity-service -am package -DskipTests && \
    java -Djarmode=tools -jar tenant-identity-service/target/*.jar extract --layers --launcher --destination /workspace/extracted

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
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -XX:+ExitOnOutOfMemoryError $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
