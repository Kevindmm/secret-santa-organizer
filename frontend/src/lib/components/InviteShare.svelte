<!-- frontend/src/lib/components/InviteShare.svelte -->
<script>
  import { onDestroy } from 'svelte';
  import { Check, Copy, MessageCircle, Share2 } from 'lucide-svelte';
  import { translator } from '$lib/i18n/index.svelte.js';
  import {
    buildInviteUrl,
    buildWhatsAppUrl,
    copyText,
    normalizeGameCode
  } from '$lib/invite.js';

  /** @type {string} */
  export let code = '';
  /** Optional exchange name used in the WhatsApp message. */
  /** @type {string} */
  export let gameName = '';

  let copied = false;
  /** @type {ReturnType<typeof setTimeout> | undefined} */
  let copyTimer;

  $: normalizedCode = normalizeGameCode(code);

  function shareOnWhatsApp() {
    if (!normalizedCode) return;

    const url = buildInviteUrl(normalizedCode);
    const text = gameName.trim()
      ? $translator('share.whatsappMessageNamed', {
          name: gameName.trim(),
          code: normalizedCode,
          url
        })
      : $translator('share.whatsappMessage', {
          code: normalizedCode,
          url
        });

    window.open(buildWhatsAppUrl(text), '_blank', 'noopener,noreferrer');
  }

  async function copyInviteLink() {
    if (!normalizedCode) return;

    const didCopy = await copyText(buildInviteUrl(normalizedCode));
    if (!didCopy) return;

    copied = true;
    clearTimeout(copyTimer);
    copyTimer = setTimeout(() => {
      copied = false;
    }, 2200);
  }

  onDestroy(() => clearTimeout(copyTimer));
</script>

<div class="invite-share">
  <div class="share-head">
    <span class="share-icon" aria-hidden="true">
      <Share2 size={16} strokeWidth={1.9} />
    </span>
    <div>
      <strong>{$translator('share.title')}</strong>
      <p>{$translator('share.body')}</p>
    </div>
  </div>

  <div class="share-actions">
    <button
      type="button"
      class="btn share-btn whatsapp-btn"
      on:click={shareOnWhatsApp}
      disabled={!normalizedCode}
    >
      <MessageCircle size={17} aria-hidden="true" />
      <span>{$translator('share.whatsapp')}</span>
    </button>

    <button
      type="button"
      class="btn share-btn copy-link-btn"
      class:is-copied={copied}
      on:click={copyInviteLink}
      disabled={!normalizedCode}
      aria-live="polite"
    >
      {#if copied}
        <Check size={17} aria-hidden="true" />
        <span>{$translator('share.copied')}</span>
      {:else}
        <Copy size={17} aria-hidden="true" />
        <span>{$translator('share.copyLink')}</span>
      {/if}
    </button>
  </div>
</div>

<style>
  .invite-share {
    display: grid;
    gap: 0.7rem;
    padding: 0.85rem;
    text-align: left;
    background: rgba(255, 255, 255, 0.4);
    border: 1px solid rgba(16, 24, 32, 0.14);
    border-radius: var(--r-md);
  }

  .share-head {
    display: flex;
    align-items: flex-start;
    gap: 0.65rem;
  }

  .share-icon {
    display: grid;
    flex: none;
    place-items: center;
    width: 34px;
    height: 34px;
    color: var(--cranberry-700);
    background: rgba(179, 32, 46, 0.08);
    border: 1px solid rgba(179, 32, 46, 0.18);
    border-radius: var(--r-sm);
  }

  .share-head strong {
    display: block;
    color: var(--ink-900);
    font-size: 0.9rem;
    font-weight: 650;
    letter-spacing: -0.01em;
  }

  .share-head p {
    margin: 0.15rem 0 0;
    color: rgba(16, 24, 32, 0.68);
    font-size: 0.78rem;
    line-height: 1.4;
  }

  .share-actions {
    display: grid;
    gap: 0.5rem;
  }

  .share-btn {
    min-height: 48px;
    padding: 0.7rem 0.9rem;
    font-size: 0.9rem;
  }

  .whatsapp-btn {
    color: var(--cream-100);
    background: linear-gradient(180deg, var(--pine-500), var(--pine-700));
    border-color: rgba(31, 90, 70, 0.4);
    box-shadow: 0 12px 26px -16px rgba(31, 90, 70, 0.7);
  }

  .copy-link-btn {
    color: var(--ink-900);
    background: transparent;
    border-color: var(--field-border);
  }

  .copy-link-btn.is-copied {
    color: var(--pine-700);
    background: rgba(47, 122, 94, 0.12);
    border-color: rgba(31, 90, 70, 0.34);
  }

  @media (hover: hover) {
    .whatsapp-btn:hover:not(:disabled) {
      background: linear-gradient(180deg, var(--pine-500), #174936);
      transform: translateY(-1px);
    }

    .copy-link-btn:hover:not(:disabled) {
      background: rgba(16, 24, 32, 0.06);
    }
  }

  @media (min-width: 520px) {
    .share-actions {
      grid-template-columns: 1fr 1fr;
    }
  }
</style>
