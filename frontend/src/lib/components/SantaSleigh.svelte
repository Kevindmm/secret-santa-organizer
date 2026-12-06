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
  let trailCanvas: HTMLCanvasElement | null = null;
  let flightTl: gsap.core.Timeline | null = null;
  let floatTl: gsap.core.Timeline | null = null;
  let resizeListener: (() => void) | null = null;
  let trailFrame: number | null = null;
  let lastTrailSpawn = 0;

  let previousX: number | null = null;
  let previousY: number | null = null;
  let currentRotation = 0;
  let rotationSetter: ((value: number) => void) | null = null;

  const TRAIL_DURATION = 3500;
  const TRAIL_SPAWN_INTERVAL = 125;

  interface TrailParticle {
    x: number;
    y: number;
    size: number;
    color: string;
    opacity: number;
    birthTime: number;
    lifetime: number;
    velocityX: number;
    velocityY: number;
    rotation: number;
    rotationSpeed: number;
  }

  let trailParticles: TrailParticle[] = [];

  function cleanup() {
    if (flightTl) {
      flightTl.kill();
      flightTl = null;
    }
    if (floatTl) {
      floatTl.kill();
      floatTl = null;
    }
    rotationSetter = null;
    previousX = null;
    previousY = null;
    currentRotation = 0;
    if (trailFrame !== null) {
      gsap.ticker.remove(updateTrailFromTick);
      trailFrame = null;
    }
    if (resizeListener) {
      window.removeEventListener('resize', resizeListener);
      resizeListener = null;
    }
    clearTrail();
  }

  function clearCanvas() {
    if (!trailCanvas) return;
    const ctx = trailCanvas.getContext('2d');
    if (!ctx) return;
    ctx.save();
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.clearRect(0, 0, trailCanvas.width, trailCanvas.height);
    ctx.restore();
  }

  function clearTrail() {
    trailParticles = [];
    lastTrailSpawn = 0;
    clearCanvas();
  }

  function resetFlightRotationState(flight?: HTMLElement) {
    previousX = null;
    previousY = null;
    currentRotation = 0;

    if (flight && rotationSetter) {
      rotationSetter(0);
      previousX = Number(gsap.getProperty(flight, 'x'));
      previousY = Number(gsap.getProperty(flight, 'y'));
    }
  }

  function updateFlightRotation(flight: HTMLElement) {
    const x = Number(gsap.getProperty(flight, 'x'));
    const y = Number(gsap.getProperty(flight, 'y'));

    if (previousX !== null && previousY !== null) {
      const dx = x - previousX;
      const dy = y - previousY;

      if (dx > 0.01) {
        // Calculate the actual direction of flight.
        const angle = Math.atan2(dy, dx) * (180 / Math.PI);

        // Visible but restrained inclination.
        const targetAngle = gsap.utils.clamp(-3.5, 5, angle);

        // Smooth the rotation to avoid jitter.
        currentRotation += (targetAngle - currentRotation) * 0.25;

        rotationSetter?.(currentRotation);
      }
    }

    previousX = x;
    previousY = y;
  }

  function resizeTrailCanvas() {
    if (!trailCanvas) return;

    const dpr = Math.min(window.devicePixelRatio || 1, 2);

    trailCanvas.width = Math.round(window.innerWidth * dpr);
    trailCanvas.height = Math.round(window.innerHeight * dpr);

    trailCanvas.style.width = `${window.innerWidth}px`;
    trailCanvas.style.height = `${window.innerHeight}px`;

    const ctx = trailCanvas.getContext('2d');
    if (!ctx) return;

    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    clearTrail();
  }

  function getTrailPosition(art: HTMLElement) {
    const svg = art.querySelector('svg.santa-svg') as SVGSVGElement | null;
    const matrix = svg?.getScreenCTM();

    if (svg && matrix) {
      const point = svg.createSVGPoint();
      point.x = 65;
      point.y = 180;

      const screenPoint = point.matrixTransform(matrix);

      return {
        x: screenPoint.x,
        y: screenPoint.y,
      };
    }

    // Fallback if the SVG transformation matrix is unavailable.
    const bounds = art.getBoundingClientRect();

    return {
      x: bounds.left + bounds.width * (65 / 560),
      y: bounds.top + bounds.height * (180 / 240),
    };
  }

  function spawnParticle(x: number, y: number, now: number) {
    // Smaller horizontal displacement behind the sleigh.
    const offsetX = -(7 + Math.random() * 12);
    // Tighter vertical dispersion.
    const offsetY = (Math.random() - 0.5) * 12;

    // Very gentle particle movement.
    const vx = (Math.random() - 0.5) * 0.08;
    const vy = (Math.random() - 0.5) * 0.08 - 0.025;

    // Smaller particles.
    const size = Math.random() > 0.92
      ? 0.8 + Math.random() * 0.4
      : 0.35 + Math.random() * 0.55;

    // Lifetime around 3.5s with variation.
    const lifetime = TRAIL_DURATION * (0.7 + Math.random() * 0.6);

    const roll = Math.random();
    const color = roll > 0.92 ? '#FFF4D7' : roll > 0.75 ? '#D4A017' : '#F2C14E';

    // Fixed initial rotation and slow independent rotation speed.
    const rotation = Math.random() * Math.PI * 2;
    const rotationSpeed = (Math.random() - 0.5) * 0.0002;

    // Lower opacity.
    const opacity = 0.25 + Math.random() * 0.35;

    trailParticles.push({
      x: x + offsetX,
      y: y + offsetY,
      size,
      color,
      opacity,
      birthTime: now,
      lifetime,
      velocityX: vx,
      velocityY: vy,
      rotation,
      rotationSpeed,
    });
  }

  function drawSnowflake(
    ctx: CanvasRenderingContext2D,
    x: number,
    y: number,
    size: number,
    color: string,
    opacity: number,
    rotation: number
  ) {
    const armLength = size * 1.4;
    const branchLength = size * 0.6;
    const branchOffset = size * 0.75;
    const branchAngle = Math.PI / 6;

    ctx.strokeStyle = color;
    ctx.globalAlpha = opacity;
    ctx.lineWidth = Math.max(0.2, size * 0.14);
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    ctx.save();
    ctx.translate(x, y);
    ctx.rotate(rotation);

    for (let i = 0; i < 6; i++) {
      const angle = (i * Math.PI) / 3;

      // Main arm.
      ctx.beginPath();
      ctx.moveTo(0, 0);
      ctx.lineTo(Math.cos(angle) * armLength, Math.sin(angle) * armLength);
      ctx.stroke();

      // Small diagonal branches near the outer end.
      const bx = Math.cos(angle) * branchOffset;
      const by = Math.sin(angle) * branchOffset;
      ctx.beginPath();
      ctx.moveTo(bx, by);
      ctx.lineTo(
        bx + Math.cos(angle + branchAngle) * branchLength,
        by + Math.sin(angle + branchAngle) * branchLength
      );
      ctx.stroke();
      ctx.beginPath();
      ctx.moveTo(bx, by);
      ctx.lineTo(
        bx + Math.cos(angle - branchAngle) * branchLength,
        by + Math.sin(angle - branchAngle) * branchLength
      );
      ctx.stroke();
    }

    ctx.restore();
    ctx.globalAlpha = 1;
  }

  function drawTrail(now: number) {
    if (!trailCanvas) return;

    const ctx = trailCanvas.getContext('2d');
    if (!ctx) return;

    clearCanvas();

    // Remove expired particles.
    const cutoff = now - TRAIL_DURATION;
    let changed = false;
    for (let i = trailParticles.length - 1; i >= 0; i--) {
      const p = trailParticles[i];
      const age = now - p.birthTime;
      if (age >= p.lifetime) {
        trailParticles.splice(i, 1);
        changed = true;
      }
    }

    if (trailParticles.length === 0) return;

    for (const p of trailParticles) {
      const age = now - p.birthTime;
      const progress = Math.max(0, Math.min(1, age / p.lifetime));
      const opacity = p.opacity * (1 - progress);
      if (opacity <= 0.02) continue;

      // Update position with gentle drift.
      const px = p.x + p.velocityX * age * 0.001;
      const py = p.y + p.velocityY * age * 0.001;

      ctx.globalAlpha = opacity;

      // Slowly rotate each snowflake over its lifetime.
      const currentRotation = p.rotation + p.rotationSpeed * age;

      drawSnowflake(ctx, px, py, p.size, p.color, opacity, currentRotation);
    }

    ctx.globalAlpha = 1;
  }

  function updateTrailFromTick() {
    if (!artEl || paused || reducedMotion) return;

    const now = performance.now();

    // Spawn a single particle every ~95ms, not every frame.
    if (now - lastTrailSpawn >= TRAIL_SPAWN_INTERVAL) {
      lastTrailSpawn = now;
      const position = getTrailPosition(artEl);
      spawnParticle(position.x, position.y, now);
    }

    drawTrail(now);
  }

  function buildAnimation() {
    cleanup();

    const flight = flightEl;
    const art = artEl;
    if (!flight || !art) return;

    // Efficient rotation setter on the flight element (not on art, which
    // keeps its own float transform from floatTl).
    rotationSetter = gsap.quickSetter(flight, 'rotation', 'deg') as (value: number) => void;

    const viewportW = window.innerWidth;
    const viewportH = window.innerHeight;
    const sleighW = art.offsetWidth || 190;
    const sleighH = art.offsetHeight || 120;

    const startY = viewportH * 0.5 - sleighH * 0.5;

    // Four consecutive left-to-right passes, each covering the full viewport.
    // Repositioning between passes happens instantly while the sleigh is
    // completely outside the viewport, so there is no visible teleportation.
    // First pass enters from middle-left (50% height) and curves upward.
    const p1 = [
      { x: -sleighW, y: startY },
      { x: viewportW * 0.25, y: viewportH * 0.38 },
      { x: viewportW * 0.60, y: viewportH * 0.16 },
      { x: viewportW + sleighW, y: viewportH * 0.22 },
    ];
    const p2 = [
      { x: -sleighW, y: viewportH * 0.38 },
      { x: viewportW * 0.25, y: viewportH * 0.30 },
      { x: viewportW * 0.70, y: viewportH * 0.43 },
      { x: viewportW + sleighW, y: viewportH * 0.52 },
    ];
    const p3 = [
      { x: -sleighW, y: viewportH * 0.70 },
      { x: viewportW * 0.30, y: viewportH * 0.62 },
      { x: viewportW * 0.70, y: viewportH * 0.78 },
      { x: viewportW + sleighW, y: viewportH * 0.90 },
    ];
    const p4 = [
      { x: -sleighW, y: viewportH * 0.88 },
      { x: viewportW * 0.30, y: viewportH * 0.96 },
      { x: viewportW * 0.70, y: viewportH * 0.82 },
      { x: viewportW + sleighW, y: viewportH * 0.72 },
    ];

    // Main flight timeline: 4 independent passes, repeated infinitely.
    // Each pass is a separate motionPath segment so there are no diagonal
    // connections between passes. Repositioning uses tl.set() with zero
    // duration, executed while the sleigh is outside the viewport.
    // The trail is cleared between passes so no connecting line appears.
    flightTl = gsap.timeline({ repeat: -1 });

    flightTl.set(flight, {
      x: -sleighW,
      y: startY,
      rotation: 0,
    });

    flightTl.call(() => resetFlightRotationState(flight));

    flightTl.to(flight, {
      duration: 16,
      ease: 'none',
      motionPath: {
        path: p1,
        type: 'thru',
        autoRotate: false,
      },
      onUpdate: () => updateFlightRotation(flight),
    });

    flightTl.call(clearTrail);
    flightTl.set(flight, {
      x: -sleighW,
      y: viewportH * 0.38,
      rotation: 0,
    });

    flightTl.call(() => resetFlightRotationState(flight));

    flightTl.to(flight, {
      duration: 16,
      ease: 'none',
      motionPath: {
        path: p2,
        type: 'thru',
        autoRotate: false,
      },
      onUpdate: () => updateFlightRotation(flight),
    });

    flightTl.call(clearTrail);
    flightTl.set(flight, {
      x: -sleighW,
      y: viewportH * 0.70,
      rotation: 0,
    });

    flightTl.call(() => resetFlightRotationState(flight));

    flightTl.to(flight, {
      duration: 16,
      ease: 'none',
      motionPath: {
        path: p3,
        type: 'thru',
        autoRotate: false,
      },
      onUpdate: () => updateFlightRotation(flight),
    });

    flightTl.call(clearTrail);
    flightTl.set(flight, {
      x: -sleighW,
      y: viewportH * 0.88,
      rotation: 0,
    });

    flightTl.call(() => resetFlightRotationState(flight));

    flightTl.to(flight, {
      duration: 16,
      ease: 'none',
      motionPath: {
        path: p4,
        type: 'thru',
        autoRotate: false,
      },
      onUpdate: () => updateFlightRotation(flight),
    });

    // Size and prepare the trail canvas before starting the ticker.
    resizeTrailCanvas();

    // Drive trail updates from GSAP's ticker (synced with animation frames).
    gsap.ticker.add(updateTrailFromTick);
    trailFrame = 1;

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

    // Rebuild trajectory on viewport resize so the curve stays correct.
    resizeListener = () => {
      buildAnimation();
    };
    window.addEventListener('resize', resizeListener);
  }

  $effect(() => {
    if (typeof document === 'undefined') return;
    const flight = flightEl;
    const art = artEl;
    if (!flight || !art) return;
    buildAnimation();
  });

  $effect(() => {
    if (reducedMotion) {
      flightTl?.pause();
      floatTl?.pause();
      clearTrail();
      if (flightEl) gsap.set(flightEl, { clearProps: 'transform' });
      if (artEl) gsap.set(artEl, { clearProps: 'transform' });
    } else if (paused) {
      flightTl?.pause();
      floatTl?.pause();
    } else {
      flightTl?.play();
      floatTl?.play();
    }
    if (paused || reducedMotion) {
      if (trailFrame !== null) {
        gsap.ticker.remove(updateTrailFromTick);
        trailFrame = null;
      }
    } else if (trailFrame === null && flightTl) {
      gsap.ticker.add(updateTrailFromTick);
      trailFrame = 1;
    }
  });

  onDestroy(() => {
    cleanup();
    flightEl = null;
    artEl = null;
  });
