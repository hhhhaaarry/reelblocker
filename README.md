# ReelBlocker

Instagram sin mecanismos de enganche: la app muestra la versión web de Instagram en un WebView propio y oculta las Stories ajenas, los Reels encadenados y el contenido sugerido, manteniendo el feed de cuentas seguidas, los mensajes, la búsqueda y la subida de contenido.

> ReelBlocker es un proyecto independiente y no está afiliado a Instagram ni a Meta.

Estado: **fase de preparación** (app vacía). La especificación completa está en [`docs/spec.md`](docs/spec.md).

## Instalar en Android (Obtainium)

1. Instala [Obtainium](https://github.com/ImranR98/Obtainium).
2. Mientras el repositorio sea privado: crea un token de GitHub *fine-grained* con acceso solo a este repositorio y permiso *Contents: Read-only*, y pégalo en Obtainium → Ajustes → GitHub.
3. Obtainium → Añadir app → URL `https://github.com/hhhhaaarry/reelblocker`.
4. Para recibir las versiones de prueba, activa «Incluir pre-releases» en la configuración de la app.

## Desarrollo

- Android: `cd android && ./gradlew assembleDebug` (JDK 17+ y Android SDK 36).
- Releases: cada tag `v*` dispara `.github/workflows/release.yml`, que compila, firma y publica el APK. Ver `CLAUDE.md`.
