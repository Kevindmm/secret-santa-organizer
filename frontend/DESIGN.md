# NOCHE DE SOBRES — Dirección de diseño

> Fase 0. Este documento fija la identidad visual antes de tocar código.
> No describe cambios de lógica, endpoints ni flujos. La app sigue siendo la misma:
> una página con dos pestañas, un panel Santa modal y tres páginas de resultado.
> **“Noche de sobres” es el nombre en clave del rediseño, no el nombre del producto.**
> La cabecera conserva el título actual de la app; este documento no lo renombra.

## 1. Idea

**Una noche de invierno en la que el grupo se intercambia cartas dentro de sobres.**

El tema no es "Navidad genérica": es el propio juego. La pantalla debe sentirse como
una mesa de madera junto a una ventana nevada, con sobres de papel, sellos de lacre,
etiquetas de regalo y un farolillo encendido. La decoración existe para explicar el
juego, no para rellenar el fondo.

**Audiencia:** grupos de amigos, familias y compañeros de trabajo que llegan desde un
enlace de WhatsApp, casi siempre en móvil. La app debe ser cálida y fiable, no infantil.

**Trabajo principal:** que alguien entienda en menos de cinco segundos si viene a
unirse o a crear un intercambio, y que el organizador encuentre el panel y el sorteo
sin perderse.

## 2. Paleta

| Token | Hex | Uso |
| --- | --- | --- |
| `--night-900` | `#0E1B2B` | Fondo base, cielo nocturno |
| `--night-800` | `#14263A` | Superficies oscuras elevadas |
| `--night-700` | `#1B3348` | Filas, campos y bordes suaves |
| `--pine-700` | `#1F5A46` | Acentos vegetales, estados confirmados |
| `--pine-500` | `#2F7A5E` | Hover y detalles sobre oscuro |
| `--cranberry-600` | `#B3202E` | Lacre, acción primaria, estado asignado |
| `--cranberry-700` | `#8E1823` | Presión y profundidad del lacre |
| `--gold-400` | `#F2C14E` | Luz cálida, focos, código, detalles |
| `--gold-300` | `#F7D98A` | Hover de oro, texto sobre oscuro |
| `--amber-700` | `#8A5A00` | “Sin confirmar” sobre papel (≈5,6:1) |
| `--cream-100` | `#FFF6E8` | Papel principal, texto sobre oscuro |
| `--cream-200` | `#F3E6D2` | Papel secundario, superficies |
| `--ink-900` | `#101820` | Texto sobre papel, foco sobre papel |
| `--muted` | `#B9C6D2` | Texto secundario sobre noche |
| `--line` | `rgba(255, 246, 232, .14)` | Bordes y separadores sobre noche |

Reglas de contraste:

- Texto principal sobre noche: `cream-100` (AA sobrado).
- Texto secundario sobre noche: `muted` (AA).
- Oro solo sobre noche o pino; **nunca** oro como texto sobre crema.
- Botón primario: `cream-100` sobre `cranberry-600`; el lacre no se usa como texto fino.
- Bordes de campos sobre papel: `rgba(16, 24, 32, .55)` (≈4:1). No usar el `.16`
  anterior: queda en ≈1,4:1 e incumple el mínimo de 3:1 para controles.
- Foco sobre papel: anillo `ink-900` de 3 px con offset. El anillo dorado se reserva
  para superficies nocturnas; sobre el botón de lacre o sobre papel es invisible.
- “Sin confirmar” sobre papel: `amber-700` como texto, o relleno `gold-400` con texto
  `ink-900`. Nunca `gold-400` como texto sobre crema.
- El estado nunca se comunica solo por color: siempre icono + texto.

## 3. Tipografía

**Display: Fraunces variable, con ejes limitados.** Solo `wght` y `opsz`; descartar
`SOFT` y `WONK` para no cargar una fuente enorme. Serif con carácter, optical size y
ejes cálidos. Se usa en titulares, nombres de juego y cifras grandes. No en párrafos
largos.

**UI y cuerpo: Figtree variable.** Sans limpia, humanista, muy legible en móvil.
Es la única sans del sistema: **no se usa DM Sans**.

