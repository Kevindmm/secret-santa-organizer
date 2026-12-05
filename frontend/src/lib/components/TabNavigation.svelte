<!-- frontend/src/lib/components/TabNavigation.svelte -->
<script>
  import { createEventDispatcher } from 'svelte';
  import { Gift, Link2 } from 'lucide-svelte';
  import { translator } from '$lib/i18n/index.svelte.js';

  // Export current active tab
  export let activeTab = 'join';

  const dispatch = createEventDispatcher();

  const tabs = [
    { id: 'join', labelKey: 'tabs.join', icon: Link2 },
    { id: 'create', labelKey: 'tabs.create', icon: Gift }
  ];

  /** @param {string} tabId */
  function selectTab(tabId) {
    activeTab = tabId;
    dispatch('tabchange', { tab: tabId });
  }

  /** @param {KeyboardEvent} event */
  function handleKeydown(event) {
    const keys = ['ArrowRight', 'ArrowLeft', 'Home', 'End'];
    if (!keys.includes(event.key)) return;

    const list = /** @type {HTMLElement} */ (event.currentTarget);
    const buttons = Array.from(list.querySelectorAll('[role="tab"]'));
    const current = buttons.indexOf(/** @type {HTMLElement} */ (document.activeElement));
    if (current === -1) return;

    let next = current;
    if (event.key === 'ArrowRight') next = (current + 1) % buttons.length;
    if (event.key === 'ArrowLeft') next = (current - 1 + buttons.length) % buttons.length;
    if (event.key === 'Home') next = 0;
    if (event.key === 'End') next = buttons.length - 1;

    event.preventDefault();
    const button = /** @type {HTMLElement} */ (buttons[next]);
    selectTab(button.dataset.tab ?? 'join');
    button.focus();
  }
</script>

<div
  class="tab-navigation"
  role="tablist"
  aria-label={$translator('tabs.aria')}
  aria-orientation="horizontal"
  tabindex="-1"
  on:keydown={handleKeydown}
>
  {#each tabs as tab (tab.id)}
    <button
      type="button"
      role="tab"
      id={`tab-${tab.id}`}
      data-tab={tab.id}
      class:active={activeTab === tab.id}
      aria-selected={activeTab === tab.id}
      aria-controls="tab-content"
      tabindex={activeTab === tab.id ? 0 : -1}
      on:click={() => selectTab(tab.id)}
    >
      <svelte:component this={tab.icon} size={18} strokeWidth={1.9} aria-hidden="true" />
      <span class="label">{$translator(tab.labelKey)}</span>
    </button>
  {/each}
</div>

<style>
  .tab-navigation {
    position: relative;
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 0.5rem;
    padding: 0;
    margin-bottom: 1rem;
    background: transparent;
    border: 0;
    box-shadow: none;
  }

  /* Cordel del que cuelgan las etiquetas. */
  .tab-navigation::before {
    position: absolute;
    top: 6px;
    right: 6%;
    left: 6%;
    height: 1px;
    background: linear-gradient(90deg, transparent, var(--line-strong), transparent);
    content: '';
    pointer-events: none;
  }

  button {
    position: relative;
    isolation: isolate;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 0.5rem;
    min-height: 52px;
    padding: 0.85rem 0.9rem 0.7rem;
    color: var(--cream-200);
    background: transparent;
    border: 0;
    border-radius: var(--r-sm);
    font-size: 0.9rem;
    font-weight: 600;
    line-height: 1.2;
    transition:
      color var(--dur) ease,
      transform var(--dur) var(--ease-spring);
  }

  /* La forma de etiqueta vive en el pseudo-elemento; el botón conserva su outline. */
  button::before {
    position: absolute;
    inset: 7px 0 0;
    z-index: -1;
    background: rgba(20, 38, 58, 0.78);
    border: 1px solid var(--line);
    border-radius: 5px 5px 10px 10px;
    clip-path: polygon(0 0, 18% 0, 24% 9%, 76% 9%, 82% 0, 100% 0, 100% 100%, 0 100%);
    content: '';
  }

  button::after {
    position: absolute;
    top: 12px;
    left: 50%;
    width: 6px;
    height: 6px;
    background: var(--night-900);
    border-radius: 50%;
    box-shadow: 0 0 0 1px var(--line-strong);
    content: '';
    transform: translateX(-50%);
  }

  button :global(svg),
  .label {
    position: relative;
    z-index: 1;
  }

  button :global(svg) {
    color: var(--gold-300);
  }

  button.active {
    color: var(--ink-900);
    transform: translateY(-2px) rotate(-1deg);
  }

  button.active::before {
    background: linear-gradient(180deg, var(--cream-100), var(--cream-200));
    border-color: rgba(16, 24, 32, 0.22);
    box-shadow: var(--shadow-paper);
  }

  button.active::after {
    background: var(--night-800);
    box-shadow: 0 0 0 1px rgba(16, 24, 32, 0.35);
  }

  button.active :global(svg) {
    color: var(--cranberry-600);
  }

  button:active {
    transform: translateY(0) scale(0.99);
  }

  .label {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  @media (hover: hover) {
    button:hover:not(.active) {
      color: var(--cream-100);
      background: transparent;
      transform: translateY(-1px);
    }
  }

  @media (max-width: 380px) {
    button {
      gap: 0.35rem;
      padding-inline: 0.45rem;
      font-size: 0.82rem;
    }
  }
</style>
