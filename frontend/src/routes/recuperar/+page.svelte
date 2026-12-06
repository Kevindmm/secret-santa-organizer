<!-- frontend/src/routes/recuperar/+page.svelte -->
<script lang="ts">
  import {
    AlertCircle,
    ArrowLeft,
    Check,
    KeyRound,
    LockKeyhole
  } from 'lucide-svelte';
  import ChristmasLayout from '$lib/components/ChristmasLayout.svelte';
  import { passwordResetApi } from '$lib/api';
  import { t } from '$lib/i18n/index.svelte.js';

  /**
   * loading -> reading the token from the URL
   * form    -> the owner can choose a new password
   * success -> the password was changed
   * invalid -> unknown, malformed or expired token
   * throttled -> too many attempts from this connection
   * network -> the API could not be reached
   * missing -> the link was opened without a token
   */
  type ResetState =
    | 'loading'
    | 'form'
    | 'success'
    | 'invalid'
    | 'throttled'
    | 'network'
    | 'missing';

  let viewState = $state<ResetState>('loading');
  let token = $state('');
  let password = $state('');
  let confirmation = $state('');
  let formError = $state<string | null>(null);
  let submitting = $state(false);

  $effect(() => {
    // The reset link uses the fragment (#token=...) so the secret never
    // reaches server logs. Keep the query fallback for older links.
    const hash = window.location.hash.startsWith('#')
      ? window.location.hash.slice(1)
      : '';
    const hashToken = new URLSearchParams(hash).get('token')?.trim() || '';
    const queryToken =
      new URLSearchParams(window.location.search).get('token')?.trim() || '';
    token = hashToken || queryToken;
    viewState = token ? 'form' : 'missing';
  });

  async function submit(): Promise<void> {
    if (submitting) return;

    if (password.length < 6) {
      formError = 'reset.short';
      return;
    }
    if (password !== confirmation) {
      formError = 'reset.mismatch';
      return;
    }

    submitting = true;
    formError = null;

    try {
      const response = await passwordResetApi.confirm({ token, newPassword: password });

      if (response.ok) {
        viewState = 'success';
        password = '';
        confirmation = '';
        return;
      }

      if (response.status === 429) {
        viewState = 'throttled';
      } else {
        viewState = 'invalid';
      }
    } catch {
      viewState = 'network';
    } finally {
      submitting = false;
    }
  }
</script>

<svelte:head>
  <title>{t('reset.pageTitle')}</title>
  <meta name="robots" content="noindex" />
  <meta name="referrer" content="no-referrer" />
</svelte:head>

