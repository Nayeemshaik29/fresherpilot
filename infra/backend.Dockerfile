# Multi-stage: JDK builds, JRE runs as non-root. Sized for the Oracle Always Free VM.
# Build context is the REPO ROOT (the jar bundles /content):  docker build -f infra/backend.Dockerfile .
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src/backend
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY content /src/content
COPY backend/src src
RUN ./mvnw -B -q package -DskipTests && cp target/*.jar /src/app.jar

FROM eclipse-temurin:25-jre
# The Ubuntu base image ships OS packages that are often a few weeks behind (Trivy flags the HIGH ones), so patch them
# at build time. /usr/bin/pebble is an unused Go service manager in the base image with its own CVEs; nothing runs it.
RUN apt-get update && apt-get -y upgrade && rm -rf /var/lib/apt/lists/* && rm -f /usr/bin/pebble
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY --from=build /src/app.jar app.jar
USER app
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
