FROM maven:3.9.11-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
COPY src ./src
COPY docker/HealthCheck.java .
RUN --mount=type=cache,id=eifreela-maven,target=/root/.m2/repository mvn -B -ntp -Dmaven.test.skip=true package && javac HealthCheck.java

FROM eclipse-temurin:21-jre-noble
WORKDIR /app
COPY --from=builder /app/target/eifreela-*.jar app.jar
COPY --from=builder /app/HealthCheck.class .
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
