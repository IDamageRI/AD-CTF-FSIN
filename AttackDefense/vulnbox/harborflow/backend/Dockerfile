FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/harborflow-backend-*.jar app.jar
ENV APP_PORT=8080
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