**Código:** monoespaciada del sistema (`ui-monospace`, `SFMono-Regular`,
`Cascadia Code`, `Roboto Mono`). No hace falta descargar otra familia.

Autoalojadas en `frontend/static/fonts/` en `woff2`, subset latino, `font-display: swap`.
Sin Google Fonts, sin CDN, sin peticiones a terceros. Incluir las licencias OFL de
Fraunces y Figtree en `frontend/static/fonts/OFL.txt`.

**Presupuesto de fuentes: ≤ 120 KB en total** para todos los `woff2`. Si Fraunces
variable con dos ejes se pasa, servir dos instancias estáticas (título y nombre) antes
que aceptar más peso.

**Fallback con métricas corregidas.** Definir una familia local de respaldo para evitar
saltos de layout mientras cargan las fuentes:

```css
@font-face {
  font-family: "Fraunces Fallback";
  src: local("Georgia");
  size-adjust: 96%; /* calibrar con DevTools midiendo el mismo titular */
  ascent-override: 92%;
  descent-override: 24%;
  line-gap-override: 0%;
}

@font-face {
  font-family: "Figtree Fallback";
  src: local("Arial");
  size-adjust: 100%; /* calibrar con DevTools */
}
```

Los valores son un punto de partida; se ajustan comparando el titular y un párrafo
con la fuente real y la de respaldo. `font-display: swap` se mantiene.

Escala:

- `--text-xs`: `.75rem` — metadatos y contadores.
- `--text-sm`: `.875rem` — ayudas y estados.
- `--text-base`: `1rem` — cuerpo y campos.
- `--text-lg`: `1.125rem` — entradillas.
- `--text-xl`: `1.375rem` — subtítulos.
- `--text-2xl`: `clamp(1.5rem, 4vw, 2rem)` — títulos de tarjeta.
- `--text-3xl`: `clamp(2rem, 7vw, 3.5rem)` — titular de portada.
- `--text-4xl`: `clamp(2.5rem, 9vw, 5rem)` — solo el foco de la portada.

Titulares con `line-height: 1.02–1.1`, `letter-spacing: -0.03em`, `text-wrap: balance`.
Cuerpo con `line-height: 1.55`, máximo 68 caracteres por línea.

## 4. Layout

### Móvil (360–430 px)

- Una columna, 20 px de margen, `100dvh`, safe-area insets.
- Guirnalda arriba, muy pocas bombillas; no tapa la cabecera.
- Portada: titular, entradilla, dos etiquetas de regalo (pestañas) y formulario.
- El formulario es un sobre de papel que se abre hacia el contenido.
- Acción principal al final del formulario, alcanzable con el pulgar.
- El panel Santa es una hoja a pantalla completa, **sin tirador**, con botón de cerrar
  de ≥ 44 px; los overlays se apilan encima con fondo oscuro y foco atrapado.
- **Cabecera a 360 px:** marca (icono + título corto), farolillo, EN/ES y panel. A 360
  el farolillo y el panel son iconos con `aria-label`; el selector de idioma se compacta.
  No se permite scroll horizontal ni que el título empuje las acciones fuera.
- **Héroe compacto con `#codigo=`:** si la URL trae un código de invitación, reducir el
  titular, ocultar la entradilla larga y bajar el espacio vertical. El formulario debe
  quedar a la vista sin scroll en 390×844: código y nombre visibles.
- **Pliegue del sobre ≤ 24 px en móvil.** El pliegue decora el borde superior del papel;
  no puede empujar los campos ni comerse el espacio del héroe.

### Tablet (≥ 768 px)

- Columna centrada de 640–720 px.
- Portada en dos bloques: titular arriba, formulario debajo, con más aire.
- Panel Santa centrado, ancho 640, lista con scroll interno.

### Escritorio (≥ 1100 px)

Composición asimétrica, no un móvil estirado:

```
┌──────────────────────────────────────────────────────────────┐
│  [marca actual]                   [farolillo] [ES/EN] [Panel] │
├───────────────────────────────┬──────────────────────────────┤
│                               │                              │
│   Titular editorial           │   ┌──────────────────────┐   │
│   en 2–3 líneas               │   │  sobre / formulario  │   │
│                               │   │  etiquetas de regalo │   │
│   Entradilla + pasos          │   │  campos de papel     │   │
│                               │   │  sello de lacre      │   │
│   (columna 5/12)              │   └──────────────────────┘   │
│                               │        (columna 6/12)        │
├───────────────────────────────┴──────────────────────────────┤
│  Cómo funciona, en tres líneas de tinta, no en tarjetas       │
└──────────────────────────────────────────────────────────────┘
```

- Ancho máximo de shell: 1200 px; gutters de 48 px.
- El titular puede quedarse fijo mientras el formulario hace scroll.
- El panel Santa en escritorio es un diálogo de dos columnas: participantes a la
  izquierda, resumen y acciones a la derecha. En móvil, una sola columna.
- Nada de tres tarjetas idénticas en fila. Los pasos se leen como una carta numerada
  porque **sí** son una secuencia.

### “Cómo funciona” (copy nuevo, fiel al flujo real)

El bloque debe explicar el flujo completo, no solo “crea y comparte”. Cuatro pasos,
en español e inglés, con las mismas claves y placeholders. Propuesta de claves y copy:

| Clave | ES | EN |
| --- | --- | --- |
| `home.how.step1.title` | Crea el intercambio | Create the exchange |
| `home.how.step1.body` | Pon nombre, presupuesto y fecha, y protege el panel con una contraseña. | Name it, set a budget and date, and protect the panel with a password. |
| `home.how.step2.title` | Comparte el código | Share the code |
| `home.how.step2.body` | Envía el enlace o el código de 8 caracteres por WhatsApp. | Send the link or the 8-character code over WhatsApp. |
| `home.how.step3.title` | Cada persona se une y confirma | Everyone joins and confirms |
| `home.how.step3.body` | Rellena sus datos y abre el enlace del correo para entrar en el sorteo. | They fill in their details and open the email link to enter the draw. |
| `home.how.step4.title` | Sortea y recibe tu amigo invisible | Draw and get your match |
| `home.how.step4.body` | Cuando haya 3 confirmados, haz el sorteo y cada persona recibe su asignación por email. | Once 3 people have confirmed, run the draw and everyone gets their match by email. |

Los pasos son una secuencia real: se pueden numerar una vez. No añadir un segundo
sistema de numeración decorativo.

## 5. Tokens

```css
:root {
  /* color */
  --night-900: #0e1b2b;
  --night-800: #14263a;
  --night-700: #1b3348;
  --pine-700: #1f5a46;
  --pine-500: #2f7a5e;
  --cranberry-600: #b3202e;
  --cranberry-700: #8e1823;
  --gold-400: #f2c14e;
  --gold-300: #f7d98a;
  --amber-700: #8a5a00;
  --cream-100: #fff6e8;
  --cream-200: #f3e6d2;
  --ink-900: #101820;
  --muted: #b9c6d2;
  --line: rgba(255, 246, 232, 0.14);
  --field-border: rgba(16, 24, 32, 0.55); /* ≥3:1, ≈4:1 sobre crema */
  --focus-on-paper: #101820;
  --focus-on-night: #f7d98a;

  /* espacio: escala de 4 px */
  --space-1: 0.25rem;
  --space-2: 0.5rem;
  --space-3: 0.75rem;
  --space-4: 1rem;
  --space-5: 1.25rem;
  --space-6: 1.5rem;
  --space-8: 2rem;
  --space-10: 2.5rem;
  --space-12: 3rem;
  --space-16: 4rem;
  --space-20: 5rem;

  /* radio: papel y lacre, no una sola burbuja para todo */
  --radius-xs: 4px;
  --radius-sm: 8px;
  --radius-md: 12px;
  --radius-lg: 18px;
  --radius-pill: 999px;

  /* sombra */
  --shadow-paper: 0 1px 0 rgba(255, 255, 255, 0.6) inset,
    0 18px 40px -24px rgba(16, 24, 32, 0.45);
  --shadow-lift: 0 10px 24px -16px rgba(16, 24, 32, 0.55);
  --shadow-seal: 0 2px 0 rgba(255, 246, 232, 0.18) inset,
    0 6px 0 var(--cranberry-700), 0 14px 24px -14px rgba(179, 32, 46, 0.7);

  /* movimiento */
  --dur-fast: 140ms;
  --dur-base: 240ms;
  --dur-slow: 480ms;
  --dur-scene: 900ms;
  --ease-out: cubic-bezier(0.22, 1, 0.36, 1);
  --ease-spring: cubic-bezier(0.34, 1.56, 0.64, 1);
  --ease-in-out: cubic-bezier(0.65, 0, 0.35, 1);

  /* z-index */
  --z-snow: 1;
  --z-santa: 1; /* trineo de Papá Noel, misma capa que la nieve */
  --z-garland: 2;
  --z-content: 10;
  --z-header: 50;
  --z-modal-backdrop: 1000;
  --z-modal: 1010;
  --z-overlay-backdrop: 1100;
  --z-overlay: 1110;
  --z-overlay-nested: 1150; /* recuperación dentro del panel */
  --z-toast: 1200; /* siempre por encima de todo */
}

/* Raíz nocturna; el papel invierte el esquema para date pickers, spinners y autofill. */
:root { color-scheme: dark; }
.paper, .field, .sheet--paper { color-scheme: light; }
```

