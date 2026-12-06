import type { LayoutServerLoad } from './$types';
import { DEFAULT_LOCALE, isLocale } from '$lib/i18n/locale';

export const load: LayoutServerLoad = ({ locals }) => {
	return {
		locale: isLocale(locals.locale) ? locals.locale : DEFAULT_LOCALE
	};
};
