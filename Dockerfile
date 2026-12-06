# ── Stage 1: build the fat JAR with Maven ─────────────────────────────
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

# Download dependencies first so they are cached between builds
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q package -DskipTests

# ── Stage 2: small runtime image ──────────────────────────────────────
FROM eclipse-temurin:17-jre
WORKDIR /app

RUN useradd --system --create-home rms
COPY --from=build /app/target/rms-*.jar app.jar
USER rms

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
