# CLAUDE.md

REST API for a library system: users register/log in (JWT) and manage books.
Java 21, **Spring Boot 4.1** (Jackson 3, Spring Security 7), Gradle Kotlin DSL, PostgreSQL.

## Commands

```bash
./gradlew compileJava          # quick compile check
./gradlew test                 # all tests (no database needed)
./gradlew bootRun              # run on :8080 with the "dev" profile
docker compose up -d           # local PostgreSQL (needs POSTGRES_PASSWORD in .env)
```

- Use `./gradlew`, not Maven; there is no `mvnw`.
- Config: `application.properties` + `application-{dev,prod}.properties`, secrets come from `.env`
  (gitignored; template in `.env.example`). Never commit `.env` or print its values.
- Swagger UI: `/swagger-ui.html` (public).

## Layout

`src/main/java/com/biblioteca/api_sistema_biblioteca/`

- `controller/` `BookController` (`/api/books`), `UserController` (`/api/users`, `/login`, `/me`)
- `service/` business logic; `JwtService` issues/validates tokens
- `config/` `SecurityConfig`, `JwtAuthenticationFilter`, `GlobalExceptionHandler`, `OpenApiConfig`
- `model/` JPA entities `Book`, `User`; `model/enums/` `ReadingStatus`, `BookFormat`
- `dto/` request/response objects; `util/ValidationUtil` manual checks (throws `IllegalArgumentException`)

## Database schema

- Flyway owns the schema: `src/main/resources/db/migration/V<n>__description.sql`. Every profile uses
  `ddl-auto=validate`, so an entity change that affects the schema needs a new migration.
- Never edit a migration that is already on `main`; add the next version instead.
- Adding a value to `ReadingStatus` or `BookFormat` also needs a migration (CHECK constraints on `books`).
- `./gradlew build` does not run the migrations (no test uses a database); start the app to check them.

## Error handling conventions

Errors thrown by controllers and services go through `GlobalExceptionHandler` and return JSON
`{timestamp, status, error, message}` (validation errors use `messages` instead of `message`).
Rejections from the Spring Security filter chain (e.g. a protected endpoint called without a valid
token → 403) happen before any controller runs, so they do not use that handler or that JSON shape.

- In services, throw `ResponseStatusException` with an explicit status, never a bare `RuntimeException`.
  - 404: the resource **in the URL** does not exist.
  - 400: bad input, including an ID **in the request body** that does not exist.
  - 401: bad credentials (`"Invalid credentials"`, same message for unknown user and wrong password).
  - 409: comes automatically from `DataIntegrityViolationException` when its SQLState is `23505`
    (unique username/email/isbn). Class `22` (data the database cannot store) becomes 400, any other
    integrity error 500. The handler reads the SQLState from the cause chain; tests must wrap a
    `SQLException` with a SQLState, or the handler cannot tell the cases apart.
  - 409 also comes from `OptimisticLockingFailureException`: `Book` has a `@Version` field, so an update
    that lost a race with another save is rejected instead of silently overwriting it.
- The `RuntimeException` handler is a 500 fallback and must stay. Without it, unhandled exceptions
  are forwarded to `/error`, which requires authentication, so anonymous callers get a misleading 403.
- Any Spring exception that is a `RuntimeException` (e.g. `MethodArgumentTypeMismatchException`,
  `HttpMessageNotReadableException`) is caught by that fallback as 500 unless it has its own handler.
  When a new client-error case appears, add a specific handler rather than widening the fallback.
- Never put `ex.getMessage()` in responses for parser or database exceptions (it leaks SQL/internals).
- User-facing messages are mostly in Spanish; keep the existing language of the surrounding code.

## Code conventions

- Constructor injection, Lombok `@Data`/`@Builder` on DTOs and entities.
- Passwords are `char[]` in DTOs and are zeroed (`Arrays.fill`) after use; keep that pattern.
- `CreateBookRequest.readingStatus`/`format` are `String`, converted with `Enum.valueOf` in the service
  (an invalid value becomes `IllegalArgumentException` → 400).
- `CreateBookRequest.available` is an optional `Boolean`: when missing, create defaults to `true` and
  update keeps the current value. Keep optional request fields as wrapper types (`Boolean`, `Integer`):
  with Jackson 3 a missing primitive makes the whole body fail as malformed JSON (400) before validation.

## Testing

- Service tests (`service/*Test.java`): plain Mockito (`@ExtendWith(MockitoExtension.class)`).
  Assert the exact exception and status, e.g.
  `assertThrows(ResponseStatusException.class, ...)` + `assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode())`.
  Do not assert just `RuntimeException`; the third argument of `assertThrows` is only a failure message.
- Web tests (`config/GlobalExceptionHandlerTest`): `@WebMvcTest` + `MockMvc` with the real `SecurityConfig`.
  Boot 4 specifics that are easy to get wrong:
  - `@WebMvcTest` is in `org.springframework.boot.webmvc.test.autoconfigure`.
  - Use `@MockitoBean` (`org.springframework.test.context.bean.override.mockito`); `@MockBean` no longer exists.
  - Mock `JpaMetamodelMappingContext`, because `@EnableJpaAuditing` sits on the main application class.
  - Authenticate by mocking `JwtService` to accept a fake token and sending `Authorization: Bearer <token>`
    (`spring-security-test` is not a dependency).
  - `JwtAuthenticationFilter` is a `@Component`, so Boot would also register it as a plain servlet filter,
    which runs before the security chain and makes authenticated requests 403. `SecurityConfig` disables
    that registration (`FilterRegistrationBean.setEnabled(false)`); keep it, and do the same for any new
    filter bean added to the security chain.

## Git

- Work on feature branches (`fix/...`), PRs into `main`.
- The app on :8080 may already be running from the IDE (devtools); check before starting another one.
