<script lang="ts">
  import { untrack } from 'svelte';
  import { API_URL } from '$lib/config';
  import { t } from '$lib/i18n/index.svelte.js';

  type Status = 'up' | 'down';

  const TIMEOUT_MS = 15000;
  const DOWN_RETRY_MS = 4000;
  const SLOW_AFTER_MS = 15000;
  const HIDE_AFTER_MS = 4000;

  // 'down' = no HTTP response (service asleep or starting).
  // 'up' = the process answers. The liveness probe never touches the database,
  // so the page does not spend a database round trip before it can render.
  let status = $state<Status>('down');
  let visible = $state(true);
  let slow = $state(false);

  let retryTimer = $state.raw<ReturnType<typeof setTimeout> | undefined>(undefined);
  let hideTimer = $state.raw<ReturnType<typeof setTimeout> | undefined>(undefined);
  let slowTimer = $state.raw<ReturnType<typeof setTimeout> | undefined>(undefined);
  let controller = $state.raw<AbortController | undefined>(undefined);

  async function check(): Promise<void> {
    controller?.abort();
    const requestController = new AbortController();
    controller = requestController;
    const requestTimeout = setTimeout(() => requestController.abort(), TIMEOUT_MS);

    let nextStatus: Status = 'down';

    try {
      // Liveness only reports the process state: no database, no extra latency.
      // The keep-alive cron already checks the full health endpoint.
      // `no-store` avoids a cached response hiding that the backend is asleep.
      const response = await fetch(`${API_URL}/actuator/health/liveness`, {
        signal: requestController.signal,
        cache: 'no-store',
        headers: { accept: 'application/json' }
      });

      const body = await response.text();

      let payload: { status?: string } | null = null;
      try {
        payload = JSON.parse(body) as { status?: string };
      } catch {
        // Render returns an HTML page while the service is not alive.
      }

      if (payload?.status === 'UP') {
        nextStatus = 'up';
      }
    } catch {
      nextStatus = 'down';
    } finally {
      clearTimeout(requestTimeout);
    }

    status = nextStatus;

    if (status === 'up') {
      clearTimeout(slowTimer);
      slow = false;
      hideTimer = setTimeout(() => {
        visible = false;
      }, HIDE_AFTER_MS);
      return;
    }

    retryTimer = setTimeout(check, DOWN_RETRY_MS);
  }

  $effect(() => {
    // The probe belongs to the browser; effects never run on the server.
    untrack(() => {
      check();
      slowTimer = setTimeout(() => {
        slow = true;
      }, SLOW_AFTER_MS);
    });

    return () => {
      untrack(() => {
        controller?.abort();
        clearTimeout(retryTimer);
        clearTimeout(hideTimer);
        clearTimeout(slowTimer);
      });
    };
  });
</script>

<!--
  The live region is always in the DOM so assistive technology hears the text
  change. `visible` only fades the lantern after a healthy start; it never
  removes the node.
-->
<div
  class="status"
  class:is-up={status === 'up'}
  class:is-slow={status !== 'up' && slow}
  class:is-down={status !== 'up' && !slow}
  class:is-hidden={!visible}
  role="status"
  aria-live="polite"
  aria-atomic="true"
