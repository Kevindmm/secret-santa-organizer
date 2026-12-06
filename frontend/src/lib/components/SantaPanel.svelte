<!-- frontend/src/lib/components/SantaPanel.svelte -->
<script>
  import { createEventDispatcher, onDestroy, tick } from 'svelte';
  import {
    AlertCircle,
    Check,
    Info,
    KeyRound,
    Mail,
    MailCheck,
    MailOpen,
    RefreshCw,
    Shuffle,
    Sparkles,
    Stamp,
    Trash2,
    UserX,
    Users,
    X
  } from 'lucide-svelte';
  import { apiFetch } from '$lib/api';
  import InviteShare from '$lib/components/InviteShare.svelte';
  import { translator } from '$lib/i18n/index.svelte.js';

  const dispatch = createEventDispatcher();

  /**
   * @typedef {{ id?: number, name?: string, email?: string, assigned?: boolean, confirmed?: boolean }} Participant
   */

  // Admin panel state
  let showAdminPanel = false;
  let adminGameCode = '';
  let adminLoading = false;
  /** @type {{ key: string, params?: Record<string, string | number> } | null} */
  let adminError = null;
  let adminSuccess = false;
  /** 'unknown' when the server did not report delivery counts (older deploy). */
  /** @type {'unknown' | 'all' | 'partial' | 'none'} */
  let emailStatus = 'unknown';
  /** Number of assignment emails the backend could actually hand to Brevo. */
  let emailsDispatched = 0;
  /** Number of participants in the game that was drawn. */
  let emailRecipients = 0;
  /** @type {Participant[]} */
  let participants = [];
  let loadingParticipants = false;
  /** @type {ReturnType<typeof setTimeout> | undefined} */
  let closeTimer;
  /** @type {AbortController | undefined} */
  let participantsController;
  let participantsRequestId = 0;
  /** Element that opened the panel, so focus can return to it on close. */
  /** @type {HTMLElement | null} */
  let triggerElement = null;
  /** @type {HTMLElement | null} */
  let sheetElement = null;
  /** @type {HTMLElement | null} */
  let deleteGateElement = null;
  /** @type {HTMLElement | null} */
  let drawGateElement = null;
  /** @type {HTMLElement | null} */
  let recoveryGateElement = null;
  /** Buttons that opened the current password gate, for focus restoration. */
  /** @type {HTMLElement | null} */
  let drawGateTrigger = null;
  /** @type {HTMLElement | null} */
  let deleteGateTrigger = null;
  /** @type {{ kind: 'participant', participant: Participant } | { kind: 'game' } | null} */
  let deleteRequest = null;
  let deletePassword = '';
  /** @type {string | null} */
  let deletePasswordError = null;
  let validatingDelete = false;
  let drawPasswordOpen = false;
  let drawPassword = '';
  /** @type {string | null} */
  let drawPasswordError = null;
  let passwordRequired = false;
  let recoveryAvailable = false;
  let recoveryOpen = false;
  let recoveryEmail = '';
  let recoverySent = false;
  /** @type {string | null} */
  let recoveryError = null;
  let requestingRecovery = false;
  /** @type {number | null} */
  let deletingParticipantId = null;
  let deletingGame = false;

  // Fetch participants for a game
  /** @param {string} gameCode */
  async function fetchParticipants(gameCode) {
    if (!gameCode.trim()) return;

    const requestId = ++participantsRequestId;
    participantsController?.abort();
    const controller = new AbortController();
    participantsController = controller;
    const timeoutId = setTimeout(() => controller.abort(), 12000);

    loadingParticipants = true;

    try {
      const response = await apiFetch(
        `/api/games/${gameCode.toUpperCase()}/participants`,
        { signal: controller.signal }
      );

      if (requestId !== participantsRequestId) return;

      if (!response.ok) {
        participants = [];
        passwordRequired = false;
        recoveryAvailable = false;
        return;
      }

      const data = await response.json();
      if (requestId !== participantsRequestId) return;
      participants = data.participants || data || [];
      passwordRequired = data.passwordRequired === true;
      recoveryAvailable = data.recoveryAvailable === true;
    } catch (error) {
      if (requestId === participantsRequestId) {
        participants = [];
        passwordRequired = false;
        recoveryAvailable = false;
      }
    } finally {
      clearTimeout(timeoutId);
      if (requestId === participantsRequestId) {
        loadingParticipants = false;
      }
    }
  }

  // Watch for game code changes and prefill the password saved at creation.
  $: normalizedAdminCode = adminGameCode.trim().toUpperCase();

  // Every game code has exactly 8 characters (for example B5CFA447).
  const GAME_CODE_LENGTH = 8;
  let lastLoadedCode = '';

  // While the code is incomplete, forget the last loaded code so that reaching
  // the full length always triggers one request.
  $: if (normalizedAdminCode.length < GAME_CODE_LENGTH) {
    lastLoadedCode = '';
  }

  $: if (
    normalizedAdminCode.length === GAME_CODE_LENGTH &&
    normalizedAdminCode !== lastLoadedCode
  ) {
    lastLoadedCode = normalizedAdminCode;
    // Do not keep the previous game's participants or password flags while the
    // new request is in flight.
    participants = [];
    passwordRequired = false;
    recoveryAvailable = false;
    drawPasswordOpen = false;
    recoveryOpen = false;
    fetchParticipants(normalizedAdminCode);
  }

  // Opening the panel must refresh the list even when the code did not change,
  // for example right after joining a game in the same session. Only a complete
  // code is queried.
  function openAdminPanel() {
    triggerElement = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    showAdminPanel = true;
    const code = adminGameCode.trim().toUpperCase();

    participants = [];
    passwordRequired = false;
    recoveryAvailable = false;
    drawPasswordOpen = false;
    recoveryOpen = false;

    // Move focus into the sheet once it exists: the code field is the first
    // thing the organizer needs, and screen readers announce the dialog.
    tick().then(() => {
      const firstField = sheetElement?.querySelector('input');
      if (firstField instanceof HTMLElement) firstField.focus();
      else sheetElement?.focus();
    });

    if (code.length !== GAME_CODE_LENGTH) {
      lastLoadedCode = '';
      return;
    }

    lastLoadedCode = code;
    fetchParticipants(code);
  }

  // Only confirmed participants enter the draw.
  $: confirmedParticipants = participants.filter((participant) => participant.confirmed !== false);

  // Format email for display (partially masked)
  /** @param {string | undefined} email */
  function formatEmail(email) {
    // The backend already returns the masked email (e.g. an***@domain.com).
    return email || '';
  }

  /** @param {string | undefined} name */
  function initial(name) {
    return (name || '?').trim().charAt(0).toUpperCase() || '?';
  }

  /**
   * @param {HTMLElement | null} trigger
   */
  function requestDrawConfirmation(trigger) {
    if (confirmedParticipants.length < 3 || adminLoading) return;

    drawGateTrigger = trigger;
    deleteRequest = null;
    deletePassword = '';
    deletePasswordError = null;
    adminError = null;

    // Legacy games have no organizer password, so the draw runs directly.
    if (!passwordRequired) {
      assignSecretSantas('');
      return;
    }

    drawPasswordOpen = true;
    drawPassword = '';
    drawPasswordError = null;
    recoveryOpen = false;
    recoveryEmail = '';
    recoverySent = false;
    recoveryError = null;
  }

  function cancelDrawPassword() {
    if (adminLoading) return;
    drawPasswordOpen = false;
    drawPassword = '';
    drawPasswordError = null;
    recoveryOpen = false;
    recoveryEmail = '';
    recoverySent = false;
    recoveryError = null;

    // Devolver el foco al botón que abrió la capa.
    tick().then(() => {
      const target = drawGateTrigger;
      drawGateTrigger = null;
      if (target && document.contains(target)) target.focus();
    });
  }

  function openRecovery() {
    recoveryOpen = true;
    recoveryEmail = '';
    recoverySent = false;
    recoveryError = null;
  }

  function backFromRecovery() {
    if (requestingRecovery) return;
    recoveryOpen = false;
    recoveryError = null;
    recoverySent = false;

    // The recovery layer is gone; put focus back inside the gate underneath.
    tick().then(() => {
      const layer = deleteRequest ? deleteGateElement : drawGateElement;
      const field = layer?.querySelector('input');
      if (field instanceof HTMLElement) field.focus();
      else layer?.focus();
    });
  }

  async function requestPasswordReset() {
    if (!normalizedAdminCode || requestingRecovery) return;

    const email = recoveryEmail.trim();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      recoveryError = 'santa.recoveryEmailInvalid';
      return;
    }

    requestingRecovery = true;
    recoveryError = null;

    try {
      const response = await apiFetch(
        `/api/games/${normalizedAdminCode}/password-reset`,
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ email })
        }
      );

      if (response.status === 429) {
        recoveryError = 'santa.recoveryRateLimit';
        return;
      }
      if (!response.ok) {
        recoveryError = 'santa.recoveryError';
        return;
      }

      // The API always answers 202, whether or not the address is the owner.
      recoverySent = true;
      recoveryEmail = '';
    } catch {
      recoveryError = 'santa.recoveryError';
    } finally {
      requestingRecovery = false;
    }
  }

  // Run the draw with the organizer password. Legacy games pass an empty value.
  /** @param {string} password */
  async function assignSecretSantas(password) {
    if (!adminGameCode.trim()) {
      adminError = { key: 'santa.errMissingCode' };
      return;
    }

    adminLoading = true;
    adminError = null;
    drawPasswordError = null;
    emailStatus = 'unknown';
    emailsDispatched = 0;
    emailRecipients = 0;

    const gameCode = adminGameCode.toUpperCase();
    /** @type {Record<string, string>} */
    const headers = {};
    if (password) {
      headers['X-Game-Password'] = password;
    }

    try {
      const response = await apiFetch(`/api/games/${gameCode}/assign`, {
        method: 'POST',
        headers
      });

      if (!response.ok) {
        if (response.status === 403) {
          // A game created before passwords were mandatory has no gate. If the
          // server still rejects the draw, open the gate and ask for one.
          passwordRequired = true;
          drawPasswordOpen = true;
          drawPasswordError = 'santa.errWrongPassword';
          recoveryOpen = false;
        } else if (response.status === 404) {
          adminError = { key: 'santa.errGameNotFound' };
        } else if (response.status === 400) {
          adminError = { key: 'santa.errMinParticipants' };
        } else if (response.status === 409) {
          adminError = { key: 'santa.errAlreadyDrawn' };
        } else if (response.status === 429) {
          adminError = { key: 'santa.errRateLimit' };
        } else {
          adminError = { key: 'santa.errAssignGeneric' };
        }
        return;
      }

      const result = await response.json().catch(() => null);
      if (result && Number.isFinite(result.emailsDispatched) && Number.isFinite(result.participants)) {
        emailsDispatched = result.emailsDispatched;
        emailRecipients = result.participants;
        emailStatus =
          emailsDispatched === emailRecipients
            ? 'all'
            : emailsDispatched > 0
              ? 'partial'
              : 'none';
      }

      drawPasswordOpen = false;
      drawPassword = '';
      recoveryOpen = false;
      adminSuccess = true;

      closeTimer = setTimeout(() => {
        dispatch('assigned', { gameCode });
        showAdminPanel = false;
        adminSuccess = false;
        adminGameCode = '';
        participants = [];
      }, 10000);
    } catch {
      adminError = { key: 'santa.errNetwork' };
    } finally {
      adminLoading = false;
    }
  }

  // Close panel
  function closePanel() {
    participantsController?.abort();
    clearTimeout(closeTimer);
    showAdminPanel = false;
    adminError = null;
    adminSuccess = false;
    participants = [];
    adminGameCode = '';
    deleteRequest = null;
    deletePassword = '';
    deletePasswordError = null;
    validatingDelete = false;
    drawPasswordOpen = false;
    drawPassword = '';
    drawPasswordError = null;
    recoveryOpen = false;
    recoveryEmail = '';
    recoverySent = false;
    recoveryError = null;
    requestingRecovery = false;
    deletingParticipantId = null;
    deletingGame = false;
    loadingParticipants = false;

    // Return focus to the trigger after the shell stops being inert.
    tick().then(() => {
      const target = triggerElement;
      triggerElement = null;
      if (target && document.contains(target)) target.focus();
    });
  }

  /** @param {number} status */
  function deleteErrorMessage(status) {
    if (status === 404) return 'santa.deleteErrNotFound';
    if (status === 409) return 'santa.deleteErrDrawn';
    if (status === 429) return 'santa.deleteErrRateLimit';
    return 'santa.deleteErrGeneric';
  }

  /** @param {Participant} participant */
  /**
   * @param {Participant} participant
   * @param {HTMLElement | null} trigger
   */
  function requestParticipantDelete(participant, trigger) {
    if (!participant?.id || !normalizedAdminCode || participant.assigned) return;

    deleteGateTrigger = trigger;
    adminError = null;
    drawPasswordOpen = false;
    drawPassword = '';
    drawPasswordError = null;
    recoveryOpen = false;
    recoveryEmail = '';
    recoverySent = false;
    recoveryError = null;
    deleteRequest = { kind: 'participant', participant };
    deletePassword = '';
    deletePasswordError = null;
  }

  /**
   * @param {HTMLElement | null} trigger
   */
  function requestGameDelete(trigger) {
    if (!normalizedAdminCode || deletingGame) return;

    deleteGateTrigger = trigger;
    adminError = null;
    drawPasswordOpen = false;
    drawPassword = '';
    drawPasswordError = null;
    recoveryOpen = false;
    recoveryEmail = '';
    recoverySent = false;
    recoveryError = null;
    deleteRequest = { kind: 'game' };
    deletePassword = '';
    deletePasswordError = null;
  }

  function cancelDelete() {
    if (validatingDelete) return;
    deleteRequest = null;
    deletePassword = '';
    deletePasswordError = null;

    // Devolver el foco al botón que abrió la capa.
    tick().then(() => {
      const target = deleteGateTrigger;
      deleteGateTrigger = null;
      if (target && document.contains(target)) target.focus();
    });
  }

  async function submitDelete() {
    if (!deleteRequest || !normalizedAdminCode) return;

    const password = deletePassword;

    if (deleteRequest.kind === 'participant') {
      await deleteParticipant(deleteRequest.participant, password);
    } else {
      await deleteGame(password);
    }
  }

  /** @param {Participant} participant @param {string} password */
  async function deleteParticipant(participant, password) {
    if (!participant?.id || !normalizedAdminCode) return;

    validatingDelete = true;
    deletingParticipantId = participant.id;
    adminError = null;
    deletePasswordError = null;

    try {
      const response = await apiFetch(
        `/api/games/${normalizedAdminCode}/participants/${participant.id}`,
        { method: 'DELETE', headers: { 'X-Game-Password': password } }
      );

      if (!response.ok) {
        deletePasswordError =
          response.status === 403
            ? 'santa.errWrongPassword'
            : deleteErrorMessage(response.status);
        return;
      }

      deleteRequest = null;
      deletePassword = '';
      await fetchParticipants(normalizedAdminCode);
    } catch {
      deletePasswordError = 'santa.errNetwork';
    } finally {
      deletingParticipantId = null;
      validatingDelete = false;
    }
  }

  /** @param {string} password */
  async function deleteGame(password) {
    if (!normalizedAdminCode) return;

    validatingDelete = true;
    deletingGame = true;
    adminError = null;
    deletePasswordError = null;

    try {
      const response = await apiFetch(`/api/games/${normalizedAdminCode}`, {
        method: 'DELETE',
        headers: { 'X-Game-Password': password }
      });

      if (!response.ok) {
        deletePasswordError =
          response.status === 403
            ? 'santa.errWrongPassword'
            : deleteErrorMessage(response.status);
        return;
      }

      dispatch('deleted', { gameCode: normalizedAdminCode });
      closePanel();
    } catch {
      deletePasswordError = 'santa.errNetwork';
    } finally {
      deletingGame = false;
      validatingDelete = false;
    }
  }

  const FOCUSABLE_SELECTOR =
    'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

  /** Topmost dialog: recovery sits above the password gates, which sit above the sheet. */
  function topLayer() {
    if (recoveryOpen) return recoveryGateElement;
    if (deleteRequest) return deleteGateElement;
    if (drawPasswordOpen) return drawGateElement;
    return sheetElement;
  }

  /** @param {KeyboardEvent} event */
  function handleKeydown(event) {
    if (!showAdminPanel) return;

    if (event.key === 'Tab') {
      const layer = topLayer();
      if (!layer) return;

      const items = Array.from(layer.querySelectorAll(FOCUSABLE_SELECTOR)).filter(
        (element) => element.getClientRects().length > 0
      );

      if (items.length === 0) {
        event.preventDefault();
        layer.focus();
        return;
      }

      const first = /** @type {HTMLElement} */ (items[0]);
      const last = /** @type {HTMLElement} */ (items[items.length - 1]);
      const active = document.activeElement;

      if (event.shiftKey && (active === first || !layer.contains(active))) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && (active === last || !layer.contains(active))) {
        event.preventDefault();
        first.focus();
      }
      return;
    }

    if (event.key !== 'Escape') return;
    if (recoveryOpen) {
      backFromRecovery();
      return;
    }
    if (deleteRequest) {
      cancelDelete();
      return;
    }
    if (drawPasswordOpen) {
      cancelDrawPassword();
      return;
    }
    closePanel();
  }

  // Refresh when the tab regains focus, so confirmations made meanwhile show up.
  function handleWindowFocus() {
    if (showAdminPanel && normalizedAdminCode.length === GAME_CODE_LENGTH && !loadingParticipants) {
      fetchParticipants(normalizedAdminCode);
    }
  }

  /** @param {HTMLInputElement} node */
  function focusOnMount(node) {
    node.focus();
  }

  /**
   * The header has backdrop-filter, which creates a containing block for
   * position: fixed. Move the modal to the body so it anchors to the viewport.
   * @param {HTMLElement} node
   */
  function portal(node) {
    document.body.appendChild(node);

    return {
      destroy() {
        node.remove();
      }
    };
  }

  // After the reset request the email field is gone; keep focus inside the
  // recovery card so the confirmation is announced from a focused dialog.
  $: if (recoveryOpen && recoverySent) {
    tick().then(() => recoveryGateElement?.focus());
  }

  // Lock the page behind the sheet. The class on <html> also pauses the
  // ambient snow animation while the panel is open. The shell becomes inert so
  // keyboard and screen readers stay inside the dialog; the sheet is portaled
  // to <body>, so it is not affected.
  $: if (typeof document !== 'undefined') {
    document.documentElement.classList.toggle('modal-open', showAdminPanel);
    document.body.style.overflow = showAdminPanel ? 'hidden' : '';

    const shell = document.querySelector('.christmas-layout');
    if (shell) {
      if (showAdminPanel) shell.setAttribute('inert', '');
      else shell.removeAttribute('inert');
    }
  }

  onDestroy(() => {
    participantsController?.abort();
    clearTimeout(closeTimer);
    if (typeof document !== 'undefined') {
      document.documentElement.classList.remove('modal-open');
      document.body.style.overflow = '';
      document.querySelector('.christmas-layout')?.removeAttribute('inert');
    }
  });
