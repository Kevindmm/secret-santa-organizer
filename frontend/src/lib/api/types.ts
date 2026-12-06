/**
 * TypeScript mirrors of the Java DTOs in
 * `server/src/main/java/com/kdmm/secretsanta/dto/`.
 *
 * Every field name and its nullability follow the Java record exactly, so a
 * change on the backend surfaces here as a type error instead of a runtime
 * surprise. Nothing in this file knows about the UI.
 */

/** `GameRequest(String name, BigDecimal maxPrice, LocalDate exchangeDate, String adminPassword, String ownerEmail)` */
export interface GameRequest {
	name: string;
	maxPrice: number | null;
	exchangeDate: string | null;
	adminPassword: string | null;
	ownerEmail: string | null;
}

/** Response of `POST /api/games`: `Map.of("gameId", gameId)`. */
export interface GameCreatedResponse {
	gameId: string;
}

/** `GameStatsDTO(long games, long participants)` */
export interface GameStatsDTO {
	games: number;
	participants: number;
}

/** `ParticipantRequest(String name, String email, String wishList)` */
export interface ParticipantRequest {
	name: string;
	email: string;
	wishList: string | null;
}

/** `JoinResult.Outcome` */
export type JoinOutcome = 'CONFIRMATION_SENT' | 'ALREADY_PENDING' | 'EMAIL_FAILED';

/** `JoinResult(Outcome outcome)` */
export interface JoinResult {
	outcome: JoinOutcome;
}

/**
 * `ParticipantDTO(Long id, String name, String email, Boolean assigned, Boolean confirmed)`
 *
 * The record is annotated with `@JsonInclude(NON_NULL)`, so a null field is
 * missing from the payload instead of being sent as `null`. The email is
 * always masked by the backend, never in full.
 */
export interface ParticipantDTO {
	id?: number;
	name?: string;
	email?: string;
	assigned?: boolean;
	confirmed?: boolean;
}

/**
 * `ParticipantListResponse(List<ParticipantDTO> participants, boolean passwordRequired, boolean recoveryAvailable)`
 */
export interface ParticipantListResponse {
	participants: ParticipantDTO[];
	passwordRequired: boolean;
	recoveryAvailable: boolean;
}

/** `AssignmentResult(int emailsDispatched, int participants)` */
export interface AssignmentResult {
	emailsDispatched: number;
	participants: number;
}

/** `ConfirmationResult(String gameId, String gameName, String name)` */
export interface ConfirmationResult {
	gameId: string;
	gameName: string;
	name: string;
}

/** `ConfirmationRequest(String token)` */
export interface ConfirmationRequest {
	token: string;
}

/** `PasswordResetRequest(String email)` */
export interface PasswordResetRequest {
	email: string;
}

/** `PasswordResetConfirmRequest(String token, String newPassword)` */
export interface PasswordResetConfirmRequest {
	token: string;
	newPassword: string;
}

/**
 * Error payloads are `Map<String, String>`: validation errors map a field name
 * to its message, other failures use a single `error` key.
 */
export interface ApiErrorBody {
	error?: string;
	[field: string]: string | undefined;
}
