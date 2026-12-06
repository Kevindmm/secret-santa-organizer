<!-- frontend/src/routes/confirmar/+page.svelte -->
<script lang="ts">
  import {
    AlertCircle,
    ArrowLeft,
    Check,
    Clock,
    KeyRound,
    MailCheck
  } from 'lucide-svelte';
  import ChristmasLayout from '$lib/components/ChristmasLayout.svelte';
  import { apiJsonOrNull, participantsApi, type ConfirmationResult } from '$lib/api';
  import { t } from '$lib/i18n/index.svelte.js';

  /**
   * loading   -> waiting for the API
   * confirmed -> the address is verified and the participant is in the draw
   * invalid   -> unknown, malformed or expired token
   * draw-done -> the draw already happened, late confirmations are useless
   * throttled -> too many attempts from this connection
   * network   -> the API could not be reached
   * missing   -> the link was opened without a token
   */
  type ConfirmState =
    | 'loading'
    | 'confirmed'
    | 'invalid'
    | 'draw-done'
    | 'throttled'
    | 'network'
    | 'missing';

  let viewState = $state<ConfirmState>('loading');
  let gameId = $state('');
  let gameName = $state('');
  let participantName = $state('');

  // El lacre cambia de material: pino al confirmar, cranberry cuando el
  // sorteo ya estaba hecho, ámbar cuando el enlace caducó o no vale.
  const sealTone = $derived(viewState === 'draw-done' ? 'seal-cranberry' : 'seal-amber');

  // The confirmation token travels in the query string and is sent from the
  // browser, so it never reaches the server logs as part of a GET.
  $effect(() => {
    void confirmParticipant();
  });

  async function confirmParticipant(): Promise<void> {
    const token = new URLSearchParams(window.location.search).get('token')?.trim();

    if (!token) {
      viewState = 'missing';
      return;
    }

    try {
      const response = await participantsApi.confirm({ token });

      if (response.ok) {
        const data = await apiJsonOrNull<ConfirmationResult>(response);
        gameId = typeof data?.gameId === 'string' ? data.gameId : '';
        gameName = typeof data?.gameName === 'string' ? data.gameName : '';
        participantName = typeof data?.name === 'string' ? data.name : '';
        viewState = 'confirmed';
        return;
      }

      if (response.status === 409) {
        viewState = 'draw-done';
      } else if (response.status === 429) {
        viewState = 'throttled';
      } else {
        viewState = 'invalid';
      }
    } catch {
      viewState = 'network';
    }
  }
</script>

<svelte:head>
  <title>{t('confirm.pageTitle')}</title>
  <meta name="robots" content="noindex" />
</svelte:head>

