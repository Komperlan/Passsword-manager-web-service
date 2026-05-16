FROM sbtscala/scala-sbt:eclipse-temurin-21.0.6_7_1.10.11_3.3.5 AS build

WORKDIR /app
COPY . .
RUN sbt assembly

FROM eclipse-temurin:21-jre

WORKDIR /app
COPY --from=build /app/target/scala-3.3.5/password-manager.jar /app/password-manager.jar

ENV PASSWORD_MANAGER_HOST=0.0.0.0
ENV PASSWORD_MANAGER_PORT=8080
ENV PASSWORD_MANAGER_STORAGE=/data/passwords.json

VOLUME ["/data"]
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/password-manager.jar"]
