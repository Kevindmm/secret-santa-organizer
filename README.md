# Secret Santa Organizer

Full-stack application for organizing Secret Santa gift exchanges. A game is created with a budget and a date, participants join with a share code, and the backend performs a fair random draw and emails each participant their assigned person.

There are no user accounts: the game code is the only way into a game, and an organizer password chosen at creation protects the draw and deletions. The creator also provides an owner email, used only to recover that password. The project is split into a SvelteKit frontend and a Spring Boot API, with PostgreSQL as the database.

## Live demo

**https://secret-santa-organizer-delta.vercel.app/**

The frontend is hosted on Vercel, the API on Render and the database on Supabase. No sign-up is needed: create a game, share the code and join from another device. The free backend sleeps after 15 minutes idle, so the first request may take up to a minute; the status indicator in the header shows when it is awake.

## Stack

| Layer | Technology |
| --- | --- |
| Frontend | SvelteKit 2, Svelte 5, Vite, native CSS |
| Backend | Spring Boot 4, Java 25, Maven |
| Database | PostgreSQL 16 (Supabase in the live demo) |
| Email | Brevo HTTP API |
| Containers | Docker and Docker Compose |

## Project structure

```text
.
├── frontend/            SvelteKit application
├── server/              Spring Boot API
├── Dockerfile           Backend image
├── docker-compose.yml   PostgreSQL + backend
└── README.md
```

## How it works

### Frontend

The UI is a single page with two tabs:

1. **Unirme**: sends `POST /api/games/{code}/participants` with the participant data and wishlist. It is the default tab, because most visitors arrive with a code. The participant stays pending until they open the confirmation link sent by email.
2. **Crear intercambio**: sends `POST /api/games` with the name, budget, date, organizer password and owner email, then shows the generated share code plus WhatsApp and copy-link buttons. The invitation link uses `/#codigo=...`, so the code stays out of server logs and referrers; opening it selects the join tab, prefills the code and focuses the name field. The same share controls appear in the Santa panel once the full code is entered.

The Santa panel is a modal opened from the header. It loads the participants of a game with `GET /api/games/{code}/participants`, shows masked email addresses with their state (`Sin confirmar`, `Confirmado` or `Asignado`), and runs the draw with `POST /api/games/{code}/assign`. Listing participants needs only the game code. Drawing requires the organizer password in `X-Game-Password`; legacy games without a hash still draw directly. Removing a participant or deleting the whole game also asks for the password in the same header. Every password gate (draw, delete participant, delete game) is an overlay, so the panel never navigates away, and when the game has an owner email each one offers `He olvidado la contraseña`, which opens a recovery overlay and sends a reset link to that address. The refresh button reloads the list, and it also reloads when the tab regains focus, so confirmations made meanwhile appear without reopening the panel.

The confirmation link from the email opens `/confirmar?token=...`. That page calls `POST /api/participants/confirm` and shows whether the address was verified, the link expired or the draw already happened. The password reset link opens `/recuperar#token=...` (the fragment stays out of server logs and referrers), where the owner chooses a new password.

The API base URL is read from `PUBLIC_API_URL` (see `frontend/src/lib/config.js`). If it is not defined, the app points to the deployed Render backend, so a local frontend must set it explicitly. Styling is plain CSS; no Tailwind or UI framework is used.

A small status widget in the header polls `/actuator/health` on page load and shows three states: backend asleep or unreachable, API up but database down, and everything healthy.

### Santa sleigh animation (v2)

The header shows a Santa sleigh flying continuously from left to right across the full screen. It was rewritten in v2.0 to use the **Web Animations API** (`Element.animate`) instead of GSAP/MotionPath:

