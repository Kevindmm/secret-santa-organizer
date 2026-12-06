<!-- frontend/src/lib/components/SantaSleigh.svelte
     Santa sleigh animation: GSAP + MotionPathPlugin + inline SVG.
     Self-contained animated component. -->
<script lang="ts">
  import { onDestroy } from 'svelte';
  import { gsap } from 'gsap';
  import { MotionPathPlugin } from 'gsap/MotionPathPlugin';

  gsap.registerPlugin(MotionPathPlugin);

  interface Props {
    paused?: boolean;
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
  const TRAIL_SPAWN_INTERVAL = 90;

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
    streak: boolean;
  }

  let trailParticles: TrailParticle[] = [];

  function cleanup() {
    flightTl?.kill();
    flightTl = null;
    floatTl?.kill();
    floatTl = null;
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

      if (dx > 0.05) {
        // Calculate the actual direction of flight.
        const angle = Math.atan2(dy, dx) * (180 / Math.PI);

        // Visible but restrained inclination: nose up when climbing, nose down when diving.
        const targetAngle = gsap.utils.clamp(-8, 8, angle);

        // Smooth the rotation so direction changes feel elegant, not jerky.
        currentRotation += (targetAngle - currentRotation) * 0.16;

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
      return { x: screenPoint.x, y: screenPoint.y };
    }

    const bounds = art.getBoundingClientRect();
    return {
      x: bounds.left + bounds.width * (65 / 560),
      y: bounds.top + bounds.height * (180 / 240),
    };
  }

  function spawnParticle(x: number, y: number, now: number) {
    // Birth point sits behind the sleigh (left side), with wider vertical spread.
    const offsetX = -(10 + Math.random() * 18);
    const offsetY = (Math.random() - 0.5) * 18;

    // Gentle drift so the trail floats and fades naturally.
    const vx = (Math.random() - 0.5) * 0.12;
    const vy = (Math.random() - 0.5) * 0.12 - 0.04;

    // Occasional larger "streak" particles for a sense of speed.
    const isStreak = Math.random() > 0.82;
    const size = isStreak
      ? 1.2 + Math.random() * 2.2
      : 0.5 + Math.random() * 1.6;

    const lifetime = 2200 + Math.random() * 2200;

    // Colors that echo the new SVG: gold, cream, soft red, sleigh red.
    const roll = Math.random();
    const color = roll > 0.88
      ? '#FFF4D7'
      : roll > 0.68
      ? '#D4A017'
      : roll > 0.42
      ? '#F2C14E'
      : '#D63B46';

    const rotation = Math.random() * Math.PI * 2;
    const rotationSpeed = (Math.random() - 0.5) * 0.0003;
    const opacity = 0.35 + Math.random() * 0.5;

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
      streak: isStreak,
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
      ctx.beginPath();
      ctx.moveTo(0, 0);
      ctx.lineTo(Math.cos(angle) * armLength, Math.sin(angle) * armLength);
      ctx.stroke();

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
    for (let i = trailParticles.length - 1; i >= 0; i--) {
      if (now - trailParticles[i].birthTime >= trailParticles[i].lifetime) {
        trailParticles.splice(i, 1);
      }
    }

    if (trailParticles.length === 0) return;

    // Soft global glow so gold particles feel magical.
    ctx.shadowColor = '#F2C14E';
    ctx.shadowBlur = 1.5;

    for (const p of trailParticles) {
      const age = now - p.birthTime;
      const progress = Math.max(0, Math.min(1, age / p.lifetime));
      const opacity = p.opacity * (1 - progress);
      if (opacity <= 0.02) continue;

      const px = p.x + p.velocityX * age * 0.001;
      const py = p.y + p.velocityY * age * 0.001;
      const rotation = p.rotation + p.rotationSpeed * age;

      ctx.strokeStyle = p.color;
      ctx.globalAlpha = opacity;
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';

      if (p.streak) {
        // Short speed line behind the particle, pointing opposite to drift.
        const streakLen = p.size * 2.2;
        ctx.lineWidth = Math.max(0.4, p.size * 0.2);
        ctx.beginPath();
        ctx.moveTo(px, py);
        ctx.lineTo(px - p.velocityX * streakLen, py - p.velocityY * streakLen);
        ctx.stroke();
      } else {
        drawSnowflake(ctx, px, py, p.size, p.color, opacity, rotation);
      }
    }

    ctx.shadowBlur = 0;
    ctx.globalAlpha = 1;
  }

  function updateTrailFromTick() {
    if (!artEl || paused || reducedMotion) return;
    const now = performance.now();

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

    // Rotation lives on the art element (which holds the SVG) so the
    // sleigh illustration pitches up/down with the flight direction.
    // floatTl animates `y` on the same element; GSAP merges both into one transform.
    rotationSetter = gsap.quickSetter(art, 'rotation', 'deg') as (value: number) => void;

    const viewportW = window.innerWidth;
    const viewportH = window.innerHeight;
    const sleighW = art.offsetWidth || 190;
    const sleighH = art.offsetHeight || 120;
    const startY = viewportH * 0.5 - sleighH * 0.5;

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

    flightTl = gsap.timeline({ repeat: -1 });
    flightTl.set(flight, { x: -sleighW, y: startY, rotation: 0 });
    flightTl.call(() => resetFlightRotationState(flight));
    flightTl.to(flight, {
      duration: 16,
      ease: 'none',
      motionPath: { path: p1, type: 'thru', autoRotate: false },
      onUpdate: () => updateFlightRotation(flight),
    });

    flightTl.call(clearTrail);
    flightTl.set(flight, { x: -sleighW, y: viewportH * 0.38, rotation: 0 });
    flightTl.call(() => resetFlightRotationState(flight));
    flightTl.to(flight, {
      duration: 16,
      ease: 'none',
      motionPath: { path: p2, type: 'thru', autoRotate: false },
      onUpdate: () => updateFlightRotation(flight),
    });

    flightTl.call(clearTrail);
    flightTl.set(flight, { x: -sleighW, y: viewportH * 0.70, rotation: 0 });
    flightTl.call(() => resetFlightRotationState(flight));
    flightTl.to(flight, {
      duration: 16,
      ease: 'none',
      motionPath: { path: p3, type: 'thru', autoRotate: false },
      onUpdate: () => updateFlightRotation(flight),
    });

    flightTl.call(clearTrail);
    flightTl.set(flight, { x: -sleighW, y: viewportH * 0.88, rotation: 0 });
    flightTl.call(() => resetFlightRotationState(flight));
    flightTl.to(flight, {
      duration: 16,
      ease: 'none',
      motionPath: { path: p4, type: 'thru', autoRotate: false },
      onUpdate: () => updateFlightRotation(flight),
    });

    resizeTrailCanvas();
    gsap.ticker.add(updateTrailFromTick);
    trailFrame = 1;

    floatTl = gsap.timeline({ repeat: -1, yoyo: true });
    floatTl.to(art, { duration: 4, y: -3, ease: 'sine.inOut' });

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

    resizeListener = () => buildAnimation();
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

<canvas class="santa-trail-canvas" bind:this={trailCanvas} aria-hidden="true"></canvas>

<div class="santa-flight" bind:this={flightEl} aria-hidden="true">
  <div class="santa-sleigh-art" bind:this={artEl}>
    <svg
      class="santa-svg"
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 560 240"
      role="img"
      aria-hidden="true"
    >
      <defs>
        <linearGradient id="sleigh-body" x1="120" y1="126" x2="330" y2="202" gradientUnits="userSpaceOnUse">
          <stop stop-color="#E84A55"/>
          <stop offset=".55" stop-color="#B82035"/>
          <stop offset="1" stop-color="#74172A"/>
        </linearGradient>
        <linearGradient id="sleigh-panel" x1="150" y1="135" x2="300" y2="185" gradientUnits="userSpaceOnUse">
          <stop stop-color="#F45A60"/>
          <stop offset="1" stop-color="#A71930"/>
        </linearGradient>
        <linearGradient id="gold-metal" x1="0" y1="0" x2="1" y2="1">
          <stop stop-color="#FFF0A8"/>
          <stop offset=".5" stop-color="#F2C14E"/>
          <stop offset="1" stop-color="#B87920"/>
        </linearGradient>
        <linearGradient id="santa-coat" x1="195" y1="70" x2="265" y2="150" gradientUnits="userSpaceOnUse">
          <stop stop-color="#F05A60"/>
          <stop offset="1" stop-color="#A71930"/>
        </linearGradient>
        <linearGradient id="gift-red" x1="0" y1="0" x2="1" y2="1">
          <stop stop-color="#F36A69"/>
          <stop offset="1" stop-color="#B51F35"/>
        </linearGradient>
        <linearGradient id="gift-teal" x1="0" y1="0" x2="1" y2="1">
          <stop stop-color="#65C9BC"/>
          <stop offset="1" stop-color="#197F83"/>
        </linearGradient>
        <filter id="soft-shadow" x="-30%" y="-30%" width="160%" height="170%">
          <feGaussianBlur in="SourceAlpha" stdDeviation="2.5"/>
          <feOffset dy="3"/>
          <feComponentTransfer>
            <feFuncA type="linear" slope=".22"/>
          </feComponentTransfer>
          <feMerge>
            <feMergeNode/>
            <feMergeNode in="SourceGraphic"/>
          </feMerge>
        </filter>
      </defs>

      <!-- A richer magical trail, kept behind the sleigh -->
      <g fill="#F2C14E">
        <path d="M22 146l5 12 12 5-12 5-5 12-5-12-12-5 12-5z" opacity=".92"/>
        <path d="M72 180l3 8 8 3-8 3-3 8-3-8-8-3 8-3z" opacity=".78"/>
        <path d="M108 139l4 10 10 4-10 4-4 10-4-10-10-4 10-4z" opacity=".88"/>
        <path d="M145 190l3 7 7 3-7 3-3 7-3-7-7-3 7-3z" opacity=".68"/>
        <path d="M48 174l2 5 5 2-5 2-2 5-2-5-5-2 5-2z" opacity=".72"/>
        <path d="M132 160l2 5 5 2-5 2-2 5-2-5-5-2 5-2z" opacity=".75"/>
        <path d="M181 178l2 5 5 2-5 2-2 5-2-5-5-2 5-2z" opacity=".62"/>
        <circle cx="55" cy="205" r="3" opacity=".8"/>
        <circle cx="91" cy="210" r="1.7" opacity=".85"/>
        <circle cx="125" cy="213" r="2" opacity=".72"/>
        <circle cx="165" cy="155" r="2.5" opacity=".9"/>
        <circle cx="30" cy="194" r="1.8" opacity=".8"/>
        <circle cx="155" cy="174" r="1.7" opacity=".72"/>
        <circle cx="195" cy="190" r="1.4" opacity=".65"/>
      </g>
      <g fill="none" stroke="#F2C14E" stroke-linecap="round">
        <path d="M5 132Q34 122 65 122" stroke-width="2.5" opacity=".65"/>
        <path d="M30 224Q72 210 111 212" stroke-width="2.5" opacity=".58"/>
        <path d="M78 119Q108 109 140 111" stroke-width="2" opacity=".58"/>
        <path d="M19 164Q59 152 98 157" stroke-width="1.6" opacity=".48"/>
        <path d="M106 225Q145 214 183 218" stroke-width="1.5" opacity=".42"/>
      </g>

      <g filter="url(#soft-shadow)" transform="rotate(-3 310 145)">
        <!-- Reins -->
        <g fill="none" stroke-linecap="round">
          <path d="M321 142Q365 119 398 105M325 153Q410 149 466 119" stroke="#5C3929" stroke-width="5"/>
          <path d="M321 142Q365 119 398 105M325 153Q410 149 466 119" stroke="#D8A85C" stroke-width="2"/>
        </g>

        <!-- Rear reindeer -->
        <g stroke="#68482F" stroke-linecap="round" stroke-linejoin="round">
          <ellipse cx="405" cy="147" rx="39" ry="20" fill="#A8794E" stroke-width="3"/>
          <path d="M380 157l-9 37 8 2 14-34M421 158l-3 36 8 1 10-36" fill="#A8794E" stroke-width="4"/>
          <path d="M369 195l-9 3m59-2l-8 3" fill="none" stroke-width="4"/>
          <path d="M430 139Q443 119 451 96l18 5q-5 29-20 49" fill="#B98A5D" stroke-width="3"/>
          <ellipse cx="469" cy="94" rx="20" ry="14" transform="rotate(-12 469 94)" fill="#C99A6B" stroke-width="3"/>
          <ellipse cx="487" cy="100" rx="10" ry="7" fill="#E8C6A0" stroke-width="2"/>
          <circle cx="477" cy="89" r="2.8" fill="#30241D" stroke="none"/>
          <circle cx="491" cy="99" r="3.5" fill="#B3202E" stroke="none"/>
          <path d="M461 82Q449 69 450 54m1 12l-12-9m12 18l-13 2M477 80Q484 66 481 51m0 12l11-9m-11 17l13 1" fill="none" stroke="#D8C09A" stroke-width="5"/>
          <path d="M369 141q-14-12-19-3q7 13 19 10" fill="#F1E0C9" stroke-width="2"/>
        </g>

        <!-- Front reindeer -->
        <g stroke="#68482F" stroke-linecap="round" stroke-linejoin="round">
          <ellipse cx="490" cy="157" rx="30" ry="17" fill="#C18D5C" stroke-width="3"/>
          <path d="M476 166l-5 28 7 2 10-27m14-9l-1 35 7 1 7-34" fill="#C18D5C" stroke-width="4"/>
          <path d="M475 196l-8 3m42-2l-8 3" fill="none" stroke-width="4"/>
          <path d="M505 148q10-19 9-35l15 1q-1 25-13 43" fill="#C18D5C" stroke-width="3"/>
          <ellipse cx="527" cy="107" rx="17" ry="13" fill="#D5A675" stroke-width="3"/>
          <ellipse cx="540" cy="112" rx="8" ry="6" fill="#EBD1B2" stroke-width="2"/>
          <circle cx="532" cy="103" r="2.5" fill="#30241D" stroke="none"/>
          <path d="M519 95q-9-13-7-26m6 11l-9-5m9 12l-10 2M533 94q8-11 6-24m-2 12l9-7" fill="none" stroke="#D8C09A" stroke-width="5"/>
        </g>

        <!-- Sleigh runners -->
        <g fill="none" stroke-linecap="round" stroke-linejoin="round">
          <path d="M88 196Q108 220 160 218Q200 216 240 212Q290 206 330 196Q350 188 365 178" stroke="#70452E" stroke-width="12"/>
          <path d="M88 194Q108 218 160 216Q200 214 240 210Q290 204 330 194Q350 186 365 176" stroke="url(#gold-metal)" stroke-width="6"/>
          <path d="M104 204l-14 14" stroke="#70452E" stroke-width="7"/>
          <path d="M104 203l-14 14" stroke="#F2C14E" stroke-width="3"/>
        </g>

        <!-- Sleigh body -->
        <path d="M108 136Q166 116 238 124Q298 128 338 150L355 179Q321 196 249 196H149Q117 188 104 168Z"
          fill="url(#sleigh-body)" stroke="#791C2B" stroke-width="4" stroke-linejoin="round"/>
        <path d="M112 141Q170 124 237 131Q300 135 344 157L338 169Q273 185 190 181Q132 178 108 163Z"
          fill="url(#sleigh-panel)" opacity=".72"/>
        <path d="M109 140Q160 122 234 130Q306 134 344 156" fill="none" stroke="#FFE28A" stroke-width="5" stroke-linecap="round"/>
        <path d="M126 171Q215 185 338 168" fill="none" stroke="#F2C14E" stroke-width="3" opacity=".9"/>
        <path d="M146 140l16 46m140-44l-7 50" fill="none" stroke="#F2C14E" stroke-width="3" opacity=".55"/>
        <circle cx="170" cy="158" r="5" fill="#FFF6E8"/>
        <circle cx="306" cy="161" r="5" fill="#FFF6E8"/>

        <!-- Gift boxes in the sleigh: layered, distinct shapes and ribbons -->
        <g stroke-linejoin="round">
          <!-- Large golden present at the back -->
          <g>
            <path d="M270 91l36-5 12 13-4 39-39 4-11-12z" fill="#C98D28" stroke="#8E5B1D" stroke-width="2.5"/>
            <path d="M270 91l36-5 12 13-39 5z" fill="#F7D16A" stroke="#8E5B1D" stroke-width="2"/>
            <path d="M290 89l3 51" stroke="#FFF0B0" stroke-width="7"/>
            <path d="M290 89l3 51" stroke="#A96D22" stroke-width="1.2"/>
            <path d="M289 88q-18-15-22-3q-2 10 22 9q18-17 25-7q4 9-25 8" fill="#F7E5A0" stroke="#A96D22" stroke-width="2"/>
          </g>

          <!-- Red present in front -->
          <g>
            <path d="M232 111l39-3 8 10-2 34-42 2-8-10z" fill="url(#gift-red)" stroke="#821A2C" stroke-width="2.5"/>
            <path d="M232 111l39-3 8 10-43 4z" fill="#FF8A7B" stroke="#821A2C" stroke-width="2"/>
            <path d="M253 109l1 44" stroke="#FFE5A0" stroke-width="7"/>
            <path d="M253 109l1 44" stroke="#B3202E" stroke-width="1.2"/>
            <path d="M253 109q-17-16-23-6q-4 9 23 11q18-17 25-7q4 9-25 9" fill="#FFE5A0" stroke="#9D2634" stroke-width="2"/>
          </g>

          <!-- Teal present, front-left -->
          <g>
            <path d="M184 128l39-2 7 9-2 34-40 1-8-10z" fill="url(#gift-teal)" stroke="#145E68" stroke-width="2.5"/>
            <path d="M184 128l39-2 7 9-42 4z" fill="#8CE0CE" stroke="#145E68" stroke-width="2"/>
            <path d="M204 127l1 42" stroke="#FFE7A2" stroke-width="7"/>
            <path d="M204 127q-16-14-22-5q-4 9 22 10q17-16 24-6q4 9-24 9" fill="#FFE7A2" stroke="#145E68" stroke-width="2"/>
          </g>
        </g>

        <!-- Santa -->
        <g>
          <path d="M180 108Q186 79 216 76Q252 72 270 105L278 147H175Z"
            fill="url(#santa-coat)" stroke="#791C2B" stroke-width="3"/>
          <path d="M186 114Q226 130 270 114" fill="none" stroke="#FFF6E8" stroke-width="9" stroke-linecap="round"/>
          <path d="M176 142H278" stroke="#F2C14E" stroke-width="5"/>
          <rect x="221" y="134" width="19" height="15" rx="4" fill="#F2C14E"/>
          <rect x="227" y="136" width="6" height="11" rx="1" fill="#8E1728"/>
          <circle cx="227" cy="73" r="26" fill="#F2C6A0" stroke="#9D6348" stroke-width="2"/>
          <path d="M203 77Q204 109 227 112Q252 108 252 76Q245 93 227 94Q210 93 203 77Z" fill="#FFF6E8"/>
          <path d="M211 76Q216 70 222 76M233 76Q239 70 244 76" fill="none" stroke="#70452E" stroke-width="3" stroke-linecap="round"/>
          <circle cx="220" cy="79" r="2.2" fill="#30241D"/>
          <circle cx="237" cy="79" r="2.2" fill="#30241D"/>
          <path d="M224 88q5 5 10 0" fill="none" stroke="#B36B55" stroke-width="2" stroke-linecap="round"/>
          <path d="M203 62Q204 22 241 27Q260 31 262 56Q241 47 227 57Z"
            fill="#B3202E" stroke="#791C2B" stroke-width="3" stroke-linejoin="round"/>
          <path d="M202 60Q226 50 259 59" fill="none" stroke="#FFF6E8" stroke-width="11" stroke-linecap="round"/>
          <circle cx="263" cy="27" r="10" fill="#FFF6E8"/>
        </g>

        <!-- Decorative little bells -->
        <g fill="url(#gold-metal)" stroke="#A66D22" stroke-width="1.5">
          <circle cx="119" cy="185" r="5"/>
          <circle cx="343" cy="176" r="5"/>
        </g>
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
    transform-origin: 50% 50%;
    --santa-width: 190px;
    width: var(--santa-width);
    height: auto;
    opacity: 0.88;
    display: block;
  }

  .santa-svg {
    width: 100%;
    height: auto;
    display: block;
    overflow: visible;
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
      opacity: 0.82;
    }
  }

  @media (min-width: 640px) {
    .santa-sleigh-art {
      --santa-width: 190px;
    }
  }

  @media (prefers-reduced-motion: reduce) {
    .santa-flight,
    .santa-trail-canvas {
      transition: none;
    }
  }
</style>
