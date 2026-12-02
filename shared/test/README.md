# Tests del motor de reglas

```bash
cd shared/test
npm install   # solo la primera vez: instala playwright-core
npm test
```

`rules.test.mjs` abre cada captura como si fuera `https://www.instagram.com/<ruta>` en Chromium (sin red: todas las peticiones se responden o cancelan en el test), inyecta `rules.css` y `rules.js` como el envoltorio Android y comprueba qué se ve y qué navegación se bloquea. Usa el Chromium de playwright-core o, si no está instalado, el que indique `CHROME_PATH` o el de la caché de Playwright del Mac.

`fixtures/` guarda capturas **anonimizadas** del DOM real de Instagram (fase 1, tarea 1). Los tests las cargan para comprobar qué ocultan `rules.css` y `rules.js` y qué navegación bloquean.

| Fixture | Pantalla | Ruta |
|---|---|---|
| `home.html` | Home, arriba (carrusel de Stories) | `/` |
| `home-sugerencias.html` | Feed con anuncios y botones «Seguir» | `/` |
| `home-fin-feed.html` | Aviso «Estás al día» y «Publicaciones sugeridas» | `/` |
| `story-propia.html` | Visor de la Story propia | `/stories/USER1/` |
| `perfil.html` | Perfil de una cuenta seguida con Story activa | `/USER2/` |
| `story-ajena.html` | Story ajena abierta desde el aro del perfil | `/stories/USER2/` |
| `reel.html` | Reel suelto abierto desde un perfil | `/USER2/reel/REEL1/` |
| `reels.html` | Pestaña Reels | `/reels/REEL1/` |
| `explorar.html` | Cuadrícula de Explorar | `/explore/` |
| `mensajes.html` | Bandeja de mensajes (modo estricto) | `/direct/inbox/` |
| `mensajes-reel.html` | Reel recibido abierto en el chat, con la lista de Reels de otras cuentas (estricto) | `/direct/t/THREAD1/` |

## Capturar una pantalla nueva

1. Conecta el móvil por USB con la depuración USB activada y abre **«ReelBlocker debug»** (`./gradlew installDebug`).
2. Navega a la pantalla.
3. `node shared/test/tools/capture.mjs <nombre> [--strict]`. Usa `--strict` en mensajes y Stories.
4. Revisa los textos conservados que muestra el comando antes de hacer commit (N2).

`tools/snapshot.js` hace la anonimización dentro de la página: los usuarios pasan a USER1, USER2…; los identificadores, a POST1, REEL1…; los textos que no son de interfaz, a `[texto]`; y las imágenes se guardan sin `src`. Nada de contenido del usuario sale del móvil sin anonimizar.
