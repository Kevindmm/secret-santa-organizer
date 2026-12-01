<!-- frontend/src/lib/components/LanguageToggle.svelte -->
<script>
  import { getLocale, setLocale, t } from '$lib/i18n/index.svelte.js';

  const options = /** @type {{ id: 'en' | 'es', label: string, name: string }[]} */ ([
    { id: 'en', label: 'EN', name: 'English' },
    { id: 'es', label: 'ES', name: 'Español' }
  ]);

  const current = $derived(getLocale());

  /** @param {'en' | 'es'} locale */
  function select(locale) {
    if (locale !== current) setLocale(locale);
  }
</script>

<div class="language-toggle" role="group" aria-label={t('lang.label')}>
  {#each options as option (option.id)}
    <button
      type="button"
      class:active={current === option.id}
      aria-pressed={current === option.id}
      title={option.name}
      onclick={() => select(option.id)}
    >
      {option.label}
    </button>
  {/each}
</div>

<style>
  .language-toggle {
    display: inline-flex;
    flex: none;
    gap: 2px;
    padding: 3px;
    background: rgba(255, 255, 255, 0.045);
    border: 1px solid var(--line);
    border-radius: 999px;
  }

  button {
    display: grid;
    place-items: center;
    min-width: 34px;
    min-height: 34px;
    padding: 0 0.4rem;
    color: var(--muted);
    background: transparent;
    border: 0;
    border-radius: 999px;
    font-size: 0.68rem;
    font-weight: 700;
    letter-spacing: 0.06em;
    transition:
      color 0.18s ease,
      background-color 0.18s ease;
  }

  button.active {
    color: var(--text);
    background: linear-gradient(160deg, rgba(255, 255, 255, 0.14), rgba(255, 255, 255, 0.05));
    box-shadow: 0 1px 0 rgba(255, 255, 255, 0.1) inset;
  }

  @media (hover: hover) {
    button:hover:not(.active) {
      color: var(--text-soft);
      background: rgba(255, 255, 255, 0.05);
    }
  }

  @media (max-width: 380px) {
    button {
      min-width: 30px;
      min-height: 30px;
    }
  }
</style>
