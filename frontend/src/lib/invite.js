// frontend/src/lib/invite.js

/** Every game code has exactly 8 uppercase alphanumeric characters. */
export const GAME_CODE_LENGTH = 8;

const GAME_CODE_PATTERN = /^[A-Z0-9]{8}$/;

/**
 * @param {string} value
 * @returns {string}
 */
export function normalizeGameCode(value) {
  return value.trim().toUpperCase();
}

/**
 * @param {string} value
 * @returns {boolean}
 */
export function isValidGameCode(value) {
  return GAME_CODE_PATTERN.test(normalizeGameCode(value));
}

/**
 * Reads the game code from a URL hash such as `#codigo=B5CFA447`.
 * Returns an empty string when the hash has no valid code.
 * @param {string} hash
 * @returns {string}
 */
export function readGameCodeFromHash(hash) {
  const params = new URLSearchParams(hash.replace(/^#/, ''));
  const code = normalizeGameCode(params.get('codigo') || '');
  return isValidGameCode(code) ? code : '';
}

/**
 * Builds the shareable invite URL. The code lives in the hash so it never
 * reaches server logs or referrers, like the password reset link.
 * @param {string} code
 * @param {string} [origin]
 * @returns {string}
 */
export function buildInviteUrl(code, origin) {
  const base = origin ?? (typeof window !== 'undefined' ? window.location.origin : '');
  return `${base}/#codigo=${normalizeGameCode(code)}`;
}

/**
 * @param {string} message
 * @returns {string}
 */
export function buildWhatsAppUrl(message) {
  return `https://wa.me/?text=${encodeURIComponent(message)}`;
}

/**
 * Copies text with the async clipboard API and falls back to a hidden
 * textarea when the browser denies it (older Safari, insecure origins).
 * @param {string} text
 * @returns {Promise<boolean>}
 */
export async function copyText(text) {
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
