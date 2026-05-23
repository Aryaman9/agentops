FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY pom.xml ./pom.xml
COPY mvnw ./mvnw
COPY .mvn ./.mvn
COPY agentops-common ./agentops-common
COPY agentops-target-app ./agentops-target-app
RUN chmod +x mvnw && ./mvnw -pl agentops-common,agentops-target-app package -DskipTests -q

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/agentops-target-app/target/*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
