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
    gap: 0;
    padding: 2px;
    background: var(--surface);
    border: 1px solid var(--line);
    border-radius: var(--r-pill);
  }

  button {
    display: grid;
    place-items: center;
    min-width: 44px;
    min-height: 44px;
    padding: 0;
    color: var(--muted);
    background: transparent;
    border: 0;
    border-radius: var(--r-pill);
    font-size: 0.68rem;
    font-weight: 700;
    letter-spacing: 0.06em;
    transition:
      color var(--dur-fast) ease,
      background-color var(--dur-fast) ease;
  }

  button.active {
    color: var(--gold-300);
    background: rgba(242, 193, 78, 0.16);
    box-shadow: inset 0 0 0 1px rgba(242, 193, 78, 0.3);
  }

  @media (hover: hover) {
    button:hover:not(.active) {
      color: var(--text-soft);
      background: var(--surface-hover);
    }
  }
</style>
