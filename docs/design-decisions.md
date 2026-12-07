# Design decisions and limitations

## Core model

- **No user accounts.** A game code lets anyone join, list participants, or request a password reset. Running the draw and deleting data require the organizer password chosen at creation. Anyone who receives the password can run the draw or delete data — share it privately. The Santa panel asks for it before drawing, but the check is enforced by the API, not only by the UI.
- **Password recovery** proves ownership through the owner email stored at creation. The request endpoint always answers `202`; only a matching owner receives a single-use link that expires after one hour; the token is stored as a SHA-256 hash. Legacy games and games without an owner email cannot recover. The owner email is never returned by the API.
- **Organizer passwords** are protected with a server-side pepper (HMAC-SHA256) before BCrypt, and the stored hash is versioned (`v1:$2a$...`). The pepper is required from the environment, never stored or logged, and can be rotated with `PASSWORD_PEPPER_VERSION`/`PASSWORD_PEPPER_PREVIOUS`; old hashes are re-hashed after the next successful admin action.
- **Confirmation tokens** are single-purpose, random, and expire after 48 hours. They are stored as plain values so the emailed link can be resolved with one indexed lookup; they cannot be used to read participant data.
- **Double opt-in:** only addresses that open the emailed link enter the draw. This proves mailbox access without a paid validation API.

## Rate limits

Stored in memory, so they reset when the backend restarts and are not shared between multiple instances. Acceptable for the current single-instance deployment; a shared store such as Redis is the natural next step if Render scales out.

## Enumeration protection

- `GET /api/games` returns only global totals (number of games and participants), with no names, dates, statuses, or share codes. It cannot be used to enumerate or draw games.
- `(game_id, email)` is unique at the database level (`ux_participant_game_email`), so two simultaneous joins cannot create duplicate rows. If the unique index rejects a concurrent insert, the API answers `ALREADY_PENDING` instead of failing with a 500.

## Retention

Unconfirmed participants are cleaned up by a scheduled job, but Render's free tier sleeps. The job runs on the next wake-up after the cron time; confirmed data is only removed when the organizer deletes the game.

## Legal

The `/privacidad` page is an informative baseline, not legal advice. A commercial or large-scale deployment should review it with a professional and add a real contact address for the data controller.
