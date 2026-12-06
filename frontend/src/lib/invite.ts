/** Every game code has exactly 8 uppercase alphanumeric characters. */
export const GAME_CODE_LENGTH = 8;

const GAME_CODE_PATTERN = /^[A-Z0-9]{8}$/;

/** Trim and uppercase a game code as the person types it. */
export function normalizeGameCode(value: string): string {
	return value.trim().toUpperCase();
}

/** A game code is valid when it holds exactly 8 uppercase alphanumeric characters. */
export function isValidGameCode(value: string): boolean {
	return GAME_CODE_PATTERN.test(normalizeGameCode(value));
}

/**
 * Reads the game code from a URL hash such as `#codigo=B5CFA447`.
 * Returns an empty string when the hash has no valid code.
 */
export function readGameCodeFromHash(hash: string): string {
	const params = new URLSearchParams(hash.replace(/^#/, ''));
	const code = normalizeGameCode(params.get('codigo') || '');
	return isValidGameCode(code) ? code : '';
}

/**
 * Builds the shareable invite URL. The code lives in the hash so it never
 * reaches server logs or referrers, like the password reset link.
 */
export function buildInviteUrl(code: string, origin?: string): string {
	const base = origin ?? (typeof window !== 'undefined' ? window.location.origin : '');
	return `${base}/#codigo=${normalizeGameCode(code)}`;
}

/** Share text encoded for the WhatsApp link. */
export function buildWhatsAppUrl(message: string): string {
	return `https://wa.me/?text=${encodeURIComponent(message)}`;
}

/**
 * Copies text with the async clipboard API and falls back to a hidden
 * textarea when the browser denies it (older Safari, insecure origins).
 */
export async function copyText(text: string): Promise<boolean> {
	try {
		await navigator.clipboard.writeText(text);
		return true;
	} catch {
		const textArea = document.createElement('textarea');
		textArea.value = text;
		textArea.setAttribute('readonly', '');
		textArea.style.position = 'fixed';
		textArea.style.opacity = '0';
		document.body.appendChild(textArea);
		textArea.select();
		const copied = document.execCommand('copy');
		document.body.removeChild(textArea);
		return copied;
	}
}
