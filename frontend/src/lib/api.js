import { API_URL } from '$lib/config';
import { getLocale } from '$lib/i18n/index.svelte.js';

/**
 * Fetch wrapper for the Spring API.
 *
 * The selected UI language travels as Accept-Language on every call, so error
 * bodies and validation messages come back in the same language the person is
 * reading. Callers that already set the header keep their value.
 *
 * @param {string} path API path, for example `/api/games`
 * @param {RequestInit} [options]
 * @returns {Promise<Response>}
 */
export function apiFetch(path, options = {}) {
  const headers = new Headers(options.headers);
  if (!headers.has('Accept-Language')) {
    headers.set('Accept-Language', getLocale());
  }

  return fetch(`${API_URL}${path}`, { ...options, headers });
}