</script>

<svelte:window on:keydown={handleKeydown} on:focus={handleWindowFocus} />

<!-- Admin trigger -->
<button
  class="admin-trigger"
  type="button"
  on:click={openAdminPanel}
  title={$translator('santa.triggerTitle')}
  aria-haspopup="dialog"
  aria-label={$translator('santa.triggerAria')}
>
  <Sparkles size={17} strokeWidth={1.9} aria-hidden="true" />
  <span class="trigger-label">{$translator('santa.triggerLabel')}</span>
</button>

<!-- Admin panel modal -->
{#if showAdminPanel}
  <div class="sheet-backdrop" role="presentation" use:portal on:click|self={closePanel}>
    <div
      class="sheet"
      role="dialog"
      aria-modal="true"
      aria-labelledby="santa-title"
      tabindex="-1"
      bind:this={sheetElement}
    >
      <div class="sheet-head">
        <div class="sheet-title">
          <p class="eyebrow">{$translator('santa.eyebrow')}</p>
          <h2 id="santa-title">{$translator('santa.title')}</h2>
          <p class="sheet-subtitle">{$translator('santa.subtitle')}</p>
        </div>

        <button
          class="btn btn-ghost btn-icon close-button"
          type="button"
          on:click={closePanel}
          aria-label={$translator('santa.closeAria')}
        >
          <X size={20} aria-hidden="true" />
        </button>
      </div>

      {#if adminSuccess}
        <div class="success-message" role="status">
          <span class="success-mark" aria-hidden="true">
            <Stamp size={30} strokeWidth={1.9} />
          </span>
          <h3>{$translator('santa.successTitle')}</h3>
          <p class="success-lede">
            {$translator('santa.successLede')}
          </p>

          <div class="mail-notice" class:is-warning={emailStatus === 'partial' || emailStatus === 'none'}>
            <Mail size={19} aria-hidden="true" />
            <div>
              {#if emailStatus === 'partial'}
                <strong>
                  {$translator('santa.emailPartialTitle', { sent: emailsDispatched, total: emailRecipients })}
                </strong>
                <span>
                  {$translator('santa.emailPartialBody')}
                </span>
              {:else if emailStatus === 'none'}
                <strong>{$translator('santa.emailNoneTitle')}</strong>
                <span>
                  {$translator('santa.emailNoneBody')}
                </span>
              {:else if emailStatus === 'all'}
                <strong>{$translator('santa.emailAllTitle')}</strong>
                <span>
                  {$translator('santa.emailAllBody', { count: emailRecipients })}
                </span>
              {:else}
                <strong>{$translator('santa.emailAllTitle')}</strong>
                <span>
                  {$translator('santa.emailUnknownBody')}
                </span>
              {/if}
            </div>
          </div>

          <div class="sheet-progress" aria-hidden="true"></div>
          <p class="note">{$translator('santa.autoClose')}</p>

          <button type="button" class="btn btn-secondary btn-block" on:click={closePanel}>
            {$translator('santa.closePanel')}
          </button>
        </div>
      {:else}
        <div class="admin-form">
          {#if adminError}
            <div class="alert alert-error admin-error" role="alert">
              <AlertCircle size={17} aria-hidden="true" />
              <span>{$translator(adminError.key, adminError.params)}</span>
            </div>
          {/if}

          <div class="field">
            <label class="field-label" for="adminGameCode">{$translator('santa.gameCodeLabel')}</label>
            <div class="input-wrap">
              <KeyRound class="input-icon" size={18} aria-hidden="true" />
              <input
                id="adminGameCode"
                class="input code-input"
                type="text"
                bind:value={adminGameCode}
                placeholder={$translator('santa.gameCodePlaceholder')}
                required
                maxlength="8"
                autocomplete="off"
                autocapitalize="characters"
                spellcheck="false"
                disabled={adminLoading}
              />
            </div>
            <p class="field-hint">
              {$translator('santa.gameCodeHint')}
            </p>
          </div>

          <div class="panel-columns">
            <div class="panel-col panel-col--list">
          <!-- Participants list -->
          {#if normalizedAdminCode.length === GAME_CODE_LENGTH}
            <section class="participants-section" aria-live="polite">
              <div class="section-head">
                <h3>
                  <Users size={17} aria-hidden="true" />
                  {$translator('santa.participants')}
                </h3>

                <div class="section-tools">
                  {#if !loadingParticipants}
                    <span class="chip chip-gold count-chip">{participants.length}</span>
                  {/if}

                  <button
                    type="button"
                    class="refresh-button"
                    on:click={() => fetchParticipants(normalizedAdminCode)}
                    disabled={loadingParticipants || normalizedAdminCode.length !== GAME_CODE_LENGTH}
                    aria-label={$translator('santa.refresh')}
                    title={$translator('santa.refresh')}
                  >
                    {#if loadingParticipants}
                      <span class="mini-spinner" aria-hidden="true"></span>
                    {:else}
                      <RefreshCw size={15} aria-hidden="true" />
                    {/if}
                  </button>
                </div>
              </div>

              {#if loadingParticipants}
                <div class="loading-state">
                  <span class="spinner" aria-hidden="true"></span>
                  <p>{$translator('santa.loadingParticipants')}</p>
                </div>
              {:else if participants.length === 0}
                <div class="empty-state">
                  <UserX size={24} aria-hidden="true" />
                  <p>{$translator('santa.emptyTitle')}</p>
                  <span>{$translator('santa.emptyBody')}</span>
                </div>
              {:else}
                <ul class="participants-list">
                  {#each participants as participant, index (participant.email || index)}
                    <li class="participant-item">
                      <span class="participant-avatar" aria-hidden="true">
                        {initial(participant.name)}
                      </span>

                      <span class="participant-info">
                        <span class="participant-name">
                          {participant.name || $translator('santa.noName')}
                        </span>
                        <span class="participant-email">
                          {formatEmail(participant.email)}
                        </span>
                      </span>

                      {#if participant.confirmed === false}
                        <span class="status-pill unconfirmed" title={$translator('santa.unconfirmedTitle')}>
                          <MailOpen size={13} aria-hidden="true" />
                          {$translator('santa.unconfirmed')}
                        </span>
                      {:else if participant.assigned}
                        <span class="status-pill assigned">
                          <Stamp size={13} aria-hidden="true" />
                          {$translator('santa.assigned')}
                        </span>
                      {:else}
                        <span class="status-pill confirmed">
                          <MailCheck size={13} aria-hidden="true" />
                          {$translator('santa.confirmed')}
                        </span>
                      {/if}

                      {#if !participant.assigned}
                        <button
                          type="button"
                          class="delete-participant"
                          on:click={(event) => requestParticipantDelete(participant, event.currentTarget)}
                          disabled={deletingParticipantId === participant.id || deletingGame}
                          aria-label={$translator('santa.deleteParticipantAria', {
                            name: participant.name || $translator('santa.participantFallback')
                          })}
                          title={$translator('santa.deleteParticipantTitle')}
                        >
                          {#if deletingParticipantId === participant.id}
                            <span class="mini-spinner" aria-hidden="true"></span>
                          {:else}
                            <Trash2 size={15} aria-hidden="true" />
                          {/if}
                        </button>
                      {/if}
                    </li>
                  {/each}
                </ul>

                <div class="participants-summary">
                  <div>
                    <span>{$translator('santa.total')}</span>
                    <strong>{participants.length}</strong>
                  </div>
                  <div>
                    <span>{$translator('santa.confirmedCount')}</span>
                    <strong>{confirmedParticipants.length}</strong>
                  </div>
                  <div>
                    <span>{$translator('santa.unconfirmedCount')}</span>
                    <strong>{participants.length - confirmedParticipants.length}</strong>
                  </div>
                </div>
              {/if}
            </section>
          {/if}
            </div>

            <div class="panel-col panel-col--side">
          {#if normalizedAdminCode.length === GAME_CODE_LENGTH}
            <div class="panel-share paper">
              <InviteShare code={normalizedAdminCode} />
            </div>
          {/if}

          <div class="requirements">
            <div class="requirements-head">
              <Info size={16} aria-hidden="true" />
              <h4>{$translator('santa.requirementsTitle')}</h4>
            </div>
            <ul>
              <li><Check size={14} aria-hidden="true" /> {$translator('santa.requirement1')}</li>
              <li><Check size={14} aria-hidden="true" /> {$translator('santa.requirement2')}</li>
              <li><Check size={14} aria-hidden="true" /> {$translator('santa.requirement3')}</li>
              {#if passwordRequired}
                <li><Check size={14} aria-hidden="true" /> {$translator('santa.requirementPassword')}</li>
              {/if}
            </ul>
            <p class="note">
              {$translator('santa.requirementsNote')}
            </p>
          </div>

          <div class="action-buttons">
            <button
              type="button"
              class="btn btn-primary btn-block"
              on:click={(event) => requestDrawConfirmation(event.currentTarget)}
              disabled={adminLoading ||
                deletingGame ||
                !adminGameCode.trim() ||
                confirmedParticipants.length < 3}
            >
              {#if adminLoading}
                <span class="spinner" aria-hidden="true"></span>
                <span>{$translator('santa.drawing')}</span>
              {:else}
                <Shuffle size={18} aria-hidden="true" />
                <span>{$translator('santa.drawButton')}</span>
              {/if}
            </button>

            <button
              type="button"
              class="btn btn-secondary btn-block"
              on:click={closePanel}
              disabled={adminLoading}
            >
              {$translator('santa.cancel')}
            </button>
          </div>

          {#if normalizedAdminCode.length === GAME_CODE_LENGTH}
            <div class="danger-zone">
              <div class="danger-copy">
                <strong>{$translator('santa.dangerTitle')}</strong>
                <span>{$translator('santa.dangerCopy')}</span>
              </div>
              <button
                type="button"
                class="delete-game-btn"
                on:click={(event) => requestGameDelete(event.currentTarget)}
                disabled={adminLoading || deletingGame}
              >
                {#if deletingGame}
                  <span class="mini-spinner" aria-hidden="true"></span>
                  {$translator('santa.deleting')}
                {:else}
                  <Trash2 size={15} aria-hidden="true" />
                  {$translator('santa.deleteGame')}
                {/if}
              </button>
            </div>
          {/if}
            </div>
          </div>
        </div>
      {/if}
    </div>

    {#if deleteRequest && !recoveryOpen}
      <div class="password-gate" role="presentation" on:click|self={cancelDelete}>
        <div
          class="password-gate-card paper"
          role="dialog"
          aria-modal="true"
          aria-labelledby="delete-gate-title"
          tabindex="-1"
          bind:this={deleteGateElement}
        >
          <span class="gate-mark" aria-hidden="true">
            <KeyRound size={24} strokeWidth={2} />
          </span>
          <h3 id="delete-gate-title">{$translator('santa.gateTitle')}</h3>
          <p class="gate-copy">
            {#if deleteRequest.kind === 'participant'}
              {$translator('santa.gateParticipant', {
                name: deleteRequest.participant.name || $translator('santa.gateParticipantFallback')
              })}
            {:else}
              {$translator('santa.gateGame', { code: normalizedAdminCode })}
            {/if}
          </p>

          <form on:submit|preventDefault={submitDelete}>
            <div class="field">
              <label class="field-label" for="deletePassword">{$translator('santa.deletePasswordLabel')}</label>
              <div class="input-wrap">
                <KeyRound class="input-icon" size={18} aria-hidden="true" />
                <input
                  id="deletePassword"
                  class="input"
                  type="password"
                  bind:value={deletePassword}
                  on:input={() => (deletePasswordError = null)}
                  maxlength="128"
                  autocomplete="current-password"
                  disabled={validatingDelete}
                  use:focusOnMount
                />
              </div>
              <p class="field-hint">
                {$translator('santa.deletePasswordHint')}
              </p>
              {#if deletePasswordError}
                <p class="inline-error" role="alert">{$translator(deletePasswordError)}</p>
              {/if}
            </div>

            {#if recoveryAvailable}
              <button type="button" class="gate-link" on:click={openRecovery}>
                {$translator('santa.forgotPassword')}
              </button>
            {/if}

            <div class="confirm-actions">
              <button
                type="button"
                class="btn btn-secondary"
                on:click={cancelDelete}
                disabled={validatingDelete}
              >
                {$translator('santa.cancel')}
              </button>
              <button type="submit" class="delete-confirm-btn" disabled={validatingDelete}>
                {#if validatingDelete}
                  <span class="mini-spinner" aria-hidden="true"></span>
                  {$translator('santa.eliminating')}
                {:else}
                  <Trash2 size={15} aria-hidden="true" />
                  {$translator('santa.delete')}
                {/if}
              </button>
            </div>
          </form>
        </div>
      </div>
    {/if}

    {#if drawPasswordOpen && !recoveryOpen}
      <div class="password-gate" role="presentation" on:click|self={cancelDrawPassword}>
        <div
          class="password-gate-card paper"
          role="dialog"
          aria-modal="true"
          aria-labelledby="draw-gate-title"
          tabindex="-1"
          bind:this={drawGateElement}
        >
          <span class="gate-mark" aria-hidden="true">
            <KeyRound size={24} strokeWidth={2} />
          </span>

          <h3 id="draw-gate-title">{$translator('santa.drawPasswordTitle')}</h3>
          <p class="gate-copy">{$translator('santa.drawPasswordCopy')}</p>
          <form on:submit|preventDefault={() => assignSecretSantas(drawPassword)}>
            <div class="field">
              <label class="field-label" for="drawPassword">
                {$translator('santa.deletePasswordLabel')}
              </label>
              <div class="input-wrap">
                <KeyRound class="input-icon" size={18} aria-hidden="true" />
                <input
                  id="drawPassword"
                  class="input"
                  type="password"
                  bind:value={drawPassword}
                  on:input={() => (drawPasswordError = null)}
                  maxlength="128"
                  autocomplete="current-password"
                  disabled={adminLoading}
                  aria-label={$translator('santa.drawPasswordAria')}
                  use:focusOnMount
                />
              </div>
              {#if drawPasswordError}
                <p class="inline-error" role="alert">{$translator(drawPasswordError)}</p>
              {/if}
            </div>

            {#if recoveryAvailable}
              <button type="button" class="gate-link" on:click={openRecovery}>
                {$translator('santa.forgotPassword')}
              </button>
            {/if}

            <div class="confirm-actions">
              <button
                type="button"
                class="btn btn-secondary"
                on:click={cancelDrawPassword}
                disabled={adminLoading}
              >
                {$translator('santa.cancel')}
              </button>
              <button type="submit" class="btn btn-primary" disabled={adminLoading || !drawPassword}>
                {#if adminLoading}
                  <span class="spinner" aria-hidden="true"></span>
                  <span>{$translator('santa.drawing')}</span>
                {:else}
                  <Shuffle size={17} aria-hidden="true" />
                  <span>{$translator('santa.draw')}</span>
                {/if}
              </button>
            </div>
          </form>
        </div>
      </div>
    {/if}

    {#if recoveryOpen}
      <div class="password-gate recovery-gate" role="presentation" on:click|self={backFromRecovery}>
        <div
          class="password-gate-card paper"
          role="dialog"
          aria-modal="true"
          aria-labelledby="recovery-gate-title"
          tabindex="-1"
          bind:this={recoveryGateElement}
        >
          <span class="gate-mark" aria-hidden="true">
            <Mail size={24} strokeWidth={2} />
          </span>

          <h3 id="recovery-gate-title">{$translator('santa.recoveryTitle')}</h3>

          {#if recoverySent}
            <p class="gate-copy">{$translator('santa.recoverySent')}</p>
            <div class="confirm-actions single-action">
              <button type="button" class="btn btn-secondary" on:click={backFromRecovery}>
                {$translator('santa.backToDraw')}
              </button>
            </div>
          {:else}
            <p class="gate-copy">{$translator('santa.recoveryCopy')}</p>
            <form on:submit|preventDefault={requestPasswordReset}>
              <div class="field">
                <label class="field-label" for="recoveryEmail">
                  {$translator('santa.recoveryEmailLabel')}
                </label>
                <div class="input-wrap">
                  <Mail class="input-icon" size={18} aria-hidden="true" />
                  <input
                    id="recoveryEmail"
                    class="input"
                    type="email"
                    bind:value={recoveryEmail}
                    on:input={() => (recoveryError = null)}
                    placeholder={$translator('santa.recoveryEmailPlaceholder')}
                    required
                    maxlength="255"
                    autocomplete="email"
                    disabled={requestingRecovery}
                    use:focusOnMount
                  />
                </div>
                {#if recoveryError}
                  <p class="inline-error" role="alert">{$translator(recoveryError)}</p>
                {/if}
              </div>

              <div class="confirm-actions">
                <button
                  type="button"
                  class="btn btn-secondary"
                  on:click={backFromRecovery}
                  disabled={requestingRecovery}
                >
                  {$translator('santa.backToDraw')}
                </button>
                <button
                  type="submit"
                  class="btn btn-primary"
                  disabled={requestingRecovery || !recoveryEmail.trim()}
                >
                  {#if requestingRecovery}
                    <span class="spinner" aria-hidden="true"></span>
                    <span>{$translator('santa.recoverySending')}</span>
                  {:else}
                    <Mail size={16} aria-hidden="true" />
                    <span>{$translator('santa.recoverySubmit')}</span>
                  {/if}
                </button>
              </div>
            </form>
          {/if}
        </div>
      </div>
    {/if}
  </div>
{/if}

<style>
  /* Trigger ------------------------------------------------- */

  .admin-trigger {
    display: inline-flex;
    flex: none;
    align-items: center;
    justify-content: center;
    gap: 0.4rem;
    min-height: 48px;
    padding: 0.5rem 0.8rem;
    color: var(--text-soft);
    background: rgba(255, 255, 255, 0.06);
    border: 1px solid var(--line);
    border-radius: 14px;
    font-size: 0.8rem;
    font-weight: 600;
    white-space: nowrap;
    transition:
      color 0.18s ease,
      background-color 0.18s ease,
      border-color 0.18s ease,
      transform 0.18s var(--ease-out);
  }

  .admin-trigger :global(svg) {
    color: var(--gold);
  }

  .admin-trigger:active {
    transform: scale(0.97);
  }

  @media (hover: hover) {
    .admin-trigger:hover {
      color: var(--text);
      background: rgba(255, 255, 255, 0.1);
      border-color: var(--line-strong);
    }
  }

  /* Sheet --------------------------------------------------- */

  .sheet-head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 0.75rem;
    margin-bottom: 1rem;
  }

  .sheet-title {
    min-width: 0;
  }

  .sheet-title h2 {
    margin: 0.25rem 0 0.2rem;
    font-size: 1.42rem;
    font-weight: 750;
    line-height: 1.15;
    letter-spacing: -0.03em;
  }

  .sheet-subtitle {
    margin: 0;
    color: var(--muted);
    font-size: 0.81rem;
    line-height: 1.4;
  }

  .close-button {
    flex: none;
    margin-top: -0.35rem;
    margin-right: -0.35rem;
  }

  .admin-form {
    display: flex;
    flex-direction: column;
    gap: 1.1rem;
  }

  .admin-error {
    margin-bottom: -0.1rem;
  }

  .code-input {
    font-family: "SFMono-Regular", Consolas, "Liberation Mono", monospace;
    font-weight: 600;
    letter-spacing: 0.12em;
    text-transform: uppercase;
  }

  /* Participantes ------------------------------------------- */

  .participants-section {
    padding: 0.85rem;
    background: rgba(255, 255, 255, 0.035);
    border: 1px solid rgba(255, 255, 255, 0.075);
    border-radius: var(--radius-lg);
  }

  .section-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 0.75rem;
    margin-bottom: 0.75rem;
  }

  .section-head h3 {
    display: flex;
    align-items: center;
    gap: 0.4rem;
    margin: 0;
    color: var(--text);
    font-size: 0.88rem;
    font-weight: 650;
  }

  .section-head h3 :global(svg) {
    color: var(--gold);
  }

  .section-tools {
    display: flex;
    flex: none;
    align-items: center;
    gap: 0.4rem;
  }

  .refresh-button {
    display: grid;
    place-items: center;
    width: 30px;
    height: 30px;
    padding: 0;
    color: var(--muted);
    background: transparent;
    border: 1px solid rgba(255, 255, 255, 0.1);
    border-radius: 10px;
    transition:
      color 0.18s ease,
      background-color 0.18s ease,
      border-color 0.18s ease;
  }

  .refresh-button:disabled {
    opacity: 0.6;
  }

  @media (hover: hover) {
    .refresh-button:hover:not(:disabled) {
      color: var(--text);
      background: rgba(255, 255, 255, 0.08);
      border-color: var(--line-strong);
    }
  }

  .count-chip {
    min-height: 28px;
    padding: 0.15rem 0.6rem;
    font-size: 0.72rem;
    font-variant-numeric: tabular-nums;
  }

  .mini-spinner {
    width: 16px;
    height: 16px;
    border: 2px solid rgba(255, 255, 255, 0.16);
    border-top-color: var(--gold);
    border-radius: 50%;
    animation: spin 0.7s linear infinite;
  }

  .loading-state {
    padding: 1.4rem 0.5rem;
    color: var(--muted);
    text-align: center;
  }

  .loading-state .spinner {
    margin: 0 auto 0.6rem;
    border-color: rgba(255, 255, 255, 0.14);
    border-top-color: var(--gold);
  }

  .loading-state p {
    margin: 0;
    font-size: 0.8rem;
  }

  .empty-state {
    padding: 1.3rem 0.5rem;
    color: var(--muted);
    text-align: center;
  }

  .empty-state > :global(svg) {
    margin: 0 auto 0.5rem;
    color: var(--muted);
    opacity: 0.8;
  }

  .empty-state p {
    margin: 0 0 0.15rem;
    color: var(--text-soft);
    font-size: 0.84rem;
    font-weight: 600;
  }

  .empty-state span {
    font-size: 0.75rem;
  }

  .participants-list {
    display: grid;
    gap: 0.4rem;
    max-height: 270px;
    padding: 0;
    margin: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
    list-style: none;
  }

  .participant-item {
    display: flex;
    align-items: center;
    gap: 0.6rem;
    padding: 0.5rem 0.6rem;
    background: rgba(0, 0, 0, 0.18);
    border: 1px solid rgba(255, 255, 255, 0.055);
    border-radius: 14px;
  }

  .participant-avatar {
    display: grid;
    flex: none;
    place-items: center;
    width: 34px;
    height: 34px;
    color: #d9f4e5;
    background: linear-gradient(145deg, rgba(45, 122, 85, 0.75), rgba(20, 73, 47, 0.9));
    border: 1px solid rgba(255, 255, 255, 0.1);
    border-radius: 50%;
    font-size: 0.8rem;
    font-weight: 700;
  }

  .participant-info {
    display: flex;
    flex: 1;
    flex-direction: column;
    min-width: 0;
  }

  .participant-name {
    overflow: hidden;
    color: var(--text);
    font-size: 0.82rem;
    font-weight: 600;
    line-height: 1.3;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .participant-email {
    overflow: hidden;
    color: var(--muted);
    font-family: "SFMono-Regular", Consolas, "Liberation Mono", monospace;
    font-size: 0.67rem;
    line-height: 1.35;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .delete-participant {
    display: grid;
    flex: none;
    place-items: center;
    width: 34px;
    height: 34px;
    padding: 0;
    color: var(--muted);
    background: transparent;
    border: 1px solid transparent;
    border-radius: 10px;
    transition:
      color 0.18s ease,
      background-color 0.18s ease,
      border-color 0.18s ease;
  }

  .delete-participant:disabled {
    opacity: 0.5;
  }

  .delete-participant .mini-spinner {
    width: 14px;
    height: 14px;
  }

  @media (hover: hover) {
    .delete-participant:hover:not(:disabled) {
      color: #ffc9c5;
      background: rgba(240, 122, 116, 0.1);
      border-color: rgba(240, 122, 116, 0.24);
    }
  }

  .participants-summary {
    display: grid;
    grid-template-columns: repeat(3, 1fr);
    gap: 0.4rem;
    padding-top: 0.75rem;
    margin-top: 0.75rem;
    border-top: 1px dashed rgba(255, 255, 255, 0.09);
  }

  .participants-summary div {
    text-align: center;
  }

  .participants-summary span {
    display: block;
    color: var(--muted);
    font-size: 0.62rem;
    font-weight: 600;
    letter-spacing: 0.05em;
    text-transform: uppercase;
  }

  .participants-summary strong {
    display: block;
    color: var(--text);
    font-size: 0.95rem;
    font-variant-numeric: tabular-nums;
  }

  /* Requisitos y acciones ----------------------------------- */

  .requirements {
    padding: 0.85rem 0.9rem;
    background: rgba(255, 255, 255, 0.028);
    border: 1px solid rgba(255, 255, 255, 0.07);
    border-radius: 16px;
  }

  .requirements-head {
    display: flex;
    align-items: center;
    gap: 0.4rem;
    margin-bottom: 0.55rem;
  }

  .requirements-head :global(svg) {
    color: var(--gold);
  }

  .requirements h4 {
    margin: 0;
    color: var(--text-soft);
    font-size: 0.73rem;
    font-weight: 700;
    letter-spacing: 0.07em;
    text-transform: uppercase;
  }

  .requirements ul {
    display: grid;
    gap: 0.35rem;
    padding: 0;
    margin: 0;
    list-style: none;
  }

  .requirements li {
    display: flex;
    align-items: flex-start;
    gap: 0.4rem;
    color: var(--muted);
    font-size: 0.76rem;
    line-height: 1.4;
  }

  .requirements li :global(svg) {
    flex: none;
    margin-top: 0.12rem;
    color: var(--success);
  }

  .note {
    margin: 0.6rem 0 0;
    color: var(--muted);
    font-size: 0.72rem;
    line-height: 1.45;
  }

  .action-buttons {
    display: grid;
    gap: 0.6rem;
  }

  .inline-error {
    margin: 0.35rem 0 0;
    color: #ffc9c5;
    font-size: 0.75rem;
    line-height: 1.4;
  }

  .confirm-actions {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 0.65rem;
    margin-top: 1.2rem;
  }

  .confirm-actions.single-action {
    grid-template-columns: 1fr;
  }

  .confirm-actions .btn {
    min-height: 50px;
    padding-inline: 0.5rem;
    font-size: 0.88rem;
  }

  /* Contraseña para borrar ---------------------------------- */

  .password-gate {
    position: fixed;
    inset: 0;
    z-index: 1100;
    display: grid;
    place-items: center;
    padding: 1.25rem;
    background: rgba(3, 9, 6, 0.78);
    backdrop-filter: blur(6px);
    -webkit-backdrop-filter: blur(6px);
    animation: fade-in 0.18s ease backwards;
  }

  .password-gate-card {
    width: 100%;
    max-width: 480px;
    padding: 1.75rem 1.75rem 1.55rem;
    background: linear-gradient(180deg, #15382a 0%, #0a1c13 100%);
    border: 1px solid var(--line-strong);
    border-radius: var(--radius-xl);
    box-shadow: 0 26px 70px rgba(0, 0, 0, 0.6);
    animation: pop-in 0.22s var(--ease-out) both;
  }

  .recovery-gate {
    z-index: 1200;
  }

  .gate-mark {
    display: grid;
    place-items: center;
    width: 52px;
    height: 52px;
    margin-bottom: 1.05rem;
    color: var(--gold);
    background: var(--gold-soft);
    border: 1px solid rgba(233, 203, 123, 0.28);
    border-radius: 16px;
  }

  .password-gate-card h3 {
    margin: 0 0 0.5rem;
    color: var(--text);
    font-size: 1.38rem;
    font-weight: 750;
    letter-spacing: -0.02em;
  }

  .gate-copy {
    margin: 0 0 1.2rem;
    color: var(--muted);
    font-size: 0.9rem;
    line-height: 1.55;
  }

  .gate-link {
    display: inline-block;
    margin: 0.7rem 0 0;
    padding: 0;
    color: var(--gold);
    background: none;
    border: 0;
    font: inherit;
    font-size: 0.85rem;
    text-decoration: underline;
    text-underline-offset: 2px;
    cursor: pointer;
  }

  @media (max-width: 420px) {
    .password-gate {
      padding: 1rem;
    }

    .password-gate-card {
      padding: 1.4rem 1.25rem 1.3rem;
    }
  }

  .delete-confirm-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 0.4rem;
    min-height: 50px;
    padding: 0.55rem 0.8rem;
    color: #ffe0dc;
    background: rgba(240, 122, 116, 0.16);
    border: 1px solid rgba(240, 122, 116, 0.34);
    border-radius: var(--radius-md);
    font-size: 0.88rem;
    font-weight: 700;
  }

  .delete-confirm-btn:disabled {
    opacity: 0.6;
  }

  @media (hover: hover) {
    .delete-confirm-btn:hover:not(:disabled) {
      background: rgba(240, 122, 116, 0.24);
    }
  }

  .danger-zone {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    justify-content: space-between;
    gap: 0.7rem;
    padding: 0.8rem 0.85rem;
    background: rgba(240, 122, 116, 0.06);
    border: 1px solid rgba(240, 122, 116, 0.18);
    border-radius: 16px;
  }

  .danger-copy {
    min-width: 0;
  }

  .danger-copy strong {
    display: block;
    color: #ffc9c5;
    font-size: 0.67rem;
    font-weight: 700;
    letter-spacing: 0.09em;
    text-transform: uppercase;
  }

  .danger-copy span {
    display: block;
    color: var(--muted);
    font-size: 0.73rem;
    line-height: 1.4;
  }

  .delete-game-btn {
    display: inline-flex;
    flex: none;
    align-items: center;
    justify-content: center;
    gap: 0.4rem;
    min-height: 42px;
    padding: 0.4rem 0.75rem;
    color: #ffc9c5;
    background: rgba(240, 122, 116, 0.1);
    border: 1px solid rgba(240, 122, 116, 0.26);
    border-radius: 12px;
    font-size: 0.76rem;
    font-weight: 600;
  }

  .delete-game-btn:disabled {
    opacity: 0.55;
  }

  @media (max-width: 420px) {
    .danger-zone {
      flex-direction: column;
      align-items: stretch;
    }
  }

  /* Éxito --------------------------------------------------- */

  .success-message {
    padding: 0.4rem 0 0;
    text-align: center;
  }

  .success-mark {
    display: grid;
    place-items: center;
    width: 62px;
    height: 62px;
    margin: 0 auto 0.9rem;
    color: #bdf6da;
    background:
      radial-gradient(circle at 30% 25%, rgba(255, 255, 255, 0.22), transparent 55%),
      linear-gradient(145deg, rgba(102, 199, 154, 0.3), rgba(45, 122, 85, 0.18));
    border: 1px solid rgba(102, 199, 154, 0.35);
    border-radius: 22px;
    box-shadow: 0 16px 36px -18px rgba(102, 199, 154, 0.65);
    animation: pop-in 0.42s var(--ease-out) both;
  }

  .success-message h3 {
    margin: 0 0 0.35rem;
    font-size: 1.35rem;
    font-weight: 750;
    letter-spacing: -0.025em;
  }

  .success-lede {
    max-width: 38ch;
    margin: 0 auto;
    color: var(--text-soft);
    font-size: 0.84rem;
    line-height: 1.5;
  }

  .mail-notice {
    display: flex;
    align-items: flex-start;
    gap: 0.7rem;
    padding: 0.85rem 0.9rem;
    margin: 1.1rem 0 0;
    text-align: left;
    background: rgba(47, 122, 94, 0.14);
    border: 1px solid rgba(47, 122, 94, 0.34);
    border-radius: var(--r-md);
  }

  .mail-notice > :global(svg) {
    flex: none;
    margin-top: 0.1rem;
    color: var(--pine-500);
  }

  .mail-notice div {
    display: flex;
    flex-direction: column;
    gap: 0.1rem;
  }

  .mail-notice strong {
    color: var(--cream-100);
    font-size: 0.67rem;
    font-weight: 700;
    letter-spacing: 0.09em;
    text-transform: uppercase;
  }

  .mail-notice span {
    color: var(--text-soft);
    font-size: 0.78rem;
    line-height: 1.45;
  }

  .mail-notice.is-warning {
    background: rgba(179, 32, 46, 0.14);
    border-color: rgba(240, 122, 116, 0.32);
  }

  .mail-notice.is-warning > :global(svg) {
    color: var(--danger);
  }

  .mail-notice.is-warning strong {
    color: #ffd5d0;
  }

  .sheet-progress {
    height: 3px;
    margin: 1.2rem 0 0.6rem;
    overflow: hidden;
    background: rgba(255, 255, 255, 0.08);
    border-radius: 999px;
  }

  .sheet-progress::after {
    display: block;
    width: 100%;
    height: 100%;
    content: "";
    background: linear-gradient(90deg, var(--gold-300), var(--pine-500));
    border-radius: inherit;
    transform-origin: left center;
    animation: progress 10s linear forwards;
  }

  .success-message .btn {
    margin-top: 0.9rem;
  }

  @media (min-width: 480px) {
    .action-buttons {
      grid-template-columns: 1.6fr 1fr;
    }
  }

  @media (max-width: 420px) {
    .trigger-label {
      display: none;
    }

    .admin-trigger {
      width: 48px;
      padding: 0;
    }
  }
  /* Hoja: fieltro nocturno, pantalla completa en móvil. ------- */

  @media (max-width: 639px) {
    .sheet {
      height: 100dvh;
      max-height: 100dvh;
      padding: 0 1rem calc(1.1rem + var(--safe-bottom));
      border: 0;
      border-radius: 0;
    }

    /* Cerrar siempre visible mientras la hoja hace scroll. */
    .sheet-head {
      position: sticky;
      top: 0;
      z-index: 3;
      margin: 0 -1rem 1rem;
      padding: calc(0.85rem + var(--safe-top)) 1rem 0.8rem;
      background: var(--night-900);
      border-bottom: 1px solid var(--line);
    }
  }

  @media (min-width: 640px) {
    .sheet {
      max-width: 960px;
      padding: 1.35rem 1.5rem 1.5rem;
    }
  }

  .panel-columns {
    display: grid;
    gap: 1.1rem;
    min-width: 0;
  }

  .panel-col {
    display: flex;
    flex-direction: column;
    gap: 1.1rem;
    min-width: 0;
  }

  .panel-share {
    border-radius: var(--r-md);
  }

  .panel-share :global(.invite-share) {
    background: transparent;
    border: 0;
  }

  @media (min-width: 860px) {
    .panel-columns {
      grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
      column-gap: 1.5rem;
      align-items: start;
    }

    .participants-list {
      max-height: 430px;
    }
  }

  /* Participantes: filas de papel sobre el fieltro. ----------- */

  .participants-section {
    padding: 0;
    background: transparent;
    border: 0;
  }

  .section-head h3 {
    color: var(--cream-100);
  }

  .refresh-button {
    width: 44px;
    height: 44px;
  }

  .participant-item {
    padding: 0.4rem 0.5rem 0.4rem 0.55rem;
    color: var(--ink-900);
    background: linear-gradient(180deg, #fffaf0 0%, var(--cream-200) 100%);
    border: 1px solid rgba(16, 24, 32, 0.2);
    border-radius: var(--r-md);
    box-shadow: 0 1px 0 rgba(255, 255, 255, 0.6) inset;
  }

  .participant-item :focus-visible {
    outline-color: var(--focus-on-paper);
  }

  .participant-avatar {
    color: var(--cream-100);
    background: linear-gradient(145deg, var(--pine-500), var(--pine-700));
    border-color: rgba(16, 24, 32, 0.22);
  }

  .participant-name {
    color: var(--ink-900);
  }

  .participant-email {
    color: rgba(16, 24, 32, 0.62);
    font-family: var(--font-mono);
  }

  .delete-participant {
    width: 44px;
    height: 44px;
    color: rgba(16, 24, 32, 0.55);
  }

  @media (hover: hover) {
    .delete-participant:hover:not(:disabled) {
      color: #7a1018;
      background: rgba(179, 32, 46, 0.1);
      border-color: rgba(179, 32, 46, 0.26);
    }
  }

  .status-pill {
    display: inline-flex;
    flex: none;
    align-items: center;
    gap: 0.25rem;
    min-height: 24px;
    padding: 0.1rem 0.5rem;
    border: 1px solid transparent;
    border-radius: var(--r-pill);
    font-size: 0.64rem;
    font-weight: 700;
    white-space: nowrap;
  }

  .status-pill.unconfirmed {
    color: var(--amber-700);
    background: rgba(242, 193, 78, 0.24);
    border-color: rgba(138, 90, 0, 0.3);
  }

  .status-pill.confirmed {
    color: var(--pine-700);
    background: rgba(47, 122, 94, 0.14);
    border-color: rgba(31, 90, 70, 0.3);
  }

  .status-pill.assigned {
    color: var(--cranberry-700);
    background: rgba(179, 32, 46, 0.12);
    border-color: rgba(179, 32, 46, 0.3);
  }

  /* Overlays: tarjetas de papel con sello de lacre. ------------ */

  .password-gate {
    z-index: var(--z-overlay-backdrop);
    background: rgba(6, 12, 20, 0.84);
    backdrop-filter: none;
    -webkit-backdrop-filter: none;
  }

  .recovery-gate {
    z-index: var(--z-overlay-nested);
  }

  .password-gate-card {
    color: var(--ink-900);
    background: linear-gradient(180deg, #fffaf0 0%, var(--cream-200) 100%);
    border: 1px solid rgba(16, 24, 32, 0.2);
    box-shadow: 0 30px 80px rgba(0, 0, 0, 0.55);
  }

  .gate-mark {
    color: var(--cream-100);
    background:
      radial-gradient(circle at 32% 28%, rgba(255, 255, 255, 0.22), transparent 58%),
      linear-gradient(145deg, var(--cranberry-600), var(--cranberry-700));
    border: 1px dashed rgba(255, 246, 232, 0.5);
    border-radius: 50%;
  }

  .password-gate-card h3 {
    color: var(--ink-900);
  }

  .gate-copy {
    color: rgba(16, 24, 32, 0.72);
  }

  .gate-link {
    color: var(--cranberry-700);
  }

  .inline-error {
    color: #7a1018;
  }

  .delete-confirm-btn {
    color: var(--cream-100);
    background: linear-gradient(180deg, var(--cranberry-600), var(--cranberry-700));
    border-color: rgba(122, 16, 24, 0.5);
  }

  @media (hover: hover) {
    .delete-confirm-btn:hover:not(:disabled) {
      background: linear-gradient(180deg, var(--cranberry-700), #8f1a26);
    }
  }

  /* Disparador: tarjeta de visita colgada. -------------------- */

  .admin-trigger {
    min-height: 44px;
    padding: 0.4rem 0.75rem;
    color: var(--ink-900);
    background: linear-gradient(180deg, #fffaf0 0%, var(--cream-200) 100%);
    border: 1px solid rgba(16, 24, 32, 0.3);
    border-radius: var(--r-sm);
    box-shadow: var(--shadow-paper);
  }

  .admin-trigger :global(svg) {
    color: var(--cranberry-700);
  }

  @media (hover: hover) {
    .admin-trigger:hover {
      color: var(--ink-900);
      background: linear-gradient(180deg, #fffdf8 0%, #f7ecd8 100%);
      border-color: rgba(16, 24, 32, 0.55);
    }
  }

  .close-button {
    width: 44px;
    height: 44px;
  }

  .code-input {
    font-family: var(--font-mono);
  }

  .success-mark {
    color: var(--cream-100);
    background: linear-gradient(145deg, var(--pine-500), var(--pine-700));
    border: 1px dashed rgba(255, 246, 232, 0.5);
    border-radius: 50%;
  }

  @media (max-width: 420px) {
    .admin-trigger {
      width: 44px;
      min-height: 44px;
    }
  }
</style>
