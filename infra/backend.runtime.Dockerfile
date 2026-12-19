# Runtime-only image: CI builds and tests the jar once, then this wraps it for linux/amd64 AND linux/arm64.
# Free hosts give a fraction of one CPU, so the image ships a class-data-sharing archive made at build time:
# measured at 0.1 CPU / 512 MB, Spring starts in ~130 s instead of ~290 s.
#   docker buildx build -f infra/backend.runtime.Dockerfile --platform linux/amd64,linux/arm64 --build-arg JAR=backend/target/app.jar .
FROM eclipse-temurin:21-jre
# The Ubuntu base image ships OS packages that are often a few weeks behind (Trivy flags the HIGH ones), so patch them
# at build time. /usr/bin/pebble is an unused Go service manager in the base image with its own CVEs; nothing runs it.
RUN apt-get update && apt-get -y upgrade && rm -rf /var/lib/apt/lists/* && rm -f /usr/bin/pebble
ARG JAR=backend/target/app.jar
ARG VERSION=dev
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY ${JAR} /tmp/app.jar
RUN java -Djarmode=tools -jar /tmp/app.jar extract --destination /app && rm /tmp/app.jar && chown -R app /app
USER app
# Training run: start the app with no database until the context is ready, then save the loaded classes.
RUN java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh -Dspring.profiles.active=default \
      -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none -Dapp.scheduling.enabled=false \
      -Dspring.datasource.url=jdbc:postgresql://127.0.0.1:1/none -jar app.jar >/dev/null 2>&1 || true; \
    test -s app.jsa
ENV APP_VERSION=${VERSION} \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-XX:SharedArchiveFile=app.jsa -XX:TieredStopAtLevel=1 -XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError -Xss512k"
EXPOSE 8080 8081
LABEL org.opencontainers.image.source="https://github.com/Nayeemshaik29/fresherpilot" \
      org.opencontainers.image.description="NoScamBro backend" \
      org.opencontainers.image.licenses="UNLICENSED"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
