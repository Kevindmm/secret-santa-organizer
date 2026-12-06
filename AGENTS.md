# AGENTS.md

Secret Santa organizer: SvelteKit frontend plus a Spring Boot API. There are no user accounts; the 8-character game code is the access key. `README.md` documents the product and security model. This file records the things that are easy to get wrong.

## Layout

- `frontend/` — SvelteKit 2, Svelte 5, Vite, plain CSS. Deploys to Vercel.
- `server/` — Spring Boot 4, Java 25, Maven wrapper. Deploys to Render; PostgreSQL/Supabase in production.
- No CI workflow, linter or formatter. Local checks are the gate.
- Direct pushes to `main` are accepted and auto-deploy both apps.

## Commands (Windows/PowerShell)

`java` is not on PATH and `JAVA_HOME` is empty in this workspace. Set it explicitly or Maven fails:

```powershell
$env:JAVA_HOME='C:\Users\kev\.jdks\openjdk-25.0.1'
cd server
.\mvnw.cmd test
.\mvnw.cmd test -Dtest=GameServiceTest
.\mvnw.cmd test -Dtest=GameServiceTest#methodName
.\mvnw.cmd spring-boot:run
```

Frontend (Node 20.19+ or 22.12+; `.npmrc` sets `engine-strict=true`):

```powershell
cd frontend
npm install
npm run check   # svelte-kit sync + svelte-check; keep 0 errors/warnings
npm run build
npm run dev
```

- Backend tests use in-memory H2 and need no PostgreSQL. Rate limits are disabled in tests.
- `docker compose up -d postgres` starts the local `secretsanta` database (`postgres`/`postgres`, port 5432).
- Production testing: you are authorized to probe and test the deployed Render API through the frontend (joins, draws, confirmations, password resets). Keep in mind the API has in-memory rate limits (5 game creations/hour per IP, etc.) and plan tests accordingly so they don't exhaust the budget. Prefer local tests first; only hit Render for the final production validation.
- If `PUBLIC_API_URL` is unset, the frontend silently calls the deployed Render API (`src/lib/config.js`). For local work, copy `frontend/.env.example` to `frontend/.env` and set `PUBLIC_API_URL=http://localhost:8080`.

## Backend

- Flow: `controller -> service -> repository`; controllers return DTOs only.
- `GameService` owns join/confirm/draw/delete rules. `GlobalExceptionHandler` maps domain exceptions to status codes and resolves their public text from `messages.properties` (Spanish default) or `messages_en.properties`. Domain exceptions implement `LocalizedException`; keep internal `super(...)` diagnostics in English.
- API locale comes from `Accept-Language` (Spanish default), and responses set `Content-Language`. `application.properties` and the test properties both need `spring.messages.fallback-to-system-locale=false`; without it, a JVM with an English default picks `messages_en` for Spanish requests. Validation messages use `{validation.*}` keys and `ValidationConfig`'s locale-forcing interpolator.
- Draw uses Sattolo's algorithm, needs at least 3 confirmed participants, never self-assigns, and sets `assignmentsDone`. The draw requires the organizer password through `X-Game-Password`; legacy games with a null hash are exempt. Participant deletion is blocked after the draw; deleting the whole game is still allowed.
- Only confirmed participants enter the draw. Double opt-in uses a 32-byte token, 48-hour expiry and a 2-minute resend cooldown; confirmation is `POST /api/participants/confirm`.
- Local schema: Hibernate `ddl-auto=update`. Production schema: `ddl-auto=none` plus `server/src/main/resources/schema.sql`. A new column needs an idempotent `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` there in addition to the entity change.
- `game` stores recovery state: `owner_email`, `password_reset_token_hash` (SHA-256, 64 chars), `password_reset_expires_at`, `password_reset_sent_at`, plus the `idx_game_password_reset_token` index. Keep the entity annotations and `schema.sql` in sync; legacy rows stay null and cannot recover.
- `participant` has a unique `(game_id, email)` index (`ux_participant_game_email`). Emails are normalized to lowercase before insert; keep the entity annotation and `schema.sql` index in sync. A duplicate insert during a concurrent join is caught and returned as `ALREADY_PENDING`.
- `ParticipantRetentionService` deletes unconfirmed participants once their confirmation link has been expired for `app.retention.unconfirmed-days` (default 7), via the daily `app.retention.cron`. Confirmed rows and legacy rows without an expiry are kept. The schedule only runs while the process is awake, so cleanup is best-effort on Render's free tier.
- CORS is configured in two places: `config/CorsWebConfig.java` for `/api/**` and `management.endpoints.web.cors.*` in `application.properties` (mirrored in test properties). Both use the `secret-santa-organizer*.vercel.app` and localhost patterns; do not widen actuator to every Vercel app. `/api/**` does not use cookies, so credentials are disabled.
- Email goes through the Brevo HTTP API, not SMTP. Missing or invalid mail config must not break startup or the draw; the draw response reports `emailsDispatched`. Keep `EmailConfig.java` even though `EmailService` uses Brevo HTTP.
- `Participant.preferredLanguage` is stored at join time from `Accept-Language` (`en` or `es`; null/legacy falls back to Spanish). Confirmation and assignment email copy lives in `EmailCopy`; assignment emails use the giver's stored language, not the organizer's draw-time locale. Password reset copy is also in `EmailCopy` and uses the reset request language. `schema.sql` must keep the `preferred_language` column.
- Passwords are hashed only in `PasswordConfig`/`PepperedPasswordEncoder`. The encoder applies HMAC-SHA256 with `PASSWORD_PEPPER`, Base64-encodes the 32-byte result and then BCrypt-hashes it (cost `PASSWORD_BCRYPT_COST`, default 12). Stored hashes are versioned (`v1:$2a$...`); never hash in the browser, send the pepper to the client or log it. `PASSWORD_PEPPER` is required (32+ random characters) and startup fails without it. Rotation uses `PASSWORD_PEPPER_VERSION` plus comma-separated `version:secret` entries in `PASSWORD_PEPPER_PREVIOUS`; `upgradeEncoding` triggers a lazy re-hash after the next successful admin action. Legacy unversioned hashes still verify with plain BCrypt.

