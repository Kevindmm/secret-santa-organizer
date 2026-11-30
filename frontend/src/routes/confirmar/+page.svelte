<!-- frontend/src/routes/confirmar/+page.svelte -->
<script>
  import { onMount } from 'svelte';
  import {
    AlertCircle,
    ArrowLeft,
    Check,
    Clock,
    KeyRound,
    MailCheck
  } from 'lucide-svelte';
  import ChristmasLayout from '$lib/components/ChristmasLayout.svelte';
  import { API_URL } from '$lib/config';

  /**
   * loading   -> waiting for the API
   * confirmed -> the address is verified and the participant is in the draw
   * invalid   -> unknown, malformed or expired token
   * draw-done -> the draw already happened, late confirmations are useless
   * throttled -> too many attempts from this connection
   * network   -> the API could not be reached
   * missing   -> the link was opened without a token
   * @type {'loading' | 'confirmed' | 'invalid' | 'draw-done' | 'throttled' | 'network' | 'missing'}
   */
  let state = 'loading';
  let gameId = '';
  let gameName = '';
  let participantName = '';

  onMount(async () => {
    const token = new URLSearchParams(window.location.search).get('token')?.trim();

    if (!token) {
      state = 'missing';
      return;
    }

    try {
      const response = await fetch(`${API_URL}/api/participants/confirm`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token })
      });

      if (response.ok) {
        const data = await response.json().catch(() => null);
        gameId = typeof data?.gameId === 'string' ? data.gameId : '';
        gameName = typeof data?.gameName === 'string' ? data.gameName : '';
        participantName = typeof data?.name === 'string' ? data.name : '';
        state = 'confirmed';
        return;
      }

      if (response.status === 409) {
        state = 'draw-done';
      } else if (response.status === 429) {
        state = 'throttled';
      } else {
        state = 'invalid';
      }
    } catch {
      state = 'network';
    }
  });
</script>

<svelte:head>
  <title>Confirmar plaza | Secret Santa Organizer</title>
  <meta name="robots" content="noindex" />
</svelte:head>

