#!/bin/bash
set -e
B=/Users/in000214-jagadeeshwaran/Documents/runloyal/backend
L=/tmp/rl-test/logs
mkdir -p $L
cd /tmp/rl-test

echo $! > pids

docker rm -f rl-test-pg >/dev/null 2>&1 || true
docker run -d --name rl-test-pg -e POSTGRES_USER=runloyal -e POSTGRES_PASSWORD=runloyal -e POSTGRES_DB=postgres \
  -p 55432:5432 -v $B/docker/postgres/init-databases.sql:/docker-entrypoint-initdb.d/init.sql:ro postgres:16-alpine >/dev/null
for i in $(seq 1 30); do docker exec rl-test-pg pg_isready -U runloyal -d booking_db >/dev/null 2>&1 && break; sleep 1; done
sleep 3

COMMON="--eureka.instance.ip-address=127.0.0.1 --eureka.client.service-url.defaultZone=http://localhost:18761/eureka/ --spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:19000/oauth2/default"

nohup java -jar $B/discovery-server/target/discovery-server-1.0.0-SNAPSHOT.jar --server.port=18761 > $L/discovery.log 2>&1 &
echo $! >> pids
sleep 12
nohup java -jar $B/tenant-identity-service/target/tenant-identity-service-1.0.0-SNAPSHOT.jar $COMMON \
  --spring.datasource.url=jdbc:postgresql://localhost:55432/tenant_db > $L/identity.log 2>&1 &
echo $! >> pids
nohup java -jar $B/catalog-staff-service/target/catalog-staff-service-1.0.0-SNAPSHOT.jar $COMMON \
  --spring.datasource.url=jdbc:postgresql://localhost:55432/catalog_db > $L/catalog.log 2>&1 &
echo $! >> pids
nohup java -jar $B/booking-service/target/booking-service-1.0.0-SNAPSHOT.jar $COMMON \
  --spring.datasource.url=jdbc:postgresql://localhost:55432/booking_db --app.locking.mode=postgres > $L/booking.log 2>&1 &
echo $! >> pids
nohup java -jar $B/api-gateway/target/api-gateway-1.0.0-SNAPSHOT.jar $COMMON --server.port=18080 --app.cors.allowed-origins=http://localhost:5174 > $L/gateway.log 2>&1 &
echo $! >> pids
echo started; wait
