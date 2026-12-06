<!-- frontend/src/lib/components/SantaSleigh.svelte ---
     Santa sleigh animation: GSAP + MotionPathPlugin + inline SVG.
     Self-contained animated component. -->
<script lang="ts">
  import { onDestroy } from 'svelte';
  import { gsap } from 'gsap';
  import { MotionPathPlugin } from 'gsap/MotionPathPlugin';

  gsap.registerPlugin(MotionPathPlugin);

  interface Props {
    /** Whether animations are paused (synced from parent/localStorage). */
    paused?: boolean;
    /** Whether the system prefers reduced motion. */
    reducedMotion?: boolean;
  }

  let { paused = false, reducedMotion = false }: Props = $props();

  let flightEl: HTMLElement | null = null;
  let artEl: HTMLElement | null = null;
  let pathSvgEl: SVGSVGElement | null = null;
  let flightTl: gsap.core.Timeline | null = null;
  let floatTl: gsap.core.Timeline | null = null;
  let motionPathEl: SVGPathElement | null = null;
  let resizeListener: (() => void) | null = null;

  function cleanup() {
    if (flightTl) {
      flightTl.kill();
      flightTl = null;
    }
    if (floatTl) {
      floatTl.kill();
      floatTl = null;
    }
    if (motionPathEl && motionPathEl.parentNode) {
      motionPathEl.parentNode.removeChild(motionPathEl);
      motionPathEl = null;
    }
    if (resizeListener) {
      window.removeEventListener('resize', resizeListener);
      resizeListener = null;
    }
  }

  function buildAnimation() {
    cleanup();

    const flight = flightEl;
    const art = artEl;
    const pathSvg = pathSvgEl;
    if (!flight || !art || !pathSvg) return;

    const path = document.createElementNS('http://www.w3.org/2000/svg', 'path');
    // Normalized coordinates: -1 = off-screen left, 2 = off-screen right,
    // 0.1 = 10vh vertical position (matches top: 10vh design).
    // No vh/vw units inside path data.
    path.setAttribute('d', 'M -1,0.1 L 2,0.1');
    pathSvg.appendChild(path);
    motionPathEl = path;

    // Main flight: left -> right only, no yoyo, no autoRotate.
    // Covers entire screen: starts off-screen left, ends off-screen right.
    flightTl = gsap.timeline({ repeat: -1 });
    flightTl.to(flight, {
      duration: 16,
      ease: 'none',
      motionPath: {
        path,
        align: path,
        autoRotate: false,
        start: 0,
        end: 1
      }
    });

    // Subtle independent float on the inner art element only (orientation fixed).
    floatTl = gsap.timeline({ repeat: -1, yoyo: true });
    floatTl.to(art, {
      duration: 4,
      y: -3,
      ease: 'sine.inOut'
    });

    if (reducedMotion) {
      flightTl.pause();
      floatTl.pause();
      gsap.set(flight, { clearProps: 'transform' });
      gsap.set(art, { clearProps: 'transform' });
    }

    if (paused) {
      flightTl.pause();
      floatTl.pause();
    }

    // Rebuild path on viewport resize so the full-screen travel stays correct.
    resizeListener = () => {
      // Path coordinates are normalized (0-1 screen), so no rebuild needed
      // for size changes. Invalidate to refresh MotionPath alignment.
      flightTl?.invalidate();
    };
    window.addEventListener('resize', resizeListener);
  }

  $effect(() => {
    if (typeof document === 'undefined') return;
    buildAnimation();
  });

  $effect(() => {
    if (flightTl) {
      if (paused) flightTl.pause();
      else flightTl.play();
    }
    if (floatTl) {
      if (paused) floatTl.pause();
      else floatTl.play();
    }
  });

  onDestroy(() => {
    cleanup();
    flightEl = null;
    artEl = null;
    pathSvgEl = null;
  });
</script>

<div
  class="santa-flight"
  bind:this={flightEl}
  aria-hidden="true"
