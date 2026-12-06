import type { Handle } from '@sveltejs/kit';
import { LOCALE_COOKIE, isLocale, negotiateLocale } from '$lib/i18n/locale';

export const handle: Handle = async ({ event, resolve }) => {
	const stored = event.cookies.get(LOCALE_COOKIE);
	const locale = isLocale(stored)
		? stored
		: negotiateLocale(event.request.headers.get('accept-language'));

	event.locals.locale = locale;

	return resolve(event, {
		transformPageChunk: ({ html }) => html.replace('%lang%', locale)
	});
};
