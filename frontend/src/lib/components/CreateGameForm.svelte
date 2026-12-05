<!-- frontend/src/lib/components/CreateGameForm.svelte -->
<script>
  import { onDestroy, onMount } from 'svelte';
  import {
    AlertCircle,
    ArrowRight,
    Calendar,
    Check,
    Copy,
    Gift,
    KeyRound,
    Mail,
    PencilLine,
    Plus,
    Stamp,
    Wallet
  } from 'lucide-svelte';
  import { apiFetch } from '$lib/api';
  import InviteShare from '$lib/components/InviteShare.svelte';
  import { copyText } from '$lib/invite.js';
  import { getLocale, translator } from '$lib/i18n/index.svelte.js';

  let gameName = '';
  let maxPrice = 10;
  let exchangeDate = '';
  let minDate = '';
  let adminPassword = '';
  let ownerEmail = '';
  let loading = false;
  /** @type {{ key: string, params?: Record<string, string | number> } | null} */
  let error = null;
  /** @type {{ gameId: string } | null} */
  let successData = null;

  let copied = false;
  /** @type {ReturnType<typeof setTimeout> | undefined} */
  let copyTimer;

  $: rangeProgress = (maxPrice / 50) * 100;

  /**
   * Local ISO date (YYYY-MM-DD), avoiding the UTC shift of toISOString.
   * @param {Date} date
   */
  function toIsoDate(date) {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }

  function initDate() {
    const today = new Date();
    // Default to today: it always belongs to the current year and never
    // proposes a date months away, which is confusing right after Christmas.
    exchangeDate = toIsoDate(today);
    minDate = toIsoDate(today);
  }

  onMount(initDate);

  onDestroy(() => clearTimeout(copyTimer));

  async function createGame() {
    if (!gameName.trim()) {
      error = { key: 'create.errorName' };
      return;
    }

    const email = ownerEmail.trim();
    if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      error = { key: 'create.errorOwnerEmail' };
      return;
    }

    loading = true;
    error = null;

    try {
      const response = await apiFetch('/api/games', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          name: gameName,
          maxPrice: maxPrice,
          exchangeDate: exchangeDate,
          adminPassword: adminPassword,
          ownerEmail: email
        })
      });

      if (!response.ok) {
        if (response.status === 429) {
          error = { key: 'create.errorRateLimit' };
        } else if (response.status === 400) {
          error = { key: 'create.errorBadRequest' };
        } else {
          error = { key: 'create.errorGeneric', params: { status: response.status } };
        }
        return;
      }

      /** @type {{ gameId: string }} */
      const data = await response.json();
      successData = data;
      // Do not keep personal data or the password in memory after the game
      // has been created.
      adminPassword = '';
      ownerEmail = '';
    } catch {
      error = { key: 'create.errorNetwork' };
    } finally {
      loading = false;
    }
  }

  async function copyGameCode() {
    if (!successData?.gameId) return;

    const didCopy = await copyText(successData.gameId);
    if (!didCopy) return;

    copied = true;
    clearTimeout(copyTimer);
    copyTimer = setTimeout(() => {
      copied = false;
    }, 2200);
  }

  function createAnother() {
    clearTimeout(copyTimer);
    copied = false;
    successData = null;
    gameName = '';
    maxPrice = 10;
    adminPassword = '';
    ownerEmail = '';
    initDate();
  }
</script>

