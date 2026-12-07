<script lang="ts">
  import { onMount } from 'svelte';

  let seconds = 7;
  let timer: ReturnType<typeof setInterval> | undefined = undefined;

  onMount(() => {
    timer = setInterval(() => {
      seconds -= 1;
      if (seconds <= 0) {
        clearInterval(timer);
        window.location.href = '/';
      }
    }, 1000);
  });
</script>

<div class="not-found">
  <div class="card">
    <div class="badge">404</div>
    <h1>Página no encontrada</h1>
    <p>Este intercambio de regalos no existe (o ya se fue al Polo Norte).</p>
    <p class="countdown">Redirigiendo al inicio en <b>{seconds}s</b>…</p>
    <a class="btn" href="/">Ir a la página principal</a>
  </div>
</div>

<style>
  .not-found {
    position: fixed;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    background: #0b1423;
    color: #f4e8d9;
    font-family: system-ui, -apple-system, sans-serif;
    z-index: 50;
  }

  .card {
    text-align: center;
    padding: 40px 32px;
    border-radius: 16px;
    background: linear-gradient(180deg, #141f2f 0%, #0e1725 100%);
    border: 2px solid #f2c14e;
    box-shadow: 0 0 40px rgba(242, 193, 78, 0.15);
    max-width: 420px;
    width: 90%;
  }

  .badge {
    display: inline-block;
    font-size: 72px;
    font-weight: 900;
    color: #d63b46;
    letter-spacing: -4px;
    margin-bottom: 8px;
    text-shadow: 0 0 20px rgba(214, 59, 70, 0.4);
  }

  h1 {
    margin: 0 0 12px;
    font-size: 24px;
    color: #f4e8d9;
  }

  p {
    margin: 0 0 16px;
    font-size: 16px;
    color: #c9b8a8;
    line-height: 1.5;
  }

  .countdown {
    font-size: 18px;
    font-weight: 700;
    color: #f2c14e;
    margin-bottom: 24px;
  }

  .btn {
    display: inline-block;
    padding: 12px 24px;
    border-radius: 8px;
    background: #f2c14e;
    color: #2a180d;
    font-weight: 700;
    text-decoration: none;
    transition: transform 0.15s, box-shadow 0.15s;
  }

  .btn:hover {
    transform: translateY(-2px);
    box-shadow: 0 0 24px rgba(242, 193, 78, 0.5);
  }

  @media (max-width: 479px) {
    .card {
      padding: 32px 20px;
    }
    .badge {
      font-size: 56px;
    }
  }
</style>
