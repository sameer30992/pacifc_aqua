# Build + unit tests + 90% coverage gate (JaCoCo)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
# verify = test + jacoco:check (≥90% line coverage). Fail build if tests/coverage fail.
RUN mvn -B verify

# Runtime
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN apt-get update \
  && apt-get install -y --no-install-recommends default-mysql-client \
  && rm -rf /var/lib/apt/lists/* \
  && useradd -r -u 10001 appuser \
  && mkdir -p /app/data/uploads /app/data/backups \
  && chown -R appuser:appuser /app/data
COPY --from=build /app/target/*.jar /app/app.jar
COPY docker-entrypoint.sh /app/docker-entrypoint.sh
RUN chmod +x /app/docker-entrypoint.sh
EXPOSE 8080
ENTRYPOINT ["/app/docker-entrypoint.sh"]
