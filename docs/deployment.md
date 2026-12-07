# Deployment

## Requirements

- JDK 25
- Node.js 20.19+ or 22.12+
- PostgreSQL 16 (or Docker for the database)
- Maven wrapper is included (no separate Maven install needed)

Docker is optional — it is the fastest way to get PostgreSQL, but an existing local server works too.

## Run locally

### 1. Database

```bash
docker compose up -d postgres
```

This creates the `secretsanta` database with user `postgres` / password `postgres`, matching the defaults in `server/src/main/resources/application.properties`.

If you already have a local PostgreSQL instance, create a database named `secretsanta` and adjust credentials with `SPRING_DATASOURCE_*` environment variables.

### 2. Backend

```bash
cd server
./mvnw spring-boot:run
```

On Windows:

```powershell
cd server
.\mvnw.cmd spring-boot:run
```

The API starts on `http://localhost:8080`. Hibernate creates/updates tables on startup (`ddl-auto=update`), so no manual migration is needed.

The backend **refuses to start without a password pepper**. Email variables are optional for local work:

```text
PASSWORD_PEPPER=at-least-32-random-characters
MAIL_FROM=verified-sender@example.com
MAIL_FROM_NAME=Secret Santa Organizer
BREVO_API_KEY=your-brevo-api-key
FRONTEND_URL=http://localhost:5173
```

Set them in your shell or IDE run configuration. On PowerShell:

```powershell
$env:PASSWORD_PEPPER = "at-least-32-random-characters"
$env:MAIL_FROM = "verified-sender@example.com"
$env:BREVO_API_KEY = "xkeysib-..."
.\mvnw.cmd spring-boot:run
```

### 3. Frontend

```bash
cd frontend
npm install
cp .env.example .env
npm run dev
```

On Windows, copy with `Copy-Item .env.example .env`.

`.env` contains:

```text
PUBLIC_API_URL=http://localhost:8080
```

The app is available at `http://localhost:5173`. If `PUBLIC_API_URL` is omitted, the frontend calls the deployed Render API instead of your local backend.

### 4. Full stack with Docker

```bash
docker compose up --build
```

This starts PostgreSQL and the Spring Boot API on `http://localhost:8080`. The frontend is not included in Compose; run it separately with `npm run dev`.

## Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/secretsanta` | Database URL |
| `SPRING_DATASOURCE_USERNAME` | `postgres` | Database user |
| `SPRING_DATASOURCE_PASSWORD` | `postgres` | Database password |
| `DB_POOL_SIZE` | `3` | Hikari max pool size (prod profile) |
| `DB_POOL_MIN_IDLE` | `2` | Hikari min idle connections |
| `PASSWORD_PEPPER` | required | HMAC-SHA256 pepper for organizer passwords; ≥32 chars; never commit |
| `PASSWORD_PEPPER_VERSION` | `v1` | Version label stored with each password hash |
| `PASSWORD_PEPPER_PREVIOUS` | empty | Comma-separated `version:secret` pairs for pepper rotation |
| `PASSWORD_BCRYPT_COST` | `12` | BCrypt cost factor (4-31) |
| `MAIL_FROM` | empty | Verified sender address in Brevo |
| `MAIL_FROM_NAME` | `Secret Santa Organizer` | Sender display name |
| `BREVO_API_KEY` | empty | Brevo API v3 key (`xkeysib-...`) |
| `FRONTEND_URL` | demo / `http://localhost:5173` | Base URL for confirmation and reset links |
| `RATE_LIMIT_ENABLED` | `true` | Enable rate limiting |
| `RATE_LIMIT_CREATE_GAMES` | `5` | Games per hour and IP |
| `RATE_LIMIT_JOIN` | `10` | Joins per minute and IP |
| `RATE_LIMIT_ASSIGN` | `3` | Draws per minute and IP |
| `RATE_LIMIT_CONFIRM` | `20` | Confirmation attempts per minute and IP |
| `RATE_LIMIT_DELETE_PARTICIPANT` | `10` | Participant deletions per minute and IP |
| `RATE_LIMIT_DELETE_GAME` | `5` | Game deletions per minute and IP |
| `RATE_LIMIT_PASSWORD_RESET` | `5` | Password reset requests per 15 min and IP |
| `RATE_LIMIT_PASSWORD_RESET_CONFIRM` | `10` | Password reset confirmations per minute and IP |
| `UNCONFIRMED_RETENTION_DAYS` | `7` | Days after confirmation expiry before unconfirmed participant deletion |
| `RETENTION_CRON` | `0 30 3 * * *` | Cron for unconfirmed-participant cleanup |
| `PUBLIC_API_URL` | deployed backend | Frontend API base URL |

## Docker Compose notes

`docker compose up` requires `PASSWORD_PEPPER` to be set in your environment:

```bash
export PASSWORD_PEPPER="at-least-32-random-characters"
docker compose up
```

Without it, the `app` container will fail to start. The database password defaults to `postgres` for local development only; override with `POSTGRES_PASSWORD` for any non-local deployment.

`BREVO_API_KEY` must be an API v3 key (starts with `xkeysib-`). The SMTP key (`xsmtpsib-`) is rejected by the HTTP API.
