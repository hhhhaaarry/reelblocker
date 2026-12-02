# ReelBlocker

Instagram sin mecanismos de enganche: la app muestra la versión web de Instagram en un WebView propio y oculta las Stories ajenas, los Reels encadenados y el contenido sugerido, manteniendo el feed de cuentas seguidas, los mensajes, la búsqueda y la subida de contenido.

> ReelBlocker es un proyecto independiente y no está afiliado a Instagram ni a Meta.

Estado: **fase 0** (prueba de viabilidad en Android). La especificación completa está en [`docs/spec.md`](docs/spec.md).

## Instalar en Android (Obtainium)

1. Instala [Obtainium](https://github.com/ImranR98/Obtainium).
2. Obtainium → pestaña «Añadir aplicación» (icono +) → URL `https://github.com/hhhhaaarry/reelblocker`. No hace falta token: el repositorio es público.
3. Para recibir las versiones de prueba, activa «Incluir versiones preliminares» antes de pulsar el + junto a la URL.

## Desarrollo

- Android: `cd android && ./gradlew assembleDebug` (JDK 17+ y Android SDK 36).
- Releases: cada tag `v*` dispara `.github/workflows/release.yml`, que compila, firma y publica el APK. Ver `CLAUDE.md`.