>
  <span class="lantern" aria-hidden="true">
    <svg viewBox="0 0 24 24" focusable="false">
      <path class="lantern-frame" d="M8 4a4 3 0 0 1 8 0" />
      <path class="lantern-frame" d="M7 5h10l-1 2H8L7 5Z" />
      <rect class="lantern-frame" x="7" y="7" width="10" height="11" rx="2" />
      <rect class="lantern-glass" x="9" y="9" width="6" height="7" rx="1" />
      <path class="lantern-frame" d="M8 18h8l1 2H7l1-2Z" />
      <path
        class="lantern-flame"
        d="M12 10.5c1.2 1.1 1.4 2.1.8 3-.5.8-1.5.8-2 0-.6-.9-.4-1.9 1.2-3Z"
      />
      <path class="lantern-slash" d="M5 4l14 17" />
    </svg>
  </span>
  <span class="text">
    {#if status === 'up'}
      {t('status.up')}
    {:else if slow}
      {t('status.slow')}
    {:else}
      {t('status.down')}
    {/if}
  </span>
</div>

<style>
  .status {
    position: relative;
    display: inline-flex;
    flex: none;
    align-items: center;
    gap: 0.35rem;
    min-width: 44px;
    min-height: 44px;
    padding: 0 0.2rem;
    color: var(--muted);
    border: 1px solid transparent;
    border-radius: var(--r-pill);
    font-size: 0.72rem;
    font-weight: 600;
    line-height: 1.2;
    transition: opacity var(--dur) ease;
  }

  .status.is-up {
    color: var(--pine-500);
  }

  .status.is-slow {
    color: var(--gold-300);
    background: rgba(242, 193, 78, 0.1);
    border-color: rgba(242, 193, 78, 0.24);
  }

  .status.is-down {
    color: #a9b6c2;
    background: rgba(185, 198, 210, 0.06);
    border-color: rgba(185, 198, 210, 0.18);
  }

  .status.is-hidden {
    visibility: hidden;
    opacity: 0;
    pointer-events: none;
  }

  .lantern {
    display: block;
    flex: none;
    width: 24px;
    height: 26px;
  }

  .lantern svg {
    display: block;
    width: 100%;
    height: 100%;
    overflow: visible;
  }

  .lantern-frame {
    fill: none;
    stroke: currentColor;
    stroke-width: 1.5;
    stroke-linecap: round;
    stroke-linejoin: round;
  }

  .lantern-glass {
    fill: rgba(242, 193, 78, 0.12);
    stroke: currentColor;
    stroke-width: 1.3;
  }

  .lantern-flame {
    fill: var(--gold-300);
    opacity: 0.95;
    transform-origin: 12px 13px;
    animation: flicker 2.8s ease-in-out infinite;
  }

  .is-up .lantern-flame {
    fill: var(--pine-500);
    animation: none;
  }

  .is-slow .lantern-flame {
    animation-duration: 1.4s;
  }

  .is-down .lantern-flame {
    opacity: 0;
  }

  .lantern-slash {
    fill: none;
    stroke: currentColor;
    stroke-width: 1.4;
    stroke-linecap: round;
    opacity: 0;
  }

  .is-down .lantern-slash {
    opacity: 0.9;
  }

  /* On mobile the text is visually hidden until the status needs attention. */
  .text {
    position: absolute;
    width: 1px;
    height: 1px;
    padding: 0;
    margin: -1px;
    overflow: hidden;
    clip: rect(0, 0, 0, 0);
    white-space: nowrap;
    border: 0;
  }

  @media (max-width: 719px) {
    .status.is-down .text,
    .status.is-slow .text {
      position: absolute;
      top: calc(100% + 6px);
      right: 0;
      width: auto;
      height: auto;
      padding: 0.35rem 0.55rem;
      margin: 0;
      overflow: visible;
      clip: auto;
      white-space: nowrap;
      color: var(--cream-100);
      background: var(--night-800);
      border: 1px solid var(--line);
      border-radius: var(--r-sm);
      box-shadow: var(--shadow-sm);
      z-index: 1;
    }
  }

  @media (min-width: 720px) {
    .text {
      position: static;
      width: auto;
      height: auto;
      margin: 0;
      overflow: visible;
      clip: auto;
      white-space: normal;
    }
  }

  @keyframes flicker {
    0%,
    100% {
      opacity: 0.95;
    }
    50% {
      opacity: 0.55;
    }
  }

  @media (prefers-reduced-motion: reduce) {
    .lantern-flame {
      animation: none;
      opacity: 0.95;
    }
  }
</style>
