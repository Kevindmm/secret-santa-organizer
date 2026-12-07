# Secret Santa Organizer

Full-stack application for organizing Secret Santa gift exchanges. A game is created with a budget and a date, participants join with a share code, and the backend performs a fair random draw and emails each participant their assigned person.

There are no user accounts: the game code is the only way into a game, and an organizer password chosen at creation protects the draw and deletions.

## Live demo

**https://secret-santa-organizer-delta.vercel.app/**

Frontend on Vercel, API on Render, database on Supabase. No sign-up needed. The free backend sleeps after 15 minutes idle; the first request may take up to a minute.

## Stack

| Layer | Technology |
|---|---|
| Frontend | SvelteKit 2, Svelte 5, Vite, native CSS |
| Backend | Spring Boot 4, Java 25, Maven |
| Database | PostgreSQL 16 (Supabase in the live demo) |
| Email | Brevo HTTP API |
| Containers | Docker and Docker Compose |

## Project structure

```text
.
├── docs/            Detailed documentation (deployment, security, API, architecture)
├── frontend/        SvelteKit application
├── server/          Spring Boot API
├── Dockerfile       Backend image
├── docker-compose.yml  PostgreSQL + backend
├── LICENSE
└── README.md
```

## Quick start

```bash
# 1. Database
docker compose up -d postgres

# 2. Backend (set PASSWORD_PEPPER first — required)
cd server
export PASSWORD_PEPPER="at-least-32-random-characters"
./mvnw spring-boot:run

# 3. Frontend (new terminal)
cd frontend
npm install
cp .env.example .env
npm run dev
```

The app is at `http://localhost:5173`; the API at `http://localhost:8080`.

## Documentation

| Topic | Document |
|---|---|
| Deployment & environment variables | `docs/deployment.md` |
| Security invariants & pepper rotation | `docs/security.md` |
| API endpoints reference | `docs/api.md` |
| Design decisions & limitations | `docs/design-decisions.md` |

## Tests and checks

```bash
cd server
./mvnw test

cd frontend
npm run check
npm run build
```

## Architecture & How It Works

```
┌─────────────┐     HTTPS/REST      ┌─────────────┐     JDBC      ┌─────────────┐
│   Frontend  │ ◄─────────────────► │   Backend   │ ◄────────────► │  Database   │
│  (Vercel)   │                     │   (Render)  │               │ (Supabase)  │
└─────────────┘                     └─────────────┘               └─────────────┘
```

### Frontend (SvelteKit 2 + Svelte 5 on Vercel)
- Svelte 5 Runes mode, TypeScript strict, Vite 7
- Native CSS with design tokens (`app.css`), mobile-first, no UI framework
- Custom i18n: flat-key JSON (`es.json`/`en.json`), ES default/fallback
- API calls via centralized `apiFetch` sending `Accept-Language`
- Pages: home (join/create), join exchange, create exchange, Santa Panel (organizer), password reset, email confirmation, privacy, 404 with countdown redirect

### Backend (Spring Boot 4 + Java 25 on Render Free Tier)
- Controller → Service → Repository, DTOs on API boundary
- No user accounts: 8-char game code = access key
- Organizer password: HMAC-SHA256 (pepper) + BCrypt (cost 12), sent via `X-Game-Password`
- Password recovery: token (SHA-256, 1h expiry) emailed to creator only
- In-memory rate limits per instance (reset on restart)
- Email via Brevo HTTP API (async, non-blocking)
- Health: `/actuator/health/liveness` (no DB), structured logging

### Database (PostgreSQL on Supabase)
- Schema via `schema.sql` (prod) / Hibernate `ddl-auto=update` (local)
- Tables: `game` (metadata, password hash, recovery fields, owner email), `participant` (name, email, wishlist, confirmation token/expiry, language, status)
- Unique index on `(game_id, email)`, recovery token index
- Retention job deletes unconfirmed participants 7 days after token expiry
- Connection: Supabase Session Pooler (port 5432, IPv4), HikariCP pool 3/1

### Key Flows
1. **Create** → POST `/api/games` → returns game code
2. **Join** → POST `/api/games/{code}/participants` → sends confirmation email (48h)
3. **Confirm** → POST `/api/participants/confirm?token=` → marks confirmed
4. **Draw** (organizer) → POST `/api/games/{code}/assign` + password → Sattolo's algorithm, emails assignments in participant's language
5. **Delete** → DELETE + password (blocked after draw)
6. **Password reset** → POST `/api/games/{code}/password-reset` → email to owner → POST `/api/password-reset/confirm`

### Local Development
```powershell
# Backend
$env:JAVA_HOME='C:\Users\kev\.jdks\openjdk-25.0.1'
cd server
.\mvnw.cmd spring-boot:run

# Frontend
cd frontend
npm install
npm run dev

# Database
docker compose up -d postgres
```

### Production Notes
- Frontend: `PUBLIC_API_URL` unset → calls Render API; set to `http://localhost:8080` for local
- Backend: `JAVA_TOOL_OPTIONS` in Render env with tuned JVM flags (Serial GC, heap 240M, etc.)
- Database: `ddl-auto=none`, schema via `schema.sql`, Supabase pooler session mode
- CORS: restricted to `secret-santa-organizer*.vercel.app` and localhost
- No CI/CD — direct push to `main` auto-deploys both apps

## License

Apache License 2.0. See `LICENSE`.
