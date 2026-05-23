FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY pom.xml ./pom.xml
COPY mvnw ./mvnw
COPY .mvn ./.mvn
COPY agentops-common ./agentops-common
COPY agentops-orchestrator ./agentops-orchestrator
RUN chmod +x mvnw && ./mvnw -pl agentops-common,agentops-orchestrator package -DskipTests -q

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/agentops-orchestrator/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
