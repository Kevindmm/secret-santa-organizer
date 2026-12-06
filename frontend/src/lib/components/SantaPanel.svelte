<!-- frontend/src/lib/components/SantaPanel.svelte -->
<script lang="ts">
  import { tick, untrack } from 'svelte';
  import type { Action } from 'svelte/action';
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
  import {
    apiJson,
    apiJsonOrNull,
    gamesApi,
    type AssignmentResult,
    type ParticipantDTO,
    type ParticipantListResponse
  } from '$lib/api';
  import InviteShare from '$lib/components/InviteShare.svelte';
  import { t } from '$lib/i18n/index.svelte.js';

  interface Props {
    /** Called once the draw finished, with the code of the game that was drawn. */
    onAssigned?: (gameCode: string) => void;
    /** Called once the whole game was deleted. */
    onDeleted?: (gameCode: string) => void;
  }

  interface AdminError {
    key: string;
    params?: Record<string, string | number>;
  }

  type DeleteRequest =
    | { kind: 'participant'; participant: ParticipantDTO }
    | { kind: 'game' };

  type EmailStatus = 'unknown' | 'all' | 'partial' | 'none';

  let { onAssigned, onDeleted }: Props = $props();

  // Admin panel state
  let showAdminPanel = $state(false);
  let adminGameCode = $state('');
  let adminLoading = $state(false);
  let adminError = $state<AdminError | null>(null);
  let adminSuccess = $state(false);
  /** 'unknown' when the server did not report delivery counts (older deploy). */
  let emailStatus = $state<EmailStatus>('unknown');
  /** Number of assignment emails the backend could actually hand to Brevo. */
  let emailsDispatched = $state(0);
  /** Number of participants in the game that was drawn. */
  let emailRecipients = $state(0);
  let participants = $state<ParticipantDTO[]>([]);
  let loadingParticipants = $state(false);
  let closeTimer = $state.raw<ReturnType<typeof setTimeout> | undefined>(undefined);
  let participantsController = $state.raw<AbortController | undefined>(undefined);
  let participantsRequestId = $state.raw(0);
  /** Element that opened the panel, so focus can return to it on close. */
  let triggerElement = $state.raw<HTMLElement | null>(null);
  let sheetElement = $state.raw<HTMLElement | null>(null);
  let deleteGateElement = $state.raw<HTMLElement | null>(null);
  let drawGateElement = $state.raw<HTMLElement | null>(null);
  let recoveryGateElement = $state.raw<HTMLElement | null>(null);
  /** Buttons that opened the current password gate, for focus restoration. */
  let drawGateTrigger = $state.raw<HTMLElement | null>(null);
  let deleteGateTrigger = $state.raw<HTMLElement | null>(null);
  let deleteRequest = $state<DeleteRequest | null>(null);
  let deletePassword = $state('');
  let deletePasswordError = $state<string | null>(null);
  let validatingDelete = $state(false);
  let drawPasswordOpen = $state(false);
  let drawPassword = $state('');
  let drawPasswordError = $state<string | null>(null);
  let passwordRequired = $state(false);
  let recoveryAvailable = $state(false);
  let recoveryOpen = $state(false);
  let recoveryEmail = $state('');
  let recoverySent = $state(false);
  let recoveryError = $state<string | null>(null);
  let requestingRecovery = $state(false);
  let deletingParticipantId = $state<number | null>(null);
  let deletingGame = $state(false);

  // Every game code has exactly 8 characters (for example B5CFA447).
  const GAME_CODE_LENGTH = 8;
  let lastLoadedCode = $state.raw('');

  // Game code as typed, normalized for the API.
  const normalizedAdminCode = $derived(adminGameCode.trim().toUpperCase());

  // Only confirmed participants enter the draw.
  const confirmedParticipants = $derived(
    participants.filter((participant) => participant.confirmed !== false)
  );

  // Name shown in the delete gate, empty for a whole-game deletion.
  const deleteTargetName = $derived(
    deleteRequest && deleteRequest.kind === 'participant'
      ? deleteRequest.participant.name || ''
      : ''
  );

  // Fetch participants for a game
  async function fetchParticipants(gameCode: string): Promise<void> {
    if (!gameCode.trim()) return;

    const requestId = ++participantsRequestId;
    participantsController?.abort();
    const controller = new AbortController();
    participantsController = controller;
    const timeoutId = setTimeout(() => controller.abort(), 12000);

    loadingParticipants = true;

    try {
      const response = await gamesApi.participants(gameCode.toUpperCase(), controller.signal);

      if (requestId !== participantsRequestId) return;

      if (!response.ok) {
        participants = [];
        passwordRequired = false;
        recoveryAvailable = false;
        return;
      }

      const data = await apiJson<ParticipantListResponse | ParticipantDTO[]>(response);
      if (requestId !== participantsRequestId) return;

      if (Array.isArray(data)) {
        // Older deploys answered with a bare list.
        participants = data;
        passwordRequired = false;
        recoveryAvailable = false;
      } else {
        participants = data.participants ?? [];
        passwordRequired = data.passwordRequired === true;
        recoveryAvailable = data.recoveryAvailable === true;
      }
    } catch {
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

  // While the code is incomplete, forget the last loaded code so that reaching
  // the full length always triggers one request.
  $effect(() => {
    const code = normalizedAdminCode;

    if (code.length < GAME_CODE_LENGTH) {
      untrack(() => {
        lastLoadedCode = '';
      });
      return;
    }

    if (code === untrack(() => lastLoadedCode)) return;

    untrack(() => {
      lastLoadedCode = code;
    });

    // Do not keep the previous game's participants or password flags while the
    // new request is in flight.
    participants = [];
    passwordRequired = false;
    recoveryAvailable = false;
    drawPasswordOpen = false;
    recoveryOpen = false;
    void fetchParticipants(code);
  });

  // Opening the panel must refresh the list even when the code did not change,
  // for example right after joining a game in the same session. Only a complete
  // code is queried.
  function openAdminPanel(): void {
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
    void tick().then(() => {
      const firstField = sheetElement?.querySelector('input');
      if (firstField instanceof HTMLElement) firstField.focus();
      else sheetElement?.focus();
    });

    if (code.length !== GAME_CODE_LENGTH) {
      lastLoadedCode = '';
      return;
    }

    lastLoadedCode = code;
    void fetchParticipants(code);
  }

  // Format email for display (partially masked)
  function formatEmail(email: string | undefined): string {
    // The backend already returns the masked email (e.g. an***@domain.com).
    return email || '';
  }

  function initial(name: string | undefined): string {
    return (name || '?').trim().charAt(0).toUpperCase() || '?';
  }

  function requestDrawConfirmation(trigger: HTMLElement | null): void {
    if (confirmedParticipants.length < 3 || adminLoading) return;

    drawGateTrigger = trigger;
    deleteRequest = null;
    deletePassword = '';
    deletePasswordError = null;
    adminError = null;

    // Legacy games have no organizer password, so the draw runs directly.
    if (!passwordRequired) {
      void assignSecretSantas('');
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

  function cancelDrawPassword(): void {
    if (adminLoading) return;
    drawPasswordOpen = false;
    drawPassword = '';
    drawPasswordError = null;
    recoveryOpen = false;
    recoveryEmail = '';
    recoverySent = false;
    recoveryError = null;

    // Devolver el foco al botón que abrió la capa.
    void tick().then(() => {
      const target = drawGateTrigger;
      drawGateTrigger = null;
      if (target && document.contains(target)) target.focus();
    });
  }

  function openRecovery(): void {
    recoveryOpen = true;
    recoveryEmail = '';
    recoverySent = false;
    recoveryError = null;
  }

  function backFromRecovery(): void {
    if (requestingRecovery) return;
    recoveryOpen = false;
    recoveryError = null;
    recoverySent = false;

    // The recovery layer is gone; put focus back inside the gate underneath.
    void tick().then(() => {
      const layer = deleteRequest ? deleteGateElement : drawGateElement;
      const field = layer?.querySelector('input');
      if (field instanceof HTMLElement) field.focus();
      else layer?.focus();
    });
  }

  async function requestPasswordReset(): Promise<void> {
    if (!normalizedAdminCode || requestingRecovery) return;

    const email = recoveryEmail.trim();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      recoveryError = 'santa.recoveryEmailInvalid';
      return;
    }

    requestingRecovery = true;
    recoveryError = null;

    try {
      const response = await gamesApi.requestPasswordReset(normalizedAdminCode, { email });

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
  async function assignSecretSantas(password: string): Promise<void> {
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

    try {
      const response = await gamesApi.assign(gameCode, password);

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

      const result = await apiJsonOrNull<AssignmentResult>(response);
      if (
        result &&
        Number.isFinite(result.emailsDispatched) &&
        Number.isFinite(result.participants)
      ) {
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
        onAssigned?.(gameCode);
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
  function closePanel(): void {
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
    void tick().then(() => {
      const target = triggerElement;
      triggerElement = null;
      if (target && document.contains(target)) target.focus();
    });
  }

  function deleteErrorMessage(status: number): string {
    if (status === 404) return 'santa.deleteErrNotFound';
    if (status === 409) return 'santa.deleteErrDrawn';
    if (status === 429) return 'santa.deleteErrRateLimit';
    return 'santa.deleteErrGeneric';
  }

  function requestParticipantDelete(
    participant: ParticipantDTO,
    trigger: HTMLElement | null
  ): void {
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

  function requestGameDelete(trigger: HTMLElement | null): void {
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

  function cancelDelete(): void {
    if (validatingDelete) return;
    deleteRequest = null;
    deletePassword = '';
    deletePasswordError = null;

    // Devolver el foco al botón que abrió la capa.
    void tick().then(() => {
      const target = deleteGateTrigger;
      deleteGateTrigger = null;
      if (target && document.contains(target)) target.focus();
    });
  }

  async function submitDelete(): Promise<void> {
    if (!deleteRequest || !normalizedAdminCode) return;

    const password = deletePassword;

    if (deleteRequest.kind === 'participant') {
      await deleteParticipant(deleteRequest.participant, password);
    } else {
      await deleteGame(password);
    }
  }

  async function deleteParticipant(
    participant: ParticipantDTO,
    password: string
  ): Promise<void> {
    if (!participant?.id || !normalizedAdminCode) return;

    validatingDelete = true;
    deletingParticipantId = participant.id;
    adminError = null;
    deletePasswordError = null;

    try {
      const response = await gamesApi.deleteParticipant(
        normalizedAdminCode,
        participant.id,
        password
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

  async function deleteGame(password: string): Promise<void> {
    if (!normalizedAdminCode) return;

    validatingDelete = true;
    deletingGame = true;
    adminError = null;
    deletePasswordError = null;

    try {
      const response = await gamesApi.deleteGame(normalizedAdminCode, password);

      if (!response.ok) {
        deletePasswordError =
          response.status === 403
            ? 'santa.errWrongPassword'
            : deleteErrorMessage(response.status);
        return;
      }

      onDeleted?.(normalizedAdminCode);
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
  function topLayer(): HTMLElement | null {
    if (recoveryOpen) return recoveryGateElement;
    if (deleteRequest) return deleteGateElement;
    if (drawPasswordOpen) return drawGateElement;
    return sheetElement;
  }

  function handleKeydown(event: KeyboardEvent): void {
    if (!showAdminPanel) return;

    if (event.key === 'Tab') {
      const layer = topLayer();
      if (!layer) return;

      const items = Array.from(layer.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)).filter(
        (element) => element.getClientRects().length > 0
      );

      if (items.length === 0) {
        event.preventDefault();
        layer.focus();
        return;
      }

      const first = items[0];
      const last = items[items.length - 1];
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
  function handleWindowFocus(): void {
    if (showAdminPanel && normalizedAdminCode.length === GAME_CODE_LENGTH && !loadingParticipants) {
      void fetchParticipants(normalizedAdminCode);
    }
  }

  /** Close a layer only when the click landed on its own backdrop. */
  function onBackdropClick(event: MouseEvent, action: () => void): void {
    if (event.target === event.currentTarget) action();
  }

  const focusOnMount: Action<HTMLInputElement> = (node) => {
    node.focus();
  };

  /**
   * The header has backdrop-filter, which creates a containing block for
   * position: fixed. Move the modal to the body so it anchors to the viewport.
   */
  const portal: Action<HTMLElement> = (node) => {
    document.body.appendChild(node);

    return {
      destroy() {
        node.remove();
      }
    };
  };

  // After the reset request the email field is gone; keep focus inside the
  // recovery card so the confirmation is announced from a focused dialog.
  $effect(() => {
    if (recoveryOpen && recoverySent) {
      void tick().then(() => recoveryGateElement?.focus());
    }
  });

  // Lock the page behind the sheet. The class on <html> also pauses the
  // ambient snow animation while the panel is open. The shell becomes inert so
  // keyboard and screen readers stay inside the dialog; the sheet is portaled
  // to <body>, so it is not affected.
  $effect(() => {
    if (typeof document === 'undefined') return;

    const open = showAdminPanel;
    document.documentElement.classList.toggle('modal-open', open);
    document.body.style.overflow = open ? 'hidden' : '';

    const shell = document.querySelector('.christmas-layout');
    if (shell) {
      if (open) shell.setAttribute('inert', '');
      else shell.removeAttribute('inert');
    }
  });

  // Release the pending request and the auto-close timer when the panel goes
  // away for good.
  $effect(() => {
    return () => {
      untrack(() => {
        participantsController?.abort();
        clearTimeout(closeTimer);
      });
    };
  });
</script>

<svelte:window onkeydown={handleKeydown} onfocus={handleWindowFocus} />

<!-- Admin trigger -->
<button
  class="admin-trigger"
  type="button"
  onclick={openAdminPanel}
  title={t('santa.triggerTitle')}
  aria-haspopup="dialog"
  aria-label={t('santa.triggerAria')}
>
  <Sparkles size={17} strokeWidth={1.9} aria-hidden="true" />
  <span class="trigger-label">{t('santa.triggerLabel')}</span>
</button>

<!-- Admin panel modal -->
{#if showAdminPanel}
  <div
    class="sheet-backdrop"
    role="presentation"
    use:portal
    onclick={(event) => onBackdropClick(event, closePanel)}
  >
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
          <p class="eyebrow">{t('santa.eyebrow')}</p>
          <h2 id="santa-title">{t('santa.title')}</h2>
          <p class="sheet-subtitle">{t('santa.subtitle')}</p>
        </div>

        <button
          class="btn btn-ghost btn-icon close-button"
          type="button"
          onclick={closePanel}
          aria-label={t('santa.closeAria')}
        >
          <X size={20} aria-hidden="true" />
        </button>
      </div>

      {#if adminSuccess}
        <div class="success-message" role="status">
          <span class="success-mark" aria-hidden="true">
            <Stamp size={30} strokeWidth={1.9} />
          </span>
          <h3>{t('santa.successTitle')}</h3>
          <p class="success-lede">
            {t('santa.successLede')}
          </p>

          <div class="mail-notice" class:is-warning={emailStatus === 'partial' || emailStatus === 'none'}>
            <Mail size={19} aria-hidden="true" />
            <div>
              {#if emailStatus === 'partial'}
                <strong>
                  {t('santa.emailPartialTitle', { sent: emailsDispatched, total: emailRecipients })}
                </strong>
                <span>
                  {t('santa.emailPartialBody')}
                </span>
              {:else if emailStatus === 'none'}
                <strong>{t('santa.emailNoneTitle')}</strong>
                <span>
                  {t('santa.emailNoneBody')}
                </span>
              {:else if emailStatus === 'all'}
                <strong>{t('santa.emailAllTitle')}</strong>
                <span>
                  {t('santa.emailAllBody', { count: emailRecipients })}
                </span>
              {:else}
                <strong>{t('santa.emailAllTitle')}</strong>
                <span>
                  {t('santa.emailUnknownBody')}
                </span>
              {/if}
            </div>
          </div>

          <div class="sheet-progress" aria-hidden="true"></div>
          <p class="note">{t('santa.autoClose')}</p>

          <button type="button" class="btn btn-secondary btn-block" onclick={closePanel}>
            {t('santa.closePanel')}
          </button>
        </div>
      {:else}
        <div class="admin-form">
          {#if adminError}
            <div class="alert alert-error admin-error" role="alert">
              <AlertCircle size={17} aria-hidden="true" />
              <span>{t(adminError.key, adminError.params)}</span>
            </div>
          {/if}

          <div class="field">
            <label class="field-label" for="adminGameCode">{t('santa.gameCodeLabel')}</label>
            <div class="input-wrap">
              <KeyRound class="input-icon" size={18} aria-hidden="true" />
              <input
                id="adminGameCode"
                class="input code-input"
                type="text"
                bind:value={adminGameCode}
                placeholder={t('santa.gameCodePlaceholder')}
                required
                maxlength="8"
                autocomplete="off"
                autocapitalize="characters"
                spellcheck="false"
                disabled={adminLoading}
              />
            </div>
            <p class="field-hint">
              {t('santa.gameCodeHint')}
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
                  {t('santa.participants')}
                </h3>

                <div class="section-tools">
                  {#if !loadingParticipants}
                    <span class="chip chip-gold count-chip">{participants.length}</span>
                  {/if}

                  <button
                    type="button"
                    class="refresh-button"
                    onclick={() => fetchParticipants(normalizedAdminCode)}
                    disabled={loadingParticipants || normalizedAdminCode.length !== GAME_CODE_LENGTH}
                    aria-label={t('santa.refresh')}
                    title={t('santa.refresh')}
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
                  <p>{t('santa.loadingParticipants')}</p>
                </div>
              {:else if participants.length === 0}
                <div class="empty-state">
                  <UserX size={24} aria-hidden="true" />
                  <p>{t('santa.emptyTitle')}</p>
                  <span>{t('santa.emptyBody')}</span>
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
                          {participant.name || t('santa.noName')}
                        </span>
                        <span class="participant-email">
                          {formatEmail(participant.email)}
                        </span>
                      </span>

                      {#if participant.confirmed === false}
                        <span class="status-pill unconfirmed" title={t('santa.unconfirmedTitle')}>
                          <MailOpen size={13} aria-hidden="true" />
                          {t('santa.unconfirmed')}
                        </span>
                      {:else if participant.assigned}
                        <span class="status-pill assigned">
                          <Stamp size={13} aria-hidden="true" />
                          {t('santa.assigned')}
                        </span>
                      {:else}
                        <span class="status-pill confirmed">
                          <MailCheck size={13} aria-hidden="true" />
                          {t('santa.confirmed')}
                        </span>
                      {/if}

                      {#if !participant.assigned}
                        <button
                          type="button"
                          class="delete-participant"
                          onclick={(event) => requestParticipantDelete(participant, event.currentTarget)}
                          disabled={deletingParticipantId === participant.id || deletingGame}
                          aria-label={t('santa.deleteParticipantAria', {
                            name: participant.name || t('santa.participantFallback')
                          })}
                          title={t('santa.deleteParticipantTitle')}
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
                    <span>{t('santa.total')}</span>
                    <strong>{participants.length}</strong>
                  </div>
                  <div>
                    <span>{t('santa.confirmedCount')}</span>
                    <strong>{confirmedParticipants.length}</strong>
                  </div>
                  <div>
                    <span>{t('santa.unconfirmedCount')}</span>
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
              <h4>{t('santa.requirementsTitle')}</h4>
            </div>
            <ul>
              <li><Check size={14} aria-hidden="true" /> {t('santa.requirement1')}</li>
              <li><Check size={14} aria-hidden="true" /> {t('santa.requirement2')}</li>
              <li><Check size={14} aria-hidden="true" /> {t('santa.requirement3')}</li>
              {#if passwordRequired}
                <li><Check size={14} aria-hidden="true" /> {t('santa.requirementPassword')}</li>
              {/if}
            </ul>
            <p class="note">
              {t('santa.requirementsNote')}
            </p>
          </div>

          <div class="action-buttons">
            <button
              type="button"
              class="btn btn-primary btn-block"
              onclick={(event) => requestDrawConfirmation(event.currentTarget)}
              disabled={adminLoading ||
                deletingGame ||
                !adminGameCode.trim() ||
                confirmedParticipants.length < 3}
            >
              {#if adminLoading}
                <span class="spinner" aria-hidden="true"></span>
                <span>{t('santa.drawing')}</span>
              {:else}
                <Shuffle size={18} aria-hidden="true" />
                <span>{t('santa.drawButton')}</span>
              {/if}
            </button>

            <button
              type="button"
              class="btn btn-secondary btn-block"
              onclick={closePanel}
              disabled={adminLoading}
            >
              {t('santa.cancel')}
            </button>
          </div>

          {#if normalizedAdminCode.length === GAME_CODE_LENGTH}
            <div class="danger-zone">
              <div class="danger-copy">
                <strong>{t('santa.dangerTitle')}</strong>
                <span>{t('santa.dangerCopy')}</span>
              </div>
              <button
                type="button"
                class="delete-game-btn"
                onclick={(event) => requestGameDelete(event.currentTarget)}
                disabled={adminLoading || deletingGame}
              >
                {#if deletingGame}
                  <span class="mini-spinner" aria-hidden="true"></span>
                  {t('santa.deleting')}
                {:else}
                  <Trash2 size={15} aria-hidden="true" />
                  {t('santa.deleteGame')}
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
      <div
        class="password-gate"
        role="presentation"
        onclick={(event) => onBackdropClick(event, cancelDelete)}
      >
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
          <h3 id="delete-gate-title">{t('santa.gateTitle')}</h3>
          <p class="gate-copy">
            {#if deleteRequest.kind === 'participant'}
              {t('santa.gateParticipant', {
                name: deleteTargetName || t('santa.gateParticipantFallback')
              })}
            {:else}
              {t('santa.gateGame', { code: normalizedAdminCode })}
            {/if}
          </p>

          <form onsubmit={(event) => { event.preventDefault(); void submitDelete(); }}>
            <div class="field">
              <label class="field-label" for="deletePassword">{t('santa.deletePasswordLabel')}</label>
              <div class="input-wrap">
                <KeyRound class="input-icon" size={18} aria-hidden="true" />
                <input
                  id="deletePassword"
                  class="input"
                  type="password"
                  bind:value={deletePassword}
                  oninput={() => (deletePasswordError = null)}
                  maxlength="128"
                  autocomplete="current-password"
                  disabled={validatingDelete}
                  use:focusOnMount
                />
              </div>
              <p class="field-hint">
                {t('santa.deletePasswordHint')}
              </p>
              {#if deletePasswordError}
                <p class="inline-error" role="alert">{t(deletePasswordError)}</p>
              {/if}
            </div>

            {#if recoveryAvailable}
              <button type="button" class="gate-link" onclick={openRecovery}>
                {t('santa.forgotPassword')}
              </button>
            {/if}

            <div class="confirm-actions">
              <button
                type="button"
                class="btn btn-secondary"
                onclick={cancelDelete}
                disabled={validatingDelete}
              >
                {t('santa.cancel')}
              </button>
              <button type="submit" class="delete-confirm-btn" disabled={validatingDelete}>
                {#if validatingDelete}
                  <span class="mini-spinner" aria-hidden="true"></span>
                  {t('santa.eliminating')}
                {:else}
                  <Trash2 size={15} aria-hidden="true" />
                  {t('santa.delete')}
                {/if}
              </button>
            </div>
          </form>
        </div>
      </div>
    {/if}

    {#if drawPasswordOpen && !recoveryOpen}
      <div
        class="password-gate"
        role="presentation"
        onclick={(event) => onBackdropClick(event, cancelDrawPassword)}
      >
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

          <h3 id="draw-gate-title">{t('santa.drawPasswordTitle')}</h3>
          <p class="gate-copy">{t('santa.drawPasswordCopy')}</p>
          <form onsubmit={(event) => { event.preventDefault(); void assignSecretSantas(drawPassword); }}>
            <div class="field">
              <label class="field-label" for="drawPassword">
                {t('santa.deletePasswordLabel')}
              </label>
              <div class="input-wrap">
                <KeyRound class="input-icon" size={18} aria-hidden="true" />
                <input
                  id="drawPassword"
                  class="input"
                  type="password"
                  bind:value={drawPassword}
                  oninput={() => (drawPasswordError = null)}
                  maxlength="128"
                  autocomplete="current-password"
                  disabled={adminLoading}
                  aria-label={t('santa.drawPasswordAria')}
                  use:focusOnMount
                />
              </div>
              {#if drawPasswordError}
                <p class="inline-error" role="alert">{t(drawPasswordError)}</p>
              {/if}
            </div>

            {#if recoveryAvailable}
              <button type="button" class="gate-link" onclick={openRecovery}>
                {t('santa.forgotPassword')}
              </button>
            {/if}

            <div class="confirm-actions">
              <button
                type="button"
                class="btn btn-secondary"
                onclick={cancelDrawPassword}
                disabled={adminLoading}
              >
                {t('santa.cancel')}
              </button>
              <button type="submit" class="btn btn-primary" disabled={adminLoading || !drawPassword}>
                {#if adminLoading}
                  <span class="spinner" aria-hidden="true"></span>
                  <span>{t('santa.drawing')}</span>
                {:else}
                  <Shuffle size={17} aria-hidden="true" />
                  <span>{t('santa.draw')}</span>
                {/if}
              </button>
            </div>
          </form>
        </div>
      </div>
    {/if}

    {#if recoveryOpen}
      <div
        class="password-gate recovery-gate"
        role="presentation"
        onclick={(event) => onBackdropClick(event, backFromRecovery)}
      >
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

          <h3 id="recovery-gate-title">{t('santa.recoveryTitle')}</h3>

          {#if recoverySent}
            <p class="gate-copy">{t('santa.recoverySent')}</p>
            <div class="confirm-actions single-action">
              <button type="button" class="btn btn-secondary" onclick={backFromRecovery}>
                {t('santa.backToDraw')}
              </button>
            </div>
          {:else}
            <p class="gate-copy">{t('santa.recoveryCopy')}</p>
            <form onsubmit={(event) => { event.preventDefault(); void requestPasswordReset(); }}>
              <div class="field">
                <label class="field-label" for="recoveryEmail">
                  {t('santa.recoveryEmailLabel')}
                </label>
                <div class="input-wrap">
                  <Mail class="input-icon" size={18} aria-hidden="true" />
                  <input
                    id="recoveryEmail"
                    class="input"
                    type="email"
                    bind:value={recoveryEmail}
                    oninput={() => (recoveryError = null)}
                    placeholder={t('santa.recoveryEmailPlaceholder')}
                    required
                    maxlength="255"
                    autocomplete="email"
                    disabled={requestingRecovery}
                    use:focusOnMount
                  />
                </div>
                {#if recoveryError}
                  <p class="inline-error" role="alert">{t(recoveryError)}</p>
                {/if}
              </div>

              <div class="confirm-actions">
                <button
                  type="button"
                  class="btn btn-secondary"
                  onclick={backFromRecovery}
                  disabled={requestingRecovery}
                >
                  {t('santa.backToDraw')}
                </button>
                <button
                  type="submit"
                  class="btn btn-primary"
                  disabled={requestingRecovery || !recoveryEmail.trim()}
                >
                  {#if requestingRecovery}
                    <span class="spinner" aria-hidden="true"></span>
                    <span>{t('santa.recoverySending')}</span>
                  {:else}
                    <Mail size={16} aria-hidden="true" />
                    <span>{t('santa.recoverySubmit')}</span>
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
    min-height: 44px;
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
