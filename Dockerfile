FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/target/ipguard-application.jar /app/ipguard.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/ipguard.jar"]
