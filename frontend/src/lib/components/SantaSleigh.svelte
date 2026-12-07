<!-- frontend/src/lib/components/SantaSleigh.svelte

     Santa's sleigh. No GSAP and no canvas: the flight is ONE Web Animations API
     animation (transform only, so it runs on the compositor) and the star trail
     is a small pool of elements animated the same way. Nothing runs per frame
     on the main thread, so scrolling, typing or hydration cannot make it stutter.

     Props
       paused         the visitor pressed "pause animations": Santa freezes in view
       reducedMotion  prefers-reduced-motion: Santa parks in view, no trail

     It also hides and pauses itself while <html> has the "modal-open" class.
     Layer: set --santa-layer (default 60) to a small number to fly behind content. -->
<script lang="ts">
  import { onMount, untrack } from 'svelte';

  interface Props {
    paused?: boolean;
    reducedMotion?: boolean;
  }

  let { paused = false, reducedMotion = false }: Props = $props();

  // <pure> ---------------------------------------------------------------
  // Everything in this block is plain math, with no DOM and no Svelte state.
  type Mode = 'run' | 'pause' | 'hidden' | 'reduced';
  interface Sample { t: number; x: number; y: number; a: number; hold: boolean }
  interface Route { start: number; end: number; next: number }
  interface Flight { samples: Sample[]; routes: Route[]; total: number }
  interface Size { w: number; h: number; sw: number; sh: number }

  // Artwork viewBox, and the point of the sleigh where the trail is born.
  const ART_W = 560;
  const ART_H = 240;
  const TAIL_X = 65 / ART_W;
  const TAIL_Y = 180 / ART_H;

  const SAMPLES_PER_ROUTE = 36;
  const GAP_MS = 2500; // rest off-screen between two crossings
  const SPEED = 0.11; // px per ms, so phones cross faster than desktops
  const MAX_TILT = 9; // degrees
  const TOP_SAFE = 76; // keeps the sleigh below the sticky header
  const BOTTOM_SAFE = 24;
  // One crossing per lane (0 = top of the free band, 1 = bottom) and a gentle wave.
  const LANES = [0.06, 0.4, 0.7, 0.96];
  const WAVES = [
    [0, -1, 0.5, -0.6, 0.2],
    [0.3, -0.7, 0.8, -0.4, 0.6],
    [-0.2, 0.9, -0.5, 0.7, -0.3],
    [0.5, -0.4, 0.6, -0.9, 0.1]
  ];

  const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v));
  const lerp = (a: number, b: number, k: number) => a + (b - a) * k;

  function catmull(p0: number, p1: number, p2: number, p3: number, t: number): number {
    const t2 = t * t;
    const t3 = t2 * t;
    return (
      0.5 *
      (2 * p1 +
        (p2 - p0) * t +
        (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 +
        (3 * p1 - p0 - 3 * p2 + p3) * t3)
    );
  }

  /** Smooth curve through the control points, sampled at n evenly spaced parameters. */
  function spline(pts: [number, number][], n: number): [number, number][] {
    const out: [number, number][] = [];
    const segs = pts.length - 1;
    for (let i = 0; i < n; i++) {
      const u = (i / (n - 1)) * segs;
      const s = Math.min(Math.floor(u), segs - 1);
      const t = u - s;
      const p0 = pts[Math.max(s - 1, 0)];
      const p1 = pts[s];
      const p2 = pts[s + 1];
      const p3 = pts[Math.min(s + 2, pts.length - 1)];
      out.push([
        catmull(p0[0], p1[0], p2[0], p3[0], t),
        catmull(p0[1], p1[1], p2[1], p3[1], t)
      ]);
    }
    return out;
  }

  /** Nose-up / nose-down angle per sample: restrained and smoothed. */
  function tilts(pos: [number, number][]): number[] {
    let out = pos.map((_, i) => {
      const a = pos[Math.max(0, i - 1)];
      const b = pos[Math.min(pos.length - 1, i + 1)];
      const deg = (Math.atan2(b[1] - a[1], b[0] - a[0]) * 180) / Math.PI;
      return clamp(deg * 0.8, -MAX_TILT, MAX_TILT);
    });
    for (let pass = 0; pass < 2; pass++) {
      out = out.map((v, i) => 0.25 * out[Math.max(0, i - 1)] + 0.5 * v + 0.25 * out[Math.min(out.length - 1, i + 1)]);
    }
    return out;
  }

  function buildFlight(s: Size): Flight {
    const travel = s.w + 2 * s.sw;
    const dur = clamp(travel / SPEED, 9000, 18000);
    const amp = Math.max(10, Math.min(s.h * 0.07, s.w * 0.1));
    const minY = TOP_SAFE + amp;
    const maxY = Math.max(minY, s.h - s.sh - BOTTOM_SAFE - amp);
    const lo = TOP_SAFE - 4;
    const hi = Math.max(lo, s.h - s.sh - BOTTOM_SAFE + 4);

    const samples: Sample[] = [];
    const routes: Route[] = [];
    let t = 0;

    LANES.forEach((lane, r) => {
      const baseY = lerp(minY, maxY, lane);
      const waves = WAVES[r];
      const pts = waves.map((w, j): [number, number] => [
        -s.sw + (j * travel) / (waves.length - 1),
        baseY + w * amp
      ]);
      const pos = spline(pts, SAMPLES_PER_ROUTE).map(([x, y]): [number, number] => [x, clamp(y, lo, hi)]);
      const ang = tilts(pos);
      const start = t;

      pos.forEach(([x, y], i) => {
        samples.push({ t: start + (dur * i) / (SAMPLES_PER_ROUTE - 1), x, y, a: ang[i], hold: false });
      });
      t = start + dur;
      // The last sample holds its position (off-screen, right) until the next route
      // starts off-screen on the left, so the sleigh never flies backwards.
      samples[samples.length - 1].hold = true;
      t += GAP_MS;
      routes.push({ start, end: start + dur, next: t });
    });

    // Closing sample equals the first one, so the loop seam is invisible.
    const first = samples[0];
    samples.push({ t, x: first.x, y: first.y, a: first.a, hold: false });
    return { samples, routes, total: t };
  }

  function toKeyframes(f: Flight): Keyframe[] {
    return f.samples.map((s) => ({
      transform: `translate3d(${s.x.toFixed(1)}px, ${s.y.toFixed(1)}px, 0) rotate(${s.a.toFixed(2)}deg)`,
      offset: s.t / f.total,
      easing: s.hold ? 'steps(1, end)' : 'linear'
    }));
  }

  /** Where the sleigh is at time t (ms inside one loop), without touching the DOM. */
  function posAt(f: Flight, t: number): { x: number; y: number; a: number } {
    const s = f.samples;
    let lo = 0;
    let hi = s.length - 1;
    while (lo < hi) {
      const mid = (lo + hi + 1) >> 1;
      if (s[mid].t <= t) lo = mid;
      else hi = mid - 1;
    }
    const a = s[lo];
    const b = s[Math.min(lo + 1, s.length - 1)];
    if (a.hold || b === a) return { x: a.x, y: a.y, a: a.a };
    const k = (t - a.t) / (b.t - a.t);
    return { x: lerp(a.x, b.x, k), y: lerp(a.y, b.y, k), a: lerp(a.a, b.a, k) };
  }

  /** Where Santa waits when motion is reduced: on screen, upper right. */
  function stillTime(f: Flight): number {
    const r = f.routes[0];
    return r.start + (r.end - r.start) * 0.6;
  }

  const modeOf = (reduced: boolean, userPaused: boolean, modal: boolean): Mode =>
    reduced ? 'reduced' : modal ? 'hidden' : userPaused ? 'pause' : 'run';
  // </pure> --------------------------------------------------------------

  const POOL = 28;
  const SPAWN_MS = 85;
  const COLORS = ['#FFF4D7', '#F2C14E', '#F2C14E', '#D4A017', '#D63B46'];
  const STAR_SHAPE =
    'polygon(50% 0%, 62% 38%, 100% 50%, 62% 62%, 50% 100%, 38% 62%, 0% 50%, 38% 38%)';

  let modalOpen = $state(false);

  let flightEl: HTMLElement | null = null;
  let trailEl: HTMLElement | null = null;
  let pool: HTMLElement[] = [];
  let poolAnims: (Animation | null)[] = [];
  let poolNext = 0;

  let anim: Animation | null = null;
  let flight: Flight | null = null;
  let size: Size = { w: 0, h: 0, sw: 0, sh: 0 };
  let mode: Mode | null = null;
  let spawnTimer: ReturnType<typeof setInterval> | null = null;
  let resizeTimer: ReturnType<typeof setTimeout> | undefined;

  const loopTime = () => (flight ? Number(anim?.currentTime ?? 0) % flight.total : 0);

  // ---- trail ----------------------------------------------------------
  function clearTrail() {
    for (const a of poolAnims) a?.cancel();
    poolAnims = poolAnims.map(() => null);
    poolNext = 0;
  }

  // Only running particles are paused/resumed: play() on a finished animation
  // would restart it and bring dead stars back to life.
  function pauseTrail() {
    for (const a of poolAnims) if (a?.playState === 'running') a.pause();
  }

  function resumeTrail() {
    for (const a of poolAnims) if (a?.playState === 'paused') a.play();
  }

  function spawn() {
    if (!anim || !flight || document.hidden) return;

    const p = posAt(flight, loopTime());
    // Tail point, rotated with the sleigh around the centre of the artwork.
    const rad = (p.a * Math.PI) / 180;
    const vx = size.sw * (TAIL_X - 0.5);
    const vy = size.sh * (TAIL_Y - 0.5);
    const tx = p.x + size.sw / 2 + vx * Math.cos(rad) - vy * Math.sin(rad);
    const ty = p.y + size.sh / 2 + vx * Math.sin(rad) + vy * Math.cos(rad);
    if (tx < -20 || tx > size.w + 20) return;

    const i = poolNext;
    const el = pool[i];
    if (!el) return;
    poolNext = (i + 1) % pool.length;
    poolAnims[i]?.cancel();

    const u = size.sw / 190; // scale with the sleigh so phones get smaller stars
    const star = Math.random() < 0.72;
    const px = (star ? 9 + Math.random() * 9 : 4 + Math.random() * 5) * u;
    const s0 = px / 12;
    const x0 = tx + (Math.random() - 0.5) * 10 * u;
    const y0 = ty + (Math.random() - 0.5) * 16 * u;
    const dx = -(8 + Math.random() * 26) * u; // drifts back, as if dragged by the air
    const dy = (6 + Math.random() * 22) * u; // and sinks a little
    const rot = (Math.random() - 0.5) * 160;

    el.style.background = COLORS[Math.floor(Math.random() * COLORS.length)];
    el.style.clipPath = star ? STAR_SHAPE : 'none';
    el.style.borderRadius = star ? '0' : '50%';

    poolAnims[i] = el.animate(
      [
        { transform: `translate3d(${x0}px, ${y0}px, 0) rotate(0deg) scale(${s0})`, opacity: 0.95 },
        { opacity: 0.75, offset: 0.5 },
        {
          transform: `translate3d(${x0 + dx}px, ${y0 + dy}px, 0) rotate(${rot}deg) scale(${s0 * 0.25})`,
          opacity: 0
        }
      ],
      { duration: 1500 + Math.random() * 800, easing: 'ease-out', fill: 'forwards' }
    );
  }

  function startSpawning() {
    if (spawnTimer === null) spawnTimer = setInterval(spawn, SPAWN_MS);
  }

  function stopSpawning() {
    if (spawnTimer !== null) {
      clearInterval(spawnTimer);
      spawnTimer = null;
    }
  }

  // ---- flight ---------------------------------------------------------
  /** Paused by the visitor while off-screen: jump to mid-crossing so Santa stays visible. */
  function keepInView() {
    if (!anim || !flight) return;
    const t = loopTime();
    const p = posAt(flight, t);
    if (p.x >= 0 && p.x + size.sw <= size.w) return;
    const r = flight.routes.find((route) => t >= route.start && t < route.next) ?? flight.routes[0];
    anim.currentTime = (r.start + r.end) / 2;
  }

  function apply(next: Mode) {
    if (!anim || !flight || next === mode) return;
    mode = next;

    if (next === 'run') {
      anim.play();
      resumeTrail();
      startSpawning();
      return;
    }

    anim.pause();
    stopSpawning();
    if (next === 'reduced') {
      clearTrail();
      anim.currentTime = stillTime(flight);
    } else {
      pauseTrail();
      if (next === 'pause') keepInView();
    }
  }

  function build(fraction: number | null) {
    if (!flightEl || typeof flightEl.animate !== 'function') return;

    anim?.cancel();
    anim = null;
    stopSpawning();
    clearTrail();

    const sw = flightEl.offsetWidth || 190;
    const sh = flightEl.offsetHeight || (sw * ART_H) / ART_W;
    size = { w: window.innerWidth, h: window.innerHeight, sw, sh };
    flight = buildFlight(size);

    anim = flightEl.animate(toKeyframes(flight), {
      duration: flight.total,
      iterations: Infinity,
      easing: 'linear',
      fill: 'both'
    });
    if (fraction !== null) anim.currentTime = fraction * flight.total;

    mode = null;
    apply(modeOf(reducedMotion, paused, modalOpen));
  }

  function onResize() {
    clearTimeout(resizeTimer);
    resizeTimer = setTimeout(() => {
      // Height-only changes (the mobile URL bar collapsing while scrolling) are ignored:
      // rebuilding would send Santa back to the start every time the page scrolls.
      if (Math.abs(window.innerWidth - size.w) < 24) return;
      build(flight ? loopTime() / flight.total : null);
    }, 250);
  }

  onMount(() => {
    pool = Array.from(trailEl?.children ?? []) as HTMLElement[];
    poolAnims = pool.map(() => null);

    const root = document.documentElement;
    modalOpen = root.classList.contains('modal-open');
    const observer = new MutationObserver(() => {
      modalOpen = root.classList.contains('modal-open');
    });
    observer.observe(root, { attributes: true, attributeFilter: ['class'] });
    window.addEventListener('resize', onResize);

    build(null);

    return () => {
      observer.disconnect();
      window.removeEventListener('resize', onResize);
      clearTimeout(resizeTimer);
      stopSpawning();
      anim?.cancel();
      anim = null;
      clearTrail();
    };
  });

  // Reacts ONLY to these three signals. Everything inside apply() runs untracked,
  // so toggling pause never rebuilds the flight or restarts Santa from the left.
  $effect(() => {
    const next = modeOf(reducedMotion, paused, modalOpen);
    untrack(() => apply(next));
  });
</script>

<div
  class="santa-root"
  class:is-hidden={modalOpen}
  class:is-paused={paused}
  class:is-reduced={reducedMotion}
  aria-hidden="true"
>
  <div class="santa-trail" bind:this={trailEl}>
    {#each { length: POOL }, i}
      <span class="p"></span>
    {/each}
  </div>

  <div class="santa-flight" bind:this={flightEl}>
    <div class="santa-art">
      <svg
        class="santa-svg"
        xmlns="http://www.w3.org/2000/svg"
        viewBox="0 0 560 240"
        focusable="false"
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
        </defs>

        <!-- Baked-in sparkle behind the sleigh; the live trail is the pool of stars outside the SVG. -->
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

        <g transform="rotate(-3 310 145)">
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

          <!-- Gift boxes in the sleigh -->
          <g stroke-linejoin="round">
            <g>
              <path d="M270 91l36-5 12 13-4 39-39 4-11-12z" fill="#C98D28" stroke="#8E5B1D" stroke-width="2.5"/>
              <path d="M270 91l36-5 12 13-39 5z" fill="#F7D16A" stroke="#8E5B1D" stroke-width="2"/>
              <path d="M290 89l3 51" stroke="#FFF0B0" stroke-width="7"/>
              <path d="M290 89l3 51" stroke="#A96D22" stroke-width="1.2"/>
              <path d="M289 88q-18-15-22-3q-2 10 22 9q18-17 25-7q4 9-25 8" fill="#F7E5A0" stroke="#A96D22" stroke-width="2"/>
            </g>
            <g>
              <path d="M232 111l39-3 8 10-2 34-42 2-8-10z" fill="url(#gift-red)" stroke="#821A2C" stroke-width="2.5"/>
              <path d="M232 111l39-3 8 10-43 4z" fill="#FF8A7B" stroke="#821A2C" stroke-width="2"/>
              <path d="M253 109l1 44" stroke="#FFE5A0" stroke-width="7"/>
              <path d="M253 109l1 44" stroke="#B3202E" stroke-width="1.2"/>
              <path d="M253 109q-17-16-23-6q-4 9 23 11q18-17 25-7q4 9-25 9" fill="#FFE5A0" stroke="#9D2634" stroke-width="2"/>
            </g>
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

          <!-- Little bells -->
          <g fill="url(#gold-metal)" stroke="#A66D22" stroke-width="1.5">
            <circle cx="119" cy="185" r="5"/>
            <circle cx="343" cy="176" r="5"/>
          </g>
        </g>
      </svg>
    </div>
  </div>
</div>

<style>
  .santa-root {
    position: fixed;
    inset: 0;
    z-index: var(--santa-layer, 60);
    overflow: hidden;
    pointer-events: none;
  }

  .santa-root.is-hidden {
    visibility: hidden;
  }

  /* Trail: a pool of small elements, positioned and animated only with transform and opacity. */
  .santa-trail {
    position: absolute;
    inset: 0;
  }

  .santa-trail .p {
    position: absolute;
    top: 0;
    left: 0;
    width: 12px;
    height: 12px;
    margin: -6px 0 0 -6px;
    background: #f2c14e;
    opacity: 0;
    will-change: transform, opacity;
  }

  /* The only element the flight animation moves. Parked off-screen until it starts. */
  .santa-flight {
    position: absolute;
    top: 0;
    left: 0;
    width: var(--santa-width, clamp(96px, 26vw, 190px));
    transform: translate3d(-100vw, 0, 0);
    will-change: transform;
  }

  /* Gentle bob on its own compositor layer: it never repaints the artwork. */
  .santa-art {
    width: 100%;
    opacity: 0.9;
    will-change: transform;
    animation: santa-bob 3.8s ease-in-out infinite alternate;
  }

  .santa-svg {
    display: block;
    width: 100%;
    height: auto;
    overflow: visible;
  }

  .santa-root.is-paused .santa-art {
    animation-play-state: paused;
  }

  .santa-root.is-reduced .santa-art {
    animation: none;
  }

  @keyframes santa-bob {
    from {
      transform: translate3d(0, 0, 0);
    }
    to {
      transform: translate3d(0, -4px, 0);
    }
  }
</style>
