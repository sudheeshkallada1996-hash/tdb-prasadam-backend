# syntax=docker/dockerfile:1
FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S gateway && adduser -S -G gateway gateway
COPY --from=build /workspace/target/prasadam-gateway.jar app.jar
USER gateway
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
