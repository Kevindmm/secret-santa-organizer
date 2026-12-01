import { DEFAULT_LOCALE, isLocale } from '$lib/i18n/locale.js';

/** @type {import('./$types').LayoutServerLoad} */
export function load({ locals }) {
  return {
    locale: isLocale(locals.locale) ? locals.locale : DEFAULT_LOCALE
  };
}
