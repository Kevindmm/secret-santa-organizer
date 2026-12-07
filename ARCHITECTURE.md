# Architecture Overview

## High-Level Flow

```
┌─────────────┐     HTTPS/REST      ┌─────────────┐     JDBC      ┌─────────────┐
│   Frontend  │ ◄─────────────────► │   Backend   │ ◄────────────► │  Database   │
│  (Vercel)   │                     │   (Render)  │               │ (Supabase)  │
└─────────────┘                     └─────────────┘               └─────────────┘
```

---

## Frontend (SvelteKit 2 + Svelte 5)

- **Framework**: SvelteKit 2, Svelte 5 (Runes mode), Vite 7, TypeScript strict
- **Deployment**: Vercel (static + SSR)
- **Styling**: Plain CSS with design tokens (`app.css`), mobile-first, no UI framework
- **i18n**: Custom flat-key dictionaries (`es.json` / `en.json`), ES default/fallback
- **API calls**: Centralized via `apiFetch` in `$lib/api/` — sends `Accept-Language` header
- **Key pages**:
  - `/` — Home, join/create tabs
  - `/unirme` — Join exchange (code + name + email + wishlist)
  - `/crear` — Create exchange (name, budget, date, password, organizer email)
  - `/panel-santa` — Organizer panel (participants, draw, delete, password recovery)
  - `/recuperar` — Password reset (token from email)
  - `/confirmar` — Email confirmation (token from email)
  - `/privacidad` — Privacy policy
  - 404 catch-all — Christmas envelope with countdown redirect

---

## Backend (Spring Boot 4 + Java 25)

- **Framework**: Spring Boot 4, Java 25, Maven wrapper
- **Deployment**: Render Free Tier (512 MB RAM, 0.1 CPU)
- **Architecture**: Controller → Service → Repository (DTOs only on API boundary)
- **Security**:
  - No user accounts — 8-char game code is the access key
  - Organizer password: HMAC-SHA256 (pepper) + BCrypt (cost 12), sent via `X-Game-Password` header
  - Password recovery: token (SHA-256 hash, 1h expiry) sent to creator's email only
  - Rate limits in-memory per instance (reset on restart)
- **Email**: Brevo HTTP API (not SMTP), async, non-blocking
- **Observability**: `/actuator/health/liveness` (no DB touch), structured logging

---

## Database (PostgreSQL on Supabase)

- **Schema**: Managed by `schema.sql` (production) / Hibernate `ddl-auto=update` (local)
- **Key tables**:
  - `game` — exchange metadata, organizer password hash, recovery fields, owner email
  - `participant` — name, email (lowercase, unique per game), wishlist, confirmation token/expiry, preferred language, status
- **Indexes**: `(game_id, email)` unique, `password_reset_token` for recovery
- **Retention**: Daily job deletes unconfirmed participants 7 days after token expiry
- **Connection**: Supabase Session Pooler (port 5432, IPv4), HikariCP pool 3/1

---

## Communication & Data Flow

1. **Create exchange** → POST `/api/games` → returns game code
2. **Join** → POST `/api/games/{code}/participants` → sends confirmation email (double opt-in, 48h)
3. **Confirm** → POST `/api/participants/confirm?token=` → marks participant confirmed
4. **Draw** (organizer only) → POST `/api/games/{code}/assign` + `X-Game-Password` → Sattolo's algorithm, sends assignment emails in participant's language
5. **Delete participant/game** → DELETE + `X-Game-Password` (blocked after draw)
6. **Password reset** → POST `/api/games/{code}/password-reset` → email to owner → POST `/api/password-reset/confirm`

---

## Local Development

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

---

## Production Notes

- **Frontend**: `PUBLIC_API_URL` unset → calls deployed Render API; set to `http://localhost:8080` for local
- **Backend**: `JAVA_TOOL_OPTIONS` in Render env with tuned JVM flags (Serial GC, heap 240M, etc.)
- **Database**: `ddl-auto=none`, schema via `schema.sql`, Supabase pooler session mode
- **CORS**: Restricted to `secret-santa-organizer*.vercel.app` and localhost
- **No CI/CD** — direct push to `main` auto-deploys both apps