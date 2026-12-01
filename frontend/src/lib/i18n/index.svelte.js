import en from './messages/en.json';
import es from './messages/es.json';
import { DEFAULT_LOCALE, LOCALE_COOKIE, isLocale } from './locale.js';

/** @typedef {import('./locale.js').Locale} Locale */
/** @typedef {(key: string, params?: Record<string, string | number>) => string} Translator */

const messages = /** @type {Record<Locale, Record<string, string>>} */ ({ es, en });

/** Current language. A rune keeps every component reactive to the toggle. */
let current = $state(/** @type {Locale} */ (DEFAULT_LOCALE));

/**
 * @param {Locale} next
 * @param {{ persist?: boolean }} [options]
 */
export function setLocale(next, options = {}) {
  if (!isLocale(next)) return;
  const changed = next !== current;
  current = next;
  if (changed) notifyTranslator();
  if (options.persist !== false) persistLocale(next);
}

/**
 * Apply the locale resolved on the server. Runs during SSR and again on
 * hydration, so the first paint already matches the requested language.
 * @param {unknown} next
 */
export function initLocale(next) {
  if (isLocale(next) && next !== current) {
    current = next;
    notifyTranslator();
  }
}

/** @returns {Locale} */
export function getLocale() {
  return current;
}

/**
 * Translate a key, optionally replacing {placeholders}.
 * Falls back to Spanish and finally to the key itself.
 * @param {string} key
 * @param {Record<string, string | number>} [params]
 * @returns {string}
 */
export function t(key, params) {
  return translate(current, key, params);
}

/**
 * @param {Locale} locale
 * @param {string} key
 * @param {Record<string, string | number>} [params]
 * @returns {string}
 */
function translate(locale, key, params) {
  const dictionary = messages[locale] ?? messages[DEFAULT_LOCALE];
  let text = dictionary[key] ?? messages[DEFAULT_LOCALE][key] ?? key;

  if (params) {
    for (const [name, value] of Object.entries(params)) {
      text = text.replaceAll(`{${name}}`, String(value));
    }
  }

  return text;
}

/**
 * Store for components compiled in legacy mode. Svelte wraps direct t()
 * calls in untrack(), so those templates would not react to locale changes.
 * Every notification hands out a new function, which makes the template
 * dependency change and re-render.
 * @type {import('svelte/store').Readable<Translator>}
 */
export const translator = {
  /** @param {(value: Translator) => void} run @returns {() => void} */
  subscribe(run) {
    translatorSubscribers.add(run);
    run(createTranslator(current));

    return () => {
      translatorSubscribers.delete(run);
    };
  }
};

/** @type {Set<(value: Translator) => void>} */
const translatorSubscribers = new Set();

/** @param {Locale} locale @returns {Translator} */
function createTranslator(locale) {
  return (key, params) => translate(locale, key, params);
}

function notifyTranslator() {
  const next = createTranslator(current);
  for (const run of translatorSubscribers) run(next);
}

/** @param {Locale} locale */
function persistLocale(locale) {
  if (typeof document === 'undefined') return;

  try {
    localStorage.setItem(LOCALE_COOKIE, locale);
  } catch {
    // Private browsing or a full quota: the cookie still persists the choice.
  }

  document.cookie = `${LOCALE_COOKIE}=${locale}; path=/; max-age=31536000; SameSite=Lax`;
}

/**
 * Read a previously stored choice from the browser.
 * @returns {Locale | null}
 */
export function readStoredLocale() {
  if (typeof localStorage === 'undefined') return null;

  try {
    const stored = localStorage.getItem(LOCALE_COOKIE);
    return isLocale(stored) ? stored : null;
  } catch {
    return null;
  }
}
