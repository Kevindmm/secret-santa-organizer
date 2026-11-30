<!-- frontend/src/lib/components/SantaPanel.svelte -->
<script>
  import { createEventDispatcher, onDestroy } from 'svelte';
  import {
    AlertCircle,
    Check,
    Clock,
    Info,
    KeyRound,
    Mail,
    RefreshCw,
    Shuffle,
    Sparkles,
    Trash2,
    UserX,
    Users,
    X
  } from 'lucide-svelte';
  import { API_URL } from '$lib/config';

  const dispatch = createEventDispatcher();

  /**
   * @typedef {{ id?: number, name?: string, email?: string, assigned?: boolean, confirmed?: boolean }} Participant
   */

  // Admin panel state
  let showAdminPanel = false;
  let adminGameCode = '';
  let adminLoading = false;
  /** @type {string | null} */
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
  /** @type {{ kind: 'participant', participant: Participant } | { kind: 'game' } | null} */
  let deleteRequest = null;
  let deletePassword = '';
  /** @type {string | null} */
  let deletePasswordError = null;
  let validatingDelete = false;
  let drawConfirmationOpen = false;
  let drawConfirmation = '';
  /** @type {string | null} */
  let drawConfirmationError = null;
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
      const response = await fetch(
        `${API_URL}/api/games/${gameCode.toUpperCase()}/participants`,
        { signal: controller.signal }
      );

      if (requestId !== participantsRequestId) return;

      if (!response.ok) {
        participants = [];
        return;
      }

      const data = await response.json();
      if (requestId !== participantsRequestId) return;
      participants = data.participants || data || [];
    } catch (error) {
      if (requestId === participantsRequestId) {
        participants = [];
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

  $: if (normalizedAdminCode.length >= 3) {
    fetchParticipants(normalizedAdminCode);
  }

  // Only confirmed participants enter the draw.
  $: confirmedParticipants = participants.filter((participant) => participant.confirmed !== false);

  /** @param {string} code */
  function readStoredPassword(code) {
    if (!code) return '';
    try {
      return localStorage.getItem(`ss-admin-${code}`) || '';
    } catch {
      return '';
    }
  }

  /** @param {string} code @param {string} password */
  function storePassword(code, password) {
    if (!code) return;
    try {
      if (password) {
        localStorage.setItem(`ss-admin-${code}`, password);
      } else {
        localStorage.removeItem(`ss-admin-${code}`);
      }
    } catch {
      // Private browsing or a full quota: the password still works if typed.
    }
  }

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

  function requestDrawConfirmation() {
    if (confirmedParticipants.length < 3 || adminLoading) return;

    deleteRequest = null;
    deletePassword = '';
    deletePasswordError = null;
    drawConfirmationOpen = true;
    drawConfirmation = '';
    drawConfirmationError = null;
    adminError = null;
  }

  function cancelDrawConfirmation() {
    if (adminLoading) return;
    drawConfirmationOpen = false;
    drawConfirmation = '';
    drawConfirmationError = null;
  }

  function confirmDraw() {
    const answer = drawConfirmation.trim().toLowerCase();
    if (answer !== 'confirmo' && answer !== 'acepto') {
      drawConfirmationError = 'Confirmación incorrecta. Escribe CONFIRMO o ACEPTO.';
      return;
    }

    drawConfirmationOpen = false;
    drawConfirmation = '';
    drawConfirmationError = null;
    assignSecretSantas();
  }

  // Run the draw. The API no longer asks for the organizer password.
  async function assignSecretSantas() {
    if (!adminGameCode.trim()) {
      adminError = 'Ingresa el código del juego';
      return;
    }

    adminLoading = true;
    adminError = null;
    emailStatus = 'unknown';
    emailsDispatched = 0;
    emailRecipients = 0;

    const gameCode = adminGameCode.toUpperCase();

    try {
      const response = await fetch(`${API_URL}/api/games/${gameCode}/assign`, {
        method: 'POST'
      });

      if (!response.ok) {
        if (response.status === 404) {
          adminError = 'Juego no encontrado';
        } else if (response.status === 400) {
          adminError = 'Se necesitan al menos 3 participantes con el email confirmado';
        } else if (response.status === 409) {
          adminError = 'El sorteo ya se hizo para este juego';
        } else if (response.status === 429) {
          adminError = 'Demasiados intentos. Espera un minuto antes de volver a sortear.';
        } else {
          adminError = 'Error al asignar amigos secretos';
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

      adminSuccess = true;

      closeTimer = setTimeout(() => {
        dispatch('assigned', { gameCode });
        showAdminPanel = false;
        adminSuccess = false;
        adminGameCode = '';
        participants = [];
      }, 10000);
    } catch {
      adminError = 'No se pudo conectar con el servidor. Inténtalo de nuevo.';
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
    drawConfirmationOpen = false;
    drawConfirmation = '';
    drawConfirmationError = null;
    deletingParticipantId = null;
    deletingGame = false;
    loadingParticipants = false;
  }

  /** @param {number} status */
  function deleteErrorMessage(status) {
    if (status === 404) return 'El juego o el participante ya no existe.';
    if (status === 409) return 'El sorteo ya se hizo: no se puede eliminar nada.';
    if (status === 429) return 'Demasiados intentos. Espera un minuto.';
    return 'No se pudo completar la operación.';
  }

  /** @param {Participant} participant */
  function requestParticipantDelete(participant) {
    if (!participant?.id || !normalizedAdminCode || participant.assigned) return;

    adminError = null;
    drawConfirmationOpen = false;
    drawConfirmation = '';
    drawConfirmationError = null;
    deleteRequest = { kind: 'participant', participant };
    deletePassword = readStoredPassword(normalizedAdminCode);
    deletePasswordError = null;
  }

  function requestGameDelete() {
    if (!normalizedAdminCode || deletingGame) return;

    adminError = null;
    drawConfirmationOpen = false;
    drawConfirmation = '';
    drawConfirmationError = null;
    deleteRequest = { kind: 'game' };
    deletePassword = readStoredPassword(normalizedAdminCode);
    deletePasswordError = null;
  }

  function cancelDelete() {
    if (validatingDelete) return;
    deleteRequest = null;
    deletePassword = '';
    deletePasswordError = null;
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
      const response = await fetch(
        `${API_URL}/api/games/${normalizedAdminCode}/participants/${participant.id}`,
        { method: 'DELETE', headers: { 'X-Game-Password': password } }
      );

      if (!response.ok) {
        deletePasswordError =
          response.status === 403
            ? 'Contraseña incorrecta. Inténtalo de nuevo.'
            : deleteErrorMessage(response.status);
        return;
      }

      storePassword(normalizedAdminCode, password);
      deleteRequest = null;
      deletePassword = '';
      await fetchParticipants(normalizedAdminCode);
    } catch {
      deletePasswordError = 'No se pudo conectar con el servidor. Inténtalo de nuevo.';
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
      const response = await fetch(`${API_URL}/api/games/${normalizedAdminCode}`, {
        method: 'DELETE',
        headers: { 'X-Game-Password': password }
      });

      if (!response.ok) {
        deletePasswordError =
          response.status === 403
            ? 'Contraseña incorrecta. Inténtalo de nuevo.'
            : deleteErrorMessage(response.status);
        return;
      }

      storePassword(normalizedAdminCode, '');
      dispatch('deleted', { gameCode: normalizedAdminCode });
      closePanel();
    } catch {
      deletePasswordError = 'No se pudo conectar con el servidor. Inténtalo de nuevo.';
    } finally {
      deletingGame = false;
      validatingDelete = false;
    }
  }

  /** @param {KeyboardEvent} event */
  function handleKeydown(event) {
    if (event.key !== 'Escape' || !showAdminPanel) return;
    if (deleteRequest) {
      cancelDelete();
      return;
    }
    if (drawConfirmationOpen) {
      cancelDrawConfirmation();
      return;
    }
    closePanel();
  }

  // Refresh when the tab regains focus, so confirmations made meanwhile show up.
  function handleWindowFocus() {
    if (showAdminPanel && normalizedAdminCode.length >= 3 && !loadingParticipants) {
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

  // Lock the page behind the sheet. The class on <html> also pauses the
  // ambient snow animation while the panel is open.
  $: if (typeof document !== 'undefined') {
    document.documentElement.classList.toggle('modal-open', showAdminPanel);
    document.body.style.overflow = showAdminPanel ? 'hidden' : '';
  }

  onDestroy(() => {
    participantsController?.abort();
    clearTimeout(closeTimer);
    if (typeof document !== 'undefined') {
      document.documentElement.classList.remove('modal-open');
      document.body.style.overflow = '';
    }
  });
</script>

<svelte:window on:keydown={handleKeydown} on:focus={handleWindowFocus} />

<!-- Admin trigger -->
<button
  class="admin-trigger"
  type="button"
  on:click={() => (showAdminPanel = true)}
  title="Panel de Santa - Asignar amigos secretos"
  aria-haspopup="dialog"
  aria-label="Abrir Panel Santa"
>
  <Sparkles size={17} strokeWidth={1.9} aria-hidden="true" />
  <span class="trigger-label">Panel Santa</span>
</button>

<!-- Admin panel modal -->
{#if showAdminPanel}
  <div class="sheet-backdrop" role="presentation" use:portal on:click|self={closePanel}>
    <div
      class="sheet"
      role="dialog"
      aria-modal="true"
      aria-labelledby="santa-title"
    >
      <div class="sheet-handle" aria-hidden="true"></div>

      <div class="sheet-head">
        <div class="sheet-title">
          <p class="eyebrow">Sorteo</p>
          <h2 id="santa-title">Panel de Santa</h2>
          <p class="sheet-subtitle">Mira los participantes y haz el sorteo cuando estén todos.</p>
        </div>

        <button
          class="btn btn-ghost btn-icon close-button"
          type="button"
          on:click={closePanel}
          aria-label="Cerrar panel"
        >
          <X size={20} aria-hidden="true" />
        </button>
      </div>

      {#if adminSuccess}
        <div class="success-message" role="status">
          <span class="success-mark" aria-hidden="true">
            <Check size={30} strokeWidth={2.2} />
          </span>
          <h3>¡Sorteo completado!</h3>
          <p class="success-lede">
            Cada participante ya tiene su amigo secreto asignado.
          </p>

          <div class="mail-notice" class:is-warning={emailStatus === 'partial' || emailStatus === 'none'}>
            <Mail size={19} aria-hidden="true" />
            <div>
              {#if emailStatus === 'partial'}
                <strong>Emails enviados a {emailsDispatched} de {emailRecipients}</strong>
                <span>
                  Algunos participantes no han recibido el aviso. Revisa la
                  configuración de correo del servidor.
                </span>
              {:else if emailStatus === 'none'}
                <strong>No se han enviado los emails</strong>
                <span>
                  El sorteo está hecho, pero el servidor no ha podido enviar los
                  avisos. Revisa la configuración de correo antes de repetirlo.
                </span>
              {:else if emailStatus === 'all'}
                <strong>Emails enviados</strong>
                <span>
                  Los avisos automáticos se han enviado correctamente a los
                  {emailRecipients} participantes.
                </span>
              {:else}
                <strong>Emails enviados</strong>
                <span>
                  Los avisos automáticos se envían a cada participante por correo.
                </span>
              {/if}
            </div>
          </div>

          <div class="sheet-progress" aria-hidden="true"></div>
          <p class="note">Este panel se cerrará automáticamente en unos segundos.</p>

          <button type="button" class="btn btn-secondary btn-block" on:click={closePanel}>
            Cerrar panel
          </button>
        </div>
      {:else}
        <div class="admin-form">
          {#if adminError}
            <div class="alert alert-error admin-error" role="alert">
              <AlertCircle size={17} aria-hidden="true" />
              <span>{adminError}</span>
            </div>
          {/if}

          <div class="field">
            <label class="field-label" for="adminGameCode">Código del juego</label>
            <div class="input-wrap">
              <KeyRound class="input-icon" size={18} aria-hidden="true" />
              <input
                id="adminGameCode"
                class="input code-input"
                type="text"
                bind:value={adminGameCode}
                placeholder="Ej. X8B3K9"
                required
                maxlength="10"
                autocomplete="off"
                autocapitalize="characters"
                spellcheck="false"
                disabled={adminLoading}
              />
            </div>
            <p class="field-hint">
              Escríbelo tal como lo compartiste con el grupo.
            </p>
          </div>

          <!-- Participants list -->
          {#if adminGameCode && adminGameCode.length >= 3}
            <section class="participants-section" aria-live="polite">
              <div class="section-head">
                <h3>
                  <Users size={17} aria-hidden="true" />
                  Participantes
                </h3>

                <div class="section-tools">
                  {#if !loadingParticipants}
                    <span class="chip chip-gold count-chip">{participants.length}</span>
                  {/if}

                  <button
                    type="button"
                    class="refresh-button"
                    on:click={() => fetchParticipants(normalizedAdminCode)}
                    disabled={loadingParticipants}
                    aria-label="Actualizar participantes"
                    title="Actualizar participantes"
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
                  <p>Buscando participantes…</p>
                </div>
              {:else if participants.length === 0}
                <div class="empty-state">
                  <UserX size={24} aria-hidden="true" />
                  <p>No hay participantes todavía</p>
                  <span>Comparte el código para que se apunten.</span>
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
                          {participant.name || 'Sin nombre'}
                        </span>
                        <span class="participant-email">
                          {formatEmail(participant.email)}
                        </span>
                      </span>

                      {#if participant.confirmed === false}
                        <span class="status-pill unconfirmed" title="No ha abierto el enlace del correo">
                          <Clock size={13} aria-hidden="true" />
                          Sin confirmar
                        </span>
                      {:else if participant.assigned}
                        <span class="status-pill assigned">
                          <Check size={13} aria-hidden="true" />
                          Asignado
                        </span>
                      {:else}
                        <span class="status-pill confirmed">
                          <Check size={13} aria-hidden="true" />
                          Confirmado
                        </span>
                      {/if}

                      {#if !participant.assigned}
                        <button
                          type="button"
                          class="delete-participant"
                          on:click={() => requestParticipantDelete(participant)}
                          disabled={deletingParticipantId === participant.id || deletingGame}
                          aria-label={`Eliminar a ${participant.name || 'participante'}`}
                          title="Eliminar participante"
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
                    <span>Total</span>
                    <strong>{participants.length}</strong>
                  </div>
                  <div>
                    <span>Confirmados</span>
                    <strong>{confirmedParticipants.length}</strong>
                  </div>
                  <div>
                    <span>Sin confirmar</span>
                    <strong>{participants.length - confirmedParticipants.length}</strong>
                  </div>
                </div>
              {/if}
            </section>
          {/if}

          <div class="requirements">
            <div class="requirements-head">
              <Info size={16} aria-hidden="true" />
              <h4>Antes de hacer el sorteo</h4>
            </div>
            <ul>
              <li><Check size={14} aria-hidden="true" /> Al menos 3 participantes con el email confirmado</li>
              <li><Check size={14} aria-hidden="true" /> El juego no debe estar asignado</li>
              <li><Check size={14} aria-hidden="true" /> Quien no confirme su correo no entra en el sorteo</li>
            </ul>
            <p class="note">
              Al hacer el sorteo, cada participante confirmado recibe su asignación
              por email automáticamente.
            </p>
          </div>

          <div class="action-buttons">
            {#if drawConfirmationOpen}
              <div class="draw-confirm" role="group" aria-label="Confirmar sorteo">
                <p class="draw-confirm-title">¿Hacer el sorteo ahora?</p>
                <p class="draw-confirm-copy">
                  Escribe <strong>CONFIRMO</strong> o <strong>ACEPTO</strong> para
                  continuar. Se enviarán los correos con las asignaciones.
                </p>
                <div class="input-wrap">
                  <KeyRound class="input-icon" size={18} aria-hidden="true" />
                  <input
                    class="input"
                    type="text"
                    bind:value={drawConfirmation}
                    on:input={() => (drawConfirmationError = null)}
                    placeholder="CONFIRMO o ACEPTO"
                    maxlength="20"
                    autocomplete="off"
                    autocapitalize="characters"
                    spellcheck="false"
                    disabled={adminLoading}
                    aria-label="Confirma el sorteo escribiendo CONFIRMO o ACEPTO"
                    use:focusOnMount
                  />
                </div>
                {#if drawConfirmationError}
                  <p class="inline-error" role="alert">{drawConfirmationError}</p>
                {/if}
                <div class="confirm-actions">
                  <button
                    type="button"
                    class="btn btn-secondary"
                    on:click={cancelDrawConfirmation}
                    disabled={adminLoading}
                  >
                    Cancelar
                  </button>
                  <button
                    type="button"
                    class="btn btn-primary"
                    on:click={confirmDraw}
                    disabled={adminLoading}
                  >
                    {#if adminLoading}
                      <span class="spinner" aria-hidden="true"></span>
                      <span>Sorteando…</span>
                    {:else}
                      <Shuffle size={17} aria-hidden="true" />
                      <span>Sortear</span>
                    {/if}
                  </button>
                </div>
              </div>
            {:else}
              <button
                type="button"
                class="btn btn-primary btn-block"
                on:click={requestDrawConfirmation}
                disabled={adminLoading ||
                  deletingGame ||
                  !adminGameCode.trim() ||
                  confirmedParticipants.length < 3}
              >
                {#if adminLoading}
                  <span class="spinner" aria-hidden="true"></span>
                  <span>Sorteando…</span>
                {:else}
                  <Shuffle size={18} aria-hidden="true" />
                  <span>Hacer el sorteo</span>
                {/if}
              </button>
            {/if}

            <button
              type="button"
              class="btn btn-secondary btn-block"
              on:click={closePanel}
              disabled={adminLoading}
            >
              Cancelar
            </button>
          </div>

          {#if normalizedAdminCode.length >= 3}
            <div class="danger-zone">
              <div class="danger-copy">
                <strong>Zona peligrosa</strong>
                <span>Borra el juego y todos sus participantes.</span>
              </div>
              <button
                type="button"
                class="delete-game-btn"
                on:click={requestGameDelete}
                disabled={adminLoading || deletingGame}
              >
                {#if deletingGame}
                  <span class="mini-spinner" aria-hidden="true"></span>
                  Borrando…
                {:else}
                  <Trash2 size={15} aria-hidden="true" />
                  Eliminar juego
                {/if}
              </button>
            </div>
          {/if}
        </div>
      {/if}
    </div>

    {#if deleteRequest}
      <div class="password-gate" role="presentation" on:click|self={cancelDelete}>
        <form
          class="password-gate-card"
          on:submit|preventDefault={submitDelete}
          aria-labelledby="delete-gate-title"
        >
          <span class="gate-mark" aria-hidden="true">
            <KeyRound size={22} strokeWidth={2} />
          </span>
          <h3 id="delete-gate-title">Confirma con tu contraseña</h3>
          <p class="gate-copy">
            {#if deleteRequest.kind === 'participant'}
              Vas a eliminar a
              <strong>{deleteRequest.participant.name || 'este participante'}</strong>.
              Esta acción no se puede deshacer.
            {:else}
              Vas a eliminar el juego <strong>{normalizedAdminCode}</strong> y todos
              sus participantes. Esta acción no se puede deshacer.
            {/if}
          </p>

          <div class="field">
            <label class="field-label" for="deletePassword">Contraseña de organizador</label>
            <div class="input-wrap">
              <KeyRound class="input-icon" size={18} aria-hidden="true" />
              <input
                id="deletePassword"
                class="input"
                type="password"
                bind:value={deletePassword}
                on:input={() => (deletePasswordError = null)}
                maxlength="72"
                autocomplete="current-password"
                disabled={validatingDelete}
                use:focusOnMount
              />
            </div>
            <p class="field-hint">
              Los juegos creados antes de esta función pueden dejarla vacía.
            </p>
            {#if deletePasswordError}
              <p class="inline-error" role="alert">{deletePasswordError}</p>
            {/if}
          </div>

          <div class="confirm-actions">
            <button
              type="button"
              class="btn btn-secondary"
              on:click={cancelDelete}
              disabled={validatingDelete}
            >
              Cancelar
            </button>
            <button type="submit" class="delete-confirm-btn" disabled={validatingDelete}>
              {#if validatingDelete}
                <span class="mini-spinner" aria-hidden="true"></span>
                Eliminando…
              {:else}
                <Trash2 size={15} aria-hidden="true" />
                Eliminar
              {/if}
            </button>
          </div>
        </form>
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

  .draw-confirm {
    display: grid;
    gap: 0.55rem;
    padding: 0.85rem;
    background: rgba(255, 255, 255, 0.035);
    border: 1px solid rgba(233, 203, 123, 0.22);
    border-radius: 16px;
  }

  .draw-confirm-title {
    margin: 0;
    color: var(--text);
    font-size: 0.9rem;
    font-weight: 700;
  }

  .draw-confirm-copy {
    margin: 0;
    color: var(--muted);
    font-size: 0.78rem;
    line-height: 1.45;
  }

  .draw-confirm-copy strong {
    color: var(--gold);
    font-weight: 700;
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
    gap: 0.55rem;
  }

  .confirm-actions .btn {
    min-height: 46px;
    padding-inline: 0.5rem;
    font-size: 0.8rem;
  }

  /* Contraseña para borrar ---------------------------------- */

  .password-gate {
    position: fixed;
    inset: 0;
    z-index: 1100;
    display: grid;
    place-items: center;
    padding: 1rem;
    background: rgba(3, 9, 6, 0.78);
    backdrop-filter: blur(6px);
    -webkit-backdrop-filter: blur(6px);
    animation: fade-in 0.18s ease backwards;
  }

  .password-gate-card {
    width: 100%;
    max-width: 390px;
    padding: 1.25rem;
    background: linear-gradient(180deg, #15382a 0%, #0a1c13 100%);
    border: 1px solid var(--line-strong);
    border-radius: var(--radius-lg);
    box-shadow: 0 26px 70px rgba(0, 0, 0, 0.6);
    animation: pop-in 0.22s var(--ease-out) both;
  }

  .gate-mark {
    display: grid;
    place-items: center;
    width: 44px;
    height: 44px;
    margin-bottom: 0.75rem;
    color: var(--gold);
    background: var(--gold-soft);
    border: 1px solid rgba(233, 203, 123, 0.28);
    border-radius: 14px;
  }

  .password-gate-card h3 {
    margin: 0 0 0.35rem;
    color: var(--text);
    font-size: 1.12rem;
    font-weight: 750;
    letter-spacing: -0.02em;
  }

  .gate-copy {
    margin: 0 0 0.9rem;
    color: var(--muted);
    font-size: 0.8rem;
    line-height: 1.5;
  }

  .gate-copy strong {
    color: var(--text-soft);
    font-weight: 650;
    overflow-wrap: anywhere;
  }

  .delete-confirm-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 0.4rem;
    min-height: 46px;
    padding: 0.55rem 0.8rem;
    color: #ffe0dc;
    background: rgba(240, 122, 116, 0.16);
    border: 1px solid rgba(240, 122, 116, 0.34);
    border-radius: var(--radius-md);
    font-size: 0.82rem;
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
    background: rgba(102, 199, 154, 0.09);
    border: 1px solid rgba(102, 199, 154, 0.24);
    border-radius: 16px;
  }

  .mail-notice > :global(svg) {
    flex: none;
    margin-top: 0.1rem;
    color: var(--success);
  }

  .mail-notice div {
    display: flex;
    flex-direction: column;
    gap: 0.1rem;
  }

  .mail-notice strong {
    color: #bdf6da;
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
    background: rgba(240, 122, 116, 0.08);
    border-color: rgba(240, 122, 116, 0.26);
  }

  .mail-notice.is-warning > :global(svg) {
    color: var(--danger);
  }

  .mail-notice.is-warning strong {
    color: #ffc9c5;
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
    background: linear-gradient(90deg, var(--gold), var(--success));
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
</style>
