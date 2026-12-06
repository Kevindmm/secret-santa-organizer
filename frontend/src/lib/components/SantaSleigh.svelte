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

  let sleighEl: HTMLElement | null = null;
  let sleighTl: gsap.core.Timeline | null = null;

  function buildSleighAnimation() {
    const sleigh = sleighEl;
    if (!sleigh) return;

    const path = document.createElementNS('http://www.w3.org/2000/svg', 'path');
    // Curved closed path: left -> right -> left, no jumps.
    path.setAttribute(
      'd',
      'M 0,10vh Q 25vw,4vh 50vw,10vh Q 75vw,16vh 100vw,10vh Q 75vw,4vh 50vw,10vh Q 25vw,16vh 0,10vh Z'
    );
    document.documentElement.appendChild(path);

    sleighTl = gsap.timeline({ repeat: -1 });
    sleighTl.to(sleigh, {
      duration: 20,
      ease: 'none',
      motionPath: {
        path,
        align: path,
        autoRotate: true,
        start: 0,
        end: 1
      }
    });

    if (reducedMotion) {
      sleighTl.pause();
      gsap.set(sleigh, { clearProps: 'transform' });
      sleigh.style.opacity = '0.8';
    }

    if (paused) {
      sleighTl.pause();
    }
  }

  $effect(() => {
    if (typeof document === 'undefined') return;
    buildSleighAnimation();
  });

  $effect(() => {
    if (sleighTl) {
      if (paused) sleighTl.pause();
      else sleighTl.play();
    }
  });

  onDestroy(() => {
    if (sleighTl) {
      sleighTl.kill();
      sleighTl = null;
    }
    sleighEl = null;
  });
</script>

<div
  class="santa-sleigh"
  bind:this={sleighEl}
  aria-hidden="true"
>
  <svg class="santa-svg" viewBox="0 0 260 130" focusable="false">
    <defs>
      <symbol id="ss-star" viewBox="0 0 24 24">
        <path d="M12 2l3 7 7 1-5 5 1 7L12 16l-7 1-5-5 7-1z" fill="#F2C14E"/>
      </symbol>
    </defs>

    <!-- Star trail (travels with the sleigh, to its left) -->
    <use href="#ss-star" x="-34" y="96" width="7" height="7" opacity="0.35" class="trail-star"/>
    <use href="#ss-star" x="-26" y="100" width="5" height="5" opacity="0.25" class="trail-star"/>
    <use href="#ss-star" x="-18" y="104" width="6" height="6" opacity="0.3" class="trail-star"/>
    <use href="#ss-star" x="-10" y="100" width="4" height="4" opacity="0.2" class="trail-star"/>
    <use href="#ss-star" x="-2" y="96" width="5" height="5" opacity="0.3" class="trail-star"/>
    <use href="#ss-star" x="6" y="100" width="7" height="7" opacity="0.35" class="trail-star"/>

    <!-- Reindeer 1 (front, left of sleigh) -->
    <g class="reindeer reno-1">
      <path d="M30,92 Q22,82 24,70" stroke="#8B7D6B" stroke-width="3" fill="none"/>
      <ellipse cx="24" cy="70" rx="5" ry="4" fill="#F3E6D2"/>
      <circle cx="21" cy="67" r="2.5" fill="#B3202E"/>
      <path d="M19,65 L16,60 M29,65 L32,60" stroke="#8B7D6B" stroke-width="2" fill="none"/>
      <path d="M24,72 Q28,88 24,100 Q20,100 24,82" stroke="#8B7D6B" stroke-width="3" fill="none"/>
      <path d="M24,100 L20,106 M24,100 L28,106" stroke="#8B7D6B" stroke-width="3" fill="none"/>
    </g>

    <!-- Reindeer 2 (front, right of sleigh) -->
    <g class="reindeer reno-2">
      <path d="M42,92 Q50,82 48,70" stroke="#8B7D6B" stroke-width="3" fill="none"/>
      <ellipse cx="48" cy="70" rx="5" ry="4" fill="#F3E6D2"/>
      <circle cx="51" cy="67" r="2.5" fill="#B3202E"/>
      <path d="M53,65 L56,60 M43,65 L40,60" stroke="#8B7D6B" stroke-width="2" fill="none"/>
      <path d="M48,72 Q44,88 48,100 Q52,100 48,82" stroke="#8B7D6B" stroke-width="3" fill="none"/>
      <path d="M48,100 L44,106 M48,100 L52,106" stroke="#8B7D6B" stroke-width="3" fill="none"/>
    </g>

    <!-- Reins connecting reindeer to sleigh -->
    <path d="M24,70 Q52,80 68,86" stroke="#5D4037" stroke-width="2" fill="none"/>
    <path d="M48,70 Q66,78 68,86" stroke="#5D4037" stroke-width="2" fill="none"/>

    <!-- Sleigh body with gold detail -->
    <path d="M22,100 Q56,90 90,92 Q124,90 158,100 L166,112 L20,112 Z" fill="#B3202E"/>
    <path d="M20,112 L16,116 M166,112 L170,116" stroke="#5D4037" stroke-width="2" fill="none"/>
    <rect x="60" y="92" width="40" height="14" fill="#F2C14E" rx="4"/>
    <circle cx="72" cy="100" r="2.5" fill="#FFF6E8"/>

    <!-- Santa seated -->
    <g class="santa">
      <circle cx="72" cy="78" r="9" fill="#FFF6E8"/>
      <path d="M65,78 Q72,72 79,78" stroke="#B3202E" stroke-width="2.5" fill="none"/>
      <path d="M63,82 Q72,92 81,82 Q72,74 63,82" fill="#FFFFFF" opacity="0.98"/>
      <rect x="66" y="86" width="12" height="10" fill="#B3202E"/>
      <rect x="66" y="86" width="12" height="2" fill="#F2C14E"/>
    </g>
  </svg>
</div>

<style>
  .santa-sleigh {
    position: fixed;
    top: 10vh;
    left: 0;
    --santa-width: 140px;
    width: var(--santa-width);
    height: auto;
    opacity: 0.8;
    pointer-events: none;
    z-index: 60;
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
    .santa-sleigh {
      --santa-width: 72px;
      top: 6vh;
      opacity: 0.75;
    }
  }

  @media (min-width: 640px) {
    .santa-sleigh {
      --santa-width: 140px;
      top: 10vh;
    }
  }
</style>
