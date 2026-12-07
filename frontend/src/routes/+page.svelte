<!-- frontend/src/routes/+page.svelte -->
<script lang="ts">
  import { Mail, Shuffle, Sparkles, Users } from 'lucide-svelte';
  import ChristmasLayout from '$lib/components/ChristmasLayout.svelte';
  import TabNavigation from '$lib/components/TabNavigation.svelte';
  import CreateGameForm from '$lib/components/CreateGameForm.svelte';
  import JoinGameForm from '$lib/components/JoinGameForm.svelte';
  import { readGameCodeFromHash } from '$lib/invite';
  import { t } from '$lib/i18n/index.svelte.js';
  import type { TabId } from '$lib/tabs';

  let activeTab = $state<TabId>('join');
  let joinCode = $state('');
  let hasInviteCode = $state(false);

  const howSteps = [
    { index: '01', title: 'home.how.step1.title', body: 'home.how.step1.body' },
    { index: '02', title: 'home.how.step2.title', body: 'home.how.step2.body' },
    { index: '03', title: 'home.how.step3.title', body: 'home.how.step3.body' },
    { index: '04', title: 'home.how.step4.title', body: 'home.how.step4.body' }
  ];

  // An invite link carries the code in the URL hash. Effects only run in the
  // browser, so the server renders the plain workspace.
  $effect(() => {
    const code = readGameCodeFromHash(window.location.hash);
    if (code) {
      joinCode = code;
      hasInviteCode = true;
      activeTab = 'join';
    }
  });
</script>

