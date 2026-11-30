# Runtime-only image: CI builds and tests the jar once, then this wraps it for linux/amd64 AND linux/arm64
# (Oracle's Always Free VMs are ARM). No compiling under emulation.
#   docker buildx build -f infra/backend.runtime.Dockerfile --platform linux/amd64,linux/arm64 --build-arg JAR=backend/target/app.jar .
FROM eclipse-temurin:21-jre
ARG JAR=backend/target/app.jar
ARG VERSION=dev
RUN useradd --system --uid 10001 app
WORKDIR /app
COPY ${JAR} app.jar
USER app
ENV APP_VERSION=${VERSION} \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080 8081
LABEL org.opencontainers.image.source="https://github.com/Nayeemshaik29/fresherpilot" \
      org.opencontainers.image.description="FresherPilot backend" \
      org.opencontainers.image.licenses="UNLICENSED"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
