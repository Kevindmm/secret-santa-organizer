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
| Architecture & how it works | `docs/architecture.md` |
| Design decisions & limitations | `docs/design-decisions.md` |

## Tests and checks

```bash
cd server
./mvnw test

cd frontend
npm run check
npm run build
```

## License

Apache License 2.0. See `LICENSE`.
