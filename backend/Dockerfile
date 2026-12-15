FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Copy pre-built Spring Boot fat JAR (built offline via `mvn -o package -DskipTests`)
COPY target/pulseroute-backend-*.jar /app/app.jar

EXPOSE 8080

ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
