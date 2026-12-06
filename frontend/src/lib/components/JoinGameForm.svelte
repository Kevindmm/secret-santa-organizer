<!-- frontend/src/lib/components/JoinGameForm.svelte -->
<script lang="ts">
  import { tick } from 'svelte';
  import {
    AlertCircle,
    ArrowRight,
    KeyRound,
    Link2,
    Mail,
    MailCheck,
    RefreshCw,
    Sparkles,
    User,
    UserPlus
  } from 'lucide-svelte';
  import { apiJsonOrNull, gamesApi, type JoinResult } from '$lib/api';
  import { t } from '$lib/i18n/index.svelte.js';

  interface Props {
    /** Game code prefilled from an invitation link (`#codigo=...`). */
    initialCode?: string;
  }

  interface FormError {
    key: string;
    params?: Record<string, string | number>;
  }

  let { initialCode = '' }: Props = $props();

  // State
  let gameCode = $state('');
  let participantName = $state('');
  let participantEmail = $state('');
  let participantWishlist = $state('');
  let loading = $state(false);
  let error = $state<FormError | null>(null);
  /**
   * Result reported by the API. The participant only enters the draw after
   * opening the confirmation link, so "joined" is no longer a single state.
   */
  let outcome = $state<JoinResult['outcome'] | null>(null);

  // Auto-uppercase game code
  const formattedGameCode = $derived(gameCode.toUpperCase());

  let nameInput = $state.raw<HTMLInputElement | null>(null);
  let appliedInitialCode = $state('');

  // An invite link carries the code in the URL hash. Prefill it once and move
  // the focus to the name field so the invitee only has to add their details.
  $effect(() => {
    if (initialCode && initialCode !== appliedInitialCode) {
      appliedInitialCode = initialCode;
      void applyInitialCode(initialCode);
    }
  });

  async function applyInitialCode(code: string): Promise<void> {
    gameCode = code;
    await tick();
    nameInput?.focus();
  }

  // API call to join game
  async function joinGame(): Promise<void> {
    // Validation
    if (!gameCode.trim()) {
      error = { key: 'join.errorGameCode' };
      return;
    }
    if (!participantName.trim()) {
      error = { key: 'join.errorName' };
      return;
    }
    if (!participantEmail.trim() || !isValidEmail(participantEmail)) {
      error = { key: 'join.errorEmail' };
      return;
    }

    loading = true;
    error = null;

    try {
      const response = await gamesApi.join(formattedGameCode, {
        name: participantName,
        email: participantEmail,
        wishList: participantWishlist
      });

      if (!response.ok) {
        if (response.status === 404) {
          error = { key: 'join.errorNotFound' };
        } else if (response.status === 409) {
          error = { key: 'join.errorConflict' };
        } else if (response.status === 429) {
          error = { key: 'join.errorRateLimit' };
        } else {
          error = { key: 'join.errorGeneric' };
        }
        return;
      }

      const data = await apiJsonOrNull<JoinResult>(response);
      // EMAIL_FAILED also answers 200: the row exists but no link was sent.
      outcome = data?.outcome || 'CONFIRMATION_SENT';
    } catch {
      error = { key: 'join.errorNetwork' };
    } finally {
      loading = false;
    }
  }

  // Retry after a delivery failure. The backend applies no cooldown when the
  // previous attempt never reached Brevo, so an immediate retry is allowed.
  function retryConfirmation(): void {
    outcome = null;
    void joinGame();
  }

  // Simple email validation
  function isValidEmail(email: string): boolean {
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
  }

  // Reset form
  function joinAnother(): void {
    outcome = null;
    error = null;
    gameCode = '';
    participantName = '';
    participantEmail = '';
    participantWishlist = '';
  }
</script>

