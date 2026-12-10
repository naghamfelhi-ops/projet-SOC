FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY . .
RUN mvn -q -pl notification-service -am package -DskipTests
FROM eclipse-temurin:17-jre
COPY --from=build /src/notification-service/target/notification-service-1.0.0.jar /app.jar
EXPOSE 8085
ENTRYPOINT ["java","--add-opens","java.base/java.lang=ALL-UNNAMED","-jar","/app.jar"]