## Security invariants

- Organizer password: HMAC-SHA256 pepper then BCrypt, sent as `X-Game-Password`, required for `POST /api/games/{id}/assign`, `DELETE /api/games/{id}/participants/{pid}` and `DELETE /api/games/{id}`. Legacy games have `admin_password_hash = null` and need no password.
- Draw and deletions are API-enforced; the old typed `CONFIRMO`/`CONFIRM` UI check was removed. A missing or wrong password returns `403`.
- Password recovery has no accounts: the creator's email is stored at game creation (`owner_email`), and only that inbox can complete a reset. `POST /api/games/{id}/password-reset` always returns `202`, even for unknown games or non-owner addresses, to avoid enumeration. A match creates a 32-byte token whose SHA-256 hash is stored with a 1-hour expiry; a new request invalidates the previous token and a 2-minute cooldown applies. The link uses `/recuperar#token=...` so the token stays out of server logs and referrers; the page still accepts the query form for old links. `POST /api/password-reset/confirm` re-hashes the new password with the current pepper and clears the token fields. Legacy games and games without an owner email cannot recover.
- `GET /api/games` must NOT return game codes or per-game details, only global totals (games and participants). Per-game summaries would let anyone enumerate active exchanges.
- Never store the organizer password in `localStorage`, return it from the API, or return `owner_email`.
- Mask emails in API responses and logs (`an***@test.com`); HTML-escape names/wishlists in emails; never log the Brevo key or full addresses.
- Production logging keeps `org.hibernate.orm.connections.pooling` and `com.zaxxer.hikari.pool.HikariPool` at `WARN` because their INFO lines print the JDBC URL and username. Never log `spring.datasource.url` or datasource credentials.
- 100 participants per game; email-triggering endpoints are rate-limited in `RateLimitFilter`, including password reset requests and confirmations. Limits live in memory per instance and reset on restart. `clientIp` takes the last `X-Forwarded-For` hop because the Render edge appends the address it saw; earlier hops are client-supplied, and malformed values fall back to `getRemoteAddr()`.

## Frontend

- Mixed Svelte styles: `BackendStatus.svelte`, `LanguageToggle.svelte` and `routes/+layout.svelte` use runes; `ChristmasLayout`, both forms, `SantaPanel` and `TabNavigation` are legacy (`export let`, `createEventDispatcher`, `on:click`). Match each file's existing style; `on:click` is not allowed in a runes component.
- i18n is custom, with no library. All user-facing copy lives in flat-key `frontend/src/lib/i18n/messages/es.json` and `en.json`; add every key and placeholder to both; never hardcode UI strings. `npm run check` runs `scripts/check-i18n.js`, which fails on key or placeholder drift.
- In legacy-mode components (`export let`), translate templates with `$translator('key', { param })`, not `t()`. Svelte compiles direct `t()` calls there inside `untrack()`, so the template would keep the old language after a toggle. `t()` is tracked in runes components and in plain route pages without `export let`; `$translator` also works there. Keep the `translator` store in `lib/i18n/index.svelte.js` notified whenever the locale changes.
- `es` is the source, fallback and default locale: a missing English key silently renders Spanish.
- SSR locale flow must stay in sync: `hooks.server.js` reads the `locale` cookie or `Accept-Language`, `+layout.server.js` passes `data.locale`, `+layout.svelte` calls `initLocale`, and `app.html` contains the `<html lang="%lang%">` placeholder replaced by the hook.
- The choice persists in the `locale` cookie and `localStorage`; the header `LanguageToggle` switches instantly through a module `$state`.
- UI copy is EN/ES. Use `apiFetch` from `$lib/api` for every API request so the selected locale is sent as `Accept-Language`; do not call `fetch` directly. Backend errors and validation follow that header (Spanish default). Confirmation and assignment emails follow the language stored with each participant at join time (Spanish for legacy rows); password reset emails follow the reset request language. The UI still maps known failures to translated generic messages (for example join `409`) instead of displaying server text.
- The create form collects the organizer password and owner email. Password recovery is requested from the Santa panel and completed at `frontend/src/routes/recuperar/+page.svelte`; the `He olvidado la contraseña` link appears in every organizer-password gate (draw, delete participant, delete game) whenever the participants response reports `recoveryAvailable`.
- `/privacidad` is a plain route with the ES/EN privacy notice (controller, data, legal basis, retention, processors, rights, security). Footer links to it; the create and join email fields link to it. Keep the retention copy in sync with `app.retention.unconfirmed-days` and the `ParticipantRetentionService` job. It is an informative baseline, not legal advice, and should be reviewed before commercial use.
- API base URL comes from `PUBLIC_API_URL` via `$env/dynamic/public`. Styling is plain CSS and mobile-first; do not add a UI framework.

## Product rules

- Default tab is join (`Unirme`), then create exchange.
- The Santa panel opens from the header with only the game code, lists masked participants and their status, refreshes on focus, and runs the draw after the organizer password is entered. When the game has an owner email, every password gate (draw, delete participant, delete game) offers `He olvidado la contraseña`; the reset link goes to the owner's inbox.
- Deletions open a separate password gate and always require typing the password; it is not prefilled or remembered. The gate is a roomy overlay, not a new page, so the panel stays a single page.
- Legacy games without a password hash draw directly and hide password recovery.
