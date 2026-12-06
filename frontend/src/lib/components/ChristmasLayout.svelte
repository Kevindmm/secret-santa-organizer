<!-- frontend/src/lib/components/ChristmasLayout.svelte ---
     Main layout shell. Santa sleigh animation lives in SantaSleigh.svelte. -->
<script lang="ts">
  import type { Snippet } from 'svelte';
  import { Snowflake } from 'lucide-svelte';
  import { t } from '$lib/i18n/index.svelte.js';
  import SantaSleigh from './SantaSleigh.svelte';
  import BackendStatus from './BackendStatus.svelte';
  import SantaPanel from './SantaPanel.svelte';
  import LanguageToggle from './LanguageToggle.svelte';

  interface Props {
    /** Title shown in the header. Falls back to the app name. */
    title?: string;
    /** Wider main column, used by the home workspace. */
    wide?: boolean;
    /** Page content rendered inside main. */
    children?: Snippet;
  }

  let { title, wide = false, children }: Props = $props();

  /* Snowfall particles */
  interface SnowflakeParticle {
    id: number;
    left: number;
    top: number;
    size: number;
    duration: number;
    delay: number;
    opacity: number;
    drift: number;
    type: string;
  }

  let snowflakes = $state<SnowflakeParticle[]>([]);
  const SNOWFLAKE_TYPES = ['❄', '❅', '❆', '✦'];

  function getRandomSnowflakeType(): string {
    return SNOWFLAKE_TYPES[Math.floor(Math.random() * SNOWFLAKE_TYPES.length)];
  }

  $effect(() => {
    snowflakes = Array.from({ length: 18 }, (_, i) => ({
      id: i,
      left: Math.random() * 100,
      top: Math.random() * 100,
      size: 6 + Math.random() * 8,
      duration: 18 + Math.random() * 18,
      delay: Math.random() * 18,
      opacity: 0.08 + Math.random() * 0.2,
      drift: -50 + Math.random() * 100,
      type: getRandomSnowflakeType()
    }));
  });

  /* Pause preference (localStorage + aria-pressed, synced to SantaSleigh) */
  let paused = $state(false);

  $effect(() => {
    const stored = localStorage.getItem('ss-animations-paused');
    if (stored !== null) {
      paused = stored === 'true';
    }
    document.documentElement.classList.toggle('animations-paused', paused);
  });

  function togglePause() {
    paused = !paused;
    document.documentElement.classList.toggle('animations-paused', paused);
    localStorage.setItem('ss-animations-paused', String(paused));
  }

  function handleAssignment(gameCode: string) {
    console.log('Friends assigned for game:', gameCode);
  }
</script>

