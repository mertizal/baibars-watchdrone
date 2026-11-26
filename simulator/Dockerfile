FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S dronewatch && adduser -S -G dronewatch dronewatch \
    && mkdir -p /var/lib/dronewatch && chown -R dronewatch:dronewatch /var/lib/dronewatch
COPY --from=build /workspace/target/simulator-*.jar /app/simulator.jar
USER dronewatch
ENTRYPOINT ["java", "-jar", "/app/simulator.jar"]
