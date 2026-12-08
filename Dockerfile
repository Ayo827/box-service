# Build the jar. Tests are skipped here; run them with the Maven Wrapper before pushing.
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN sh ./mvnw -B -q clean package -DskipTests

# Run it on a smaller image, as a non-root user
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/box-service-*.jar app.jar
USER 1000
# The database console is a local development aid, so it is off in containers
ENV SPRING_H2_CONSOLE_ENABLED=false
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
