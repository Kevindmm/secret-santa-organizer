<script lang="ts">
	import { onMount } from 'svelte';
	import '../app.css';
	import favicon from '$lib/assets/favicon.svg';
	import BackendStatus from '$lib/components/BackendStatus.svelte';
	import { API_URL } from '$lib/config';
	import {
		getLocale,
		initLocale,
		readStoredLocale,
		setLocale,
		t
	} from '$lib/i18n/index.svelte.js';

	let { children, data } = $props();

	// The server resolves the locale from the cookie or Accept-Language, so the
	// first server-rendered paint is already in the right language.
	// svelte-ignore state_referenced_locally
	initLocale(data.locale);

	onMount(() => {
		// Reconcile a manual choice stored in the browser if the cookie was lost.
		const stored = readStoredLocale();
		if (stored && stored !== getLocale()) {
			setLocale(stored, { persist: false });
			document.cookie = `locale=${stored}; path=/; max-age=31536000; SameSite=Lax`;
		}
	});

	$effect(() => {
		document.documentElement.lang = getLocale();
	});
</script>

<svelte:head>
	<link rel="icon" href={favicon} />
	<!-- Open the connection to the backend before the health request, so the
	     free Render service wakes up as early as possible. -->
	<link rel="preconnect" href={API_URL} crossorigin="anonymous" />
	<meta name="description" content={t('app.description')} />
</svelte:head>

<!-- Mounted before the content so the health request starts on page load. -->
<BackendStatus />
{@render children()}