>
  <!-- Path container: full-screen SVG for MotionPathPlugin alignment.
       Coordinates are normalized 0-1; no vh/vw inside path data. -->
  <svg
    class="santa-path-svg"
    bind:this={pathSvgEl}
    focusable="false"
    aria-hidden="true"
    viewBox="0 0 1 1"
    preserveAspectRatio="none"
  ></svg>

  <div class="santa-sleigh-art" bind:this={artEl}>
    <svg class="santa-svg" viewBox="0 0 400 200" focusable="false">
      <defs>
        <symbol id="ss-star" viewBox="0 0 24 24">
          <path d="M12 2l3 7 7 1-5 5 1 7L12 16l-7 1-5-5 7-1z" fill="#F2C14E"/>
        </symbol>
      </defs>

      <!-- Star trail: positioned INSIDE viewBox, behind the sleigh -->
      <use href="#ss-star" x="20" y="150" width="8" height="8" opacity="0.3" class="trail-star"/>
      <use href="#ss-star" x="45" y="156" width="6" height="6" opacity="0.2" class="trail-star"/>
      <use href="#ss-star" x="70" y="150" width="9" height="9" opacity="0.35" class="trail-star"/>
      <use href="#ss-star" x="95" y="158" width="5" height="5" opacity="0.15" class="trail-star"/>
      <use href="#ss-star" x="120" y="152" width="7" height="7" opacity="0.25" class="trail-star"/>
      <use href="#ss-star" x="145" y="158" width="6" height="6" opacity="0.2" class="trail-star"/>

      <!-- Reindeer 1 (left, slightly behind) -->
      <g class="reindeer reno-1" transform="translate(20, 20)">
        <path d="M30,70 Q45,60 70,70 Q90,80 80,95 Q60,100 30,90 Q15,80 30,70" fill="#8B7D6B"/>
        <path d="M80,80 Q95,75 100,65 Q105,55 95,50 Q85,55 80,65" fill="#8B7D6B"/>
        <path d="M95,50 Q110,45 118,50 Q122,58 115,66 Q105,68 95,58 Q88,52 95,50" fill="#F3E6D2"/>
        <path d="M115,52 Q122,50 126,58 Q124,66 118,68 Q110,66 115,52" fill="#F3E6D2" opacity="0.9"/>
        <circle cx="128" cy="60" r="4" fill="#B3202E"/>
        <circle cx="108" cy="54" r="2" fill="#333"/>
        <path d="M92,48 Q85,40 80,35 Q75,30 72,38 Q70,45 75,52 Q80,48 92,48" stroke="#8B7D6B" stroke-width="3" fill="none"/>
        <path d="M75,32 Q70,28 68,34 Q72,40 76,46" stroke="#8B7D6B" stroke-width="2" fill="none"/>
        <path d="M102,46 Q108,38 114,34 Q120,30 124,38 Q126,46 122,52 Q116,46 102,46" stroke="#8B7D6B" stroke-width="3" fill="none"/>
        <path d="M125,32 Q130,28 132,34 Q130,40 126,46" stroke="#8B7D6B" stroke-width="2" fill="none"/>
        <path d="M42,90 Q44,100 40,110" stroke="#8B7D6B" stroke-width="3" fill="none" stroke-linecap="round"/>
        <path d="M56,90 Q58,100 54,110" stroke="#8B7D6B" stroke-width="3" fill="none" stroke-linecap="round"/>
        <path d="M74,90 Q76,100 72,110" stroke="#8B7D6B" stroke-width="3" fill="none" stroke-linecap="round"/>
        <path d="M88,90 Q90,100 86,110" stroke="#8B7D6B" stroke-width="3" fill="none" stroke-linecap="round"/>
        <path d="M38,110 L44,112 M52,110 L58,112 M70,110 L76,112 M84,110 L90,112" stroke="#5D4037" stroke-width="2" fill="none"/>
        <path d="M85,68 Q92,66 98,72 Q95,78 88,76 Q82,74 85,68" fill="#5D4037" opacity="0.8"/>
      </g>

      <!-- Reindeer 2 (right, slightly ahead) -->
      <g class="reindeer reno-2" transform="translate(130, 15)">
        <path d="M30,70 Q45,60 70,70 Q90,80 80,95 Q60,100 30,90 Q15,80 30,70" fill="#8B7D6B"/>
        <path d="M80,80 Q95,75 100,65 Q105,55 95,50 Q85,55 80,65" fill="#8B7D6B"/>
        <path d="M95,50 Q110,45 118,50 Q122,58 115,66 Q105,68 95,58 Q88,52 95,50" fill="#F3E6D2"/>
        <path d="M115,52 Q122,50 126,58 Q124,66 118,68 Q110,66 115,52" fill="#F3E6D2" opacity="0.9"/>
        <circle cx="128" cy="60" r="4" fill="#B3202E"/>
        <circle cx="108" cy="54" r="2" fill="#333"/>
        <path d="M92,48 Q85,40 80,35 Q75,30 72,38 Q70,45 75,52 Q80,48 92,48" stroke="#8B7D6B" stroke-width="3" fill="none"/>
        <path d="M75,32 Q70,28 68,34 Q72,40 76,46" stroke="#8B7D6B" stroke-width="2" fill="none"/>
        <path d="M102,46 Q108,38 114,34 Q120,30 124,38 Q126,46 122,52 Q116,46 102,46" stroke="#8B7D6B" stroke-width="3" fill="none"/>
        <path d="M125,32 Q130,28 132,34 Q130,40 126,46" stroke="#8B7D6B" stroke-width="2" fill="none"/>
        <path d="M42,90 Q44,100 40,110" stroke="#8B7D6B" stroke-width="3" fill="none" stroke-linecap="round"/>
        <path d="M56,90 Q58,100 54,110" stroke="#8B7D6B" stroke-width="3" fill="none" stroke-linecap="round"/>
        <path d="M74,90 Q76,100 72,110" stroke="#8B7D6B" stroke-width="3" fill="none" stroke-linecap="round"/>
        <path d="M88,90 Q90,100 86,110" stroke="#8B7D6B" stroke-width="3" fill="none" stroke-linecap="round"/>
        <path d="M38,110 L44,112 M52,110 L58,112 M70,110 L76,112 M84,110 L90,112" stroke="#5D4037" stroke-width="2" fill="none"/>
        <path d="M85,68 Q92,66 98,72 Q95,78 88,76 Q82,74 85,68" fill="#5D4037" opacity="0.8"/>
      </g>

      <!-- Reins connecting reindeer to sleigh -->
      <path d="M98,72 Q130,80 170,86" stroke="#5D4037" stroke-width="2" fill="none"/>
      <path d="M115,70 Q145,78 170,84" stroke="#5D4037" stroke-width="2" fill="none"/>

      <!-- Sleigh body -->
      <path d="M20,110 Q60,100 110,102 Q160,100 200,110 L215,125 L15,125 Z" fill="#B3202E"/>
      <path d="M15,125 L10,132 M215,125 L220,132" stroke="#5D4037" stroke-width="3" fill="none"/>
      <path d="M10,132 Q60,128 110,130 Q160,128 220,132" stroke="#5D4037" stroke-width="3" fill="none"/>
      <path d="M40,104 Q90,100 140,102 Q190,100 180,108" stroke="#F2C14E" stroke-width="4" fill="none"/>
      <rect x="95" y="104" width="20" height="12" fill="#F2C14E" rx="3"/>
      <circle cx="110" cy="110" r="2.5" fill="#FFF6E8"/>

      <!-- Santa seated in sleigh -->
      <g class="santa" transform="translate(90, 40)">
        <path d="M-5,0 Q15,-25 45,0 Q55,-10 55,15 Q45,25 15,25 Q5,15 -5,0" fill="#B3202E"/>
        <path d="M-5,15 Q15,25 45,15" stroke="#FFF6E8" stroke-width="3" fill="none"/>
        <circle cx="45" cy="0" r="5" fill="#FFF6E8"/>
        <circle cx="20" cy="18" r="8" fill="#FFF6E8"/>
        <circle cx="16" cy="15" r="1.5" fill="#333"/>
        <circle cx="24" cy="15" r="1.5" fill="#333"/>
        <circle cx="20" cy="20" r="2" fill="#B3202E"/>
        <path d="M10,26 Q20,36 30,26 Q25,32 20,30 Q15,32 10,26" fill="#FFFFFF" opacity="0.98"/>
        <path d="M10,30 Q20,42 30,30 Q25,40 20,35 Q15,40 10,30" fill="#B3202E"/>
        <path d="M12,33 Q20,32 28,33" stroke="#5D4037" stroke-width="2" fill="none"/>
        <rect x="18" y="31" width="4" height="4" fill="#F2C14E"/>
        <path d="M8,32 Q2,40 4,48" stroke="#B3202E" stroke-width="3" fill="none"/>
        <path d="M32,32 Q38,40 36,48" stroke="#B3202E" stroke-width="3" fill="none"/>
        <circle cx="4" cy="48" r="2.5" fill="#FFF6E8"/>
        <circle cx="36" cy="48" r="2.5" fill="#FFF6E8"/>
      </g>
    </svg>
  </div>
</div>

<style>
  .santa-flight {
    position: fixed;
    top: 0;
    left: 0;
    width: auto;
    height: auto;
    pointer-events: none;
    z-index: 60;
  }

  .santa-path-svg {
    position: fixed;
    inset: 0;
    width: 100vw;
    height: 100vh;
    pointer-events: none;
    display: block;
  }

  .santa-sleigh-art {
    --santa-width: 140px;
    width: var(--santa-width);
    height: auto;
    opacity: 0.8;
    display: block;
  }

  .santa-svg {
    width: 100%;
    height: auto;
    display: block;
  }

  .trail-star {
    will-change: transform, opacity;
  }

  .reindeer {
    will-change: transform;
  }

  .santa {
    will-change: transform;
  }

  @media (prefers-reduced-motion: reduce) {
    .trail-star,
    .reindeer,
    .santa {
      animation: none !important;
      animation-play-state: paused !important;
    }
  }

  @media (max-width: 479px) {
    .santa-sleigh-art {
      --santa-width: 72px;
      opacity: 0.75;
    }
  }

  @media (min-width: 640px) {
    .santa-sleigh-art {
      --santa-width: 140px;
    }
  }
</style>