<ChristmasLayout title={t('reset.layoutTitle')}>
  <section class="reset-wrap">
    <div class="reset-card paper envelope" aria-live="polite">
      {#if viewState === 'loading'}
        <div class="state">
          <span class="spinner state-spinner" aria-hidden="true"></span>
          <h1>{t('reset.loadingTitle')}</h1>
        </div>
      {:else if viewState === 'form'}
        <div class="state">
          <span class="state-mark seal seal-amber pop-in" aria-hidden="true">
            <LockKeyhole size={30} strokeWidth={2.2} />
          </span>
          <p class="eyebrow">{t('reset.eyebrow')}</p>
          <h1>{t('reset.title')}</h1>
          <p class="state-lede">{t('reset.subtitle')}</p>

          <form class="reset-form" onsubmit={(event) => { event.preventDefault(); void submit(); }}>
            <div class="field">
              <label class="field-label" for="newPassword">{t('reset.passwordLabel')}</label>
              <div class="input-wrap">
                <KeyRound class="input-icon" size={18} aria-hidden="true" />
                <input
                  id="newPassword"
                  class="input"
                  type="password"
                  bind:value={password}
                  oninput={() => (formError = null)}
                  placeholder={t('reset.passwordPlaceholder')}
                  required
                  minlength="6"
                  maxlength="128"
                  autocomplete="new-password"
                  disabled={submitting}
                />
              </div>
            </div>

            <div class="field">
              <label class="field-label" for="confirmPassword">{t('reset.confirmLabel')}</label>
              <div class="input-wrap">
                <KeyRound class="input-icon" size={18} aria-hidden="true" />
                <input
                  id="confirmPassword"
                  class="input"
                  type="password"
                  bind:value={confirmation}
                  oninput={() => (formError = null)}
                  placeholder={t('reset.confirmPlaceholder')}
                  required
                  minlength="6"
                  maxlength="128"
                  autocomplete="new-password"
                  disabled={submitting}
                />
              </div>
            </div>

            {#if formError}
              <p class="inline-error" role="alert">{t(formError)}</p>
            {/if}

            <button type="submit" class="btn btn-primary btn-block" disabled={submitting}>
              {#if submitting}
                <span class="spinner" aria-hidden="true"></span>
                <span>{t('reset.submitting')}</span>
              {:else}
                <KeyRound size={17} aria-hidden="true" />
                <span>{t('reset.submit')}</span>
              {/if}
            </button>
          </form>
        </div>
      {:else if viewState === 'success'}
        <div class="state">
          <span class="state-mark seal seal-pine pop-in" aria-hidden="true">
            <Check size={30} strokeWidth={2.2} />
          </span>
          <p class="eyebrow">{t('reset.successEyebrow')}</p>
          <h1>{t('reset.successTitle')}</h1>
          <p class="state-lede">{t('reset.successBody')}</p>
          <a class="btn btn-primary btn-block home-link" href="/">
            <ArrowLeft size={17} aria-hidden="true" />
            {t('reset.backHome')}
          </a>
        </div>
      {:else}
        <div class="state">
          <span class="state-mark seal seal-amber pop-in" aria-hidden="true">
            <AlertCircle size={30} strokeWidth={2.2} />
          </span>

          {#if viewState === 'throttled'}
            <p class="eyebrow">{t('reset.throttledEyebrow')}</p>
            <h1>{t('reset.throttledTitle')}</h1>
            <p class="state-lede">{t('reset.throttledBody')}</p>
          {:else if viewState === 'network'}
            <p class="eyebrow">{t('reset.networkEyebrow')}</p>
            <h1>{t('reset.networkTitle')}</h1>
            <p class="state-lede">{t('reset.networkBody')}</p>
          {:else if viewState === 'missing'}
            <p class="eyebrow">{t('reset.missingEyebrow')}</p>
            <h1>{t('reset.missingTitle')}</h1>
            <p class="state-lede">{t('reset.missingBody')}</p>
          {:else}
            <p class="eyebrow">{t('reset.invalidEyebrow')}</p>
            <h1>{t('reset.invalidTitle')}</h1>
            <p class="state-lede">{t('reset.invalidBody')}</p>
          {/if}

          <a class="btn btn-secondary btn-block home-link" href="/">
            <ArrowLeft size={17} aria-hidden="true" />
            {t('reset.backHome')}
          </a>
        </div>
      {/if}
    </div>
  </section>
</ChristmasLayout>

<style>
  .reset-wrap {
    display: grid;
    place-items: center;
    width: 100%;
    padding: 1rem 0 2rem;
  }

  .reset-card {
    width: 100%;
    max-width: 520px;
    padding: 1.5rem 1.2rem;
    border-radius: var(--radius-lg);
    animation: fade-up 0.45s var(--ease-out) both;
  }

  .state {
    text-align: center;
  }

  .state-spinner {
    width: 34px;
    height: 34px;
    margin: 0.4rem auto 1rem;
  }

  /* Sello de lacre: un material por resultado. */
  .state-mark {
    display: grid;
    place-items: center;
    width: 62px;
    height: 62px;
    margin: 0 auto 0.9rem;
    color: var(--cream-100);
    border: 1px dashed rgba(255, 246, 232, 0.55);
    border-radius: 50%;
  }

  .seal-pine {
    background: linear-gradient(145deg, var(--pine-500), var(--pine-700));
    box-shadow: 0 16px 36px -18px rgba(31, 90, 70, 0.65);
  }

  .seal-amber {
    color: var(--ink-900);
    background: linear-gradient(145deg, var(--gold-300), var(--gold-400));
    border-color: rgba(138, 90, 0, 0.35);
    box-shadow: 0 16px 36px -18px rgba(138, 90, 0, 0.55);
  }

  .state h1 {
    margin: 0.35rem 0 0.55rem;
    color: var(--ink-900);
    font-size: clamp(1.35rem, 5.5vw, 1.75rem);
    font-weight: 750;
    line-height: 1.15;
    letter-spacing: -0.03em;
    text-wrap: balance;
  }

  .state-lede {
    max-width: 42ch;
    margin: 0 auto;
    color: rgba(16, 24, 32, 0.72);
    font-size: 0.88rem;
    line-height: 1.55;
  }

  .reset-form {
    margin-top: 1.4rem;
    text-align: left;
  }

  .inline-error {
    margin: -0.35rem 0 0.8rem;
    color: #7a1018;
    font-size: 0.78rem;
    line-height: 1.4;
  }

  .home-link {
    min-height: 52px;
    margin-top: 1.4rem;
    text-decoration: none;
  }

  @media (min-width: 640px) {
    .reset-card {
      padding: 1.9rem;
    }
  }
</style>