<ChristmasLayout wide>
  <div class="home">
    <section class="hero" class:compact={hasInviteCode}>
      <p class="eyebrow">
        <Sparkles size={14} strokeWidth={2} aria-hidden="true" />
        {t('home.eyebrow')}
      </p>

      <h1>
        {t('home.titleLine')}
        <span class="accent">{t('home.titleAccent')}</span>
      </h1>

      <p class="hero-lede">
        {t('home.lede')}
      </p>

      <ul class="hero-facts" aria-label={t('home.factsAria')}>
        <li><Users size={15} aria-hidden="true" /> {t('home.factMinPeople')}</li>
        <li><Shuffle size={15} aria-hidden="true" /> {t('home.factFairDraw')}</li>
        <li><Mail size={15} aria-hidden="true" /> {t('home.factEmails')}</li>
      </ul>
    </section>

    <section class="workspace" aria-label={t('home.workspaceAria')}>
      <TabNavigation bind:activeTab />

      <div
        id="tab-content"
        class="content-container fade-up"
        role="tabpanel"
        aria-labelledby={`tab-${activeTab}`}
        tabindex="0"
      >
        {#if activeTab === 'create'}
          <CreateGameForm />
        {:else}
          <JoinGameForm initialCode={joinCode} />
        {/if}
      </div>
    </section>

    <section class="how" aria-labelledby="how-title">
      <div class="how-head">
        <p class="eyebrow">{t('home.howEyebrow')}</p>
        <h2 id="how-title">{t('home.howTitle')}</h2>
      </div>

      <ol class="steps">
        {#each howSteps as step (step.index)}
          <li>
            <span class="step-index" aria-hidden="true">{step.index}</span>
            <div>
              <h3>{t(step.title)}</h3>
              <p>{t(step.body)}</p>
            </div>
          </li>
        {/each}
      </ol>
    </section>
  </div>
</ChristmasLayout>

<style>
  .home {
    display: grid;
    gap: 1.75rem;
    min-width: 0;
  }

  .hero {
    padding: 0.25rem 0 1.5rem;
    animation: fade-up 0.45s var(--ease-out) both;
  }

  .hero h1 {
    margin: 0.55rem 0 0.9rem;
    font-size: clamp(2.15rem, 9vw, 3.2rem);
    font-weight: 600;
    line-height: 1.02;
    letter-spacing: -0.035em;
    text-wrap: balance;
  }

  .hero h1 .accent {
    display: block;
    color: var(--gold-300);
  }

  .hero-lede {
    max-width: 46ch;
    margin: 0 0 1.2rem;
    color: var(--cream-200);
    font-size: 0.98rem;
    line-height: 1.6;
  }

  .hero-facts {
    display: flex;
    flex-wrap: wrap;
    gap: 0.5rem;
    padding: 0;
    margin: 0;
    list-style: none;
  }

  .hero-facts li {
    display: inline-flex;
    align-items: center;
    gap: 0.4rem;
    padding: 0.42rem 0.7rem;
    color: var(--cream-200);
    background: transparent;
    border: 1px solid var(--line);
    border-radius: var(--r-pill);
    font-size: 0.75rem;
    font-weight: 600;
  }

  .hero-facts :global(svg) {
    color: var(--gold-300);
  }

  /* With a code in the URL, the form should display without scrolling on mobile. */
  .hero.compact {
    padding-bottom: 0.75rem;
  }

  .hero.compact h1 {
    margin-top: 0.35rem;
    margin-bottom: 0.35rem;
    font-size: clamp(1.75rem, 7vw, 2.2rem);
  }

  .hero.compact .hero-lede,
  .hero.compact .hero-facts {
    display: none;
  }

  .workspace {
    min-width: 0;
  }

  .content-container {
    min-width: 0;
  }

  .content-container:focus-visible {
    outline: 3px solid var(--focus-on-night);
    outline-offset: 4px;
    border-radius: var(--r-md);
  }

  .how {
    margin-top: 0.5rem;
    padding-top: 1.75rem;
    border-top: 1px solid var(--line);
  }

  .how-head {
    margin-bottom: 1.1rem;
  }

  .how-head h2 {
    margin: 0.4rem 0 0;
    font-size: clamp(1.5rem, 4vw, 2.2rem);
    font-weight: 600;
    letter-spacing: -0.025em;
  }

  .steps {
    display: grid;
    gap: 0;
    padding: 0;
    margin: 0;
    border-top: 1px solid var(--line);
    list-style: none;
  }

  .steps li {
    display: grid;
    grid-template-columns: 44px 1fr;
    gap: 0.85rem;
    padding: 1.05rem 0;
    border-bottom: 1px solid var(--line);
  }

  .step-index {
    padding-top: 0.1rem;
    color: var(--gold-300);
    font-family: var(--font-display);
    font-size: 1.35rem;
    line-height: 1;
  }

  .steps h3 {
    margin: 0 0 0.2rem;
    font-size: 1rem;
    font-weight: 600;
    letter-spacing: -0.01em;
  }

  .steps p {
    margin: 0;
    color: var(--muted);
    font-size: 0.88rem;
    line-height: 1.5;
  }

  @media (min-width: 640px) {
    .hero {
      padding-bottom: 2rem;
    }

    .hero-lede {
      font-size: 1.04rem;
    }

    .steps {
      grid-template-columns: 1fr 1fr;
      column-gap: 2.5rem;
    }
  }

  @media (min-width: 1100px) {
    .home {
      grid-template-columns: minmax(0, 5fr) minmax(0, 6fr);
      column-gap: clamp(3rem, 6vw, 6rem);
      row-gap: 0;
      align-items: start;
    }

    .hero {
      grid-row: 1;
      grid-column: 1;
      align-self: start;
      padding-top: 0.5rem;
    }

    .hero h1 {
      font-size: clamp(2.6rem, 4.2vw, 3.8rem);
    }

    .hero.compact h1 {
      font-size: clamp(2rem, 3.4vw, 2.8rem);
    }

    .workspace {
      grid-row: 1;
      grid-column: 2;
    }

    .how {
      grid-column: 1 / -1;
      margin-top: 3.5rem;
      padding-top: 2.5rem;
    }
  }
</style>
