FROM eclipse-temurin:21-jre

WORKDIR /app
COPY target/home-audit-service-1.0.0-SNAPSHOT.jar app.jar

EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]