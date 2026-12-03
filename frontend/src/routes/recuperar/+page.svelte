<!-- frontend/src/routes/recuperar/+page.svelte -->
<script>
  import { onMount } from 'svelte';
  import {
    AlertCircle,
    ArrowLeft,
    Check,
    KeyRound,
    LockKeyhole
  } from 'lucide-svelte';
  import ChristmasLayout from '$lib/components/ChristmasLayout.svelte';
  import { apiFetch } from '$lib/api';
  import { t } from '$lib/i18n/index.svelte.js';

  /**
   * loading -> reading the token from the URL
   * form    -> the owner can choose a new password
   * success -> the password was changed
   * invalid -> unknown, malformed or expired token
   * throttled -> too many attempts from this connection
   * network -> the API could not be reached
   * missing -> the link was opened without a token
   * @type {'loading' | 'form' | 'success' | 'invalid' | 'throttled' | 'network' | 'missing'}
   */
  let state = 'loading';
  let token = '';
  let password = '';
  let confirmation = '';
  /** @type {string | null} */
  let formError = null;
  let submitting = false;

  onMount(() => {
    // The reset link uses the fragment (#token=...) so the secret never
    // reaches server logs. Keep the query fallback for older links.
    const hash = window.location.hash.startsWith('#')
      ? window.location.hash.slice(1)
      : '';
    const hashToken = new URLSearchParams(hash).get('token')?.trim() || '';
    const queryToken =
      new URLSearchParams(window.location.search).get('token')?.trim() || '';
    token = hashToken || queryToken;
    state = token ? 'form' : 'missing';
  });

  async function submit() {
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
      const response = await apiFetch('/api/password-reset/confirm', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token, newPassword: password })
      });

      if (response.ok) {
        state = 'success';
        password = '';
        confirmation = '';
        return;
      }

      if (response.status === 429) {
        state = 'throttled';
      } else {
        state = 'invalid';
      }
    } catch {
      state = 'network';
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
    <div class="reset-card glass-card" aria-live="polite">
      {#if state === 'loading'}
        <div class="state">
          <span class="spinner state-spinner" aria-hidden="true"></span>
          <h1>{t('reset.loadingTitle')}</h1>
        </div>
      {:else if state === 'form'}
        <div class="state">
          <span class="state-mark success" aria-hidden="true">
            <LockKeyhole size={30} strokeWidth={2.2} />
          </span>
          <p class="eyebrow">{t('reset.eyebrow')}</p>
          <h1>{t('reset.title')}</h1>
          <p class="state-lede">{t('reset.subtitle')}</p>

          <form class="reset-form" on:submit|preventDefault={submit}>
            <div class="field">
              <label class="field-label" for="newPassword">{t('reset.passwordLabel')}</label>
              <div class="input-wrap">
                <KeyRound class="input-icon" size={18} aria-hidden="true" />
                <input
                  id="newPassword"
                  class="input"
                  type="password"
                  bind:value={password}
                  on:input={() => (formError = null)}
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
                  on:input={() => (formError = null)}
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
      {:else if state === 'success'}
        <div class="state">
          <span class="state-mark success" aria-hidden="true">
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
          <span class="state-mark error" aria-hidden="true">
            <AlertCircle size={30} strokeWidth={2.2} />
          </span>

          {#if state === 'throttled'}
            <p class="eyebrow">{t('reset.throttledEyebrow')}</p>
            <h1>{t('reset.throttledTitle')}</h1>
            <p class="state-lede">{t('reset.throttledBody')}</p>
          {:else if state === 'network'}
            <p class="eyebrow">{t('reset.networkEyebrow')}</p>
            <h1>{t('reset.networkTitle')}</h1>
            <p class="state-lede">{t('reset.networkBody')}</p>
          {:else if state === 'missing'}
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
  }

  .state {
    text-align: center;
  }

  .state-spinner {
    width: 34px;
    height: 34px;
    margin: 0.4rem auto 1rem;
  }

  .state-mark {
    display: grid;
    place-items: center;
    width: 62px;
    height: 62px;
    margin: 0 auto 0.9rem;
    border-radius: 22px;
  }

  .state-mark.success {
    color: #bdf6da;
    background:
      radial-gradient(circle at 30% 25%, rgba(255, 255, 255, 0.22), transparent 55%),
      linear-gradient(145deg, rgba(102, 199, 154, 0.3), rgba(45, 122, 85, 0.18));
    border: 1px solid rgba(102, 199, 154, 0.35);
    box-shadow: 0 16px 36px -18px rgba(102, 199, 154, 0.65);
  }

  .state-mark.error {
    color: #ffd7a3;
    background:
      radial-gradient(circle at 30% 25%, rgba(255, 255, 255, 0.16), transparent 55%),
      linear-gradient(145deg, rgba(233, 203, 123, 0.24), rgba(150, 96, 40, 0.16));
    border: 1px solid rgba(233, 203, 123, 0.35);
  }

  .state h1 {
    margin: 0.35rem 0 0.55rem;
    font-size: clamp(1.35rem, 5.5vw, 1.75rem);
    font-weight: 750;
    line-height: 1.15;
    letter-spacing: -0.03em;
    text-wrap: balance;
  }

  .state-lede {
    max-width: 42ch;
    margin: 0 auto;
    color: var(--text-soft);
    font-size: 0.88rem;
    line-height: 1.55;
  }

  .reset-form {
    margin-top: 1.4rem;
    text-align: left;
  }

  .inline-error {
    margin: -0.35rem 0 0.8rem;
    color: #ffc9c5;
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