## 6. Superficies y materiales

### Papel

- Fondo: `linear-gradient(180deg, #fff9ef 0%, #f6e9d6 100%)`.
- Grano sutil con `repeating-linear-gradient` de 1 px y opacidad ≤ 3 %.
- Borde de 1 px `rgba(16, 24, 32, .55)` (≈4:1 sobre crema). El `.12`/`.16` no alcanza
  el mínimo de 3:1 para bordes de control.
- Sombra cálida, nunca negro puro.
- Texto `ink-900`; enlaces `cranberry-600` con subrayado.
- `color-scheme: light` en las superficies de papel.

### Sobre

- La tarjeta del formulario lleva un pliegue superior: triángulo de papel más claro
  con una línea de doblez. No es una decoración que tape campos.
- Un sello de lacre pequeño en la esquina inferior derecha, fuera del flujo del formulario.
- En la portada, la pestaña activa parece una etiqueta de regalo con agujero y cordel.

### Noche

- Fondo con gradiente vertical `#0e1b2b → #0b1624` y dos capas de nieve.
- **Prioridad de motivos:** noche con nieve, guirnalda, sobre con lacre, etiquetas y
  farolillo. Son suficientes. Colinas, pinos y matasellos son opcionales: si compiten
  con el formulario o añaden peso, se quitan. Evitar el kitsch acumulativo.
- La guirnalda es una línea de luz cálida con 6–8 bombillas en móvil y 14–18 en
  escritorio. Parpadeo escalonado lento; con reduced motion queda **estática y
  encendida**, no desaparece.
- No usar glassmorphism como material principal. El cristal se reserva para el
  farolillo y algún borde de ventana.

## 7. Componentes

### Cabecera

- **Conserva el título actual de la app.** “Noche de sobres” es el nombre en clave del
  rediseño, no la marca. No renombrar la cabecera ni el `<title>`.
- Marca compacta: icono de copo + título actual. A 360 px el título se acorta si hace
  falta, pero no se sustituye por el nombre en clave.
- Farolillo de estado del backend a la derecha, junto al selector de idioma.
- Botón "Panel Santa" como tarjeta de visita colgada, no como botón genérico.
- En móvil, el farolillo y el panel son solo icono con `aria-label`; el texto del
  farolillo aparece cuando está lento o caído.
- A 360 px: icono + título, farolillo, EN/ES y panel caben en una fila sin scroll
  horizontal. Si no caben, se reduce el título antes que apilar.

### Pestañas

- Dos etiquetas de regalo con un pequeño agujero y un cordel que las une.
- La activa se levanta 2 px, gira -1.5° y proyecta sombra; la inactiva queda plana.
- Transición con `--ease-spring`; `prefers-reduced-motion` la desactiva.
- **No usar `clip-path` en el elemento que lleva el foco.** La forma de etiqueta se
  dibuja con un pseudo-elemento (`::before`) y el `outline` queda en el botón/contenedor
  real, sin recortarse.