- 4 spline-traced lanes cover ~6%–96% of the viewport height, one pass every ~16 seconds, infinite loop
- Santa always faces forward, never flies backward, no `yoyo`, no rotation beyond a subtle nose tilt (±8°)
- The reset happens completely off-screen, so there is no visible teleportation between passes
- A particle trail follows behind the sleigh, animated as a pool of DOM elements (no canvas, no per-frame main-thread work)
- `paused` freezes Santa in view; `prefers-reduced-motion` parks Santa and disables the trail
- SSR-safe, cleans up on unmount, no duplicate timelines

### Languages

The interface is available in Spanish and English. Spanish is the default and the fallback. On the first visit the server picks the language from the `locale` cookie or, if it is missing, from the browser's `Accept-Language` header, and renders `<html lang="...">` accordingly, so there is no flash of the wrong language. The `EN` / `ES` toggle in the header switches instantly without a reload and stores the choice in the same cookie and in `localStorage`.

Translations live in `frontend/src/lib/i18n/messages/es.json` and `en.json` as flat key/value dictionaries. Components call `t('key', { placeholder })` from `frontend/src/lib/i18n`; legacy-mode components use `$translator(...)` so their templates react to the toggle. Adding a string means adding the key and its placeholders to both files; `npm run check` fails if the dictionaries drift apart. API errors and validation messages also follow the language selected in the app through the `Accept-Language` request header (Spanish by default, English when requested), and the response echoes it in `Content-Language`. Confirmation and assignment emails use the language each participant had selected when they joined, not the organizer's language at draw time; legacy participants without a stored language receive Spanish. Password reset emails follow the language of the reset request. The UI still maps known API failures to translated messages.

### Backend

The backend follows a conventional layered structure:

```text
controller -> service -> repository -> PostgreSQL
```

- `GameController` exposes the game and participant REST endpoints.
- `PasswordResetController` confirms a password reset from the emailed token.
- `ParticipantController` confirms a participant from the double opt-in token.
- `GameService` contains the business rules: game creation, participant registration and confirmation, participant deletion, game deletion, listing, password recovery and the draw.
- `GameRepository` and `ParticipantRepository` are Spring Data JPA repositories.
- `EmailService` sends the confirmation, assignment and password reset emails through the Brevo HTTP API.
- `GlobalExceptionHandler` maps domain exceptions to HTTP status codes.

### Organizer password

Every new game is created with a password chosen by its creator (6 to 128 characters). The application does not store the password or a plain BCrypt hash: it first applies HMAC-SHA256 with a server-side pepper and BCrypt-encodes the Base64 result, so each stored value is versioned (`v1:$2a$12$...`) and includes a unique random salt. The pepper lives only in the server environment, never in the database, the browser or the logs. The API never returns the password, so other organizers must receive it separately.

The password is required in the `X-Game-Password` header for:

- running the draw: `POST /api/games/{gameId}/assign`;
- removing a participant: `DELETE /api/games/{gameId}/participants/{participantId}`;
- deleting the game: `DELETE /api/games/{gameId}`.

Joining, listing participants and confirming an email do not need it. The Santa panel asks for the password before drawing; there is no typed confirmation anymore. A wrong or missing password returns `403` with `{"error":"La contraseña de organizador no es correcta."}`.

Games created before this feature have `admin_password_hash = null`. They keep working without a password for the draw and deletions, so an upgrade does not lock anyone out of an existing game; they also have no owner email, so they cannot use password recovery.

### Password pepper and rotation

Passwords are hashed exclusively in the backend. The frontend sends the password over HTTPS and never hashes it in the browser: a client-side hash would become the effective password and would be vulnerable to pass-the-hash.

