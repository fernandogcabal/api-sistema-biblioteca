# 📚 API Sistema Biblioteca

A robust, production-ready RESTful API developed with **Java 21** and **Spring Boot 4.1**, serving as the backend core for the Library Management System.

The application implements JWT-based authentication, database persistence with PostgreSQL and Spring Data JPA, comprehensive input validation with custom exception handlers, and pagination for high-performance resource querying.

---

## 🛠️ Tech Stack & Architecture

* **Language & Framework:** Java 21, Spring Boot 4.1
* **Database & Persistence:** PostgreSQL, Spring Data JPA / Hibernate, Flyway migrations
* **Security:** Spring Security & JWT (JSON Web Tokens)
* **Validation & Error Handling:** Jakarta Bean Validation & Centralized `@RestControllerAdvice`
* **API Documentation:** OpenAPI / Swagger UI (springdoc)
* **Build Tool:** Gradle (Kotlin DSL)
* **Testing & CI:** JUnit 5, Mockito, MockMvc, GitHub Actions

### 📂 Project Structure

The project adheres to a clean layered architecture separating API controllers, business logic, data persistence, and security configuration:

```text
src/main/java/com/biblioteca/api_sistema_biblioteca/
├── config/                  # Security, JWT filter, OpenAPI & exception handling
│   ├── GlobalExceptionHandler.java
│   ├── JwtAuthenticationFilter.java
│   ├── OpenApiConfig.java
│   └── SecurityConfig.java
├── controller/              # REST endpoints
│   ├── BookController.java
│   └── UserController.java
├── dto/                     # Request & response objects
├── model/                   # JPA entities
│   ├── enums/               # BookFormat, ReadingStatus
│   ├── Book.java
│   └── User.java
├── repository/              # Spring Data JPA repositories
├── service/                 # Business logic
│   ├── BookService.java
│   ├── JwtService.java
│   └── UserService.java
└── util/                    # Manual validation helpers
```

---

## 🔥 Key Backend Engineering Highlights

### 🛡️ Centralized Exception & Validation Handling
* Implemented a custom `GlobalExceptionHandler` using `@RestControllerAdvice` to process Jakarta Validation failures (`MethodArgumentNotValidException` and `HandlerMethodValidationException`).
* Structured responses to prevent message overriding by mapping error parameters using `Map<String, List<String>>` for multi-rule validation reporting.
* Client errors return the matching status code (`400`, `401`, `404`, `409`) without exposing SQL details for database errors.

### 🔐 JWT Authentication & Authorization
* Stateless security workflow powered by Spring Security filters.
* Secured REST endpoints requiring JWT Bearer token validation for book management and user profile modifications.
* Book ownership: users can only list, view, update and delete their own books. The owner is taken from the token, and another user's book returns `404`.

### 🔄 Concurrent Update Protection
* Optimistic locking (`@Version`) on books: an update that loses a race with another one returns `409` instead of silently overwriting it.

### ⚡ Optimized Querying & Pagination
* Spring Data JPA pagination support (`Pageable`, `Page<T>`) for book listings to reduce server memory overhead during large queries.
* Case-insensitive title search integrated into the paginated repository methods.

---

## 📡 API Endpoints

| Method | Endpoint | Description | Token required |
|---|---|---|---|
| `POST` | `/api/users` | Register a user | No |
| `POST` | `/api/users/login` | Log in and receive a JWT | No |
| `GET` | `/api/users/me` | Get the current user's profile | Yes |
| `PUT` | `/api/users/me` | Update the current user's profile | Yes |
| `GET` | `/api/books` | List your books (`title`, `page`, `size`) | Yes |
| `GET` | `/api/books/{id}` | Get one of your books | Yes |
| `POST` | `/api/books` | Create a book | Yes |
| `PUT` | `/api/books/{id}` | Update one of your books | Yes |
| `DELETE` | `/api/books/{id}` | Delete one of your books | Yes |

Send the token as `Authorization: Bearer <token>`. Tokens expire after 24 hours. Requests to protected endpoints without a valid token return `403`.

Example body for creating or updating a book:

```json
{
  "title": "Clean Code",
  "author": "Robert C. Martin",
  "isbn": "9780132350884",
  "readingStatus": "READING",
  "format": "PHYSICAL",
  "available": true
}
```

* `readingStatus`: `READING`, `COMPLETED`, `TO_READ` or `WISHLIST`
* `format`: `EBOOK` or `PHYSICAL`
* `available`: optional; defaults to `true` on create and keeps its current value on update

With the application running, interactive documentation is available at `http://localhost:8080/swagger-ui.html`.

---

## 🚀 Getting Started Locally

### Prerequisites
* **Java Development Kit (JDK)**: `21`
* **Docker**, to run PostgreSQL with the included `compose.yaml` (or your own PostgreSQL instance)
* **Gradle**: no installation needed, the Gradle Wrapper is included (`./gradlew`)

### Installation & Execution

The commands below are for macOS and Linux.

1. **Clone the repository:**
   ```bash
   git clone https://github.com/fernandogcabal/api-sistema-biblioteca.git
   cd api-sistema-biblioteca
   ```

2. **Create your `.env` file:**
   ```bash
   cp .env.example .env
   ```
   Set `POSTGRES_PASSWORD` and `JWT_SECRET` (at least 32 characters; you can generate one with `openssl rand -base64 32`). `.env` is ignored by Git: never commit it.

3. **Start PostgreSQL:**
   ```bash
   docker compose up -d
   ```
   This creates the `bibliotecadb` database. If you use your own PostgreSQL instance, create the database yourself and adjust the `POSTGRES_*` values in `.env`.

4. **Load the variables and run the application:**
   ```bash
   set -a; source .env; set +a
   ./gradlew bootRun
   ```

The API will start at `http://localhost:8080`. Flyway creates the tables on the first start (see [Database Migrations](#database-migrations)). CORS allows requests from the Angular dev server at `http://localhost:4200`.

### Production Profile

`application-prod.properties` is not included in the repository, so you must provide your own configuration for the `prod` profile. Keep `spring.jpa.hibernate.ddl-auto=validate`: Flyway applies the schema changes at startup, so nothing has to be run by hand on a new database.

### Database Migrations

The schema is defined by versioned SQL files in `src/main/resources/db/migration`. At startup, Flyway runs the ones the database does not have yet and records them in the `flyway_schema_history` table. Hibernate then checks that the tables match the entities.

To change the schema, add a new file (`V2__description.sql`, `V3__...`). Never edit a migration that has already been applied: Flyway compares checksums and the application will not start.

**Databases created before Flyway was added** already have the tables but no history, so the application fails with `Found non-empty schema(s) ... but no schema history table`. Start it once with this variable to mark the database as being at V1 and keep its data:

```bash
SPRING_FLYWAY_BASELINE_ON_MIGRATE=true ./gradlew bootRun
```

For a deployed application, set the same variable for its first start only. The existing tables must already match V1. In particular, databases created before optimistic locking was added need this first:

```sql
ALTER TABLE books ADD COLUMN version bigint DEFAULT 0 NOT NULL;
```

---

## 🧪 Testing

To run the service unit tests and the web layer tests (no database needed):

```bash
./gradlew test
```

To compile, test and package the application, as CI does:

```bash
./gradlew build
```

GitHub Actions runs the build on every pull request and on every push to `main`.

---

## 🔗 Related Frontend Project

This REST API serves as the backend service for the Angular single-page application:
* 🐙 **Frontend Repository:** [UI-SISTEMA-BIBLIOTECA](https://github.com/fernandogcabal/UI-SISTEMA-BIBLIOTECA)
