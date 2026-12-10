# 01 — Project setup

[Entry point](BOILERPLATE.md) | Next: [Architecture](02-architecture-conventions.md)

## Stack and bootstrap

Java 21, Spring Boot 4.0.7, Gradle 9.5.1 Kotlin DSL, Spring MVC, Spring Data JPA, Spring Security, OAuth2 Resource Server JWT, Jakarta Validation, MySQL 8.4 LTS, Flyway. Pin versions rather than using `latest` or dynamic ranges. Use Spring Initializr or an installed Gradle distribution to generate and commit genuine wrapper scripts, properties and JAR (including the distribution checksum from Gradle's official release checksum). Do not handcraft the wrapper JAR. For a new project use a supported patched release if the pinned baseline is no longer supported, explicitly record the upgrade and re-run all gates. Do not mix Spring Boot 3 starter names and Boot 4 test modules without verification.

`settings.gradle.kts`:

```kotlin
rootProject.name = "backend"
```

`build.gradle.kts` (add the quality blocks from 07 in the same file):

```kotlin
plugins {
    java
    id("org.springframework.boot") version "4.0.7"
    id("io.spring.dependency-management") version "1.1.7"
    checkstyle
    pmd
    jacoco
}

group = "com.example"
version = "0.0.1-SNAPSHOT"

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}
repositories { mavenCentral() }
dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.flywaydb:flyway-mysql")
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")
    runtimeOnly("com.mysql:mysql-connector-j")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testCompileOnly("org.projectlombok:lombok")
    testAnnotationProcessor("org.projectlombok:lombok")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
tasks.withType<Test>().configureEach { useJUnitPlatform() }
```

Integration tests use real MySQL (CI service/container), not H2 as an acceptance substitute. Lombok is available to main and test sources through compile-only dependencies and annotation processors; Spring Boot dependency management supplies its version. Verify Lombok and Java 21 compatibility during implementation. Follow the usage limits in 02 and run the quality gates in 07. No frontend, AI, batch, mail or Azure dependencies by default.

Main class `BackendApplication.java` at root package: standard `@SpringBootApplication`, `SpringApplication.run(BackendApplication.class, args)`. Use `@ConfigurationPropertiesScan` for typed config if chosen.

## Configuration

`src/main/resources/application.yml`:

```yaml
spring:
  application:
    name: backend
  datasource:
    url: ${DB_URL}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
  jpa:
    open-in-view: false
    hibernate:
      ddl-auto: validate
    properties:
      hibernate.jdbc.time_zone: UTC
  flyway:
    enabled: true
  jackson:
    deserialization:
      fail-on-unknown-properties: true
  web:
    error:
      include-message: never
      include-stacktrace: never
server:
  port: ${SERVER_PORT:8080}
management:
  endpoints:
    web:
      exposure:
        include: health
  endpoint:
    health:
      show-details: never
app:
  jwt:
    secret-base64: ${JWT_SECRET_BASE64}
    issuer: ${JWT_ISSUER:backend}
    audience: ${JWT_AUDIENCE:backend-api}
    access-token-ttl: ${JWT_ACCESS_TOKEN_TTL:PT15M}
  cors:
    allowed-origins: ${CORS_ALLOWED_ORIGINS:}
```

Validate config at startup: nonempty DB credentials, valid base64 decoding to at least 32 random bytes, issuer and audience nonblank, TTL positive and <= 30 minutes, explicit valid CORS origins only. Do not log the key or config object's secret fields. Set production DB connection timezone to UTC; use TLS in deployed environments. Restrict actuator to health, no anonymous details. Do not enable Swagger publicly by default.

`compose.yaml` (local development only):

```yaml
services:
  db:
    image: mysql:8.4
    environment:
      MYSQL_DATABASE: ${DB_NAME:-app_db}
      MYSQL_USER: ${DB_USERNAME:?set DB_USERNAME}
      MYSQL_PASSWORD: ${DB_PASSWORD:?set DB_PASSWORD}
      MYSQL_ROOT_PASSWORD: ${MYSQL_ROOT_PASSWORD:?set MYSQL_ROOT_PASSWORD}
    ports:
      - "127.0.0.1:${DB_PORT:-3306}:3306"
    volumes:
      - db_data:/var/lib/mysql
    healthcheck:
      test: ["CMD", "mysqladmin", "ping", "-h", "localhost"]
      interval: 5s
      timeout: 3s
      retries: 30
volumes:
  db_data:
```

Pin an exact image digest in production. Local `mysql:8.4` tracks the 8.4 patch series deliberately. Copy [the environment template](.env.example) into the generated project's root as `.env.example`, then copy it to `.env` locally and fill the blank secrets before starting. Keep `DB_URL` and `DB_NAME`/`DB_PORT` consistent if changed. Compose reads `.env` for interpolation, but does not export its variables into the JVM process; configure the same application variables in the shell or IDE before `bootRun`. Never source an untrusted env file. Ignore `.env`, `.env.*` except `.env.example`, `.gradle/`, `build/`, IDE files, logs, local data. Admin bootstrap credentials are supplied temporarily to the one-off process as specified in 06, never stored in `.env`.

Local start: create random passwords and a signing secret (`openssl rand -base64 32`), populate local env, `docker compose up -d --wait db`, `./gradlew bootRun`. Windows: `gradlew.bat bootRun` in PowerShell with `$env:...` values. Health check `GET /actuator/health` returns UP only when healthy. Database recreation via `docker compose down -v` is destructive and never a default troubleshooting step.
