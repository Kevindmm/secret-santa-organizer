/**
 * Locale utilities shared by the server hooks and the client store.
 * Keeping them free of runes lets hooks.server.js import this file.
 */

/** @typedef {'es' | 'en'} Locale */

/** @type {Locale[]} */
export const SUPPORTED_LOCALES = ['es', 'en'];

/** @type {Locale} */
export const DEFAULT_LOCALE = 'es';

export const LOCALE_COOKIE = 'locale';

/**
 * @param {unknown} value
 * @returns {value is Locale}
 */
export function isLocale(value) {
  return value === 'es' || value === 'en';
}

/**
 * Pick the best supported locale from an Accept-Language header.
 * @param {string | null | undefined} header
 * @returns {Locale}
 */
export function negotiateLocale(header) {
  if (!header) return DEFAULT_LOCALE;

  const entries = header
    .split(',')
    .map((part) => {
      const [tag, ...params] = part.trim().split(';');
      let quality = 1;

      for (const param of params) {
        const [name, value] = param.split('=');
        if (name?.trim() === 'q') {
          const parsed = Number.parseFloat(value ?? '');
          quality = Number.isFinite(parsed) ? parsed : 0;
        }
      }

      return { tag: tag.trim().toLowerCase(), quality };
    })
    .filter((entry) => entry.tag.length > 0)
    .sort((a, b) => b.quality - a.quality);

  for (const { tag } of entries) {
    const base = tag.split('-')[0];
    if (isLocale(base)) return base;
  }

  return DEFAULT_LOCALE;
}
