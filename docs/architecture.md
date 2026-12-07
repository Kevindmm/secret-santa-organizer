# Architecture

## How it works

### Frontend

The UI is a single page with two tabs:

1. **Join** (default): sends `POST /api/games/{code}/participants` with participant data and wishlist. Most visitors arrive with a code. The participant stays pending until they open the confirmation link sent by email.
2. **Create exchange**: sends `POST /api/games` with name, budget, date, organizer password and owner email, then shows the generated share code plus WhatsApp and copy-link buttons.

The invitation link uses `/#codigo=...`, so the code stays out of server logs and referrers; opening it selects the join tab, prefills the code and focuses the name field.

The Santa panel is a modal opened from the header. It loads participants with `GET /api/games/{code}/participants`, shows masked email addresses with their state, and runs the draw with `POST /api/games/{code}/assign`. Every password gate (draw, delete participant, delete game) is an overlay, so the panel never navigates away.

The confirmation link opens `/confirmar?token=...`. The password reset link opens `/recuperar#token=...` (fragment stays out of server logs and referrers).

### Languages

Spanish and English. Spanish is the default and fallback. Language is picked from the `locale` cookie or `Accept-Language` header, rendered as `<html lang="...">`. The EN/ES toggle switches instantly and stores the choice in the cookie and `localStorage`.

Translations live in `frontend/src/lib/i18n/messages/es.json` and `en.json`. Adding a string means adding the key to both files; `npm run check` fails if dictionaries drift apart.

### Backend

Layered structure: `controller -> service -> repository -> PostgreSQL`.

- `GameController`: game and participant REST endpoints.
- `PasswordResetController`: confirms password reset from emailed token.
- `ParticipantController`: confirms participant from double opt-in token.
- `GameService`: business rules — creation, registration, confirmation, deletion, listing, password recovery, draw.
- `EmailService`: sends confirmation, assignment, and password reset emails through Brevo HTTP API.
- `GlobalExceptionHandler`: maps domain exceptions to HTTP status codes.

### Draw

Uses Sattolo's algorithm (random cyclic permutation). Guarantees: no self-assignment, every participant appears exactly once as receiver, result on first attempt without retries. Minimum 3 confirmed participants required.

### Double opt-in

Join stores `confirmed = false` with a 32-byte token valid 48 hours. Only after clicking the confirmation link is the participant marked confirmed and eligible for the draw.

### Password recovery

Owner email stored at game creation. Only that inbox can complete a reset. Token is 32 bytes, SHA-256 hash stored, 1-hour expiry, 2-minute cooldown between requests.

### Email safety

- Emails masked in API responses (`an***@test.com`).
- Names/wishlists HTML-escaped in emails.
- Confirmation/assignment emails use the participant's stored language at join time.
- Brevo API key never logged.

### Retention

Unconfirmed participants are deleted by a daily cron after their confirmation link has been expired for `app.retention.unconfirmed-days` (default 7 days). Confirmed rows are kept. The schedule runs only while the process is awake.

### Santa sleigh animation (v2)

The header shows a Santa sleigh flying continuously left-to-right across the full screen, rewritten in v2.0 with the Web Animations API (`Element.animate`) instead of GSAP/MotionPath:

- 4 spline-traced lanes cover ~6%–96% of viewport height, ~16s per pass, infinite loop
- Santa always faces forward, never flies backward, no `yoyo`, nose tilt ±8°
- Reset happens completely off-screen (no visible teleportation)
- Particle trail follows behind the sleigh (DOM elements, no canvas)
- `paused` freezes Santa; `prefers-reduced-motion` parks Santa and disables the trail
- SSR-safe, cleans up on unmount, no duplicate timelines
