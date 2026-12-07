<script lang="ts">
  import { goto } from '$app/navigation';
  import { t } from '$lib/i18n/index.svelte.js';

  const TOTAL = 7;
  const RADIUS = 24;
  const CIRCUMFERENCE = 2 * Math.PI * RADIUS;

  let seconds = $state(TOTAL);
  let cancelled = $state(false);
  let home = $state<HTMLAnchorElement>();

  // Redirects home after TOTAL seconds unless the visitor chooses to stay.
  $effect(() => {
    if (cancelled) return;
    const id = setInterval(() => {
      seconds -= 1;
      if (seconds <= 0) {
        clearInterval(id);
        void goto('/');
      }
    }, 1000);
    return () => clearInterval(id);
  });

  function stay() {
    cancelled = true;
    // The button disappears, so hand focus to the next useful control.
    home?.focus();
  }

  // Decoration. Deterministic (no Math.random) so server and client render the same markup.
  const flakes = Array.from({ length: 18 }, (_, i) => ({
    x: (i * 53 + 7) % 100,
    size: 3 + ((i * 7) % 5),
    dur: 11 + ((i * 5) % 9),
    delay: -((i * 37) % 17),
    drift: ((i * 29) % 41) - 20,
    y: (i * 41 + 13) % 100,
    opacity: 0.35 + ((i * 13) % 6) / 10
  }));

  // Garland: a wire with SWAGS scallops and two bulbs hanging from each one.
  const SWAGS = 8;
  const SAG = 20;
  const BULB_COLORS = ['#f2c14e', '#ef5a68', '#fff1cf', '#6fd1a0'];
  const wire =
    'M0 3' +
    Array.from(
      { length: SWAGS },
      (_, i) => ` Q${((i + 0.5) * 100) / SWAGS} ${SAG} ${((i + 1) * 100) / SWAGS} 3`
    ).join('');
  const bulbs = Array.from({ length: SWAGS * 2 }, (_, k) => {
    const swag = Math.floor(k / 2);
    const tt = ((k % 2) + 1) / 3;
    const u = 1 - tt;
    const x0 = (swag * 100) / SWAGS;
    const xm = ((swag + 0.5) * 100) / SWAGS;
    const x1 = ((swag + 1) * 100) / SWAGS;
    return {
      x: u * u * x0 + 2 * u * tt * xm + tt * tt * x1,
      y: u * u * 3 + 2 * u * tt * SAG + tt * tt * 3,
      color: BULB_COLORS[(swag + (k % 2) * 2) % 4],
      delay: (k * 0.37) % 2.4
    };
  });
</script>

<svelte:head>
  <title>{t('notFound.title')}</title>
  <meta name="robots" content="noindex" />
</svelte:head>