The backend reads `PASSWORD_PEPPER` (at least 32 random characters) from the environment. It applies HMAC-SHA256 to the password with that pepper, Base64-encodes the 32-byte result (44 characters, so BCrypt's 72-byte limit cannot truncate it) and passes it to BCrypt with cost 12. The stored value is versioned, for example `v1:$2a$12$...`; the version identifies which pepper was used. The pepper is never written to the database, returned by the API, sent to the browser or logged.

The application fails at startup when the pepper is missing, shorter than 32 characters or malformed. This is intentional: a silent fallback would produce hashes that cannot be verified later, or weaker ones.

Render does not provide HashiCorp Vault. Use a Render environment secret named `PASSWORD_PEPPER` (or the equivalent secret store of your platform). Generate it once and keep a backup: losing it makes existing organizer passwords unverifiable.

To rotate the pepper:

1. Set `PASSWORD_PEPPER_VERSION` to the new label (for example `v2`) and `PASSWORD_PEPPER` to the new secret.
2. Move the previous pair to `PASSWORD_PEPPER_PREVIOUS` using `version:secret` syntax; separate multiple old peppers with commas. Use Base64 secrets so the values cannot contain the delimiters.
3. Deploy. Existing `v1:` hashes are still verified with the old pepper and are re-hashed with the current pepper the next time their organizer draws or deletes something successfully.

`PASSWORD_BCRYPT_COST` defaults to 12. Legacy hashes without a version prefix were created before the pepper and are still verified with plain BCrypt; they are upgraded on the next successful admin action.

### Password recovery

New games record the creator's email in `game.owner_email`. It is the only recovery channel, because there are no accounts: proving ownership means receiving the reset link.

1. The organizer sends `POST /api/games/{gameId}/password-reset` with `{"email":"..."}` from the Santa panel.
2. The API always answers `202` with no body, whether the game exists or the address matches. This avoids turning the endpoint into an account enumerator.
3. Only when the normalized address equals the stored owner email does the API create a random 32-byte token, store its SHA-256 hash (never the token), set a 1-hour expiry and email a link to `{FRONTEND_URL}/recuperar#token=...`. A new request invalidates the previous token, and a 2-minute cooldown prevents mailbox flooding.
4. The page calls `POST /api/password-reset/confirm` with `{"token":"...","newPassword":"..."}`. A valid token replaces the stored hash (re-encoded with the current pepper) and clears the token fields; an invalid or expired token returns `400`.

Anyone who knows the game code can request a reset, but only the owner's inbox receives the link. Legacy games, or games without an owner email, hide the option and cannot be recovered.

### Privacy and data protection

The public page `/privacidad` (ES/EN) explains the data model in plain language. Links appear in the footer and next to the email fields.

- The organizer who creates an exchange is the data controller. The app stores participant names, addresses, optional wishlists, confirmation state and language, plus the game's owner email and the BCrypt hash of its organizer password.
- The legal basis is the service itself, consent for the confirmation email, and legitimate interest for temporary in-memory IPs used by the rate limiter. There are no analytics, advertising or tracking cookies; only the language preference is stored in a cookie and `localStorage`.
- Emails are delivered through Brevo, data is stored in Supabase/PostgreSQL, and the backend and frontend run on Render and Vercel. The page names these processors and the rights available under the GDPR, including contacting the AEPD.
- Unconfirmed participants are deleted by a scheduled job 7 days after their confirmation link expires (`app.retention.unconfirmed-days`). Confirmed data stays until the organizer deletes the game. The schedule only runs while the backend is awake, so cleanup is best-effort on the free Render tier.
- The page is an informative baseline, not legal advice. A commercial or large-scale deployment should review it with a professional and add a real contact address for the controller.

### Double opt-in

A join does not put the address in the draw immediately:

1. `POST /api/games/{gameId}/participants` stores the participant with `confirmed = false` and a random 32-byte token, valid for 48 hours.
2. Brevo sends a confirmation email with a link to `{FRONTEND_URL}/confirmar?token=...`.
3. The page calls `POST /api/participants/confirm` with `{"token":"..."}`. Only then is the participant marked as confirmed.

The join response reports what happened: `CONFIRMATION_SENT`, `ALREADY_PENDING` (the previous email was sent less than two minutes ago) or `EMAIL_FAILED`. Repeating the join for the same unconfirmed address sends a new link after the cooldown and also lets the person fix their name or wishlist. Repeating it for a confirmed address is a duplicate and returns `409`.

Only confirmed participants enter the draw, and they are also the ones counted against the minimum of three. Joins and confirmations are rejected with `409` once the draw is done, because a late participant would never receive an assignment. Reopening a used confirmation link is idempotent and shows success again.

### The draw

The draw uses Sattolo's algorithm, which produces a random cyclic permutation. This guarantees that:

- no participant is assigned to themselves;
- every participant appears exactly once as a receiver;
- the result is produced on the first attempt, without retry loops.

Once the draw is done, the game is marked as assigned and participants can no longer be deleted, so the existing pairs stay consistent. Deleting the whole game is still allowed: the assignments already live in the participants' inboxes, and the organizer may want to clean up.

### Email safety

- Full email addresses are never returned by the API; `ParticipantDTO` masks them (for example `an***@test.com`).
- Logs use masked addresses plus the `messageId` that Brevo returns for each accepted message, which can be searched in the Brevo dashboard.
- User-provided names and wishlists are HTML-escaped before being inserted into the email.
- Confirmation and assignment emails use the language stored with the participant at join time (`preferred_language`). Existing participants without it, or joins without a language header, receive Spanish; the organizer's language at draw time does not override it.
- Password reset emails are sent only to the stored owner address and use the language of the reset request.
- The Brevo payload is built with Jackson, so quotes or line breaks cannot break the JSON.
- Emails are sent in parallel through HTTPS requests; the API key is never logged.
- Rate limits (including the password reset request and confirmation) and a maximum of 100 participants per game reduce abuse of the email flow.

If `MAIL_FROM` or `BREVO_API_KEY` is missing, the application still starts and the draw still works, but no email is sent. The problem is logged at startup and the draw response reports how many messages the mail provider accepted, so the UI never claims delivery when nothing was sent.

| Startup state | Log | Draw response |
| --- | --- | --- |
| `MAIL_FROM` and `BREVO_API_KEY` set | `Email delivery enabled. sender=...` | Real count accepted by Brevo |
| `MAIL_FROM` empty, key set | `Email delivery misconfigured: MAIL_FROM is not set` | `emailsDispatched: 0` |
| `BREVO_API_KEY` is an SMTP key | `Email delivery misconfigured: ... SMTP key ...` | `emailsDispatched: 0` |
| No `BREVO_API_KEY` | `Email delivery disabled` and simulated emails | `emailsDispatched: 0` |

Without credentials, local runs simply skip delivery: the draw succeeds and the console prints the pair that would have been sent.

## API

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/games` | Global totals only: number of games and participants |
| `POST` | `/api/games` | Create a game with its organizer password and owner email, and return the share code |
| `POST` | `/api/games/{gameId}/participants` | Join a game; starts the email confirmation |
| `POST` | `/api/participants/confirm` | Confirm an address with the token from the email |
| `GET` | `/api/games/{gameCode}/participants` | List participants with masked emails, status, and whether the draw needs a password or offers recovery |
| `POST` | `/api/games/{gameId}/assign` | Run the draw and return how many emails Brevo accepted (`emailsDispatched`) out of `participants` (`X-Game-Password` required unless the game has no hash) |
| `POST` | `/api/games/{gameId}/password-reset` | Request a recovery email; always answers `202` and only emails the stored owner |
| `POST` | `/api/password-reset/confirm` | Set a new password with the token from the recovery email |
| `DELETE` | `/api/games/{gameId}/participants/{participantId}` | Remove a participant before the draw (`X-Game-Password` required) |
| `DELETE` | `/api/games/{gameId}` | Delete a game and all its participants (`X-Game-Password` required) |

Game codes are 8 characters, uppercase. Requests and responses use JSON. Send `Accept-Language: es` or `Accept-Language: en` to choose the language of error and validation messages; without the header, or with an unsupported language, the API answers in Spanish and returns the chosen language in `Content-Language`. When joining, the same header is stored with the participant and selects the language of their confirmation and assignment emails. The password reset email uses the language of the reset request.

Quick check once the backend is running:

```bash
curl -X POST http://localhost:8080/api/games \
  -H "Content-Type: application/json" \
  -d '{"name":"Test","maxPrice":10,"exchangeDate":"2026-12-24","adminPassword":"santa-2026","ownerEmail":"owner@example.com"}'
```

## Requirements

- JDK 25
- Node.js 20.19+ or 22.12+
- PostgreSQL 16, or Docker for the database
- Maven is not required: the Maven wrapper is included

Docker is optional. It is the fastest way to get PostgreSQL, but an existing local server works too.

## Run locally

### 1. Database

Start PostgreSQL with Docker:

```bash
docker compose up -d postgres
```

This creates the database `secretsanta` with user `postgres` and password `postgres`, matching the defaults in `server/src/main/resources/application.properties`.

If you already have a local PostgreSQL instance, create a database named `secretsanta` and adjust the credentials with the `SPRING_DATASOURCE_*` environment variables.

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

The API starts on `http://localhost:8080`. Locally, Hibernate creates or updates the tables on startup, so no manual migration is needed. In the production profile, `schema.sql` owns the schema and applies idempotent `ALTER TABLE ... IF NOT EXISTS` statements, so an existing Supabase database is upgraded without losing data.

The backend refuses to start without a password pepper. Email delivery and link variables are optional for local work:

```text
PASSWORD_PEPPER=at-least-32-random-characters
MAIL_FROM=verified-sender@example.com
MAIL_FROM_NAME=Secret Santa Organizer
BREVO_API_KEY=your-brevo-api-key
FRONTEND_URL=http://localhost:5173
```

`PASSWORD_PEPPER` is required in every environment; use a random value of at least 32 characters and never commit it. `FRONTEND_URL` is the base used to build the double opt-in and password reset links. In production it defaults to the deployed demo, so set it if the frontend lives somewhere else. Locally it defaults to `http://localhost:5173`. Without the email variables the API still starts and simulates email delivery.

Set them in your shell or in the run configuration of your IDE. On PowerShell:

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

On Windows, copy the file with `Copy-Item .env.example .env`.

`.env` contains:

```text
PUBLIC_API_URL=http://localhost:8080
```

The app is available at `http://localhost:5173`.

If `PUBLIC_API_URL` is omitted, the frontend calls the deployed Render API instead of your local backend. Keep it set while developing.

### 4. Tests and checks

```bash
cd server
./mvnw test
```

Backend tests use an in-memory H2 database and do not require PostgreSQL. They cover the draw and its password, the organizer password, password recovery and tokens, double opt-in and confirmation tokens, deletions, email formatting, the Brevo integration (with HTTP mocked), rate limits, masking and the health endpoint.

```bash
cd frontend
npm run check
npm run build
```

`npm run check` runs `svelte-check` and reports type and accessibility issues.

### 5. Full backend stack with Docker

```bash
docker compose up --build
```

This starts PostgreSQL and the Spring Boot API on `http://localhost:8080`. The frontend is not included in the Compose file; run it separately with `npm run dev`.

### Local troubleshooting

| Symptom | Likely cause |
| --- | --- |
| `Connection refused` on `localhost:5432` | PostgreSQL is not running; start it with `docker compose up -d postgres` |
| `Port 8080 is already in use` | Another process owns the port; stop it or run with `--server.port=8081` and update `PUBLIC_API_URL` |
| The UI shows no participants | The frontend points to Render; check `PUBLIC_API_URL` in `frontend/.env` |
| CORS error in the browser | The frontend origin is not allowed in `CorsWebConfig`; localhost is allowed by default |
| Draw returns `emailsDispatched: 0` | `MAIL_FROM` or `BREVO_API_KEY` is missing or invalid; the startup log explains which one |
| Deletion or draw returns HTTP 403 | The organizer password is missing or wrong; legacy games without a password never return 403 |
| The API fails at startup with `PASSWORD_PEPPER` | The pepper is missing, shorter than 32 characters or has an invalid version; set a random secret of at least 32 characters |
| Confirmation link says it expired | Tokens last 48 hours; join again to receive a new one |
| Draw returns HTTP 409 | The game was already drawn; create a new game to test again |

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/secretsanta` | Database URL |
| `SPRING_DATASOURCE_USERNAME` | `postgres` | Database user |
| `SPRING_DATASOURCE_PASSWORD` | `postgres` | Database password |
| `DB_POOL_SIZE` | `3` | Hikari maximum pool size (production profile) |
| `DB_POOL_MIN_IDLE` | `2` | Hikari minimum idle connections |
| `PASSWORD_PEPPER` | required | HMAC-SHA256 pepper for organizer passwords; at least 32 random characters; never commit |
| `PASSWORD_PEPPER_VERSION` | `v1` | Version label stored with each password hash |
| `PASSWORD_PEPPER_PREVIOUS` | empty | Comma-separated `version:secret` pairs kept valid during pepper rotation |
| `PASSWORD_BCRYPT_COST` | `12` | BCrypt cost factor for organizer passwords (4-31) |
| `MAIL_FROM` | empty | Verified sender address in Brevo |
| `MAIL_FROM_NAME` | `Secret Santa Organizer` | Sender display name |
| `BREVO_API_KEY` | empty | Brevo API v3 key (`xkeysib-...`) |
| `FRONTEND_URL` | demo / `http://localhost:5173` | Base URL for confirmation and password reset links |
| `RATE_LIMIT_ENABLED` | `true` | Enable or disable rate limiting |
| `RATE_LIMIT_CREATE_GAMES` | `5` | Games per hour and IP |
| `RATE_LIMIT_JOIN` | `10` | Joins per minute and IP |
| `RATE_LIMIT_ASSIGN` | `3` | Draws per minute and IP |
| `RATE_LIMIT_CONFIRM` | `20` | Confirmation attempts per minute and IP |
| `RATE_LIMIT_DELETE_PARTICIPANT` | `10` | Participant deletions per minute and IP |
| `RATE_LIMIT_DELETE_GAME` | `5` | Game deletions per minute and IP |
| `RATE_LIMIT_PASSWORD_RESET` | `5` | Password reset requests per 15 minutes and IP |
| `RATE_LIMIT_PASSWORD_RESET_CONFIRM` | `10` | Password reset confirmations per minute and IP |
| `UNCONFIRMED_RETENTION_DAYS` | `7` | Days after the confirmation link expires before an unconfirmed participant is deleted |
| `RETENTION_CRON` | `0 30 3 * * *` | Cron for the unconfirmed-participant cleanup |
| `PUBLIC_API_URL` | deployed backend | Frontend API base URL |

Secrets such as `PASSWORD_PEPPER`, `MAIL_FROM` and `BREVO_API_KEY` are read from environment variables and must never be committed. The repository only contains empty defaults.

### Gitignore coverage

The root `.gitignore` and `frontend/.gitignore` exclude:

- All `.env` files (except `.env.example` and `.env.test`, which are templates only)
- All `.log` files (build logs, test logs, runtime logs)
- `server/target/` and build output
- `frontend/node_modules/`, `.svelte-kit/`, `dist/`, `build/`, `.vercel`
- `.agents/`, `skills-lock.json`, `opencode.json` (local tooling files)

`BREVO_API_KEY` must be an API v3 key, which starts with `xkeysib-`. The SMTP key (`xsmtpsib-`) is a different credential and is rejected by the HTTP API. The startup log reports the SMTP key mistake without printing the key.

## Security

### Credentials never committed

- `.gitignore` excludes all `application*.properties`, `application*.yml`, `application*.yaml` files — none are tracked in git, so real database or email credentials cannot be accidentally committed.
- `.env` files (except `.env.example` / `.env.test` templates) are excluded from both root and frontend `.gitignore`.
- All `.log` files are excluded.
- `PASSWORD_PEPPER` (≥32 random characters) is **required** at startup; the application refuses to start without it. It must be set as an environment variable, never hardcoded.

### Docker Compose

`docker compose up` requires `PASSWORD_PEPPER` to be set in your environment:

```bash
export PASSWORD_PEPPER="at-least-32-random-characters"
docker compose up
```

Without it, the `app` container will fail to start. The database password defaults to `postgres` for local development only; override with `POSTGRES_PASSWORD` for any non-local deployment.

### Security invariants

- Organizer password: HMAC-SHA256 with pepper + BCrypt (cost 12), versioned `v1:$2a$...`. Sent as `X-Game-Password` header, never stored in localStorage, never returned by the API.
- Draw and deletions require `X-Game-Password` (403 if missing/wrong); legacy games with `admin_password_hash = null` draw without password and cannot recover.
- `GET /api/games` returns only global totals (games, participants) — no game codes or per-game details, preventing enumeration.
- Password recovery: owner email only, 202 always (no enumeration), SHA-256 token hash, 1-hour expiry, 2-minute cooldown, link via `/recuperar#token=` fragment.
- Emails masked in API responses and logs (`an***@test.com`); names/wishlists HTML-escaped in emails; Brevo key never logged.
- Rate limits in memory per IP + endpoint, including password reset requests and confirmations.
- CORS restricted to `secret-santa-organizer*.vercel.app` and localhost patterns; credentials disabled.

This README is an informative baseline, not legal advice. Review with a professional before commercial use.

## Health endpoints

- `GET /actuator/health`: full status, including the database.
- `GET /actuator/health/liveness`: process status only, without database access.

`/actuator/health` returns `UP` only when the application and the database are healthy. The frontend uses it to show the connection status.

## Design decisions and limitations

- There are no user accounts. A game code lets anyone join, list participants or request a password reset; running the draw and deleting data require the organizer password chosen at creation. Anyone who receives the password can run the draw or delete data, so share it privately. The Santa panel asks for it before drawing, but the check is enforced by the API, not only by the UI.
- Password recovery proves ownership through the owner email stored at creation. The request endpoint always answers `202`, and only a matching owner receives a single-use link that expires after one hour; the token is stored as a SHA-256 hash. Legacy games and games without an owner email cannot recover. The owner email is never returned by the API.
- Organizer passwords are protected with a server-side pepper (HMAC-SHA256) before BCrypt, and the stored hash is versioned (`v1:$2a$...`). The pepper is required from the environment, never stored or logged, and can be rotated with `PASSWORD_PEPPER_VERSION`/`PASSWORD_PEPPER_PREVIOUS`; old hashes are re-hashed after the next successful admin action.
- Confirmation tokens are single-purpose, random and expire after 48 hours. They are stored as plain values so the emailed link can be resolved with one indexed lookup; they cannot be used to read participant data.
- Emails are verified with a free double opt-in: only addresses that open the emailed link enter the draw. This proves access to the mailbox without depending on a paid validation API.
- Rate limits are stored in memory, so they reset when the backend restarts and are not shared between multiple instances. This is acceptable for the current single-instance deployment; a shared store such as Redis is the natural next step if Render scales out.
- `GET /api/games` returns only global totals (number of games and participants), with no names, dates, statuses or share codes. It therefore cannot be used to enumerate or draw games.
- `(game_id, email)` is unique at the database level (`ux_participant_game_email`), so two simultaneous joins cannot create duplicate rows. If the unique index rejects a concurrent insert, the API answers `ALREADY_PENDING` instead of failing with a 500.
- Unconfirmed participants are cleaned up by a scheduled job, but Render's free tier sleeps. The job runs on the next wake-up after the cron time; confirmed data is only removed when the organizer deletes the game.

## License

Apache License 2.0. See `LICENSE`.
