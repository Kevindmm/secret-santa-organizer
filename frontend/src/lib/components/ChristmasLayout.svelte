<!-- frontend/src/lib/components/ChristmasLayout.svelte -->
<script lang="ts">
  import type { Snippet } from 'svelte';
  import { Snowflake } from 'lucide-svelte';
  import { t } from '$lib/i18n/index.svelte.js';
  import BackendStatus from './BackendStatus.svelte';
  import SantaPanel from './SantaPanel.svelte';
  import LanguageToggle from './LanguageToggle.svelte';

  interface Props {
    /** Title shown in the header. Falls back to the app name. */
    title?: string;
    /** Wider main column, used by the home workspace. */
    wide?: boolean;
    children?: Snippet;
  }

  let { title, wide = false, children }: Props = $props();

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
    // Always render the snow. With reduced motion it stays still instead of
    // disappearing, so the winter night remains part of the identity. Effects
    // only run in the browser, so the server renders an empty sky.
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

  function handleAssignment(gameCode: string) {
    console.log('Amigos secretos asignados para:', gameCode);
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

    <!-- Papá Noel en trineo: capa decorativa de fondo, fuera del flujo. -->
    <div class="santa-layer" aria-hidden="true">
      <svg class="santa-svg" viewBox="0 0 200 110" focusable="false">
        <!-- Trineo base -->
        <path d="M28,94 Q60,88 92,94 Q124,88 152,94 L158,106 L22,106 Z" fill="#f2c14e" opacity="0.92"/>
        <path d="M22,106 L18,110 M158,106 L162,110" stroke="#8a5a00" stroke-width="2" fill="none"/>
        <!-- Papá Noel -->
        <circle cx="72" cy="70" r="12" fill="#fff6e8"/>
        <path d="M60,56 Q72,50 84,56" stroke="#b3202e" stroke-width="3" fill="none"/>
        <path d="M63,70 Q72,82 81,70 Q72,62 63,70" fill="#f3e6d2" opacity="0.97"/>
        <rect x="66" y="78" width="12" height="16" fill="#b3202e"/>
        <!-- Reno izquierdo -->
        <path d="M42,90 L36,82 L30,86 L24,78" stroke="#f3e6d2" stroke-width="3" fill="none" stroke-linecap="round"/>
        <!-- Reno derecho -->
        <path d="M136,90 L142,82 L148,86 L154,78" stroke="#f3e6d2" stroke-width="3" fill="none" stroke-linecap="round"/>
      </svg>
      <div class="santa-track">
        <div class="santa-arc"></div>
      </div>
    </div>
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
      </p>
    </footer>
  </div>
</div>

<style>
  /* Pause the ambient animation while a modal is open: it is hidden behind
     the scrim anyway and repainting it on every frame makes the sheet
     stutter on phones. */
  :global(html.modal-open) .snowflake {
    animation-play-state: paused;
  }

  .christmas-layout {
    position: relative;
    isolation: isolate;
    min-height: 100vh;
    min-height: 100dvh;
    background:
      radial-gradient(ellipse 90% 60% at 50% -12%, rgba(47, 122, 94, 0.24), transparent 70%),
      radial-gradient(ellipse 60% 50% at 100% 8%, rgba(179, 32, 46, 0.1), transparent 70%),
      linear-gradient(180deg, var(--night-900) 0%, var(--night-950) 100%);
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

  @keyframes snowfall {
    from {
      transform: translate3d(0, -10vh, 0) rotate(0deg);
    }
    to {
      transform: translate3d(var(--drift, 40px), 112vh, 0) rotate(320deg);
    }
  }

  /* ======================== Papá Noel en trineo ======================== */
  /* Capa decorativa de fondo, fuera del flujo. Nunca empuja nada. */
  .santa-layer {
    position: fixed;
    inset: 0;
    overflow: hidden;
    pointer-events: none;
    z-index: var(--z-santa);
    /* El trineo vuela por una franja alta del cielo, lejos del formulario. */
    clip-path: inset(0 0 70% 0);
  }

  .santa-svg {
    position: absolute;
    width: 120px;
    height: auto;
    top: 8vh;
    left: -140px; /* empieza fuera de pantalla, a la izquierda */
    will-change: transform;
    animation:
      santa-fly 10s linear 6s infinite,   /* primer vuelo tras ~6 s */
      santa-arc 10s ease-in-out 6s infinite;
  }

  /* El contenedor del arco sube y baja mientras el trineo avanza lateralmente. */
  .santa-track {
    position: absolute;
    top: 0;
    left: 0;
    width: 100vw;
    height: 100%;
    will-change: transform;
  }

  .santa-arc {
    position: absolute;
    top: 8vh;
    left: -140px;
    width: 120px;
    height: auto;
    will-change: transform;
  }

  @keyframes santa-fly {
    0% {
      transform: translateX(0);
    }
    88% {
      transform: translateX(calc(100vw + 140px));
    }
    100% {
      transform: translateX(calc(100vw + 140px));
    }
  }

  @keyframes santa-arc {
    0% {
      transform: translateY(0) scale(1);
    }
    25% {
      transform: translateY(-14vh) scale(1.02);
    }
    50% {
      transform: translateY(0) scale(1);
    }
    75% {
      transform: translateY(-10vh) scale(1.01);
    }
    100% {
      transform: translateY(0) scale(1);
    }
  }

  /* Pausa cuando el panel está abierto (la pestaña oculta se gestiona igual que
     la nieve, vía la misma regla global en app.css si se necesita). */
  :global(html.modal-open) .santa-svg,
  :global(html.modal-open) .santa-arc {
    animation-play-state: paused !important;
  }

  @media (prefers-reduced-motion: reduce) {
    .santa-svg,
    .santa-arc {
      animation: none !important;
      /* Queda quieto y visible en un hueco del cielo. */
      transform: translateX(10vw) translateY(6vh);
    }
  }

  /* En móvil reducimos el tamaño y la velocidad; si no hay carril libre, quieto. */
  @media (max-width: 479px) {
    .santa-svg,
    .santa-arc {
      width: 70px;
      top: 6vh;
    }
  }

  @media (min-width: 640px) {
    .santa-svg,
    .santa-arc {
      width: 140px;
      top: 10vh;
    }
  }

  @media (max-width: 479px) {
    .app-header {
      padding-right: max(0.75rem, env(safe-area-inset-right));
      padding-left: max(0.75rem, env(safe-area-inset-left));
    }

    .brand {
      gap: 0.45rem;
    }

    .brand-mark {
      width: 34px;
      height: 34px;
    }

    .brand-eyebrow {
      display: none;
    }

    .brand-title {
      font-size: 0.88rem;
    }
  }

  @media (min-width: 640px) {
    .app-main {
      padding-top: 2.25rem;
      padding-right: 1.5rem;
      padding-left: 1.5rem;
    }

    .brand-title {
      font-size: 1.02rem;
    }
  }

  @media (min-width: 1100px) {
    .app-main.wide {
      padding: 3rem 3rem 4rem;
    }
  }

  /* A 360 px la marca completa cabe si se compacta unos píxeles. */
  @media (max-width: 380px) {
    .brand {
      gap: 0.35rem;
    }

    .brand-mark {
      width: 34px;
      height: 34px;
    }

    .brand-title {
      font-size: 0.88rem;
    }
  }

  @media (prefers-reduced-motion: reduce) {
    .snowflake {
      animation: none !important;
      opacity: 0.45 !important;
    }
  }
</style>
