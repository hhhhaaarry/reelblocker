# Selectores verificados

Registro de cada selector usado en `shared/rules.css` y `shared/rules.js` (C4).
Un selector solo entra aquí si se ha observado en el DOM real de Instagram; si no, se marca `SIN VERIFICAR` (spec §0.6).

| Requisito | Selector | Qué oculta o detecta | Verificado el | Captura |
|---|---|---|---|---|
| R1 | `div:has(> [role="button"][aria-label^="Historia de "] + [role="button"][aria-label^="Historia de "]) > [role="button"][aria-label^="Historia de "]:not(:first-child)` | Las burbujas del carrusel de Stories de la home salvo la primera («Tu historia») | 2 dic 2026 | Inspección del DOM en «ReelBlocker debug» (Android 16, WebView 157, Instagram en español): 10 burbujas `div[role=button]` hermanas con `aria-label` «Historia de USER, vista» / «Historia de USER, no vista»; la primera contiene «Tu historia». En la home la etiqueta no aparece fuera del carrusel. Tras aplicar la regla: 10 burbujas, 1 visible («Tu historia»). Captura anonimizada, sin guardar contenido (N2) |

**Límites conocidos de R1** (C5: se revisan con R13 en la fase 1):

- Depende de Instagram en español («Historia de …»). Con otro idioma la regla no actúa: `SIN VERIFICAR` qué etiqueta usa.
- Supone que «Tu historia» es siempre la primera burbuja, como se observó.
- No observado: cómo es «Tu historia» cuando no tienes Story publicada. Si entonces no lleva `aria-label` «Historia de …» y solo hay **una** burbuja ajena, el `:has()` no encuentra dos seguidas y esa burbuja se vería. Hay que capturarlo cuando no haya Story propia.

