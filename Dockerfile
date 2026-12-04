FROM maven:3.10.2-eclipse-temurin-25-noble@sha256:683ef25a79a554853a86074418a2c9873edf9feebfca6d305baaddce3f22d42a AS build
WORKDIR /build
COPY backend/pom.xml ./pom.xml
COPY backend/src/ ./src/
RUN --mount=type=cache,target=/root/.m2 mvn -B verify

FROM eclipse-temurin:25.0.5.1_2-jre-noble@sha256:22979b66470fe2b26bfe2716793388ddcc131cc6965772f1d0383c8154138fdd
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/target/nextai-0.1.0-SNAPSHOT.jar /app/nextai.jar
RUN mkdir -p /data && chown 10001:10001 /data
USER 10001
EXPOSE 8107
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=8 CMD curl --fail --silent http://127.0.0.1:8107/actuator/health >/dev/null || exit 1
ENTRYPOINT ["java","-jar","/app/nextai.jar"]
LABEL org.opencontainers.image.source="https://github.com/human-centered-computing/nextai"