- Mantener `role="tablist"`, `role="tab"`, `aria-selected` y `aria-controls`.

### Botón primario (lacre)

- Fondo `cranberry-600`, texto `cream-100`, borde interior claro y borde inferior
  `cranberry-700` de 3–4 px.
- Al pulsar: `translateY(2px)` y sombra inferior reducida, como un sello que se aprieta.
- Cargando: el icono se convierte en un compás de lacre que gira una vuelta y se
  detiene; nada de spinners genéricos.
- Foco visible **sobre papel**: anillo `ink-900` de 3 px con offset 3 px. El anillo
  `gold-300` solo se usa sobre noche; sobre el lacre o el papel crema es invisible.

### Campos

- Sobre papel: fondo `cream-100`, borde `rgba(16,24,32,.55)` (≈4:1), texto `ink-900`,
  `font-size: 1rem` mínimo (16 px), altura mínima 54 px.
- Focus: borde `cranberry-600` + anillo `ink-900` de 3 px con offset 2 px. No usar un
  anillo dorado sobre papel.
- `color-scheme: light` en el campo para que el date picker, los spinners y el autofill
  no salgan con estilos oscuros.
- El código va en mono, mayúsculas, `letter-spacing: .18em`, con un recuadro punteado
  opcional. Sigue siendo un único `<input>` real con `maxlength="8"`, `inputmode`,
  `autocapitalize="characters"` y `autocomplete="off"`.

### Estados de participante

