# springboot-openshift-service

`common-openshift-service` — Spring Boot REST service (port `8181`) providing a web +
Actuator + springdoc/OpenAPI surface. There is no Feign client and no SOAP/web-services
stack: both starters are banned by the Maven Enforcer (see below), so they cannot come back
silently.

## Required toolchain

- **JDK 21** (LTS) — the build compiles with `--release 21` (`java.version=21`);
  no other JDK is supported (`requireJavaVersion [21,22)`).
- **Maven 3.9+**
- **Docker** — only if you build the container image (see `-Pdocker` below).

## Version lockstep

| Component    | Version  | Notes |
|--------------|----------|-------|
| Java         | 21       | `maven-compiler-plugin` `<release>21</release>` |
| Spring Boot  | 3.4.3    | `spring-boot-starter-parent` |
| Spring Cloud | 2024.0.1 | `spring-cloud-dependencies` BOM imported for version alignment only — **no Spring Cloud starter is used** (in particular not `spring-cloud-starter-openfeign`) |
| springdoc    | 2.8.8    | `springdoc-openapi-starter-webmvc-ui`, built for Spring Framework 6.2 |
| JaCoCo       | 0.8.12   | INSTRUCTION **and** LINE coverage gate |
| Enforcer     | parent-managed | `banDuplicateClasses` / `dependencyConvergence` rules; the plugin version is intentionally **not** overridden. Pinning it, or adding a separately versioned `maven-enforcer-rules`, makes the build fail at `validate` with `Failed to create enforcer rules with name: banDuplicateClasses` |
| Jib          | 3.4.4    | container image, base image pinned by digest |

Spring Boot 3.4.x is validated against the Spring Cloud **2024.0.x** release train: keep the
two in lockstep even though no Cloud starter is declared, because the BOM still manages
shared libraries. `springdoc.version` must track the Spring Framework generation pulled in by
the Boot parent — after any change, re-verify `/v3/api-docs` and `/swagger-ui.html` in the
running app.

The Enforcer `bannedDependencies` rule blocks `io.springfox:*`,
`*:spring-boot-starter-web-services`, `org.springframework.cloud:spring-cloud-starter-openfeign`
and `*:*:*-javax.*` (javax-based artifacts never work on Boot 3 / Jakarta EE 10).

## Build and test

```bash
mvn clean verify
```

**Always run the full lifecycle.** `mvn surefire:test` (or any direct plugin goal) skips the
`initialize` phase where `maven-dependency-plugin:properties` resolves the Mockito
`-javaagent` path. The `mockito-agent` profile (activated on the `mockito.agent.path`
property) then appends `-javaagent:` to the Surefire `argLine`; skipping `initialize` leaves
that property deliberately empty, so Surefire fails loudly instead of silently running tests
without the agent.

`verify` runs the full test suite plus the JaCoCo `check` goal, which enforces a minimum
of **80% coverage** for both the `INSTRUCTION` and `LINE` counters over the whole bundle
(`pom.xml` → `jacoco-maven-plugin` → execution `check`, bound to the `verify` phase). It also
runs OWASP `dependency-check` (fails on CVSS ≥ 7; supply the NVD API key through the
`NVD_API_KEY` environment variable — it is never stored in the POM). A coverage regression or
a new high/critical finding therefore fails the build.

## Container image

Jib is bound to the **`docker`** profile only, so a plain `mvn install` never builds or
pushes an image. Release builds must invoke the profile explicitly:

```bash
mvn -Pdocker clean verify
```

Credentials are never stored in the POM — supply them through CI secrets
(`jib.to.auth.username` / `jib.to.auth.password` properties or the `DOCKER_*`
environment variables). The base image (`eclipse-temurin:21-jre`) is pinned by digest; the
same digest is used by the `Dockerfile` `ARG BASE_IMAGE`, so refresh both in the same commit
(see the comment in `pom.xml`).

## Configuration

Runtime settings live in `src/main/resources/application.yaml`:

| Property | Purpose |
|----------|---------|
| `server.port` | `8181` |
| `springdoc.*` | OpenAPI JSON at `/v3/api-docs`, Swagger UI at `/swagger-ui.html` |
| `app.version` | API version reported by `/api/v1/status` (default `1.0.0`) |
| `app.http.client.connect-timeout` / `read-timeout` | outbound HTTP timeouts, `java.time.Duration` (default `3s`), bound by `HttpClientTimeouts` |
| `app.cors.allowed-origins` | explicit CORS allow-list (env: `APP_CORS_ALLOWED_ORIGINS`); never `*` |
| `microservices.department.url` | downstream department service base URL (env: `DEPARTMENT_SERVICE`) |

Only `microservices.department.url` is bound (`CommonController.MicroserviceProperties`).
Do not add `microservices.*` keys without a matching properties field — an unbound key is a
silent misconfiguration.

`springdoc` properties deliberately sit under the **top-level `springdoc` namespace**
(not `spring.doc`) — that is the only prefix springdoc reads.

## API

- `GET /api/v1/status` — local status payload (`statusCode` `000`).
- `POST /api/v1/status` — calls the department service through the shared `RestClient`
  (`RestClientConfig`); `200` on a 2xx downstream response **with** a body, `502` on a 2xx
  without a body or a non-5xx upstream error, `500` when the downstream call fails outright.
  Failures are never reported as `200`.

## CI

No GitHub Actions workflows are checked in yet. When adding them, the required commands are:

- CI — `mvn -B clean verify` with JDK 21 and the `NVD_API_KEY` secret (tests, the 80% JaCoCo
  gate and the dependency graph locks). Never call `surefire:test` directly.
- Release — `mvn -B -Pdocker clean verify` with the `NVD_API_KEY` secret; keep the
  `Dockerfile` `ARG BASE_IMAGE` and `<jib.from.image>` digest in sync in the same commit.

`clean` is always used: a stale `target/classes/application.yaml` must never be packaged
or used to run tests.

## Maintenance

Apply Spring Boot 3.4.x patch bumps periodically. Each bump must re-validate
`springdoc.version` (2.8.8) and `spring-cloud.version` (2024.0.1) in lockstep with
`mvn -B dependency:tree`, and must pass `mvn -B clean verify` (80% coverage gate) before
merging.
