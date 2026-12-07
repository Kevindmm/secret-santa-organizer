# API Reference

All endpoints use JSON. Game codes are 8 uppercase characters.

Send `Accept-Language: es` or `Accept-Language: en` to choose the language of error and validation messages; without the header, or with an unsupported language, the API answers in Spanish and returns the chosen language in `Content-Language`.

| Method | Endpoint | Description | Auth |
|---|---|---|---|
| `GET` | `/api/games` | Global totals only: number of games and participants | None |
| `POST` | `/api/games` | Create a game; returns the share code | None |
| `POST` | `/api/games/{gameId}/participants` | Join a game; starts email confirmation | None |
| `POST` | `/api/participants/confirm` | Confirm an address with the token from the email | None |
| `GET` | `/api/games/{gameCode}/participants` | List participants with masked emails, status, draw password/recovery info | None |
| `POST` | `/api/games/{gameId}/assign` | Run the draw; returns `emailsDispatched` count | `X-Game-Password` (unless legacy) |
| `POST` | `/api/games/{gameId}/password-reset` | Request recovery email; always `202`; only emails stored owner | None |
| `POST` | `/api/password-reset/confirm` | Set new password with the token from the recovery email | None |
| `DELETE` | `/api/games/{gameId}/participants/{participantId}` | Remove a participant before the draw | `X-Game-Password` |
| `DELETE` | `/api/games/{gameId}` | Delete a game and all its participants | `X-Game-Password` |

## Quick check

```bash
curl -X POST http://localhost:8080/api/games \
  -H "Content-Type: application/json" \
  -d '{"name":"Test","maxPrice":10,"exchangeDate":"2026-12-24","adminPassword":"santa-2026","ownerEmail":"owner@example.com"}'
```

## Health endpoints

- `GET /actuator/health`: full status including database.
- `GET /actuator/health/liveness`: process status only, without database access.

`/actuator/health` returns `UP` only when the application and database are healthy. The frontend uses it to show the connection status.
