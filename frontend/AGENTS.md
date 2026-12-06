# Frontend Rules — Svelte 5 + Java Backend

> Este archivo es la fuente de verdad para todo lo que vive dentro de `frontend/`.
> Si contradice la sección "Frontend" del `AGENTS.md` de la raíz (que hoy describe
> un código con Svelte mixto), **manda este archivo**: aquí no se admite sintaxis antigua.

## Stack & Version

- **Framework:** Svelte 5 (strictly Runes mode).
- **Language:** TypeScript (strict types mapped from Java backend DTOs).
- **Backend:** Java REST API (do not modify backend files unless explicitly requested).

## Svelte 5 Strict Conventions

- **State:** Always use `$state()` and `$state.raw()` instead of `let x = ...` reactive variables or legacy `writable()` stores.
- **Derived values:** Always use `$derived()` or `$derived.by()` instead of `$:`.
- **Side effects:** Always use `$effect()` instead of `$:` blocks or `onMount` when reacting to state changes.
- **Props:** Always destructure props using `$props()` with TypeScript interfaces instead of `export let`.
- **Events:** Use standard HTML event attributes (`onclick={...}`, `onsubmit={...}`) instead of `on:click` or `createEventDispatcher`.
- **Slots / Composition:** Use `{@render children?.()}` and `$snippet` instead of `<slot />`.

## API & Architecture

- Keep all `fetch` calls and DTO interfaces isolated in `src/lib/api/`.
- Match Java JSON field names and nullability strictly in TypeScript interfaces.
- Break UI into small, single-responsibility `.svelte` components under `src/lib/components/`.

## Este proyecto en concreto

- **Build:** SvelteKit 2 (`@sveltejs/kit`) + Vite 7 + `svelte-check`. `npm run check` debe quedar en 0 errores / 0 warnings.
- **Estilos:** CSS nativo en `<style>` scoped (sin Tailwind, sin UI kit, sin CDNs ni assets remotos).
- **Tipos:** TypeScript estricto. Los DTOs del API viven en `src/lib/api/` (interfaces + `apiFetch`); los componentes usan `lang="ts"` y JSDoc solo para tipos públicos puntuales.
- **i18n:** diccionarios planos propios en `src/lib/i18n/messages/es.json` y `en.json` (ES es la fuente y el fallback). Todo texto visible por el usuario vive en ambos ficheros, nunca hardcodeado.
- **Backend:** `server/` es Java/Spring Boot y no se toca salvo petición explícita. Endpoints, payloads, validaciones y flujos se consideran intocables: este trabajo es de diseño visual, no de lógica.
- **Ficheros que no se commitean:** `.agents/`, `opencode.json`, `skills-lock.json` (configuración local del harness).