<ChristmasLayout title="Confirmar plaza">
  <section class="confirm-wrap">
    <div class="confirm-card glass-card" aria-live="polite">
      {#if state === 'loading'}
        <div class="state">
          <span class="spinner state-spinner" aria-hidden="true"></span>
          <h1>Confirmando tu plaza…</h1>
          <p>Estamos comprobando el enlace. Tarda solo un momento.</p>
        </div>
      {:else if state === 'confirmed'}
        <div class="state">
          <span class="state-mark success" aria-hidden="true">
            <Check size={30} strokeWidth={2.2} />
          </span>
          <p class="eyebrow">Estás dentro</p>
          <h1>
            {participantName ? `¡Gracias, ${participantName}!` : '¡Gracias!'}
          </h1>
          <p class="state-lede">
            Tu correo está confirmado{#if gameName}{' '}y ya formas parte de
            <strong>{gameName}</strong>{/if}. Solo queda esperar a que el
            organizador haga el sorteo.
          </p>

          {#if gameId}
            <div class="pill-row">
              <span class="chip chip-gold">
                <KeyRound size={14} aria-hidden="true" />
                {gameId}
              </span>
            </div>
          {/if}

          <div class="info-card">
            <h2>
              <MailCheck size={17} aria-hidden="true" />
              ¿Qué pasa ahora?
            </h2>
            <ol>
              <li>
                <span aria-hidden="true">1</span>
                El organizador hará el sorteo cuando estén todos.
              </li>
              <li>
                <span aria-hidden="true">2</span>
                Recibirás un correo con tu amigo secreto.
              </li>
              <li>
                <span aria-hidden="true">3</span>
                Mantén el secreto hasta el día del intercambio.
              </li>
            </ol>
          </div>

          <a class="btn btn-primary btn-block home-link" href="/">
            <ArrowLeft size={17} aria-hidden="true" />
            Volver al inicio
          </a>
        </div>
      {:else}
        <div class="state">
          <span class="state-mark error" aria-hidden="true">
            {#if state === 'draw-done'}
              <Clock size={30} strokeWidth={2.2} />
            {:else}
              <AlertCircle size={30} strokeWidth={2.2} />
            {/if}
          </span>

          {#if state === 'draw-done'}
            <p class="eyebrow">Demasiado tarde</p>
            <h1>El sorteo ya se hizo</h1>
            <p class="state-lede">
              Este enlace ya no puede confirmar tu plaza porque el organizador
              hizo el sorteo sin ella. Habla con el organizador si crees que es
              un error.
            </p>
          {:else if state === 'throttled'}
            <p class="eyebrow">Un momento</p>
            <h1>Demasiados intentos</h1>
            <p class="state-lede">
              Has abierto el enlace muchas veces seguidas. Espera un minuto y
              vuelve a probar.
            </p>
          {:else if state === 'network'}
            <p class="eyebrow">Sin conexión</p>
            <h1>No pudimos confirmar tu plaza</h1>
            <p class="state-lede">
              No se pudo conectar con el servidor. Comprueba tu conexión y vuelve
              a abrir el enlace del correo.
            </p>
          {:else if state === 'missing'}
            <p class="eyebrow">Enlace incompleto</p>
            <h1>Falta el código de confirmación</h1>
            <p class="state-lede">
              Abre el enlace directamente desde el correo que te enviamos. Si lo
              copiaste a mano, puede que se haya cortado.
            </p>
          {:else}
            <p class="eyebrow">Enlace no válido</p>
            <h1>No pudimos confirmar tu plaza</h1>
            <p class="state-lede">
              El enlace no es válido o ha caducado. Vuelve a unirte al juego con
              tu email para recibir uno nuevo.
            </p>
          {/if}

          <a class="btn btn-secondary btn-block home-link" href="/">
            <ArrowLeft size={17} aria-hidden="true" />
            Volver al inicio
          </a>
        </div>
      {/if}
    </div>
  </section>
</ChristmasLayout>

<style>
  .confirm-wrap {
    display: grid;
    place-items: center;
    width: 100%;
    padding: 1rem 0 2rem;
  }

  .confirm-card {
    width: 100%;
    max-width: 520px;
    padding: 1.5rem 1.2rem;
  }

  .state {
    text-align: center;
  }

  .state-spinner {
    width: 34px;
    height: 34px;
    margin: 0.4rem auto 1rem;
  }

  .state-mark {
    display: grid;
    place-items: center;
    width: 62px;
    height: 62px;
    margin: 0 auto 0.9rem;
    border-radius: 22px;
  }

  .state-mark.success {
    color: #bdf6da;
    background:
      radial-gradient(circle at 30% 25%, rgba(255, 255, 255, 0.22), transparent 55%),
      linear-gradient(145deg, rgba(102, 199, 154, 0.3), rgba(45, 122, 85, 0.18));
    border: 1px solid rgba(102, 199, 154, 0.35);
    box-shadow: 0 16px 36px -18px rgba(102, 199, 154, 0.65);
  }

  .state-mark.error {
    color: #ffd7a3;
    background:
      radial-gradient(circle at 30% 25%, rgba(255, 255, 255, 0.16), transparent 55%),
      linear-gradient(145deg, rgba(233, 203, 123, 0.24), rgba(150, 96, 40, 0.16));
    border: 1px solid rgba(233, 203, 123, 0.35);
  }

  .state h1 {
    margin: 0.35rem 0 0.55rem;
    font-size: clamp(1.35rem, 5.5vw, 1.75rem);
    font-weight: 750;
    line-height: 1.15;
    letter-spacing: -0.03em;
    text-wrap: balance;
  }

  .state-lede {
    max-width: 42ch;
    margin: 0 auto;
    color: var(--text-soft);
    font-size: 0.88rem;
    line-height: 1.55;
  }

  .state-lede strong {
    color: var(--text);
    font-weight: 600;
    overflow-wrap: anywhere;
  }

  .pill-row {
    display: flex;
    flex-wrap: wrap;
    justify-content: center;
    gap: 0.5rem;
    margin-top: 1rem;
  }

  .pill-row .chip :global(svg) {
    color: var(--gold);
  }

  .info-card {
    padding: 1rem;
    margin: 1.35rem 0;
    background: rgba(255, 255, 255, 0.035);
    border: 1px solid rgba(255, 255, 255, 0.075);
    border-radius: var(--radius-lg);
    text-align: left;
  }

  .info-card h2 {
    display: flex;
    align-items: center;
    gap: 0.45rem;
    margin: 0 0 0.8rem;
    color: var(--text);
    font-size: 0.9rem;
    font-weight: 650;
  }

  .info-card h2 :global(svg) {
    color: var(--gold);
  }

  .info-card ol {
    display: grid;
    gap: 0.65rem;
    padding: 0;
    margin: 0;
    list-style: none;
  }

  .info-card li {
    display: flex;
    align-items: flex-start;
    gap: 0.6rem;
    color: var(--text-soft);
    font-size: 0.81rem;
    line-height: 1.45;
  }

  .info-card li > span {
    display: grid;
    flex: none;
    place-items: center;
    width: 24px;
    height: 24px;
    color: var(--gold);
    background: var(--gold-soft);
    border-radius: 50%;
    font-size: 0.68rem;
    font-weight: 700;
  }

  .home-link {
    min-height: 52px;
    margin-top: 0.4rem;
    text-decoration: none;
  }

  @media (min-width: 640px) {
    .confirm-card {
      padding: 1.9rem;
    }
  }
</style>