<div class="create-game-form paper envelope">
  {#if successData}
    <div class="success-card pop-in">
      <div class="success-hero">
        <span class="success-mark" aria-hidden="true">
          <Stamp size={28} strokeWidth={1.8} />
        </span>
        <p class="eyebrow">{$translator('create.successEyebrow')}</p>
        <h2>{$translator('create.successTitle', { name: gameName })}</h2>
        <p class="success-lede">
          {$translator('create.successLede')}
        </p>
      </div>

      <div class="code-card">
        <span class="code-label">{$translator('create.codeLabel')}</span>
        <strong class="code-value">{successData.gameId}</strong>
        <button
          type="button"
          class="btn btn-secondary copy-btn"
          class:is-copied={copied}
          on:click={copyGameCode}
        >
          {#if copied}
            <Check size={17} aria-hidden="true" />
            <span>{$translator('create.copied')}</span>
          {:else}
            <Copy size={17} aria-hidden="true" />
            <span>{$translator('create.copyCode')}</span>
          {/if}
        </button>
      </div>

      <InviteShare code={successData.gameId} gameName={gameName} />

      <ul class="detail-list">
        <li>
          <span class="detail-icon" aria-hidden="true">
            <PencilLine size={16} />
          </span>
          <span class="detail-copy">
            <span>{$translator('create.detailName')}</span>
            <strong>{gameName}</strong>
          </span>
        </li>
        <li>
          <span class="detail-icon" aria-hidden="true">
            <Wallet size={16} />
          </span>
          <span class="detail-copy">
            <span>{$translator('create.detailBudget')}</span>
            <strong>{maxPrice} €</strong>
          </span>
        </li>
        <li>
          <span class="detail-icon" aria-hidden="true">
            <Calendar size={16} />
          </span>
          <span class="detail-copy">
            <span>{$translator('create.detailDate')}</span>
            <strong>
              {new Date(`${exchangeDate}T00:00:00`).toLocaleDateString(
                getLocale() === 'en' ? 'en-GB' : 'es-ES',
                {
                  day: 'numeric',
                  month: 'long',
                  year: 'numeric'
                }
              )}
            </strong>
          </span>
        </li>
        <li>
          <span class="detail-icon" aria-hidden="true">
            <KeyRound size={16} />
          </span>
          <span class="detail-copy">
            <span>{$translator('create.detailPassword')}</span>
            <strong>{$translator('create.detailPasswordValue')}</strong>
          </span>
        </li>
      </ul>

      <div class="next-step">
        <Mail size={18} aria-hidden="true" />
        <p>
          <strong>{$translator('create.nextStepTitle')}</strong>
          {$translator('create.nextStepBody')}
        </p>
      </div>

      <button type="button" class="btn btn-secondary btn-block secondary-btn" on:click={createAnother}>
        <Plus size={17} aria-hidden="true" />
        {$translator('create.createAnother')}
      </button>
    </div>
  {:else}
    <div class="form-header">
      <span class="form-icon" aria-hidden="true">
        <Gift size={21} strokeWidth={1.8} />
      </span>
      <div>
        <h2>{$translator('create.headerTitle')}</h2>
        <p>{$translator('create.headerSubtitle')}</p>
      </div>
    </div>

    {#if error}
      <div class="alert alert-error form-error" role="alert">
        <AlertCircle size={17} aria-hidden="true" />
        <span>{$translator(error.key, error.params)}</span>
      </div>
    {/if}

    <form class="form-body" on:submit|preventDefault={createGame}>
      <div class="field">
        <label class="field-label" for="gameName">{$translator('create.nameLabel')}</label>
        <div class="input-wrap">
          <PencilLine class="input-icon" size={18} aria-hidden="true" />
          <input
            id="gameName"
            class="input"
            type="text"
            bind:value={gameName}
            placeholder={$translator('create.namePlaceholder')}
            required
            maxlength="50"
            autocomplete="off"
            disabled={loading}
          />
        </div>
        <p class="field-hint">{$translator('create.nameHint')}</p>
      </div>

      <div class="field">
        <label class="field-label" for="maxPrice">
          <span>{$translator('create.budgetLabel')}</span>
          <span class="budget-pill">{maxPrice} €</span>
        </label>
        <input
          id="maxPrice"
          class="range"
          type="range"
          bind:value={maxPrice}
          min="0"
          max="50"
          step="5"
          disabled={loading}
          style="--range-progress: {rangeProgress}%"
        />
        <div class="range-scale" aria-hidden="true">
          <span>0 €</span>
          <span>25 €</span>
          <span>50 €</span>
        </div>
        <p class="field-hint">{$translator('create.budgetHint')}</p>
      </div>

      <div class="field">
        <label class="field-label" for="exchangeDate">{$translator('create.dateLabel')}</label>
        <div class="input-wrap">
          <Calendar class="input-icon" size={18} aria-hidden="true" />
          <input
            id="exchangeDate"
            class="input"
            type="date"
            bind:value={exchangeDate}
            required
            min={minDate}
            disabled={loading}
          />
        </div>
      </div>

      <div class="field">
        <label class="field-label" for="adminPassword">{$translator('create.passwordLabel')}</label>
        <div class="input-wrap">
          <KeyRound class="input-icon" size={18} aria-hidden="true" />
          <input
            id="adminPassword"
            class="input"
            type="password"
            bind:value={adminPassword}
            placeholder={$translator('create.passwordPlaceholder')}
            required
            minlength="6"
            maxlength="128"
            autocomplete="new-password"
            disabled={loading}
          />
        </div>
        <p class="field-hint">
          {$translator('create.passwordHint')}
        </p>
      </div>

      <div class="field">
        <label class="field-label" for="ownerEmail">{$translator('create.ownerEmailLabel')}</label>
        <div class="input-wrap">
          <Mail class="input-icon" size={18} aria-hidden="true" />
          <input
            id="ownerEmail"
            class="input"
            type="email"
            bind:value={ownerEmail}
            placeholder={$translator('create.ownerEmailPlaceholder')}
            required
            maxlength="255"
            autocomplete="email"
            disabled={loading}
          />
        </div>
        <p class="field-hint">
          {$translator('create.ownerEmailHint')}
          <a class="privacy-link" href="/privacidad">{$translator('privacy.linkLabel')}</a>
        </p>
      </div>

      <button
        type="submit"
        class="btn btn-primary btn-block submit-btn"
        disabled={loading ||
          !gameName.trim() ||
          !ownerEmail.trim() ||
          adminPassword.length < 6}
      >
        {#if loading}
          <span class="spinner" aria-hidden="true"></span>
          <span>{$translator('create.submitting')}</span>
        {:else}
          <span>{$translator('create.submit')}</span>
          <ArrowRight size={18} aria-hidden="true" />
        {/if}
      </button>

      <p class="form-note">{$translator('create.formNote')}</p>
    </form>
  {/if}
</div>

<style>
  .create-game-form {
    padding: 1.5rem 1.15rem 1.15rem;
  }

  .form-header {
    display: flex;
    align-items: center;
    gap: 0.8rem;
    margin-bottom: 1.4rem;
  }

  .form-icon {
    display: grid;
    flex: none;
    place-items: center;
    width: 44px;
    height: 44px;
    color: var(--cranberry-700);
    background: rgba(179, 32, 46, 0.08);
    border: 1px solid rgba(179, 32, 46, 0.18);
    border-radius: 12px;
  }

  .form-header h2 {
    margin: 0 0 0.15rem;
    color: var(--ink-900);
    font-size: 1.3rem;
    font-weight: 600;
    letter-spacing: -0.02em;
  }

  .form-header p {
    margin: 0;
    color: rgba(16, 24, 32, 0.68);
    font-size: 0.82rem;
    line-height: 1.4;
  }

  .form-error {
    margin-bottom: 1.1rem;
  }

  .form-body {
    display: grid;
    gap: 1.2rem;
  }

  .budget-pill {
    display: inline-flex;
    align-items: center;
    min-height: 30px;
    padding: 0.2rem 0.65rem;
    color: var(--amber-700);
    background: rgba(242, 193, 78, 0.24);
    border: 1px solid rgba(138, 90, 0, 0.26);
    border-radius: var(--r-pill);
    font-size: 0.82rem;
    font-weight: 700;
    white-space: nowrap;
  }

  .range {
    width: 100%;
    height: 44px;
    padding: 0;
    margin: 0;
    background: transparent;
    cursor: pointer;
    -webkit-appearance: none;
    appearance: none;
  }

  .range::-webkit-slider-runnable-track {
    height: 8px;
    background: linear-gradient(
      to right,
      var(--cranberry-600) 0%,
      var(--cranberry-600) var(--range-progress),
      rgba(16, 24, 32, 0.14) var(--range-progress),
      rgba(16, 24, 32, 0.14) 100%
    );
    border-radius: var(--r-pill);
  }

  .range::-webkit-slider-thumb {
    width: 28px;
    height: 28px;
    margin-top: -10px;
    background: var(--cream-100);
    border: 4px solid var(--cranberry-600);
    border-radius: 50%;
    box-shadow: 0 4px 14px rgba(16, 24, 32, 0.28);
    transition: transform var(--dur-fast) ease;
    -webkit-appearance: none;
    appearance: none;
  }

  .range:active::-webkit-slider-thumb {
    transform: scale(1.08);
  }

  .range::-moz-range-track {
    height: 8px;
    background: rgba(16, 24, 32, 0.14);
    border-radius: var(--r-pill);
  }

  .range::-moz-range-progress {
    height: 8px;
    background: var(--cranberry-600);
    border-radius: var(--r-pill);
  }

  .range::-moz-range-thumb {
    width: 22px;
    height: 22px;
    background: var(--cream-100);
    border: 4px solid var(--cranberry-600);
    border-radius: 50%;
    box-shadow: 0 4px 14px rgba(16, 24, 32, 0.28);
  }

  .range:focus-visible {
    outline: 3px solid var(--focus-on-paper);
    outline-offset: 4px;
    border-radius: var(--r-pill);
  }

  .range-scale {
    display: flex;
    justify-content: space-between;
    margin-top: -0.25rem;
    color: rgba(16, 24, 32, 0.62);
    font-size: 0.7rem;
    font-weight: 600;
  }

  .submit-btn {
    min-height: 56px;
    margin-top: 0.2rem;
    font-size: 1.02rem;
  }

  .form-note {
    margin: -0.35rem 0 0;
    color: rgba(16, 24, 32, 0.62);
    font-size: 0.76rem;
    text-align: center;
  }

  /* Success state ------------------------------------------ */

  .success-card {
    padding: 0.35rem 0;
  }

  .success-hero {
    text-align: center;
  }

  .success-mark {
    display: grid;
    place-items: center;
    width: 62px;
    height: 62px;
    margin: 0 auto 0.9rem;
    color: var(--cream-100);
    background: linear-gradient(145deg, var(--pine-500), var(--pine-700));
    border: 1px dashed rgba(255, 246, 232, 0.55);
    border-radius: 50%;
    box-shadow: 0 16px 36px -18px rgba(31, 90, 70, 0.65);
  }

  .success-hero h2 {
    margin: 0.35rem 0 0.5rem;
    color: var(--ink-900);
    font-size: clamp(1.4rem, 5.5vw, 1.8rem);
    font-weight: 600;
    line-height: 1.15;
    letter-spacing: -0.025em;
    text-wrap: balance;
  }

  .success-lede {
    max-width: 40ch;
    margin: 0 auto;
    color: rgba(16, 24, 32, 0.72);
    font-size: 0.86rem;
    line-height: 1.5;
  }

  .code-card {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 0.35rem;
    padding: 1.15rem 1rem;
    margin: 1.35rem 0 1.1rem;
    text-align: center;
    background: rgba(255, 255, 255, 0.42);
    border: 1px dashed rgba(138, 90, 0, 0.4);
    border-radius: var(--r-md);
  }

  .code-label {
    color: rgba(16, 24, 32, 0.62);
    font-size: 0.66rem;
    font-weight: 700;
    letter-spacing: 0.14em;
    text-transform: uppercase;
  }

  .code-value {
    max-width: 100%;
    color: var(--cranberry-700);
    font-family: var(--font-mono);
    font-size: clamp(1.6rem, 9vw, 2.15rem);
    font-weight: 700;
    line-height: 1.2;
    letter-spacing: 0.16em;
    overflow-wrap: anywhere;
  }

  .copy-btn {
    min-height: 48px;
    margin-top: 0.55rem;
    color: var(--ink-900);
    background: rgba(16, 24, 32, 0.04);
    border-color: var(--field-border);
  }

  .copy-btn.is-copied {
    color: var(--pine-700);
    background: rgba(47, 122, 94, 0.12);
    border-color: rgba(31, 90, 70, 0.34);
  }

  .detail-list {
    display: grid;
    gap: 0.5rem;
    padding: 0;
    margin: 0;
    list-style: none;
    text-align: left;
  }

  .detail-list li {
    display: flex;
    align-items: center;
    gap: 0.7rem;
    min-width: 0;
    padding: 0.65rem 0.75rem;
    background: rgba(255, 255, 255, 0.4);
    border: 1px solid rgba(16, 24, 32, 0.12);
    border-radius: var(--r-md);
  }

  .detail-icon {
    display: grid;
    flex: none;
    place-items: center;
    width: 34px;
    height: 34px;
    color: var(--cranberry-700);
    background: rgba(179, 32, 46, 0.08);
    border-radius: var(--r-sm);
  }

  .detail-copy {
    display: flex;
    flex: 1 1 auto;
    flex-direction: column;
    min-width: 0;
  }

  .detail-copy span {
    color: rgba(16, 24, 32, 0.58);
    font-size: 0.66rem;
    font-weight: 700;
    letter-spacing: 0.1em;
    text-transform: uppercase;
  }

  .detail-copy strong {
    max-width: 100%;
    overflow-wrap: anywhere;
    color: var(--ink-900);
    font-size: 0.88rem;
    font-weight: 600;
  }

  .next-step {
    display: flex;
    align-items: flex-start;
    gap: 0.7rem;
    padding: 0.85rem 0.9rem;
    margin: 1.1rem 0;
    color: var(--ink-900);
    background: rgba(242, 193, 78, 0.18);
    border: 1px solid rgba(138, 90, 0, 0.22);
    border-radius: var(--r-md);
  }

  .next-step > :global(svg) {
    flex: none;
    margin-top: 0.15rem;
    color: var(--amber-700);
  }

  .next-step p {
    margin: 0;
    font-size: 0.79rem;
    line-height: 1.5;
  }

  .next-step strong {
    display: block;
    margin-bottom: 0.1rem;
    color: var(--amber-700);
    font-size: 0.68rem;
    letter-spacing: 0.1em;
    text-transform: uppercase;
  }

  .secondary-btn {
    min-height: 50px;
    color: var(--ink-900);
    background: transparent;
    border-color: var(--field-border);
  }

  @media (hover: hover) {
    .copy-btn:hover:not(:disabled),
    .secondary-btn:hover:not(:disabled) {
      background: rgba(16, 24, 32, 0.06);
      border-color: rgba(16, 24, 32, 0.5);
    }
  }

  @media (min-width: 640px) {
    .create-game-form {
      padding: 1.9rem 1.6rem 1.6rem;
    }

    .form-body {
      gap: 1.35rem;
    }
  }
</style>