<div class="christmas-layout">
  <div class="ambient" aria-hidden="true">
    <span class="glow glow-gold"></span>
    <span class="glow glow-red"></span>

    <div class="snow">
      {#each snowflakes as flake (flake.id)}
        <span
          class="snowflake"
          style="
            left: {flake.left}%;
            top: {flake.top}%;
            font-size: {flake.size}px;
            opacity: {flake.opacity};
            animation-duration: {flake.duration}s;
            animation-delay: -{flake.delay}s;
            --drift: {flake.drift}px;
          "
        >{flake.type}</span>
      {/each}
    </div>

    <SantaSleigh {paused} />
  </div>

  <div class="app-shell">
    <header class="app-header">
      <div class="app-header-inner">
        <div class="brand">
          <span class="brand-mark" aria-hidden="true">
            <Snowflake size={18} strokeWidth={1.75} />
          </span>
          <span class="brand-copy">
            <span class="brand-eyebrow">{t('app.brandEyebrow')}</span>
            <span class="brand-title">{title ?? t('app.brandTitle')}</span>
          </span>
        </div>

        <div class="header-actions">
          <BackendStatus />
          <LanguageToggle />
          <SantaPanel onAssigned={handleAssignment} />
        </div>
      </div>
    </header>

    <main class="app-main" class:wide>
      {@render children?.()}
    </main>

    <footer class="app-footer">
      <p>
        {t('app.footer')}
        <span aria-hidden="true">·</span>
        <a href="/privacidad">{t('privacy.footerLink')}</a>
        <span aria-hidden="true">·</span>
        <button
          class="btn-pause"
          onclick={togglePause}
          aria-pressed={paused}
          aria-label={paused ? t('app.resumeAnimations') : t('app.pauseAnimations')}
        >
          {paused ? t('app.resumeAnimations') : t('app.pauseAnimations')}
        </button>
      </p>
    </footer>
  </div>
</div>

<style>
  .christmas-layout {
    position: relative;
    isolation: isolate;
    min-height: 100vh;
    min-height: 100dvh;
    background: linear-gradient(180deg, var(--night-900) 0%, var(--night-950) 100%);
  }

  .ambient {
    position: fixed;
    inset: 0;
    z-index: 0;
    overflow: hidden;
    pointer-events: none;
  }

  .glow {
    position: absolute;
    width: 70vw;
    height: 70vw;
    max-width: 720px;
    max-height: 720px;
    border-radius: 50%;
  }

  .glow-gold {
    top: -24%;
    right: -28%;
    background: radial-gradient(circle, rgba(242, 193, 78, 0.16), transparent 68%);
  }

  .glow-red {
    bottom: -30%;
    left: -32%;
    background: radial-gradient(circle, rgba(179, 32, 46, 0.14), transparent 68%);
  }

  .snow {
    position: absolute;
    inset: 0;
  }

  .snowflake {
    position: absolute;
    color: rgba(255, 246, 232, 0.85);
    animation-name: snowfall;
    animation-timing-function: linear;
    animation-iteration-count: infinite;
    user-select: none;
  }

  @keyframes snowfall {
    from {
      transform: translate3d(0, -10vh, 0) rotate(0deg);
    }
    to {
      transform: translate3d(var(--drift, 40px), 112vh, 0) rotate(320deg);
    }
  }

  .app-shell {
    position: relative;
    z-index: 10;
    display: flex;
    flex-direction: column;
    min-height: 100vh;
    min-height: 100dvh;
  }

  .app-header {
    position: sticky;
    top: 0;
    z-index: 50;
    padding-top: calc(0.55rem + var(--safe-top));
    padding-right: max(1rem, env(safe-area-inset-right));
    padding-bottom: 0.55rem;
    padding-left: max(1rem, env(safe-area-inset-left));
    background: linear-gradient(180deg, var(--night-900) 0%, var(--night-900) 78%, rgba(14, 27, 43, 0.97) 100%);
    border-bottom: 1px solid var(--line);
  }

  .app-header-inner {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 0.5rem;
    width: 100%;
    max-width: 1200px;
    margin: 0 auto;
    min-width: 0;
  }

  .brand {
    display: flex;
    align-items: center;
    gap: 0.55rem;
    min-width: 0;
  }

  .header-actions {
    display: flex;
    flex: none;
    align-items: center;
    gap: 0.1rem;
  }

  .brand-mark {
    display: grid;
    flex: none;
    place-items: center;
    width: 38px;
    height: 38px;
    color: var(--gold-300);
    background: radial-gradient(circle at 35% 30%, rgba(242, 193, 78, 0.2), rgba(242, 193, 78, 0.04));
    border: 1px solid rgba(242, 193, 78, 0.28);
    border-radius: 50%;
    box-shadow: 0 1px 0 rgba(255, 246, 232, 0.12) inset;
  }

  .brand-copy {
    display: flex;
    flex-direction: column;
    min-width: 0;
    line-height: 1.1;
  }

  .brand-eyebrow {
    color: var(--gold-300);
    font-size: 0.56rem;
    font-weight: 700;
    letter-spacing: 0.16em;
    text-transform: uppercase;
  }

  .brand-title {
    overflow: hidden;
    color: var(--text);
    font-size: 0.95rem;
    font-weight: 650;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .app-main {
    flex: 1;
    width: 100%;
    max-width: 720px;
    margin: 0 auto;
    padding: 1.25rem max(1rem, env(safe-area-inset-left)) 2.5rem max(1rem, env(safe-area-inset-right));
  }

  .app-main.wide {
    max-width: 1200px;
  }

  .app-footer {
    width: 100%;
    max-width: 1200px;
    margin: 0 auto;
    padding: 1.1rem 1.25rem calc(1.1rem + var(--safe-bottom));
    border-top: 1px solid var(--line);
    color: var(--muted);
    font-size: 0.76rem;
    text-align: center;
  }

  .app-footer p {
    margin: 0;
  }

  .app-footer a {
    display: inline-block;
    padding-block: 15px;
    margin-block: -15px;
    color: var(--cream-200);
    text-decoration-color: rgba(243, 230, 210, 0.45);
    text-underline-offset: 3px;
  }

  .btn-pause {
    background: transparent;
    border: none;
    color: var(--cream-200);
    font: inherit;
    font-size: 0.76rem;
    padding-block: 16px;
    margin-block: -16px;
    cursor: pointer;
    text-decoration: underline;
    text-decoration-color: rgba(243, 230, 210, 0.45);
    text-underline-offset: 3px;
  }

  .btn-pause:hover {
    text-decoration-color: var(--cream-100);
  }

  .btn-pause[aria-pressed="true"] {
    color: var(--gold-300);
    text-decoration-color: rgba(242, 193, 78, 0.45);
  }

  @media (max-width: 479px) {
    .app-header {
      padding-right: max(0.75rem, env(safe-area-inset-right));
      padding-left: max(0.75rem, env(safe-area-inset-left));
    }
    .brand { gap: 0.45rem; }
    .brand-mark { width: 34px; height: 34px; }
    .brand-eyebrow { display: none; }
    .brand-title { font-size: 0.88rem; }
  }

  @media (min-width: 640px) {
    .app-main {
      padding-top: 2.25rem;
      padding-right: 1.5rem;
      padding-left: 1.5rem;
    }
    .brand-title { font-size: 1.02rem; }
  }
</style>
