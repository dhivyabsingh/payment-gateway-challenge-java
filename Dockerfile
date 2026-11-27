# Build the jar with Gradle on a JDK 17 image
FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
# Download dependencies in their own layer so code changes don't re-download them
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY payment-gateway-api payment-gateway-api
RUN ./gradlew --no-daemon bootJar

# Run it on a smaller JRE-only image
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/build/libs/payment-gateway-challenge-java-0.0.1-SNAPSHOT.jar app.jar
# 8090: API, 8091: actuator (internal only)
EXPOSE 8090 8091
ENTRYPOINT ["java", "-jar", "app.jar"]
