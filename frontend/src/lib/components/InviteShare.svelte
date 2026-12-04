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
    background: rgba(255, 255, 255, 0.04);
    border: 1px solid rgba(255, 255, 255, 0.08);
    border-radius: 16px;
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
    color: var(--gold);
    background: var(--gold-soft);
    border: 1px solid rgba(233, 203, 123, 0.2);
    border-radius: 11px;
  }

  .share-head strong {
    display: block;
    font-size: 0.9rem;
    font-weight: 650;
    letter-spacing: -0.01em;
  }

  .share-head p {
    margin: 0.15rem 0 0;
    color: var(--muted);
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
    color: #eafff2;
    background: linear-gradient(135deg, #25d366 0%, #128c4a 100%);
    border-color: transparent;
    box-shadow:
      0 1px 0 rgba(255, 255, 255, 0.22) inset,
      0 12px 26px -16px rgba(37, 211, 102, 0.9);
  }

  .copy-link-btn.is-copied {
    color: #bdf6da;
    background: rgba(102, 199, 154, 0.14);
    border-color: rgba(102, 199, 154, 0.32);
  }

  @media (hover: hover) {
    .whatsapp-btn:hover:not(:disabled) {
      background: linear-gradient(135deg, #2ee276 0%, #159c53 100%);
      transform: translateY(-1px);
    }

    .copy-link-btn:hover:not(:disabled) {
      background: rgba(255, 255, 255, 0.11);
    }
  }

  @media (min-width: 520px) {
    .share-actions {
      grid-template-columns: 1fr 1fr;
    }
  }
</style>
