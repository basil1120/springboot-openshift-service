# springboot-openshift-service

`common-openshift-service` — Spring Boot REST service (port `8181`) with OpenFeign clients,
Actuator and springdoc/OpenAPI documentation.

## Required toolchain

- **JDK 21** (LTS) — the build compiles with `--release 21` (`java.version=21`);
  no other JDK is supported.
- **Maven 3.9+**
- **Docker** — only if you build the container image (see `-Pdocker` below).

## Version lockstep

| Component   | Version    | Notes |
|-------------|------------|-------|
| Java        | 21         | `maven-compiler-plugin` `<release>21</release>` |
| Spring Boot | 3.4.3      | `spring-boot-starter-parent` |
| Spring Cloud| 2024.0.1   | `spring-cloud-dependencies` BOM, required by `spring-cloud-starter-openfeign` |
| springdoc   | 2.8.6      | `springdoc-openapi-starter-webmvc-ui`, built for Spring Framework 6.2 |
| JaCoCo      | 0.8.12     | INSTRUCTION **and** LINE coverage gate |
| Enforcer    | 3.6.2      | `banDuplicateClasses` / `dependencyConvergence` rules; 3.5.0 cannot instantiate the built-in `banDuplicateClasses` rule |
| Jib         | 3.4.4      | container image, base image pinned by digest |

**Do not bump Spring Boot and Spring Cloud independently.** Spring Boot must always be
paired with its matching Spring Cloud release train (3.4.x ↔ 2024.0.x); a mismatched pair
breaks the OpenFeign integration. Likewise, `springdoc.version` must track the
Spring Framework generation pulled in by the Boot parent — after any change, re-verify
`/v3/api-docs` and `/swagger-ui.html` in the running app.

## Build and test

```bash
mvn clean verify
```

`verify` runs the full test suite plus the JaCoCo `check` goal, which enforces a minimum
of **80% coverage** for both the `INSTRUCTION` and `LINE` counters over the whole bundle
(`pom.xml` → `jacoco-maven-plugin` → execution `check`, bound to the `verify` phase). A
coverage regression therefore fails the build.

## Container image

Jib is bound to the **`docker`** profile only, so a plain `mvn install` never builds or
pushes an image. Release pipelines must invoke the profile explicitly:

```bash
mvn -Pdocker clean verify
```

Credentials are never stored in the POM — supply them through CI secrets
(`jib.to.auth.username` / `jib.to.auth.password` properties or the `DOCKER_*`
environment variables). The base image (`eclipse-temurin:21-jre`) is pinned by digest;
refresh that digest deliberately (see the comment in `pom.xml`).

## Configuration

Runtime settings live in `src/main/resources/application.yaml`:

| Property | Purpose |
|----------|---------|
| `server.port` | `8181` |
| `springdoc.*` | OpenAPI JSON at `/v3/api-docs`, Swagger UI at `/swagger-ui.html` |
| `app.version` | API version reported by `/api/v1/status` |
| `app.cors.allowed-origins` | explicit CORS allow-list (env: `APP_CORS_ALLOWED_ORIGINS`); never `*` |
| `microservices.*.url` | downstream service base URLs (`EMPLOYEE_SERVICE`, `DEPARTMENT_SERVICE`, `HANDLER_SERVICE`) |

`springdoc` properties deliberately sit under the **top-level `springdoc` namespace**
(not `spring.doc`) — that is the only prefix springdoc reads.

## API

- `GET /api/v1/status` — local status payload (`statusCode` `000`).
- `POST /api/v1/status` — calls the department service; `200` on a 2xx downstream
  response, `502` on a non-2xx, `500` when the downstream call fails outright.
  Failures are never reported as `200`.

## CI

Two GitHub Actions workflows live in `.github/workflows/`:

- **`ci.yml`** — on every PR/push to `main`, runs `mvn -B clean verify` (tests + the 80%
  JaCoCo gate) and a dependency lockstep check that fails if a removed dependency
  (springfox, `spring-boot-starter-web-services`, `dockerfile-maven-plugin`) or any
  `javax.*` dependency reappears, or if `spring-cloud.version` / `springdoc.version` /
  `java.version` drift from their pinned values.
- **`release.yml`** — on a `v*` tag (or manually), runs
  `mvn -B -Pdocker clean verify` with the base image pinned by digest
  (`-Djib.from.image=eclipse-temurin:21-jre@sha256:<digest>`) and registry credentials
  taken from `REGISTRY_USERNAME` / `REGISTRY_PASSWORD` secrets. The target image comes
  from the `DOCKER_IMAGE_NAME` repository variable.

`clean` is always used: a stale `target/classes/application.yaml` must never be packaged
or used to run tests.

## Maintenance

Apply Spring Boot 3.4.x patch bumps periodically. Each bump must re-validate
`springdoc.version` (2.8.6) and `spring-cloud.version` (2024.0.1) in lockstep with
`mvn -B dependency:tree`, and must pass `mvn -B clean verify` (80% coverage gate) before
merging.