| Estado | Metáfora | Icono | Color sobre papel |
| --- | --- | --- | --- |
| Sin confirmar | Sobre abierto, sin sellar | sobre abierto | `amber-700` (#8A5A00) o relleno `gold-400` con texto `ink-900` |
| Confirmado | Sobre cerrado, con solapa | sobre cerrado | pino |
| Asignado | Sobre lacrado, con brillo | sello de lacre | cranberry |

Siempre icono + texto. El color es refuerzo, no la única señal. **Nunca `gold-400`
como texto sobre crema**: no cumple contraste y rompe la regla de la sección 2.

### Farolillo de backend

- Un farolillo colgante pequeño en la cabecera.
- **Caído (`down`):** cristal apagado, gris-ámbar sin brillo y un aspa o cable cortado;
  texto honesto **"Sin conexión con el servidor"**. No decir "despertando": no hay
  servidor al otro lado. Es un estado distinto del lento, no una variante.
- **Lento (`slow`):** parpadeo suave ámbar (estático en reduced motion); texto
  **"Los elfos están despertando el servidor"**. Este es el **único** estado que habla
  de despertar.
- **Sano (`up`):** luz cálida estable; texto "Servidor conectado".
- `aria-live="polite"` **siempre presente en el DOM** (región vacía o con el texto
  actual). Si la región se monta al aparecer el texto, muchos lectores no la anuncian.
  El texto cambia dentro de la región; no se recrea el nodo.
- No cambiar el polling ni la lógica: solo el copy y el aspecto.

### Panel Santa

- En móvil: hoja a pantalla completa **sin tirador**, fondo de fieltro verde-noche y
  botón de cerrar de ≥ 44 × 44 px siempre visible. No prometer un gesto de arrastre
  que no existe.
- En escritorio: diálogo de dos columnas, máximo 960 px.
- La lista de participantes son filas de papel con el estado como sobre.
- Los overlays de contraseña y recuperación son tarjetas de papel con sello de lacre,
  no otro modal oscuro. Escala: panel 1000, overlay 1100, recuperación anidada 1150,
  toast 1200. El toast queda siempre por encima de todo.
- El fondo se bloquea, el foco se mueve al primer campo y vuelve al disparador al cerrar.
- **Escape cierra solo la capa superior**, en orden: recuperación → borrado → sorteo →
  panel. Nunca cierra el panel mientras hay un overlay encima.

### Sorteo

- La animación se lanza **solo después** de la respuesta real.
- Duración máxima 1,5 s; se puede saltar con clic, tecla o botón.
- Sobres que se barajan y se sellan; el resultado aparece con el número real de
  `emailsDispatched`.
- **Sin confeti en ningún caso.** El éxito es contenido: los sellos se posan y la carta
  queda cerrada. Nada de celebración estridente.
- La celebración contenida solo aparece cuando `emailsDispatched` coincide con el total
  de participantes asignados. Si es 0 o menor que el total, se muestra el aviso real ya
  existente, sin sellos de éxito.
- Con reduced motion, el estado final aparece de inmediato (sin barajar).

### Páginas de resultado

- `/confirmar`: sobre que se abre con un check animado para éxito; para caducado y
  sorteo ya hecho, un sello distinto (ámbar y cranberry) con el mismo texto real.
- `/recuperar`: carta de papel con dos campos y un sello; éxito con sobre cerrado.
- `/privacidad`: documento legal legible, 65–72 caracteres por línea, separadores
  como líneas de tinta. Sin decoración que compita con el texto.

## 8. Movimiento

- Animar solo `transform` y `opacity`.
- **Nunca animar `box-shadow`, `filter` ni `background-position`.** El brillo de las
  bombillas y las sombras de las etiquetas se animan con `opacity` sobre un
  pseudo-elemento (`::before`/`::after`) que ya lleva la sombra o el degradado.
- Un solo momento orquestado por pantalla: la entrada de la portada, no cada sección.
- Entrada: el sobre sube 12 px y aparece; las etiquetas se posan con un pequeño retardo.
- Nieve: 10–14 copos en móvil, 24 en escritorio; pausa con pestaña oculta.
- **Papá Noel en trineo:** capa decorativa de fondo, fuera del flujo del layout. No
  ocupa espacio, no empuja nada y no vive en la cabecera. Vuela de izquierda a
  derecha, siempre activo — también en móvil. Solo se detiene con
  `prefers-reduced-motion` (queda quieto y visible) o si el visitante pulsa el botón
  de pausa del pie. Un pase dura ~9 s y un reposo ~3–4 s dentro del mismo keyframe.
- **Estela:** 6–8 estrellas viajan con el trineo, como hijas del mismo elemento
  animado, colocadas detrás (a la izquierda si vuela hacia la derecha), cada una más
  pequeña y tenue que la anterior, con parpadeo de `opacity` escalonado mediante 2–3
  keyframes compartidos. No hay fila separada ni `drift`. Un solo elemento con
  `will-change`, nunca uno por estrella. Estrellas como SVG `<symbol>` definido una
  vez y reutilizado con `<use>`. Peso total del trineo + estela ≤ 5 KB.
- **Pills de estado:** nunca se animan. Hasta 100 filas en el panel; el estado se
  comunica con icono + texto. Sin pulso de opacidad en ninguna fila.
- **Farolillo:** respiración suave solo en estado `up`; parpadeo ámbar en `slow`;
  apagado en `down`, según la sección 7.
- **Reduced motion:** la guirnalda y la nieve quedan **estáticas y visibles**, no se
  eliminan. Papá Noel queda quieto y visible en un hueco del cielo. El parpadeo de
  `slow` pasa a ámbar fijo. El sorteo muestra el estado final sin barajar. La escena
  sigue siendo navideña sin movimiento.
- Sin animar filas de la lista de participantes una por una.

### Papá Noel en trineo — detalles de implementación

- **SVG inline:** un `<symbol id="star">` definido una vez, reutilizado con
  `<use>` para las 6–8 estrellas de la estela. Silueta de trineo, dos renos y Papá
  Noel, relleno plano cálido (crema/oro), ≤ 5 KB en total (trineo + estela).
  Sin imágenes, sin GIF, sin Lottie, sin canvas, sin dependencias nuevas.
- **Capa:** `position: fixed; inset: 0; overflow: hidden; pointer-events: none;
  aria-hidden="true"`; `z-index: var(--z-santa)`. Debe ir **por debajo del contenido**
  para no competir con la lectura. Nunca provoca scroll horizontal.
- **Tamaño y opacidad:** ~72 px de ancho en móvil, algo mayor en escritorio, y algo
  translúcido (`opacity` entre 0.7 y 0.9) para que no estorbe al titular ni a los
  campos cuando pase detrás.
- **Animación:** solo `transform`. El contenedor del trineo recorre la pantalla con
  `translateX` lineal de izquierda a derecha; el mismo contenedor sube y baja con
  `translateY` y `ease-in-out` formando un arco. Las estrellas de la estela son hijas
  de ese mismo contenedor, así que siguen el arco automáticamente. Sin JS para animar,
  sin `offset-path`, sin `filter`, sin `drop-shadow`, sin `box-shadow` animados.
  `will-change` solo durante el vuelo.
- **Cadencia:** ~9 s de vuelo + ~3–4 s de reposo dentro del mismo keyframe (fuera de
  pantalla, a la derecha). Primer vuelo con `animation-delay` de ~6 s.
- **Pausa:** `animation-play-state: paused` cuando la pestaña está oculta (como la
  nieve), cuando el panel Santa está abierto (`html.modal-open`) y cuando el visitante
  pulsa el botón de pausa del pie (`html.animations-paused`). La elección del botón se
  guarda en `localStorage`.
- **`prefers-reduced-motion`:** Papá Noel y la estela quedan quietos y visibles, igual
  que guirnalda y nieve.
- **Sustituye, no se suma:** si compite con nieve y guirnalda, reducir los copos de
  nieve. No vuela mientras se anima el sorteo.

### Botón de pausa (pie de página)

- WCAG 2.2.2 (nivel A): una animación automática que dura más de 5 s necesita un
  mecanismo de pausa. El botón vive en el pie, junto al enlace de privacidad.
- Dos claves de i18n: `app.pauseAnimations` (en reproducción) y
  `app.resumeAnimations` (pausado). `aria-pressed` refleja el estado.
- Por defecto las animaciones están encendidas. Al pulsar, se añade la clase
  `html.animations-paused`, que para Papá Noel, la estela, la nieve y la guirnalda
  (quedan visibles y quietas). La elección se guarda en `localStorage` y se lee al
  montar.

## 9. Prohibido

- Gradientes morados genéricos, glassmorphism por defecto, tarjetas SaaS idénticas.
- Eyebrows en mayúsculas sobre cada bloque; solo donde aporten información real.
- "01 / 02 / 03" decorativos: los pasos son una secuencia real, pero no se numeran
  dos veces.
- Flechas "→" pegadas a cada CTA.
- Rojo y verde saturados de supermercado; el rojo es lacre, el verde es pino.
- Imágenes remotas, fuentes de Google, CDN, iconos de terceros en runtime.
- Confeti, sonidos automáticos o animaciones que bloqueen la acción.
- Cualquier cambio de lógica, endpoint, payload o flujo.

## 10. Accesibilidad y responsive

- Zonas táctiles ≥ 44 × 44 px; inputs con `font-size` ≥ 16 px.
- `100dvh`, `env(safe-area-inset-*)`, sin scroll horizontal.
- **`app.html`:** `viewport-fit=cover` en el meta viewport (sin él, los safe-area insets
  valen 0) y `theme-color` acorde al fondo nocturno.
- **`color-scheme`:** `dark` en la raíz y `light` en las superficies de papel, para que
  el selector de fecha, los spinners numéricos y el autofill no desentonen.
- Foco visible en todos los controles; orden de tabulación natural. Sobre papel, anillo
  `ink-900`; sobre noche, `gold-300`.
- `aria-live` para estados dinámicos (copia, sorteo, backend, errores). La región existe
  siempre en el DOM; solo cambia su contenido.
- Contraste AA ≥ 4.5:1 en texto normal; ≥ 3:1 en texto grande y bordes de control.
- `prefers-reduced-motion`: guirnalda y nieve **estáticas** (no eliminadas), `slow` en
  ámbar fijo y sorteo sin animación. La app sigue siendo navideña sin movimiento.
- ES/EN con las mismas claves y placeholders; `check-i18n.js` debe pasar.
- Lighthouse móvil objetivo: Performance ≥ 90, Accessibility ≥ 95.

## 11. Auditoría previa (antes de rediseñar)

Hallazgos verificados sobre el render actual, no sobre el código futuro:

1. **Escritorio desaprovechado.** A 1440 px todo sigue en una columna de 720 px
   centrada, con grandes vacíos laterales. La composición no cambia respecto al móvil.
   Corrección: split asimétrico 5/12 + 6/12 y shell de 1200 px.
2. **El estado del backend flota sobre el contenido.** En móvil, la píldora fija
   inferior izquierda se superpone a los campos del formulario y no pertenece a la
   cabecera. Corrección: farolillo integrado en la cabecera, con texto solo cuando
   hace falta.
3. **Confirmado y asignado comparten el mismo verde.** Aunque cambian icono y texto,
   los dos estados se leen casi igual en la lista. Corrección: confirmado en pino,
   asignado en lacre, sin confirmar en ámbar; tres materiales distintos.

Estos tres hallazgos guían la Fase 1–4, pero no autorizan cambios de lógica.

### Repaso específico a 360 px, teclado y foco

Medido en el navegador sobre la app actual, no sobre el código futuro.

4. **El panel Santa no recibe el foco ni lo atrapa.** Al abrirlo con teclado, el foco
   se queda en el botón de la cabecera. `Tab` sigue recorriendo la página de fondo
   (pestañas, campos, enlace de privacidad) aunque el diálogo tenga `aria-modal="true"`.
   Las puertas de contraseña sí enfocan su input, pero `Tab` también se escapa tras
   tres pulsaciones. Corrección: enfocar el diálogo o su primer campo al abrir, ciclo
   de foco dentro de la capa superior, fondo `inert`/`aria-hidden` y foco atrapado en
   cada overlay.
5. **El foco no vuelve al disparador al cerrar.** Tras `Escape`, el foco queda en el
   enlace de privacidad del fondo o en `body`, no en "Panel Santa". Corrección: guardar
   el disparador y restaurar el foco al cerrar la capa.
6. **Objetivos táctiles pequeños.** EN/ES miden 34×34 px; refrescar 30×30; borrar
   participante 34×34; borrar juego 42 px de alto. Por debajo de 44×44. Corrección:
   ampliar el área táctil con padding o pseudo-elemento sin agrandar el icono.
7. **Pestañas sin navegación por flechas.** Tienen `role="tablist"`/`role="tab"`, pero
   `ArrowRight`/`ArrowLeft` no mueven el foco ni seleccionan. Ambos tabs están en el
   orden de tabulación (sin roving `tabindex`), y `aria-controls` apunta al mismo
   `#tab-content` sin `aria-labelledby`. Corrección: patrón WAI-ARIA completo
   (flechas, Home/End, `tabindex` móvil y panel etiquetado).
8. **El héroe no se compacta con `#codigo=`.** A 390×844 el titular, la entradilla y
   las tres píldoras ocupan 356 px. El código empieza en y=676 y el nombre en y=803,
   cortado por el borde inferior (844). No existe ningún estado compacto. Corrección:
   detectar el hash y reducir titular, entradilla y espaciado para que código y nombre
   se vean sin scroll.
9. **La píldora del backend se superpone al formulario a 360.** Medido: formulario
   desde y=533 y píldora fija en y=752–786. Confirma el hallazgo 2 con números.
10. **La región `aria-live` del backend se desmonta.** `{#if visible}` elimina el nodo
    a los 4 s en `up`; al volver a montarse, muchos lectores no anuncian el cambio.
    Corrección: región siempre presente, solo cambia el texto (sección 7).
11. **El foco de los campos depende de un halo tenue.** El anillo actual es
    `rgba(233,203,123,.12)` de 4 px; la señal principal es el borde dorado al 55 %.
    En papel será invisible. Corrección: anillo sólido de 2–3 px (`ink-900` sobre
    papel, `gold-300` sobre noche), no solo un halo translúcido.
12. **La cabecera a 360 cabe, pero justa.** Marca 155 px + acciones 125 px + gap 48 px
    = 328 px, sin scroll horizontal. El título se trunca y el panel ya es solo icono.
    No añadir más acciones a la cabecera móvil.

Con esto, la Fase 1 puede convertir los tokens sin arrastrar los defectos anteriores.