<div class="scene">
  <div class="decor" aria-hidden="true">
    <div class="drift drift-back"></div>
    <div class="drift"></div>

    {#each flakes as f}
      <span
        class="flake"
        style="--x:{f.x}%; --s:{f.size}px; --d:{f.dur}s; --dl:{f.delay}s; --dr:{f.drift}px; --y:{f.y}; --o:{f.opacity}"
      ></span>
    {/each}

    <div class="garland">
      <svg class="wire" viewBox="0 0 100 30" preserveAspectRatio="none" focusable="false">
        <path
          d={wire}
          fill="none"
          stroke="rgba(255, 246, 232, 0.4)"
          stroke-width="1.5"
          vector-effect="non-scaling-stroke"
        />
      </svg>
      {#each bulbs as b}
        <span class="bulb" style="--x:{b.x}%; --by:{b.y}; --bc:{b.color}; --dl:{b.delay}s"></span>
      {/each}
    </div>
  </div>

  <main class="envelope">
    <div class="flap" aria-hidden="true"></div>
    <div class="seal" aria-hidden="true"><span>404</span></div>

    <h1><span class="sr-only">404. </span>{t('notFound.title')}</h1>
    <p class="lead">{t('notFound.body')}</p>

    <div class="count" class:is-done={cancelled}>
      <div class="dial">
        <svg class="ring" viewBox="0 0 56 56" aria-hidden="true" focusable="false">
          <circle class="track" cx="28" cy="28" r={RADIUS} />
          <circle
            class="progress"
            cx="28"
            cy="28"
            r={RADIUS}
            stroke-dasharray={CIRCUMFERENCE}
            stroke-dashoffset={CIRCUMFERENCE * (1 - Math.max(seconds, 0) / TOTAL)}
            transform="rotate(-90 28 28)"
          />
        </svg>
        <span class="num" aria-hidden="true">{Math.max(seconds, 0)}</span>
      </div>
      <p class="count-text" aria-live="polite">
        {cancelled ? t('notFound.cancelled') : t('notFound.redirecting')}
      </p>
    </div>

    <div class="actions">
      <a class="btn" href="/" bind:this={home}>{t('notFound.home')}</a>
      {#if !cancelled}
        <button class="stay" type="button" onclick={stay}>{t('notFound.cancel')}</button>
      {/if}
    </div>
  </main>
</div>

<style>
  .scene {
    --c-night: var(--night-900, #0e1b2b);
    --c-night-deep: var(--night-950, #0b1624);
    --c-cream: var(--cream-100, #fff6e8);
    --c-ink: var(--ink-900, #101820);
    --c-red: var(--cranberry-600, #b3202e);
    --c-red-deep: var(--cranberry-700, #8e1823);
    --c-pine: var(--pine-700, #1f5a46);
    --font-title: var(--font-display, 'Fraunces', Georgia, 'Times New Roman', serif);
    --gh: 40px; /* garland height */
    --flap: 64px;
    --seal: 76px;

    position: fixed;
    inset: 0;
    z-index: 50;
    display: flex;
    overflow-y: auto;
    padding: calc(var(--gh) + 1.75rem + env(safe-area-inset-top, 0px)) 1.25rem
      calc(2rem + env(safe-area-inset-bottom, 0px));
    color: var(--c-cream);
    font-family: var(--font-sans, system-ui, -apple-system, 'Segoe UI', sans-serif);
    background:
      radial-gradient(ellipse 80% 55% at 85% -8%, rgba(242, 193, 78, 0.18), transparent 70%),
      radial-gradient(ellipse 90% 60% at 10% -10%, rgba(47, 122, 94, 0.28), transparent 70%),
      linear-gradient(180deg, var(--c-night) 0%, var(--c-night-deep) 100%);
  }

  /* ---------- Decoration ---------- */
  .decor {
    position: fixed;
    inset: 0;
    overflow: hidden;
    pointer-events: none;
  }

  .drift {
    position: absolute;
    right: -12%;
    bottom: 0;
    left: -12%;
    height: 100px;
    height: clamp(76px, 16dvh, 150px);
    border-radius: 50% 50% 0 0 / 100% 100% 0 0;
    background: linear-gradient(180deg, #f1f6fb 0%, #c6d6e7 100%);
    box-shadow: 0 -12px 44px rgba(242, 193, 78, 0.1);
  }

  .drift-back {
    right: 30%;
    left: -30%;
    height: 130px;
    height: clamp(96px, 22dvh, 190px);
    background: linear-gradient(180deg, #9db3cc 0%, #6f89a8 100%);
    opacity: 0.55;
  }

  .flake {
    position: absolute;
    top: 0;
    left: var(--x);
    width: var(--s);
    height: var(--s);
    border-radius: 50%;
    background: #fff6e8;
    opacity: var(--o);
    /* Static position, used as is when motion is reduced. */
    transform: translate3d(0, calc(var(--y) * 1vh), 0);
  }

  .garland {
    position: absolute;
    top: env(safe-area-inset-top, 0px);
    right: 0;
    left: 0;
    height: var(--gh);
  }

  .wire {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    overflow: visible;
  }

  .bulb {
    position: absolute;
    top: calc(var(--by) / 30 * var(--gh));
    left: var(--x);
    width: 10px;
    height: 14px;
    margin-left: -5px;
    border-radius: 50% 50% 55% 55%;
    background: var(--bc);
    box-shadow:
      inset -2px -3px 0 rgba(0, 0, 0, 0.2),
      inset 2px 2px 0 rgba(255, 255, 255, 0.35);
  }

  .bulb::before {
    content: '';
    position: absolute;
    top: -3px;
    left: 2px;
    width: 6px;
    height: 4px;
    border-radius: 1px;
    background: #3a4654;
  }

  .bulb::after {
    content: '';
    position: absolute;
    inset: -9px -9px -6px;
    border-radius: 50%;
    background: radial-gradient(circle, var(--bc), transparent 68%);
    opacity: 0.5;
  }

  /* ---------- Envelope ---------- */
  .envelope {
    position: relative;
    z-index: 1;
    width: min(100%, 440px);
    margin: auto;
    padding: calc(var(--flap) + var(--seal) / 2 + 1rem) 1.5rem 2.5rem;
    border: 1px solid rgba(16, 24, 32, 0.28);
    border-radius: 8px 8px 16px 16px;
    color: var(--c-ink);
    text-align: center;
    background: linear-gradient(180deg, #fff9ef 0%, #f6e9d6 100%);
    box-shadow:
      0 1px 0 rgba(255, 255, 255, 0.7) inset,
      0 28px 50px -26px rgba(0, 0, 0, 0.65),
      0 0 0 1px rgba(242, 193, 78, 0.12);
  }

  /* Candy-stripe edge along the bottom of the envelope. */
  .envelope::after {
    content: '';
    position: absolute;
    right: 0;
    bottom: 0;
    left: 0;
    height: 9px;
    border-radius: 0 0 15px 15px;
    background: repeating-linear-gradient(
      135deg,
      var(--c-red) 0 12px,
      var(--c-cream) 12px 20px,
      var(--c-pine) 20px 32px,
      var(--c-cream) 32px 40px
    );
  }

  .flap {
    position: absolute;
    top: 0;
    right: 0;
    left: 0;
    height: var(--flap);
    border-radius: 7px 7px 0 0;
    background: rgba(16, 24, 32, 0.26);
    clip-path: polygon(0 0, 100% 0, 50% 100%);
  }

  .flap::before {
    content: '';
    position: absolute;
    inset: 0;
    background: linear-gradient(180deg, #f3e3c8 0%, #e8d5b4 100%);
    clip-path: polygon(0 0, 100% 0, 50% calc(100% - 3px));
  }

  .seal {
    position: absolute;
    top: calc(var(--flap) - var(--seal) / 2);
    left: calc(50% - var(--seal) / 2);
    z-index: 2;
    display: grid;
    place-items: center;
    width: var(--seal);
    height: var(--seal);
    border-radius: 52% 48% 54% 46% / 48% 53% 47% 52%;
    background: radial-gradient(circle at 34% 28%, #d9444f 0%, var(--c-red) 46%, var(--c-red-deep) 100%);
    box-shadow:
      0 3px 0 var(--c-red-deep),
      0 12px 18px -8px rgba(142, 24, 35, 0.75),
      inset 0 2px 0 rgba(255, 246, 232, 0.28);
    transform: rotate(-8deg);
  }

  .seal::before {
    content: '';
    position: absolute;
    inset: 8px;
    border: 2px solid rgba(255, 246, 232, 0.38);
    border-radius: 50%;
  }

  .seal span {
    position: relative;
    color: var(--c-cream);
    font-family: var(--font-title);
    font-size: calc(var(--seal) * 0.34);
    font-weight: 700;
    letter-spacing: -0.02em;
    text-shadow: 0 1px 0 rgba(0, 0, 0, 0.3);
  }

  h1 {
    margin: 0 0 0.6rem;
    font-family: var(--font-title);
    font-size: clamp(1.65rem, 6vw, 2.2rem);
    font-weight: 650;
    line-height: 1.08;
    letter-spacing: -0.02em;
    text-wrap: balance;
  }

  .lead {
    max-width: 32ch;
    margin: 0 auto 1.5rem;
    color: rgba(16, 24, 32, 0.82);
    font-size: 1rem;
    line-height: 1.55;
    text-wrap: pretty;
  }

  /* ---------- Countdown ---------- */
  .count {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 0.9rem;
    margin-bottom: 1.4rem;
  }

  .count.is-done .dial {
    display: none;
  }

  .dial {
    position: relative;
    flex: none;
    width: 56px;
    height: 56px;
  }

  .ring {
    display: block;
    width: 100%;
    height: 100%;
  }

  .track {
    fill: none;
    stroke: rgba(16, 24, 32, 0.14);
    stroke-width: 5;
  }

  .progress {
    fill: none;
    stroke: var(--c-red);
    stroke-width: 5;
    stroke-linecap: round;
    transition: stroke-dashoffset 1s linear;
  }

  .num {
    position: absolute;
    inset: 0;
    display: grid;
    place-items: center;
    font-family: var(--font-title);
    font-size: 1.25rem;
    font-variant-numeric: tabular-nums;
    font-weight: 700;
  }

  .count-text {
    max-width: 22ch;
    margin: 0;
    color: rgba(16, 24, 32, 0.82);
    font-size: 0.95rem;
    line-height: 1.4;
    text-align: left;
  }

  .count.is-done .count-text {
    max-width: none;
    text-align: center;
  }

  /* ---------- Actions ---------- */
  .actions {
    display: grid;
    gap: 0.4rem;
  }

  .btn {
    display: flex;
    align-items: center;
    justify-content: center;
    min-height: 52px;
    padding: 0 1.5rem;
    border-radius: 12px;
    background: var(--c-red);
    box-shadow:
      0 4px 0 var(--c-red-deep),
      inset 0 1px 0 rgba(255, 246, 232, 0.25);
    color: var(--c-cream);
    font-size: 1rem;
    font-weight: 700;
    text-decoration: none;
    transition:
      transform 0.14s ease,
      box-shadow 0.14s ease;
  }

  .btn:active {
    box-shadow:
      0 1px 0 var(--c-red-deep),
      inset 0 1px 0 rgba(255, 246, 232, 0.25);
    transform: translateY(3px);
  }

  .stay {
    min-height: 44px;
    padding: 0 1rem;
    border: 0;
    background: none;
    color: var(--c-ink);
    font: inherit;
    font-size: 0.95rem;
    text-decoration: underline;
    text-underline-offset: 4px;
    cursor: pointer;
  }

  .btn:focus-visible,
  .stay:focus-visible {
    outline: 3px solid var(--c-ink);
    outline-offset: 3px;
  }

  .sr-only {
    position: absolute;
    width: 1px;
    height: 1px;
    margin: -1px;
    padding: 0;
    overflow: hidden;
    border: 0;
    clip-path: inset(50%);
    white-space: nowrap;
  }

  /* ---------- Motion (only when the visitor has not asked to reduce it) ---------- */
  @media (prefers-reduced-motion: no-preference) {
    .flake {
      animation: fall var(--d) linear var(--dl) infinite;
      will-change: transform;
    }

    .bulb::after {
      animation: twinkle 2.6s ease-in-out var(--dl) infinite alternate;
    }

    /* One orchestrated moment: the envelope settles, then the seal is pressed. */
    .envelope {
      animation: rise 0.7s cubic-bezier(0.22, 1, 0.36, 1) both;
    }

    .seal {
      animation: stamp 0.45s cubic-bezier(0.34, 1.56, 0.64, 1) 0.45s both;
    }
  }

  @media (prefers-reduced-motion: reduce) {
    .progress {
      transition: none;
    }
  }

  @keyframes fall {
    from {
      transform: translate3d(0, -6vh, 0);
    }
    to {
      transform: translate3d(var(--dr), 106vh, 0);
    }
  }

  @keyframes twinkle {
    from {
      opacity: 0.25;
    }
    to {
      opacity: 0.75;
    }
  }

  @keyframes rise {
    from {
      opacity: 0;
      transform: translate3d(0, 16px, 0);
    }
    to {
      opacity: 1;
      transform: translate3d(0, 0, 0);
    }
  }

  @keyframes stamp {
    from {
      opacity: 0;
      transform: scale(1.7) rotate(-20deg);
    }
    to {
      opacity: 1;
      transform: scale(1) rotate(-8deg);
    }
  }

  /* ---------- Layout ---------- */
  /* Phones keep one bulb per scallop. */
  @media (max-width: 639px) {
    .bulb:nth-of-type(even) {
      display: none;
    }
  }

  @media (min-width: 640px) {
    .scene {
      --gh: 56px;
      --flap: 84px;
      --seal: 92px;
    }

    .envelope {
      padding-right: 2.25rem;
      padding-left: 2.25rem;
    }
  }
</style>
