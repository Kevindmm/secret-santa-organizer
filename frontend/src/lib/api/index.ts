import { API_URL } from '$lib/config';
import { getLocale } from '$lib/i18n/index.svelte.js';
import type {
	AssignmentResult,
	ConfirmationRequest,
	ConfirmationResult,
	GameCreatedResponse,
	GameRequest,
	GameStatsDTO,
	JoinResult,
	ParticipantListResponse,
	ParticipantRequest,
	PasswordResetConfirmRequest,
	PasswordResetRequest
} from './types';

export * from './types';

/**
 * Fetch wrapper for the Spring API.
 *
 * The selected UI language travels as Accept-Language on every call, so error
 * bodies and validation messages come back in the same language the person is
 * reading. Callers that already set the header keep their value.
 */
export function apiFetch(path: string, options: RequestInit = {}): Promise<Response> {
	const headers = new Headers(options.headers);
	if (!headers.has('Accept-Language')) {
		headers.set('Accept-Language', getLocale());
	}

	return fetch(`${API_URL}${path}`, { ...options, headers });
}

/** Read a JSON body, or `null` when the response carries no usable payload. */
export async function apiJsonOrNull<T>(response: Response): Promise<T | null> {
	return (await response.json().catch(() => null)) as T | null;
}

/** Read a JSON body that is expected to be present. */
export async function apiJson<T>(response: Response): Promise<T> {
	return (await response.json()) as T;
}

function jsonRequest(method: string, body: unknown): RequestInit {
	return {
		method,
		headers: { 'Content-Type': 'application/json' },
		body: JSON.stringify(body)
	};
}

/**
 * Every call the frontend makes to the Spring API.
 *
 * The helpers resolve to the raw `Response` on purpose: the components decide
 * what each status code means, and that mapping stays where it was.
 */
export const gamesApi = {
	/** `GET /api/games` -> global totals only. */
	stats: (): Promise<Response> => apiFetch('/api/games'),

	/** `POST /api/games` -> 201 with the new game code. */
	create: (body: GameRequest): Promise<Response> => apiFetch('/api/games', jsonRequest('POST', body)),

	/** `POST /api/games/{gameId}/participants` -> the join outcome. */
	join: (gameCode: string, body: ParticipantRequest): Promise<Response> =>
		apiFetch(`/api/games/${gameCode}/participants`, jsonRequest('POST', body)),

	/** `GET /api/games/{gameCode}/participants` -> masked participants. */
	participants: (gameCode: string, signal?: AbortSignal): Promise<Response> =>
		apiFetch(`/api/games/${gameCode}/participants`, { signal }),

	/** `POST /api/games/{gameId}/assign` -> the draw result. */
	assign: (gameCode: string, password?: string | null): Promise<Response> =>
		apiFetch(`/api/games/${gameCode}/assign`, {
			method: 'POST',
			headers: password ? { 'X-Game-Password': password } : undefined
		}),

	/** `POST /api/games/{gameId}/password-reset` -> always 202, never a body. */
	requestPasswordReset: (gameCode: string, body: PasswordResetRequest): Promise<Response> =>
		apiFetch(`/api/games/${gameCode}/password-reset`, jsonRequest('POST', body)),

	/** `DELETE /api/games/{gameId}/participants/{participantId}` -> 204. */
	deleteParticipant: (gameCode: string, participantId: number, password: string): Promise<Response> =>
		apiFetch(`/api/games/${gameCode}/participants/${participantId}`, {
			method: 'DELETE',
			headers: { 'X-Game-Password': password }
		}),

	/** `DELETE /api/games/{gameId}` -> 204. */
	deleteGame: (gameCode: string, password: string): Promise<Response> =>
		apiFetch(`/api/games/${gameCode}`, {
			method: 'DELETE',
			headers: { 'X-Game-Password': password }
		})
};

/** Confirmation of a participant from the double opt-in email. */
export const participantsApi = {
	/** `POST /api/participants/confirm` -> the confirmed game and name. */
	confirm: (body: ConfirmationRequest): Promise<Response> =>
		apiFetch('/api/participants/confirm', jsonRequest('POST', body))
};

/** Organizer password recovery. */
export const passwordResetApi = {
	/** `POST /api/password-reset/confirm` -> 204. */
	confirm: (body: PasswordResetConfirmRequest): Promise<Response> =>
		apiFetch('/api/password-reset/confirm', jsonRequest('POST', body))
};
