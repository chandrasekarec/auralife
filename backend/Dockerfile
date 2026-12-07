FROM maven:3.10.2-eclipse-temurin-25 AS build

WORKDIR /workspace

COPY backend/pom.xml .
COPY backend/src ./src

RUN mvn --batch-mode -DskipTests package

FROM eclipse-temurin:25-jre

WORKDIR /app

COPY --from=build --chown=10001:10001 /workspace/target/auralife-backend-0.0.1-SNAPSHOT.jar /app/app.jar

USER 10001:10001

EXPOSE 10000

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=65.0", "-jar", "/app/app.jar"]