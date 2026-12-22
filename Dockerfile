# syntax=docker/dockerfile:1
FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S prasadam && adduser -S -G prasadam prasadam
COPY --from=build /workspace/target/prasadam.jar app.jar
USER prasadam
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