<ChristmasLayout title={t('confirm.layoutTitle')}>
  <section class="confirm-wrap">
    <div class="confirm-card paper envelope" aria-live="polite">
      {#if viewState === 'loading'}
        <div class="state">
          <span class="spinner state-spinner" aria-hidden="true"></span>
          <h1>{t('confirm.loadingTitle')}</h1>
          <p>{t('confirm.loadingBody')}</p>
        </div>
      {:else if viewState === 'confirmed'}
        <div class="state">
          <span class="state-mark seal seal-pine pop-in" aria-hidden="true">
            <Check size={30} strokeWidth={2.2} />
          </span>
          <p class="eyebrow">{t('confirm.confirmedEyebrow')}</p>
          <h1>
            {participantName
              ? t('confirm.confirmedTitleNamed', { name: participantName })
              : t('confirm.confirmedTitle')}
          </h1>
          <p class="state-lede">
            {t('confirm.confirmedBodyBefore')}{#if gameName}{t('confirm.confirmedBodyWithGame')}<strong>{gameName}</strong>{/if}{t('confirm.confirmedBodyAfter')}
          </p>

          {#if gameId}
            <div class="pill-row">
              <span class="chip chip-gold">
                <KeyRound size={14} aria-hidden="true" />
                {gameId}
              </span>
            </div>
          {/if}

          <div class="info-card">
            <h2>
              <MailCheck size={17} aria-hidden="true" />
              {t('confirm.whatNowTitle')}
            </h2>
            <ol>
              <li>
                <span aria-hidden="true">1</span>
                {t('confirm.whatNow1')}
              </li>
              <li>
                <span aria-hidden="true">2</span>
                {t('confirm.whatNow2')}
              </li>
              <li>
                <span aria-hidden="true">3</span>
                {t('confirm.whatNow3')}
              </li>
            </ol>
          </div>

          <a class="btn btn-primary btn-block home-link" href="/">
            <ArrowLeft size={17} aria-hidden="true" />
            {t('confirm.backHome')}
          </a>
        </div>
      {:else}
        <div class="state">
          <span class="state-mark {sealTone} pop-in" aria-hidden="true">
            {#if viewState === 'draw-done'}
              <Clock size={30} strokeWidth={2.2} />
            {:else}
              <AlertCircle size={30} strokeWidth={2.2} />
            {/if}
          </span>

          {#if viewState === 'draw-done'}
            <p class="eyebrow">{t('confirm.drawDoneEyebrow')}</p>
            <h1>{t('confirm.drawDoneTitle')}</h1>
            <p class="state-lede">
              {t('confirm.drawDoneBody')}
            </p>
          {:else if viewState === 'throttled'}
            <p class="eyebrow">{t('confirm.throttledEyebrow')}</p>
            <h1>{t('confirm.throttledTitle')}</h1>
            <p class="state-lede">
              {t('confirm.throttledBody')}
            </p>
          {:else if viewState === 'network'}
            <p class="eyebrow">{t('confirm.networkEyebrow')}</p>
            <h1>{t('confirm.networkTitle')}</h1>
            <p class="state-lede">
              {t('confirm.networkBody')}
            </p>
          {:else if viewState === 'missing'}
            <p class="eyebrow">{t('confirm.missingEyebrow')}</p>
            <h1>{t('confirm.missingTitle')}</h1>
            <p class="state-lede">
              {t('confirm.missingBody')}
            </p>
          {:else}
            <p class="eyebrow">{t('confirm.invalidEyebrow')}</p>
            <h1>{t('confirm.invalidTitle')}</h1>
            <p class="state-lede">
              {t('confirm.invalidBody')}
            </p>
          {/if}

          <a class="btn btn-secondary btn-block home-link" href="/">
            <ArrowLeft size={17} aria-hidden="true" />
            {t('confirm.backHome')}
          </a>
        </div>
      {/if}
    </div>
  </section>
</ChristmasLayout>

<style>
  .confirm-wrap {
    display: grid;
    place-items: center;
    width: 100%;
    padding: 1rem 0 2rem;
  }

  .confirm-card {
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

  .seal-cranberry {
    background: linear-gradient(145deg, var(--cranberry-600), var(--cranberry-700));
    box-shadow: 0 16px 36px -18px rgba(142, 24, 35, 0.6);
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

  .state-lede strong {
    color: var(--ink-900);
    font-weight: 600;
    overflow-wrap: anywhere;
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

  .info-card {
    padding: 1rem;
    margin: 1.35rem 0;
    background: rgba(255, 255, 255, 0.42);
    border: 1px solid rgba(16, 24, 32, 0.14);
    border-radius: var(--radius-lg);
    text-align: left;
  }

  .info-card h2 {
    display: flex;
    align-items: center;
    gap: 0.45rem;
    margin: 0 0 0.8rem;
    color: var(--ink-900);
    font-size: 0.9rem;
    font-weight: 650;
  }

  .info-card h2 :global(svg) {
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
    color: rgba(16, 24, 32, 0.72);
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
    background: rgba(242, 193, 78, 0.28);
    border-radius: 50%;
    font-size: 0.68rem;
    font-weight: 700;
  }

  .home-link {
    min-height: 52px;
    margin-top: 0.4rem;
    text-decoration: none;
  }

  @media (min-width: 640px) {
    .confirm-card {
      padding: 1.9rem;
    }
  }
</style>
