# ---- build
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---- run
FROM eclipse-temurin:21-jre
RUN useradd --system --create-home --uid 1001 kahvi && mkdir -p /data/uploads && chown kahvi /data/uploads
WORKDIR /app
COPY --from=build /app/target/kahvi-salon-backend-*.jar app.jar
USER kahvi
ENV SPRING_PROFILES_ACTIVE=prod UPLOAD_DIR=/data/uploads JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
VOLUME /data/uploads
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s CMD wget -qO- http://localhost:8080/actuator/health | grep -q UP || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
