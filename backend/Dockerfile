FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S dronewatch && adduser -S -G dronewatch dronewatch
COPY --from=build /workspace/target/backend-*.jar /app/app.jar
USER dronewatch
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