<div class="join-game-form paper envelope">
  {#if outcome}
    <div class="success-card pop-in" role="status">
      <div class="success-hero">
        <span class="success-mark" class:warning={outcome === 'EMAIL_FAILED'} aria-hidden="true">
          {#if outcome === 'EMAIL_FAILED'}
            <AlertCircle size={30} strokeWidth={2.2} />
          {:else}
            <MailCheck size={30} strokeWidth={2.2} />
          {/if}
        </span>

        {#if outcome === 'EMAIL_FAILED'}
          <p class="eyebrow warning-text">{t('join.emailFailedEyebrow')}</p>
          <h2>{t('join.emailFailedTitle')}</h2>
          <p class="success-lede">
            {t('join.emailFailedLedeBefore')}<strong>{participantEmail}</strong>{t('join.emailFailedLedeAfter')}
          </p>
        {:else if outcome === 'ALREADY_PENDING'}
          <p class="eyebrow">{t('join.alreadyPendingEyebrow')}</p>
          <h2>{t('join.alreadyPendingTitle', { name: participantName })}</h2>
          <p class="success-lede">
            {t('join.alreadyPendingLedeBefore')}<strong>{participantEmail}</strong>{t('join.alreadyPendingLedeAfter')}
          </p>
        {:else}
          <p class="eyebrow">{t('join.confirmEyebrow')}</p>
          <h2>{t('join.confirmTitle', { name: participantName })}</h2>
          <p class="success-lede">
            {t('join.confirmLedeBefore')}<strong>{participantEmail}</strong>{t('join.confirmLedeAfter')}
          </p>
        {/if}

        <div class="pill-row">
          <span class="chip chip-gold">
            <KeyRound size={14} aria-hidden="true" />
            {formattedGameCode}
          </span>
          <span class="chip name-chip">
            <User size={14} aria-hidden="true" />
            <span class="truncate">{participantName}</span>
          </span>
        </div>
      </div>

      {#if outcome === 'EMAIL_FAILED'}
        <div class="info-card warning-card">
          <h3>
            <AlertCircle size={17} aria-hidden="true" />
            {t('join.emailFailedHelpTitle')}
          </h3>
          <p class="warning-copy">
            {t('join.emailFailedHelpBody')}
          </p>
        </div>
      {:else}
        <div class="info-card">
          <h3>
            <Mail size={17} aria-hidden="true" />
            {t('join.whatNowTitle')}
          </h3>
          <ol>
            <li>
              <span aria-hidden="true">1</span>
              {t('join.whatNow1')}
            </li>
            <li>
              <span aria-hidden="true">2</span>
              {t('join.whatNow2')}
            </li>
            <li>
              <span aria-hidden="true">3</span>
              {t('join.whatNow3')}
            </li>
          </ol>
        </div>

        <div class="next-step">
          <Sparkles size={18} aria-hidden="true" />
          <p>
            <strong>{t('join.noConfirmTitle')}</strong>
            {t('join.noConfirmBody')}
          </p>
        </div>
      {/if}

      {#if outcome === 'EMAIL_FAILED'}
        <div class="success-actions">
          <button
            type="button"
            class="btn btn-primary btn-block"
            onclick={retryConfirmation}
            disabled={loading}
          >
            {#if loading}
              <span class="spinner" aria-hidden="true"></span>
              {t('join.retrying')}
            {:else}
              <RefreshCw size={17} aria-hidden="true" />
              {t('join.resend')}
            {/if}
          </button>
          <button type="button" class="btn btn-secondary btn-block secondary-btn" onclick={joinAnother}>
            <UserPlus size={17} aria-hidden="true" />
            {t('join.tryAnotherEmail')}
          </button>
        </div>
      {:else}
        <button
          type="button"
          class="btn btn-secondary btn-block secondary-btn"
          onclick={joinAnother}
        >
          <UserPlus size={17} aria-hidden="true" />
          {t('join.joinAnother')}
        </button>
      {/if}
    </div>
  {:else}
    <div class="form-header">
      <span class="form-icon" aria-hidden="true">
        <Link2 size={21} strokeWidth={1.8} />
      </span>
      <div>
        <h2>{t('join.headerTitle')}</h2>
        <p>{t('join.headerSubtitle')}</p>
      </div>
    </div>

    {#if error}
      <div class="alert alert-error form-error" role="alert">
        <AlertCircle size={17} aria-hidden="true" />
        <span>{t(error.key, error.params)}</span>
      </div>
    {/if}

    <form class="form-body" onsubmit={(event) => { event.preventDefault(); joinGame(); }}>
      <div class="field">
        <label class="field-label" for="gameCode">{t('join.gameCodeLabel')}</label>
        <div class="input-wrap">
          <KeyRound class="input-icon" size={18} aria-hidden="true" />
          <input
            id="gameCode"
            class="input code-input"
            type="text"
            bind:value={gameCode}
            placeholder={t('join.gameCodePlaceholder')}
            required
            maxlength="8"
            autocomplete="off"
            autocapitalize="characters"
            spellcheck="false"
            disabled={loading}
          />
        </div>
        {#if gameCode.trim()}
          <p class="field-hint code-hint">
            <span>{t('join.codeHintJoinedBefore')}<strong>{formattedGameCode}</strong>{t('join.codeHintJoinedAfter')}</span>
          </p>
        {:else}
          <p class="field-hint">{t('join.codeHintMissing')}</p>
        {/if}
      </div>

      <div class="field">
        <label class="field-label" for="participantName">{t('join.nameLabel')}</label>
        <div class="input-wrap">
          <User class="input-icon" size={18} aria-hidden="true" />
          <input
            id="participantName"
            class="input"
            type="text"
            bind:value={participantName}
            bind:this={nameInput}
            placeholder={t('join.namePlaceholder')}
            required
            maxlength="50"
            autocomplete="name"
            disabled={loading}
          />
        </div>
      </div>

      <div class="field">
        <label class="field-label" for="participantEmail">{t('join.emailLabel')}</label>
        <div class="input-wrap">
          <Mail class="input-icon" size={18} aria-hidden="true" />
          <input
            id="participantEmail"
            class="input"
            type="email"
            bind:value={participantEmail}
            placeholder={t('join.emailPlaceholder')}
            required
            autocomplete="email"
            inputmode="email"
            disabled={loading}
          />
        </div>
        <p class="field-hint">
          {t('join.emailHint')}
          <a class="privacy-link" href="/privacidad">{t('privacy.linkLabel')}</a>
        </p>
      </div>

      <div class="field">
        <label class="field-label" for="participantWishlist">
          <span>{t('join.wishlistLabel')}</span>
          <span class="optional-tag">{t('join.optional')}</span>
        </label>
        <textarea
          id="participantWishlist"
          class="input"
          bind:value={participantWishlist}
          placeholder={t('join.wishlistPlaceholder')}
          rows="4"
          maxlength="200"
          disabled={loading}
        ></textarea>
        <div class="field-foot">
          <p class="field-hint">{t('join.wishlistHint')}</p>
          <span class="char-count">{participantWishlist.length}/200</span>
        </div>
      </div>

      <button
        type="submit"
        class="btn btn-primary btn-block submit-btn"
        disabled={loading ||
          !gameCode.trim() ||
          !participantName.trim() ||
          !participantEmail.trim()}
      >
        {#if loading}
          <span class="spinner" aria-hidden="true"></span>
          <span>{t('join.submitting')}</span>
        {:else}
          <span>{t('join.submit')}</span>
          <ArrowRight size={18} aria-hidden="true" />
        {/if}
      </button>

      <p class="form-note">
        {t('join.formNote')}
      </p>
    </form>
  {/if}
</div>

<style>
  .join-game-form {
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

  .code-input {
    font-family: "SFMono-Regular", Consolas, "Liberation Mono", monospace;
    font-weight: 600;
    letter-spacing: 0.12em;
    text-transform: uppercase;
  }

  .code-hint strong {
    color: var(--amber-700);
    letter-spacing: 0.08em;
  }

  .optional-tag {
    display: inline-flex;
    align-items: center;
    min-height: 26px;
    padding: 0.12rem 0.55rem;
    color: rgba(16, 24, 32, 0.72);
    background: rgba(16, 24, 32, 0.05);
    border: 1px solid rgba(16, 24, 32, 0.16);
    border-radius: var(--r-pill);
    font-size: 0.66rem;
    font-weight: 600;
    letter-spacing: 0.04em;
    text-transform: uppercase;
  }

  .field-foot {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 0.75rem;
  }

  .char-count {
    flex: none;
    color: rgba(16, 24, 32, 0.62);
    font-size: 0.7rem;
    font-variant-numeric: tabular-nums;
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

  .success-mark.warning {
    color: var(--cream-100);
    background: linear-gradient(145deg, #b8862a, var(--amber-700));
    border-color: rgba(138, 90, 0, 0.45);
    box-shadow: 0 16px 36px -18px rgba(138, 90, 0, 0.5);
  }

  .warning-text {
    color: var(--amber-700);
  }

  .success-lede strong {
    color: var(--ink-900);
    font-weight: 600;
    overflow-wrap: anywhere;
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

  .pill-row {
    display: flex;
    flex-wrap: wrap;
    justify-content: center;
    gap: 0.5rem;
    margin-top: 1rem;
  }

  .pill-row .chip :global(svg) {
    color: var(--amber-700);
  }

  .name-chip {
    max-width: 100%;
  }

  .truncate {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .info-card {
    padding: 1rem;
    margin: 1.25rem 0;
    background: rgba(255, 255, 255, 0.4);
    border: 1px solid rgba(16, 24, 32, 0.12);
    border-radius: var(--r-md);
    text-align: left;
  }

  .info-card h3 {
    display: flex;
    align-items: center;
    gap: 0.45rem;
    margin: 0 0 0.8rem;
    color: var(--ink-900);
    font-size: 0.9rem;
    font-weight: 650;
  }

  .info-card h3 :global(svg) {
    color: var(--amber-700);
  }

  .info-card ol {
    display: grid;
    gap: 0.65rem;
    padding: 0;
    margin: 0;
    list-style: none;
  }

  .info-card li {
    display: flex;
    align-items: flex-start;
    gap: 0.6rem;
    color: rgba(16, 24, 32, 0.74);
    font-size: 0.81rem;
    line-height: 1.45;
  }

  .info-card li > span {
    display: grid;
    flex: none;
    place-items: center;
    width: 24px;
    height: 24px;
    color: var(--amber-700);
    background: rgba(242, 193, 78, 0.24);
    border-radius: 50%;
    font-size: 0.68rem;
    font-weight: 700;
  }

  .warning-card {
    background: rgba(242, 193, 78, 0.16);
    border-color: rgba(138, 90, 0, 0.24);
  }

  .warning-card h3 :global(svg) {
    color: var(--amber-700);
  }

  .warning-copy {
    margin: 0;
    color: rgba(16, 24, 32, 0.74);
    font-size: 0.81rem;
    line-height: 1.5;
  }

  .success-actions {
    display: grid;
    gap: 0.6rem;
  }

  .next-step {
    display: flex;
    align-items: flex-start;
    gap: 0.7rem;
    padding: 0.85rem 0.9rem;
    margin-bottom: 1.1rem;
    color: var(--ink-900);
    background: rgba(242, 193, 78, 0.18);
    border: 1px solid rgba(138, 90, 0, 0.22);
    border-radius: var(--r-md);
    text-align: left;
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
    .secondary-btn:hover:not(:disabled) {
      background: rgba(16, 24, 32, 0.06);
      border-color: rgba(16, 24, 32, 0.5);
    }
  }

  @media (min-width: 640px) {
    .join-game-form {
      padding: 1.9rem 1.6rem 1.6rem;
    }

    .form-body {
      gap: 1.35rem;
    }
  }
</style>
