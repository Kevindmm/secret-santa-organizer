<!-- frontend/src/routes/privacidad/+page.svelte -->
<script lang="ts">
  import { ArrowLeft, ShieldCheck } from 'lucide-svelte';
  import ChristmasLayout from '$lib/components/ChristmasLayout.svelte';
  import { t } from '$lib/i18n/index.svelte.js';
</script>

<svelte:head>
  <title>{t('privacy.pageTitle')}</title>
  <meta name="description" content={t('privacy.metaDescription')} />
</svelte:head>

<ChristmasLayout title={t('privacy.layoutTitle')}>
  <section class="privacy-wrap">
    <article class="privacy-card paper">
      <header class="privacy-header">
        <span class="privacy-mark" aria-hidden="true">
          <ShieldCheck size={26} strokeWidth={2.1} />
        </span>
        <p class="eyebrow">{t('privacy.eyebrow')}</p>
        <h1>{t('privacy.title')}</h1>
        <p class="updated">{t('privacy.updated')}</p>
      </header>

      <p class="intro">{t('privacy.intro')}</p>

      <div class="privacy-section">
        <h2>{t('privacy.controllerTitle')}</h2>
        <p>{t('privacy.controllerBody')}</p>
      </div>

      <div class="privacy-section">
        <h2>{t('privacy.dataTitle')}</h2>
        <p>{t('privacy.dataParticipants')}</p>
        <p>{t('privacy.dataOrganizer')}</p>
        <p>{t('privacy.dataTechnical')}</p>
      </div>

      <div class="privacy-section">
        <h2>{t('privacy.purposeTitle')}</h2>
        <p>{t('privacy.purposeBody')}</p>
      </div>

      <div class="privacy-section">
        <h2>{t('privacy.basisTitle')}</h2>
        <p>{t('privacy.basisBody')}</p>
      </div>

      <div class="privacy-section">
        <h2>{t('privacy.retentionTitle')}</h2>
        <p>{t('privacy.retentionBody')}</p>
      </div>

      <div class="privacy-section">
        <h2>{t('privacy.recipientsTitle')}</h2>
        <p>{t('privacy.recipientsBody')}</p>
      </div>

      <div class="privacy-section">
        <h2>{t('privacy.cookiesTitle')}</h2>
        <p>{t('privacy.cookiesBody')}</p>
      </div>

      <div class="privacy-section">
        <h2>{t('privacy.rightsTitle')}</h2>
        <p>{t('privacy.rightsBody')}</p>
      </div>

      <div class="privacy-section">
        <h2>{t('privacy.securityTitle')}</h2>
        <p>{t('privacy.securityBody')}</p>
      </div>

      <div class="privacy-section">
        <h2>{t('privacy.contactTitle')}</h2>
        <p>{t('privacy.contactBody')}</p>
      </div>

      <p class="legal-note">{t('privacy.legalNote')}</p>

      <a class="btn btn-secondary back-link" href="/">
        <ArrowLeft size={17} strokeWidth={2} aria-hidden="true" />
        {t('privacy.backHome')}
      </a>
    </article>
  </section>
</ChristmasLayout>

<style>
  .privacy-wrap {
    width: min(100%, 880px);
    margin: 0 auto;
    padding: 2rem 1rem 4.5rem;
  }

  /* Documento legal: medida de 68 caracteres y separadores de tinta. */
  .privacy-card {
    padding: clamp(1.4rem, 5vw, 3rem);
    border-radius: var(--radius-lg);
  }

  .privacy-header {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 0.55rem;
    padding-bottom: 1.4rem;
    margin-bottom: 1.5rem;
    border-bottom: 1px solid rgba(16, 24, 32, 0.18);
  }

  .privacy-mark {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 48px;
    height: 48px;
    margin-bottom: 0.35rem;
    border-radius: 50%;
    color: var(--cranberry-700);
    background: rgba(179, 32, 46, 0.08);
    border: 1px solid rgba(179, 32, 46, 0.18);
  }

  .privacy-header .eyebrow {
    margin: 0;
  }

  .privacy-header h1 {
    margin: 0;
    color: var(--ink-900);
    font-size: clamp(1.7rem, 4.5vw, 2.4rem);
    line-height: 1.15;
  }

  .updated {
    margin: 0;
    color: rgba(16, 24, 32, 0.6);
    font-size: 0.85rem;
  }

  .intro {
    max-width: 68ch;
    margin: 0;
    color: rgba(16, 24, 32, 0.78);
    line-height: 1.7;
  }

  .privacy-section {
    max-width: 68ch;
    padding-top: 1.5rem;
    margin-top: 1.5rem;
    border-top: 1px solid rgba(16, 24, 32, 0.12);
  }

  .privacy-section h2 {
    margin: 0 0 0.6rem;
    font-size: 1.1rem;
    line-height: 1.25;
    color: var(--ink-900);
  }

  .privacy-section p {
    margin: 0.45rem 0 0;
    color: rgba(16, 24, 32, 0.78);
    line-height: 1.68;
  }

  .legal-note {
    max-width: 68ch;
    margin: 2rem 0 0;
    padding-top: 1.2rem;
    border-top: 1px solid rgba(16, 24, 32, 0.18);
    color: rgba(16, 24, 32, 0.62);
    font-size: 0.85rem;
    line-height: 1.6;
  }

  .back-link {
    display: inline-flex;
    align-items: center;
    gap: 0.5rem;
    min-height: 44px;
    margin-top: 1.6rem;
    text-decoration: none;
  }

  @media (max-width: 640px) {
    .privacy-wrap {
      padding: 1.25rem 0.85rem 3rem;
    }

    .privacy-section {
      padding-top: 1.25rem;
      margin-top: 1.25rem;
    }
  }
</style>
