# ReelBlocker

Instagram sin mecanismos de enganche: la app muestra la versión web de Instagram en un WebView propio y oculta las Stories ajenas, los Reels encadenados y el contenido sugerido, manteniendo el feed de cuentas seguidas, los mensajes, la búsqueda y la subida de contenido.

> ReelBlocker es un proyecto independiente y no está afiliado a Instagram ni a Meta.

Estado: **fase 2** (app completa en Android). La especificación completa está en [`docs/spec.md`](docs/spec.md).

## Qué hace

| Se oculta | Sigue funcionando |
|---|---|
| Las Stories de otras cuentas en la parte de arriba de la home | Tu propia Story («Tu historia») y subir Stories |
| La sección Reels y pasar de un Reel a otro de una cuenta distinta | Ver un Reel concreto (desde un perfil o un mensaje) |
| Anuncios y publicaciones sugeridas en el feed | El feed de las cuentas que sigues |
| La cuadrícula de Explorar | El buscador de cuentas y los perfiles |
| | Mensajes, notificaciones y publicar fotos, Stories y Reels |

Las Stories de una cuenta se pueden ver entrando en su perfil y tocando su foto.

## Instalar en Android

**Necesitas:** un móvil Android 10 o superior e Instagram configurado **en español**. Con otro idioma la app oculta el feed entero, por precaución.

Hay dos formas. Elige una:

- **Opción A · Obtainium (recomendada).** Te avisa de cada versión nueva y se actualiza con un toque. Es importante porque Instagram cambia a menudo y las reglas se van ajustando.
- **Opción B · Solo el APK.** Más rápido la primera vez, pero tendrás que actualizar a mano.

---

### Opción A · Con Obtainium (recomendada)

Obtainium es una app gratuita y de código abierto que instala apps directamente desde GitHub y te avisa cuando sale una versión nueva.

**1. Instala Obtainium**

1. En el móvil, abre esta página: <https://github.com/ImranR98/Obtainium/releases/latest>
2. Baja hasta el apartado **Assets** y toca el archivo que termina en **`arm64-v8a-release.apk`** (sirve para casi todos los móviles actuales).
3. Cuando termine la descarga, toca la notificación o abre el archivo desde «Descargas».
4. Si Android dice que no puede instalar apps de esta fuente: toca **Ajustes**, activa **Permitir de esta fuente** y vuelve atrás. El nombre exacto cambia según el fabricante, pero siempre es un interruptor para permitir instalar desde el navegador.
5. Toca **Instalar**.

**2. Añade ReelBlocker en Obtainium**

1. Abre Obtainium.
2. Abajo, toca la pestaña **Añadir aplicación**.
3. En el campo de la URL, pega exactamente esto:
   ```
   https://github.com/hhhhaaarry/reelblocker
   ```
4. Toca el botón **Añadir** (el **+** que hay junto a la URL). No hace falta tocar ninguna otra opción ni poner ningún token.
5. Obtainium encuentra la última versión y la añade a su lista.

**3. Instala ReelBlocker**

1. En Obtainium, ve a la pestaña **Aplicaciones** (abajo) y toca **ReelBlocker**.
2. Toca **Instalar**.
3. La primera vez, Android pedirá permiso para que Obtainium instale apps: toca **Ajustes**, activa **Permitir de esta fuente**, vuelve atrás y toca **Instalar** otra vez.
4. Si aparece un aviso de Google Play Protect, toca **Más detalles** y luego **Instalar de todas formas**. Sale porque la app no viene de Google Play, no porque haya nada raro (el código es público en este repositorio).

**4. Actualizaciones**

Obtainium mira cada cierto tiempo si hay versión nueva y te manda una notificación. Para actualizar:

1. Abre Obtainium (o toca la notificación).
2. Toca **ReelBlocker** → **Actualizar**.

Si quieres comprobarlo a mano, en la lista de aplicaciones de Obtainium desliza hacia abajo. Al actualizar **no se pierde la sesión** de Instagram.

---

### Opción B · Solo el APK

1. En el móvil, abre esta página: <https://github.com/hhhhaaarry/reelblocker/releases/latest>
2. En **Assets**, toca el archivo **`reelblocker-v….apk`**.
3. Abre el archivo descargado y toca **Instalar**. Si Android pide permiso para instalar desde el navegador, o sale el aviso de Play Protect, haz lo mismo que en los pasos 1.4 y 3.4 de la opción A.

**Para actualizar:** repite los mismos pasos con la versión nueva, instalándola encima de la que tienes, sin desinstalar. No se pierde la sesión. Si en algún momento quieres avisos automáticos, pasa a la opción A cuando quieras: no hace falta desinstalar nada.

---

### Primer uso

1. Abre **ReelBlocker** e inicia sesión con tu **usuario (o correo) y contraseña** de Instagram. «Iniciar sesión con Facebook» no funciona dentro de la app.
2. La sesión se queda guardada: no tendrás que volver a entrar al cerrar la app ni al actualizar.

### Si ves algo que no debería verse

Un anuncio, una publicación sugerida, un Reel o una Story de otra cuenta… Haz una **captura de pantalla** y mándasela a quien te pasó la app, o abre un *issue* en este repositorio. Así se ajustan las reglas para la siguiente versión.

### ¿Es seguro?

- La app solo se conecta a `instagram.com`: no tiene analítica, ni servidores propios, ni envía nada a nadie.
- No lee, guarda ni transmite tus publicaciones ni tus mensajes. Tu contraseña se escribe en la web de Instagram, igual que en el navegador.
- El código es público en este repositorio y cualquiera puede revisarlo.

## Desarrollo

- Android: `cd android && ./gradlew assembleDebug` (JDK 17+ y Android SDK 36).
- Tests de las reglas: `cd shared/test && npm install && npm test`.
- Releases: cada tag `v*` dispara `.github/workflows/release.yml`, que compila, firma y publica el APK. Ver `CLAUDE.md`.
