# Security

## Credentials never committed

- `.gitignore` excludes all `application*.properties`, `application*.yml`, `application*.yaml` files — none are tracked in git, so real database or email credentials cannot be accidentally committed.
- `.env` files (except `.env.example` / `.env.test` templates) are excluded from both root and frontend `.gitignore`.
- All `.log` files are excluded.
- `PASSWORD_PEPPER` (≥32 random characters) is **required** at startup; the application refuses to start without it. It must be set as an environment variable, never hardcoded.

## Password hashing

Organizer passwords are hashed exclusively in the backend:

1. HMAC-SHA256 with a server-side pepper (`PASSWORD_PEPPER`)
2. Base64-encode the 32-byte result
3. BCrypt with cost 12

Stored value is versioned, e.g. `v1:$2a$12$...`. The pepper lives only in the server environment — never in the database, browser, or logs. The frontend sends the password over HTTPS and never hashes it in the browser.

## Pepper rotation

1. Set `PASSWORD_PEPPER_VERSION` to the new label (e.g. `v2`) and `PASSWORD_PEPPER` to the new secret.
2. Move the previous pair to `PASSWORD_PEPPER_PREVIOUS` using `version:secret` syntax; separate multiple old peppers with commas.
3. Deploy. Existing `v1:` hashes are still verified with the old pepper and are re-hashed with the current pepper on the next successful admin action.

Legacy hashes without a version prefix are verified with plain BCrypt and upgraded on the next successful admin action.

## Password recovery

- Only the game's `owner_email` can initiate recovery.
- `POST /api/games/{id}/password-reset` always returns `202`, even for unknown games or non-owner addresses (no account enumeration).
- A match creates a 32-byte token; its SHA-256 hash is stored with a 1-hour expiry. A new request invalidates the previous token; a 2-minute cooldown applies.
- The link uses `/recuperar#token=...` (token stays out of server logs and referrers).
- `POST /api/password-reset/confirm` re-hashes the new password with the current pepper and clears the token fields.
- Legacy games and games without an owner email cannot recover.

## Security invariants

| Rule | Enforcement |
|---|---|
| Organizer password required for draw | `X-Game-Password` header on `POST /api/games/{id}/assign` (403 if missing/wrong) |
| Organizer password required for participant deletion | `X-Game-Password` on `DELETE /api/games/{id}/participants/{pid}` |
| Organizer password required for game deletion | `X-Game-Password` on `DELETE /api/games/{id}` |
| Legacy games (null hash) | Draw without password; no recovery |
| `GET /api/games` | Global totals only — no game codes or per-game details (prevents enumeration) |
| Emails masked in responses/logs | `an***@test.com` format |
| Names/wishlists HTML-escaped | Before insertion into emails |
| Brevo key never logged | SMTP key mistake reported without printing the key |
| Rate limits | In memory per IP + endpoint; includes password reset requests and confirmations |
| CORS | Restricted to `secret-santa-organizer*.vercel.app` and localhost; credentials disabled |

## Gitignore coverage

The root `.gitignore` and `frontend/.gitignore` exclude:

- All `.env` files (except `.env.example` and `.env.test` templates)
- All `.log` files
- `server/target/` and build output
- `frontend/node_modules/`, `.svelte-kit/`, `dist/`, `build/`, `.vercel`
- `.agents/`, `skills-lock.json`, `opencode.json` (local tooling files)
