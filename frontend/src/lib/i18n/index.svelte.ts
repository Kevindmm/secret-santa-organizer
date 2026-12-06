import type { Readable } from 'svelte/store';
import en from './messages/en.json';
import es from './messages/es.json';
import { DEFAULT_LOCALE, LOCALE_COOKIE, isLocale, type Locale } from './locale';

export type { Locale } from './locale';

type Messages = Record<string, string>;
export type Translator = (key: string, params?: Record<string, string | number>) => string;

const messages: Record<Locale, Messages> = { es, en };

/** Current language. A rune keeps every component reactive to the toggle. */
let current = $state<Locale>(DEFAULT_LOCALE);

/**
 * Switch the language. The choice is persisted unless the caller opts out,
 * which the layout uses when it only reconciles the stored value.
 */
export function setLocale(next: Locale, options: { persist?: boolean } = {}): void {
	if (!isLocale(next)) return;
	const changed = next !== current;
	current = next;
	if (changed) notifyTranslator();
	if (options.persist !== false) persistLocale(next);
}

/**
 * Apply the locale resolved on the server. Runs during SSR and again on
 * hydration, so the first paint already matches the requested language.
 */
export function initLocale(next: unknown): void {
	if (isLocale(next) && next !== current) {
		current = next;
		notifyTranslator();
	}
}

/** The language currently in use. */
export function getLocale(): Locale {
	return current;
}

/**
 * Translate a key, optionally replacing {placeholders}.
 * Falls back to Spanish and finally to the key itself.
 */
export function t(key: string, params?: Record<string, string | number>): string {
	return translate(current, key, params);
}

function translate(locale: Locale, key: string, params?: Record<string, string | number>): string {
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
 * Store for components that read the translator through the `$translator`
 * subscription. Every notification hands out a new function, which makes the
 * template dependency change and re-render.
 */
export const translator: Readable<Translator> = {
	subscribe(run) {
		translatorSubscribers.add(run);
		run(createTranslator(current));

		return () => {
			translatorSubscribers.delete(run);
		};
	}
};

const translatorSubscribers = new Set<(value: Translator) => void>();

function createTranslator(locale: Locale): Translator {
	return (key, params) => translate(locale, key, params);
}

function notifyTranslator(): void {
	const next = createTranslator(current);
	for (const run of translatorSubscribers) run(next);
}

function persistLocale(locale: Locale): void {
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
 */
export function readStoredLocale(): Locale | null {
	if (typeof localStorage === 'undefined') return null;

	try {
		const stored = localStorage.getItem(LOCALE_COOKIE);
		return isLocale(stored) ? stored : null;
	} catch {
		return null;
	}
}
