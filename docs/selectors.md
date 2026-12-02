# Selectores verificados

Registro de cada selector usado en `shared/rules.css` y `shared/rules.js` (C4).
Un selector solo entra aquí si se ha observado en el DOM real de Instagram; si no, se marca `SIN VERIFICAR` (spec §0.6).

| Requisito | Selector | Qué oculta o detecta | Verificado el | Captura |
|---|---|---|---|---|
| R1 | `div:has(> [role="button"][aria-label^="Historia de "] + [role="button"][aria-label^="Historia de "]) > [role="button"][aria-label^="Historia de "]:not(:first-child)` | Las burbujas del carrusel de Stories de la home salvo la primera («Tu historia») | 2 dic 2026 | Inspección del DOM en «ReelBlocker debug» (Android 16, WebView 157, Instagram en español): 10 burbujas `div[role=button]` hermanas con `aria-label` «Historia de USER, vista» / «Historia de USER, no vista»; la primera contiene «Tu historia». En la home la etiqueta no aparece fuera del carrusel. Tras aplicar la regla: 10 burbujas, 1 visible («Tu historia»). Captura anonimizada, sin guardar contenido (N2) |
| R3 | Rutas `/stories/<cuenta>/…` y `/stories/highlights/<id>/` (rules.js) | Detecta el cambio de cuenta dentro del visor de Stories y vuelve a la pantalla desde la que se abrió | 2 dic 2026 | Fixtures `story-propia`, `story-ajena` (abierta desde el aro del perfil) y `perfil`. El aro del perfil no lleva «Historia de …», así que R1 no lo toca. `SIN VERIFICAR`: si el avance automático usa `pushState` o `replaceState` (rules.js admite los dos) |
| R4a | `div:has(> span > div > a[href="/reels/"])` y `a[href="/reels/"]` | Icono de Reels de la barra inferior | 2 dic 2026 | Fixture `home`: cada icono de la barra es `div > span > div > a`. En el móvil, tras la regla, el enlace no es visible |
| R4a / R4b | Rutas `/reels/…` (sección y `/reels/audio/…`, R4a) y `/<cuenta>/reel/<id>/` o `/reel/<id>/` (R4b) (rules.js) | Bloquea la sección Reels (R4a) y el paso a un Reel de otra cuenta o sin cuenta en la URL (R4b) | 2 dic 2026 | Fixtures `reels` (`/reels/<id>/`) y `reel` (`/<cuenta>/reel/<id>/` desde el perfil). En el móvil, `pushState('/reels/')` vuelve a `/` y emite `blocked R4` |
| R4b | En `/direct/…`: ancestro más alto con un solo `<video>` y enlace de autor `a[href="/<cuenta>/reels/"]` (rules.js) | Reels de la lista deslizable que Instagram monta bajo un Reel recibido por mensaje, si no son de la cuenta del enviado | 2 dic 2026 | Fixture `mensajes-reel`: la URL sigue en `/direct/t/<id>/`; dentro de una `<section>`, el Reel enviado y, a su lado, una lista de 15 Reels de cuentas distintas. Harry lo detectó al deslizar en el móvil |
| R5 | `main article` en la home, oculto (`visibility: hidden`, conserva su altura) salvo `[data-reelblocker="ok"]` | Toda publicación del feed hasta que rules.js la clasifica | 2 dic 2026 | Fixtures `home`, `home-sugerencias` y `home-fin-feed`: cada publicación es un `<article>` hermano |
| R5 | Texto «Publicidad» / «Patrocinado» / «Sugerencia(s) para ti» dentro del `<article>`; `[role="button"]` con texto «Seguir» | Anuncios y publicaciones de cuentas no seguidas | 2 dic 2026 | Fixture `home-sugerencias`: 2 anuncios con «Publicidad» y 4 publicaciones con botón «Seguir» en la cabecera. «Patrocinado» y «Sugerencia para ti» no aparecieron en la web: se mantienen por la experiencia de la app oficial (C5) |
| R5 | `img[alt^="Foto del perfil de "]` dentro del `<article>` | Cabecera ya cargada: solo entonces se puede dar la publicación por buena | 2 dic 2026 | Todas las publicaciones de los fixtures lo tienen |
| R5 | Textos «Estás al día», «Has visto todas las publicaciones nuevas…» y «Publicaciones sugeridas» | Aviso de fin del feed: todo `<article>` posterior se oculta; el título «Publicaciones sugeridas» también | 2 dic 2026 | Fixture `home-fin-feed`: el aviso es hermano de los `<article>` y todo lo que sigue es sugerido. En la web no existe el enlace «Publicaciones anteriores» (§9) |
| R6 | `main > :not(nav):has(a[href^="/p/"], a[href*="/reel/"])` en `/explore/…` | La cuadrícula de Explorar; el `<nav>` con `input[type="search"]` queda visible | 2 dic 2026 | Fixture `explorar`: `main` contiene el `<nav>` del buscador y un div con 20 enlaces `/p/`. Resultados de búsqueda verificados en el móvil el 2 dic 2026: `/explore/search/` los pinta dentro del mismo `<nav>`; con la regla, 9 de 9 enlaces a perfiles visibles y ninguna publicación |
| R13 | `[role="button"][aria-label^="Historia de "]` y `main article` en la home; `main input[type="search"]` en Explorar | Elementos que deben existir; si faltan 5 s después de navegar, el modo diagnóstico avisa | 2 dic 2026 | Los mismos fixtures |

**Límites conocidos de R1** (C5: se revisan con R13 en la fase 1):

- Depende de Instagram en español («Historia de …»). Con otro idioma la regla no actúa: `SIN VERIFICAR` qué etiqueta usa.
- Supone que «Tu historia» es siempre la primera burbuja, como se observó.
- No observado: cómo es «Tu historia» cuando no tienes Story publicada. Si entonces no lleva `aria-label` «Historia de …» y solo hay **una** burbuja ajena, el `:has()` no encuentra dos seguidas y esa burbuja se vería. Hay que capturarlo cuando no haya Story propia.


**Límites conocidos de R3–R6:**

- Todos los textos están en español. Si `<html lang>` no es `es` (verificado: Instagram pone `lang="es"`), R5 no da ninguna publicación por buena y el feed queda oculto (C5); el modo diagnóstico lo avisa. R1, R6 y R4 (icono) dependen de etiquetas en español o de `href` y no se han probado en otros idiomas: `SIN VERIFICAR`.
- R5 depende de que el aviso de fin del feed siga siendo hermano de los `<article>`. Si cambia, R13 no lo detecta (el aviso es opcional); los tests con `home-fin-feed` sí.