</script>

<!-- Golden trail: full-screen Canvas, coordinates in viewport pixels.
     Kept OUTSIDE .santa-flight so GSAP transforms on the sleigh do not
     move or distort the trail canvas. -->
<canvas
  bind:this={trailCanvas}
  class="santa-trail-canvas"
  aria-hidden="true"
></canvas>

<!-- Only this element is animated by GSAP -->
<div
  class="santa-flight"
  bind:this={flightEl}
  aria-hidden="true"
>
  <div class="santa-sleigh-art" bind:this={artEl}>
    <svg
    class="santa-svg"
    xmlns="http://www.w3.org/2000/svg"
    viewBox="0 0 560 240"
    fill="none"
    role="img"
    aria-hidden="true"
  >
    <defs>
      <linearGradient id="sleigh-red" x1="120" y1="130" x2="340" y2="205" gradientUnits="userSpaceOnUse">
        <stop stop-color="#D63B46"/>
        <stop offset="1" stop-color="#8E1728"/>
      </linearGradient>
      <linearGradient id="santa-red" x1="190" y1="55" x2="280" y2="155" gradientUnits="userSpaceOnUse">
        <stop stop-color="#E64A50"/>
        <stop offset="1" stop-color="#A91E31"/>
      </linearGradient>
    </defs>

    <!-- Magical star trail -->
    <g fill="#F2C14E">
      <!-- Main sparkles -->
      <path d="M25 151l5 13 13 5-13 5-5 13-5-13-13-5 13-5z" opacity=".9"/>
      <path d="M77 181l3 8 8 3-8 3-3 8-3-8-8-3 8-3z" opacity=".75"/>
      <path d="M105 139l4 10 10 4-10 4-4 10-4-10-10-4 10-4z" opacity=".9"/>
      <path d="M145 193l3 7 7 3-7 3-3 7-3-7-7-3 7-3z" opacity=".6"/>

      <!-- Secondary sparkles -->
      <path d="M48 174l2.5 6 6 2.5-6 2.5-2.5 6-2.5-6-6-2.5 6-2.5z" opacity=".65"/>
      <path d="M132 160l2 5 5 2-5 2-2 5-2-5-5-2 5-2z" opacity=".75"/>
      <path d="M180 181l2 5 5 2-5 2-2 5-2-5-5-2 5-2z" opacity=".55"/>

      <!-- Tiny particles -->
      <circle cx="55" cy="205" r="3" opacity=".8"/>
      <circle cx="125" cy="213" r="2" opacity=".7"/>
      <circle cx="165" cy="155" r="2.5" opacity=".9"/>
      <circle cx="30" cy="194" r="1.8" opacity=".75"/>
      <circle cx="91" cy="210" r="1.5" opacity=".8"/>
      <circle cx="155" cy="174" r="1.7" opacity=".7"/>
      <circle cx="195" cy="190" r="1.3" opacity=".6"/>
    </g>

    <!-- Flowing golden streaks -->
    <g stroke="#F2C14E" stroke-linecap="round" fill="none">
      <path d="M8 132Q36 124 63 122" stroke-width="2.5" opacity=".6"/>
      <path d="M35 224Q73 211 110 212" stroke-width="2.5" opacity=".55"/>
      <path d="M82 119Q108 111 137 111" stroke-width="2" opacity=".55"/>
      <path d="M25 164Q65 153 94 157" stroke-width="1.5" opacity=".4"/>
      <path d="M110 224Q143 216 177 218" stroke-width="1.5" opacity=".4"/>
    </g>

    <!-- Sleigh + reindeer + Santa, tilted slightly up for angle of attack -->
    <g transform="rotate(-4 280 150)">
      <!-- Reins -->
    <g stroke="#70452E" stroke-width="4" stroke-linecap="round">
      <path d="M320 143Q363 122 397 105"/>
      <path d="M325 153Q410 149 466 119"/>
    </g>
    <g stroke="#D8A85C" stroke-width="2">
      <path d="M320 143Q363 122 397 105"/>
      <path d="M325 153Q410 149 466 119"/>
    </g>

    <!-- Rear reindeer -->
    <g stroke="#62452F" stroke-linecap="round" stroke-linejoin="round">
      <!-- Body -->
      <ellipse cx="405" cy="147" rx="39" ry="20" fill="#A8794E" stroke-width="3"/>
      <path d="M380 157l-9 37 8 2 14-34M421 158l-3 36 8 1 10-36" fill="#A8794E" stroke-width="4"/>
      <path d="M369 195l-9 3m59-2l-8 3" stroke-width="4"/>
      <!-- Neck and head -->
      <path d="M430 139Q443 119 451 96l18 5q-5 29-20 49" fill="#B98A5D" stroke-width="3"/>
      <ellipse cx="469" cy="94" rx="20" ry="14" transform="rotate(-12 469 94)" fill="#C99A6B" stroke-width="3"/>
      <ellipse cx="487" cy="100" rx="10" ry="7" fill="#E8C6A0" stroke-width="2"/>
      <circle cx="477" cy="89" r="2.8" fill="#30241D" stroke="none"/>
      <circle cx="491" cy="99" r="3.5" fill="#B3202E" stroke="none"/>
      <!-- Antlers -->
      <path d="M461 82Q449 69 450 54m1 12l-12-9m12 18l-13 2" fill="none" stroke="#D8C09A" stroke-width="5"/>
      <path d="M477 80Q484 66 481 51m0 12l11-9m-11 17l13 1" fill="none" stroke="#D8C09A" stroke-width="5"/>
      <!-- Tail -->
      <path d="M369 141q-14-12-19-3q7 13 19 10" fill="#F1E0C9" stroke-width="2"/>
    </g>

    <!-- Front reindeer -->
    <g stroke="#62452F" stroke-linecap="round" stroke-linejoin="round">
      <ellipse cx="490" cy="157" rx="30" ry="17" fill="#C18D5C" stroke-width="3"/>
      <path d="M476 166l-5 28 7 2 10-27m14-9l-1 35 7 1 7-34" fill="#C18D5C" stroke-width="4"/>
      <path d="M475 196l-8 3m42-2l-8 3" stroke-width="4"/>
      <path d="M505 148q10-19 9-35l15 1q-1 25-13 43" fill="#C18D5C" stroke-width="3"/>
      <ellipse cx="527" cy="107" rx="17" ry="13" fill="#D5A675" stroke-width="3"/>
      <ellipse cx="540" cy="112" rx="8" ry="6" fill="#EBD1B2" stroke-width="2"/>
      <circle cx="532" cy="103" r="2.5" fill="#30241D" stroke="none"/>
      <path d="M519 95q-9-13-7-26m6 11l-9-5m9 12l-10 2" stroke="#D8C09A" stroke-width="5" fill="none"/>
      <path d="M533 94q8-11 6-24m-2 12l9-7" stroke="#D8C09A" stroke-width="5" fill="none"/>
    </g>

    <!-- Sleigh runners (elegant curved runners) -->
    <g stroke="#F2C14E" stroke-width="7" stroke-linecap="round" stroke-linejoin="round" fill="none">
      <path d="M88 196Q108 220 160 218Q200 216 240 212Q290 206 330 196Q350 188 365 178"/>
      <path d="M104 204l-14 14"/>
    </g>
    <g stroke="#70452E" stroke-width="3.5" stroke-linecap="round" stroke-linejoin="round" fill="none">
      <path d="M109 191Q124 206 162 208Q202 208 242 204Q292 198 332 188Q352 180 367 170"/>
    </g>

    <!-- Sleigh body -->
    <path d="M108 136Q166 116 238 124Q298 128 338 150L355 179Q321 196 249 196H149Q117 188 104 168Z" fill="url(#sleigh-red)" stroke="#791C2B" stroke-width="4" stroke-linejoin="round"/>
    <!-- Decorative gold trim on sleigh body -->
    <path d="M109 140Q160 122 234 130Q306 134 344 156" stroke="#F2C14E" stroke-width="5" stroke-linecap="round" fill="none"/>
    <path d="M126 171Q215 185 338 168" stroke="#F2C14E" stroke-width="3" opacity=".85" fill="none"/>
    <path d="M146 140l16 46m140-44l-7 50" stroke="#F2C14E" stroke-width="3" opacity=".55" fill="none"/>
    <circle cx="170" cy="158" r="5" fill="#FFF6E8"/>
    <circle cx="306" cy="161" r="5" fill="#FFF6E8"/>

    <!-- Santa's coat -->
    <path d="M180 108Q186 79 216 76Q252 72 270 105L278 147H175Z" fill="url(#santa-red)" stroke="#791C2B" stroke-width="3"/>
    <path d="M186 114Q226 130 270 114" stroke="#FFF6E8" stroke-width="9" stroke-linecap="round" fill="none"/>
    <path d="M176 142H278" stroke="#F2C14E" stroke-width="5" fill="none"/>
    <rect x="221" y="134" width="19" height="15" rx="4" fill="#F2C14E"/>
    <rect x="227" y="136" width="6" height="11" rx="1" fill="#8E1728"/>

    <!-- Santa's face and beard -->
    <circle cx="227" cy="73" r="26" fill="#F2C6A0" stroke="#9D6348" stroke-width="2"/>
    <path d="M203 77Q204 109 227 112Q252 108 252 76Q245 93 227 94Q210 93 203 77Z" fill="#FFF6E8"/>
    <path d="M211 76Q216 70 222 76M233 76Q239 70 244 76" stroke="#70452E" stroke-width="3" stroke-linecap="round" fill="none"/>
    <circle cx="220" cy="79" r="2.2" fill="#30241D"/>
    <circle cx="237" cy="79" r="2.2" fill="#30241D"/>
    <path d="M224 88q5 5 10 0" stroke="#B36B55" stroke-width="2" stroke-linecap="round" fill="none"/>

    <!-- Santa's hat -->
    <path d="M203 62Q204 22 241 27Q260 31 262 56Q241 47 227 57Z" fill="#B3202E" stroke="#791C2B" stroke-width="3" stroke-linejoin="round"/>
    <path d="M202 60Q226 50 259 59" stroke="#FFF6E8" stroke-width="11" stroke-linecap="round" fill="none"/>
    <circle cx="263" cy="27" r="10" fill="#FFF6E8"/>

    <!-- Gift sack -->
    <path d="M274 102Q290 88 308 100Q325 116 312 141Q295 148 275 134Z" fill="#F2C14E" stroke="#A8782E" stroke-width="3"/>
    <path d="M277 108q18 8 36 0" stroke="#FFF6E8" stroke-width="3" stroke-linecap="round" fill="none"/>
    <path d="M290 103q-4-13 6-18q12 7 7 18" stroke="#A8782E" stroke-width="3" fill="none"/>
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
    transform-origin: 50% 50%;
  }

  .santa-sleigh-art {
    position: relative;
    z-index: 60;
    --santa-width: 190px;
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

  .santa-trail-canvas {
    position: fixed;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
    z-index: 59;
  }

  @media (max-width: 479px) {
    .santa-sleigh-art {
      --santa-width: 100px;
      opacity: 0.75;
    }
  }

  @media (min-width: 640px) {
    .santa-sleigh-art {
      --santa-width: 190px;
    }
  }
</style>
