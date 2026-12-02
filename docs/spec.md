# ReelBlocker — Dossier del proyecto

2 dic 2026 · harry

> Transcripción en Markdown del PDF original «ReelBlocker — Dossier del proyecto». Es la fuente de verdad del proyecto: el agente actualiza aquí el checklist (§6) y las decisiones (§9).

## 0. Instrucciones para el agente

Este documento es la especificación de ReelBlocker. Está escrito para que un agente de programación (Claude Opus 5.5 u otro) lo ejecute fase a fase con supervisión de Harry.

1. Lee el documento completo antes de escribir código. Las secciones 2 (restricciones) y 3 (requisitos) prevalecen sobre cualquier otra.
2. Trabaja solo en la fase activa (sección 5). No adelantes tareas de fases posteriores.
3. Cada requisito tiene un ID (`R1`, `R2`…). Cita el ID en commits, comentarios de código y resúmenes.
4. Una fase está terminada solo cuando cumple todos sus criterios de aceptación y has ejecutado su verificación. Informa de cada criterio como `cumple` / `no cumple` con la evidencia (log, captura, test).
5. Si un criterio no se puede verificar en tu entorno (por ejemplo, requiere el móvil físico o iniciar sesión en Instagram), detente y pide a Harry que lo pruebe, indicando los pasos exactos.
6. No inventes selectores, rutas ni comportamientos de Instagram. Si no los has observado en el DOM real, márcalos como `SIN VERIFICAR` y pide un volcado o captura.
7. Ante ambigüedad, elige la opción más restrictiva para el usuario (bloquear de más antes que de menos), señala la decisión en el resumen y añádela a la sección 9.
8. Idioma: código y nombres en inglés; comentarios, textos de interfaz y resúmenes en español.
9. Actualiza el checklist (sección 6) al cerrar cada tarea.

**Contexto del desarrollador:** Harry es desarrollador web (JavaScript, PHP, Pug) con poca experiencia en Android e iOS. Explica los pasos de Android Studio y Xcode con detalle. Equipo: MacBook M1 y Nothing Phone (2) con Android 16. No tiene iPhone: iOS se prueba en el simulador de Xcode.

## 1. Contexto y objetivo

ReelBlocker es una app para Android e iOS que da acceso a Instagram a través de su versión web, eliminando los mecanismos de enganche: el usuario ve lo que busca, pero no puede encadenar contenido infinito ni recibir contenido sugerido.

**Usuarios:** Harry, un amigo y un grupo creciente de personas interesadas (decenas), todas con uso compulsivo de Instagram. Se distribuye fuera de las tiendas oficiales (sección 8).

**Modelo de uso:** hay dos modos. Modo recomendado: la app oficial de Instagram NO está instalada, ReelBlocker es la única forma de usar Instagram en el móvil y saltarse el bloqueo exige un acto deliberado (instalar la app oficial). Modo notificaciones (solo Android, opcional): la app oficial sigue instalada para recibir notificaciones push, y al pulsar una se abre ReelBlocker en vez de Instagram (R16). No hay guardián que impida abrir la app oficial: es decisión del usuario. Cada usuario elige también qué reglas aplicar (R10, R15).

**Se bloquea (perfil Estricto; cada regla se puede desactivar):**

- El carrusel de Stories de otras cuentas en la home.
- La pestaña Reels y el scroll de un Reel a otro de una cuenta distinta.
- El salto automático de las Stories de una persona a las de la siguiente.
- Todo contenido de cuentas que el usuario no sigue: sugerencias, anuncios, Reels recomendados.

**Se mantiene:**

- Feed de cuentas seguidas, incluidas las publicaciones anteriores.
- Tu propia Story: verla y añadir una nueva desde "Tu historia".
- Subir contenido: publicaciones, Stories y Reels propios.
- Perfiles, búsqueda, mensajes y el contenido que te envían.

**Antecedente:** existe un prototipo Android (ReelBlocker v14) basado en un servicio de accesibilidad sobre la app oficial. Validó las reglas, pero se abandona: depende de la app oficial instalada, sus capas van con retraso al hacer scroll y requiere un permiso muy sensible. Sus aprendizajes están en el anexo de la sección 9.

## 2. Restricciones no negociables

Estas reglas se aplican en todas las fases. Si una tarea entra en conflicto con ellas, la tarea pierde.

**DEBE:**

- `C1` Cargar Instagram exclusivamente desde `https://www.instagram.com` dentro de un WebView propio (Android `WebView`, iOS `WKWebView`).
- `C2` Definir todas las reglas de bloqueo en dos archivos compartidos por ambas plataformas: `rules.css` y `rules.js`. Los envoltorios nativos solo los inyectan y les pasan la configuración.
- `C3` Ocultar con CSS antes del primer pintado siempre que sea posible (inyección al inicio del documento), y recurrir a JS solo para lo que dependa de la navegación.
- `C4` Basar los selectores en atributos estables: `aria-label`, `role`, `href` y texto visible. Cada selector va acompañado de un comentario con la fecha en que se verificó.
- `C5` Fallar de forma restrictiva: si una regla no puede determinar si un contenido es de una cuenta seguida, lo oculta.
- `C6` Guardar la sesión de Instagram (cookies) de forma persistente entre arranques.

**NO DEBE:**

- `N1` Declarar ni usar acceso a Internet para nada que no sea cargar instagram.com y sus recursos. Sin analítica, telemetría, servidores propios ni actualizaciones remotas de reglas.
- `N2` Leer, almacenar o transmitir contenido del usuario: mensajes, credenciales, publicaciones. Las estadísticas locales solo cuentan eventos de bloqueo. Excepción R16: el contenido de las notificaciones de Instagram se procesa en memoria para reenviarlas y nunca se guarda ni se registra.
- `N3` Automatizar acciones en Instagram (likes, follows, comentarios, mensajes). Las reglas solo ocultan elementos y controlan la navegación.
- `N4` Usar APIs privadas de Instagram, modificar sus peticiones de red o hacerse pasar por la app oficial.
- `N5` Bloquear la subida de contenido, la propia Story, los mensajes, la búsqueda ni los perfiles.
- `N6` Depender de que la app oficial de Instagram esté instalada, ni intentar bloquearla. Solo el modo notificaciones (R16), opcional, interactúa con ella.

## 3. Requisitos funcionales

Cada requisito tiene un criterio de aceptación comprobable. Los marcados como configurables aparecen en ajustes (`R10`); el resto está siempre activo.

| ID | Requisito | Criterio de aceptación | Configurable |
|---|---|---|---|
| R1 | Ocultar el carrusel de Stories de la home salvo el elemento "Tu historia" | En la home solo se ve y responde "Tu historia"; las burbujas de otras cuentas no se ven ni se pueden pulsar | Sí |
| R2 | Permitir ver la propia Story y añadir una nueva | Desde "Tu historia" y desde el propio perfil se abre la Story propia o el flujo de creación, y se publica una Story de prueba | No |
| R3 | Stories de otras cuentas solo desde su perfil o el halo de su foto, sin salto al siguiente usuario | Si el visor de Stories cambia de usuario (por avance automático o deslizando), se cierra o vuelve a la pantalla de origen en menos de 500 ms | Sí |
| R4 | Sin pestaña Reels ni scroll entre Reels de cuentas distintas | El enlace a la sección Reels no se ve; entrar en ella por URL devuelve atrás; un Reel concreto abierto desde perfil, mensaje o feed se reproduce; pasar a un Reel de otra cuenta devuelve atrás; los Reels de la misma cuenta se pueden pasar. Se configura en dos partes: R4a (sección y pestaña Reels) y R4b (Reels encadenados de otras cuentas, también los que se abren desde mensajes) | Sí |
| R5 | Feed solo con cuentas seguidas | Se ocultan publicaciones con "Sugerencia para ti", "Publicidad", "Patrocinado", botón "Seguir" en la cabecera y bloques de sugerencias. Tras el aviso "Has visto las publicaciones más recientes" solo queda visible el enlace "Publicaciones anteriores", y al final de estas tampoco aparece contenido sugerido | Sí |
| R6 | Ocultar la cuadrícula de Explorar | La sección Explorar no muestra la cuadrícula; el buscador de cuentas sigue funcionando | Sí (por defecto, activado) |
| R7 | Subir contenido | Se publica una foto en el feed, una Story y un Reel desde el dispositivo, eligiendo archivo de la galería y usando la cámara | No |
| R8 | Mensajes completos | Se leen y envían mensajes; un Reel o publicación recibido por mensaje se abre (con `R4` aplicado al deslizar) | No |
| R9 | Navegación nativa | Gesto o botón atrás recorre el historial del WebView y solo sale de la app en la pantalla inicial; pull-to-refresh en la home; pantalla completa; los enlaces a sitios distintos de instagram.com se abren en el navegador del sistema | No |
| R10 | Pantalla de ajustes | Interruptor general; selector de Stories en tres niveles (carrusel oculto salvo «Tu historia»: R1 + R3; carrusel visible pero sin pasar de un perfil a otro: R3; libre); interruptores para la pestaña Reels (R4a), los Reels encadenados (R4b), las sugerencias del feed (R5) y la cuadrícula de Explorar (R6); y perfiles Estricto, Equilibrado y Personalizado (R15); los cambios se guardan, se pasan a `rules.js` y se aplican sin reiniciar la app | No |
| R11 | Fricción al relajar el bloqueo | Desactivar una regla o el interruptor general surte efecto tras una espera (10 min por defecto) y se puede cancelar; activar es inmediato; el desbloqueo temporal completo se rige por R18; PIN opcional del compañero para cualquier cambio que relaje | No |
| R12 | Estadísticas locales | Recuento diario de bloqueos por regla, visible en ajustes y guardado solo en el dispositivo (`N1`, `N2`) | No |
| R13 | Modo diagnóstico | Con el modo activo, `rules.js` registra qué reglas actúan y avisa cuando una regla esperada no encuentra su elemento (señal de que Instagram ha cambiado) | No |
| R14 | Aspecto de lo oculto | Las zonas ocultas muestran un texto discreto con los colores de Instagram en modo claro y oscuro; no quedan huecos rotos ni saltos de diseño | No |
| R15 | Primer arranque con elección de perfil: Estricto (todas las reglas), Equilibrado (R3, R4a, R4b, R5 y R6: carrusel visible, pero sin pasar de un perfil a otro) o Personalizado (interruptor por regla) | En el primer arranque, antes de iniciar sesión, se elige perfil sin fricción; después, pasar a un perfil más permisivo aplica R11. Cada regla explica en una línea qué bloquea | No |
| R16 | Modo notificaciones (solo Android): con la app oficial instalada, las notificaciones de Instagram abren ReelBlocker | Con el permiso de acceso a notificaciones (NotificationListenerService), cada notificación de com.instagram.android se cancela y se vuelve a publicar con el mismo título y texto; al pulsarla se abre ReelBlocker en la sección correspondiente (mensajes en la bandeja de entrada, actividad en notificaciones). Si el tipo no se reconoce, se abre la home. En iOS no aplica | Sí (desactivado por defecto) |
| R17 | Abrir enlaces de instagram.com en ReelBlocker (solo Android) | La app declara los enlaces de instagram.com y la pantalla de ajustes guía al usuario para activarlos en "Abrir enlaces compatibles". Un enlace recibido por WhatsApp se abre en ReelBlocker con las reglas aplicadas (si la app oficial está instalada, puede tener prioridad). En iOS no aplica | No |
| R18 | Modo libre: desbloqueo temporal con fricción que permite usar Instagram con normalidad, con todas las reglas desactivadas | Botón "Usar Instagram sin bloqueo" en el menú de la app. Pasos: 1) elegir duración (10, 20 o 30 min; máximo 60); 2) escribir una frase fija mostrada en pantalla (por ejemplo, "Elijo usar Instagram sin límites durante 20 minutos"); 3) cuenta atrás de 3 min con la app en primer plano, que se reinicia si se sale. Cada desbloqueo del mismo día duplica la espera (3, 6, 12 min…). Durante el modo libre, una franja fina muestra el tiempo restante; al acabar, las reglas se reactivan solas y se recarga la página. Ampliar exige repetir la fricción. Con PIN de compañero (R11) activado, se pide también. R12 cuenta desbloqueos y minutos | Sí (duraciones y espera base) |

## 4. Arquitectura

Dos envoltorios nativos mínimos comparten un único motor de reglas web. Toda la lógica de bloqueo vive en `shared/`; los envoltorios no contienen reglas.

**Componentes:**

- **`shared/rules.css`:** oculta elementos. Se inyecta al inicio del documento.
- **`shared/rules.js`:** observa la navegación de la SPA (intercepta `history.pushState`, `replaceState` y `popstate`, más un `MutationObserver` para el DOM) y aplica las reglas que dependen de la URL o del contenido: `R3`, `R4`, `R5`. Expone `window.ReelBlocker.configure(config)` y emite eventos (`blocked`, `diagnostic`) al envoltorio.
- **`shared/config.schema.json`:** contrato de la configuración que el envoltorio pasa a `rules.js` (reglas activas, modo diagnóstico).
- **Envoltorio Android:** Kotlin, una `Activity` con `WebView`, inyección con `WebViewCompat.addDocumentStartJavaScript`, puente con `addWebMessageListener`, selector de archivos con `onShowFileChooser`, ajustes con Jetpack Compose y DataStore.
- **Envoltorio iOS:** Swift + SwiftUI, `WKWebView` con `WKUserScript` en `.atDocumentStart`, puente con `WKScriptMessageHandler`, `WKWebsiteDataStore.default()` para la sesión, ajustes con `@AppStorage`.

**Flujo:** el envoltorio arranca, lee la configuración, inyecta `rules.css` y `rules.js` al inicio del documento y llama a `configure()`. `rules.js` aplica las reglas y envía eventos de vuelta; el envoltorio actualiza estadísticas (`R12`) y el registro de diagnóstico (`R13`).

**Estructura del repositorio:**

```
reelblocker/
├── shared/
│   ├── rules.css
│   ├── rules.js
│   ├── config.schema.json
│   └── test/            # tests del motor con HTML capturado de Instagram
├── android/             # proyecto Android Studio (Kotlin)
├── ios/                 # proyecto Xcode (Swift)
├── docs/
│   └── selectors.md     # selectores verificados, con fecha y captura
└── README.md
```

Los archivos de `shared/` se copian a los recursos de cada envoltorio en tiempo de compilación (tarea de Gradle y fase de compilación de Xcode). Nunca se editan las copias.

## 5. Plan por fases

Cinco fases sin fechas: cada una se cierra cuando cumple sus criterios de aceptación. La fase 0 decide si el enfoque con WebView es viable antes de invertir más.

**Hoja de ruta · 5 fases, 4 condiciones de paso** (la fase 0 decide si Instagram web en un WebView es viable):

1. **Fase 0 · Prueba de viabilidad en Android.** WebView con instagram.com, sesión persistente, subida de contenido y R1 en CSS. Comprueba lo que podría tumbar el proyecto antes de invertir más.
   - ◆ **Decisión:** login, sesión y subida funcionan; si no, se detiene.
2. **Fase 1 · Motor de reglas completo.** R2 a R9, R13 y R14 en shared/rules.css y rules.js, con HTML capturado y tests. Selectores documentados en docs/selectors.md.
   - ◇ Todos los criterios cumplidos y una semana de uso sin fugas.
3. **Fase 2 · App completa en Android.** Ajustes (R10), fricción (R11) y estadísticas locales (R12). APK firmado y página de descarga con guía, QR y actualizaciones con Obtainium.
   - ◇ Una persona sin ayuda instala la app desde la página de descarga.
4. **Fase 3 · iOS.** Envoltorio SwiftUI con WKWebView que reutiliza shared/ sin cambios. Verificación en el simulador; distribución Ad Hoc y solicitud de TestFlight.
   - ◇ Requisitos verificados en iOS y Android sigue pasando.
5. **Fase 4 · Mantenimiento continuo.** Cuando R13 avise: capturar HTML, actualizar selectores y tests, recompilar. Nunca relajar C5 para que una regla funcione.

### Fase 0 · Prueba de viabilidad en Android

**Objetivo:** demostrar que Instagram web dentro de un WebView permite iniciar sesión, mantenerla y subir contenido, y que una regla CSS se aplica sin parpadeo.

**Tareas:**

1. Crear el proyecto Android mínimo: una `Activity` con `WebView` a pantalla completa cargando `https://www.instagram.com`.
2. Activar JavaScript, almacenamiento DOM y cookies persistentes (incluidas las de terceros si Instagram las necesita).
3. Implementar `onShowFileChooser` con galería y cámara, y pedir los permisos de Android 16 necesarios.
4. Inyectar al inicio del documento un `rules.css` que implemente `R1`.
5. Conectar el botón atrás al historial del WebView.

**Criterios de aceptación:**

- Se inicia sesión con usuario y contraseña y la sesión sigue activa tras cerrar y abrir la app.
- `R1` se cumple sin que el carrusel llegue a verse ni un instante.
- `R7` se cumple al menos para una foto en el feed y una Story.
- Harry confirma que la fluidez es aceptable para uso diario.

**Fuera de alcance:** ajustes, fricción, iOS, el resto de reglas.

**Si falla:** si Instagram bloquea el inicio de sesión o la subida, detente y documenta el error exacto en la sección 9. No busques formas de esquivar las protecciones de Meta (`N4`).

### Fase 1 · Motor de reglas completo

**Objetivo:** implementar en `shared/` todas las reglas de bloqueo y navegación, probadas sobre Android.

**Tareas:**

1. Capturar el HTML real de cada pantalla implicada (home, Story propia y ajena, Reel suelto, sección Reels, Explorar, mensajes, publicación sugerida, aviso de fin del feed) con ayuda de Harry, y guardarlo en `shared/test/`.
2. Documentar cada selector en `docs/selectors.md` con fecha de verificación.
3. Implementar `R3`, `R4`, `R5`, `R6`, `R8`, `R9`, `R13` y `R14` en `rules.css` y `rules.js`.
4. Escribir tests del motor que carguen el HTML capturado y comprueben qué se oculta y qué navegación se bloquea.

**Criterios de aceptación:** todos los criterios de los requisitos anteriores se cumplen en el Nothing Phone (2), los tests pasan y Harry usa la app una semana sin encontrar contenido bloqueado visible.

**Fuera de alcance:** pantalla de ajustes (las reglas van fijas), iOS.

### Fase 2 · App completa en Android

**Objetivo:** convertir el prototipo en una app compartible.

**Tareas:**

1. Pantalla de ajustes con `R10`, fricción con `R11` y estadísticas con `R12`.
2. Modo libre (R18), primer arranque con perfiles (R15), modo notificaciones (R16) y apertura de enlaces (R17). Firmar la app con un keystore propio y generar el APK de entrega.
3. Publicar la página de descarga con guía de instalación, QR, preguntas frecuentes y página de privacidad, y documentar las actualizaciones con Obtainium (sección 8).

**Criterios de aceptación:** `R10`, `R11` y `R12`, R15, R16, R17 y R18 se cumplen; una persona sin ayuda instala el APK desde la página de descarga en un Android nuevo y recibe una actualización con Obtainium.

### Fase 3 · iOS

**Objetivo:** el mismo producto en iOS, reutilizando `shared/` sin cambios específicos de plataforma.

**Tareas:** envoltorio SwiftUI con `WKWebView`, inyección de `shared/`, selector de archivos, ajustes, fricción y estadísticas; distribución Ad Hoc y solicitud de TestFlight (sección 8).

**Criterios de aceptación:** todos los requisitos se cumplen en el simulador de iOS, salvo los que exigen cámara, que se verifican en un iPhone real cuando haya uno disponible. Cualquier cambio necesario en `shared/` se valida también en Android.

### Fase 4 · Mantenimiento

**Objetivo:** mantener las reglas funcionando cuando Instagram cambie.

**Procedimiento:** cuando el modo diagnóstico (`R13`) avise o Harry vea contenido que debería estar oculto: capturar el HTML nuevo, actualizar el selector en `shared/` y en `docs/selectors.md`, añadir el caso a los tests, recompilar ambos envoltorios y entregar la versión nueva.

## 6. Checklist

Todo está pendiente en la nueva arquitectura; el agente actualiza el estado al cerrar cada tarea (instrucción 9).

| Elemento | Fase | Android | iOS |
|---|---|---|---|
| Repositorio, keystore y flujo de releases con Obtainium | Prep. | Hecho (v0.0.1-beta.1 instalada con Obtainium el 2 dic 2026; actualización v0.0.2-beta.1 → v0.0.3-beta.1 desde Obtainium sin desinstalar y sin perder la sesión, verificado por Harry el 2 dic 2026) | No aplica |
| Envoltorio con WebView, sesión persistente | 0 | Hecho (v0.0.2-beta.1: inicio de sesión con usuario y contraseña y sesión tras cerrar la app, verificado por Harry el 2 dic 2026) | Pendiente |
| R1 Carrusel salvo "Tu historia" | 0 | Hecho (2 dic 2026, verificado por Harry en la variante debug con el mismo rules.css que v0.0.3-beta.1: no parpadea y «Tu historia» responde desde la home y el perfil; límites en docs/selectors.md) | Pendiente |
| R7 Subir contenido | 0 | Hecho (foto en el feed desde la galería y Story con la cámara con v0.0.2-beta.1; Reel con v0.1.0-beta.3, verificado por Harry el 2 dic 2026) | Pendiente |
| R2 Story propia | 1 | Hecho (2 dic 2026: «Tu historia» abre la Story propia desde la home y el perfil y se publicó una Story con la cámara, verificado por Harry; el test «story-propia» comprueba que las reglas de la fase 1 no ocultan nada en su visor) | Pendiente |
| R3 Stories sin salto de usuario | 1 | Hecho (2 dic 2026, Harry en la variante debug: la Story abierta desde el aro del perfil vuelve al perfil al acabar. Instagram no encadenó otra cuenta, así que el bloqueo no actuó; ese caso solo está cubierto por los tests) | Pendiente |
| R4 Reels sin pestaña ni scroll | 1 | Hecho (2 dic 2026: icono oculto y `/reels/` vuelve a la home, por CDP; un Reel abierto desde un perfil se ve como publicación suelta sin pasar a otro; desde mensajes, los Reels de otras cuentas se ocultan, verificado por Harry tras el arreglo `c8ae111`. Pasar entre Reels de la misma cuenta solo con tests) | Pendiente |
| R5 Feed solo de cuentas seguidas | 1 | Hecho (2 dic 2026, Harry en la variante debug: sin anuncios ni «Seguir»; tras «Estás al día» no queda nada y, quieto 20 s, no se cargan más publicaciones) | Pendiente |
| R6 Explorar sin cuadrícula | 1 | Hecho (2 dic 2026, Harry en la variante debug: sin cuadrícula; la búsqueda muestra resultados y abre perfiles) | Pendiente |
| R8 Mensajes | 1 | Hecho (2 dic 2026, Harry con v0.1.0-beta.3: se leen y envían mensajes; un Reel recibido se abre sin pasar a Reels de otras cuentas) | Pendiente |
| R9 Navegación nativa | 1 | Hecho (atrás y enlaces externos desde la fase 0; pull-to-refresh verificado por Harry el 2 dic 2026; pantalla completa no aplica: la web no la ofrece, §9) | Pendiente |
| R13 Modo diagnóstico y R14 aspecto | 1 | Hecho (R13: eventos en `adb logcat -s ReelBlocker`, verificado el 2 dic 2026. R14: Harry revisó con v0.1.0-beta.3 la línea de las publicaciones ocultas, el texto de Explorar, el de fin del feed y el de mensajes, sin huecos ni solapes) | Pendiente |
| Fase 1: una semana de uso sin fugas (criterio de §5) | 1 | En curso (del 2 al 9 dic 2026, con v0.1.0-beta.3; Harry avisa si ve contenido que debería estar oculto) | Pendiente |
| R10 Ajustes por regla | 2 | Hecho (v0.2.0-beta.1, probado por Harry en el móvil el 3 dic 2026: ajustes desde el atajo del icono y cambios aplicados al volver; cambios en caliente también cubiertos por tests) | Pendiente |
| R11 Fricción | 2 | Pendiente (será una opción de los ajustes con varias modalidades, decisión de Harry del 3 dic 2026) | Pendiente |
| R12 Estadísticas locales | 2 | Pendiente | Pendiente |
| R15 Primer arranque con perfiles | 2 | Hecho salvo la fricción (v0.2.0-beta.1, probado por Harry en el móvil el 3 dic 2026: cuatro pasos con elección de perfil. Pasar después a un perfil más permisivo aplicará R11 cuando exista) | Pendiente |
| R16 Modo notificaciones | 2 | Pendiente | No aplica |
| R17 Enlaces de instagram.com en la app | 2 | Pendiente | No aplica |
| Firma, página de descarga e instalación sin ayuda | 2 / 3 | Pendiente | Pendiente |

## 7. Riesgos y protocolo ante fallos

El riesgo que puede tumbar el proyecto es que Meta bloquee el inicio de sesión o la subida de contenido en WebView; por eso se comprueba en la fase 0. La columna "Qué hace el agente" es obligatoria.

| Riesgo | Señal | Qué hace el agente |
|---|---|---|
| Meta bloquea el inicio de sesión o pide verificaciones en bucle | Error o desafío al iniciar sesión en la fase 0 | Detenerse, documentar el error en la sección 9 y esperar decisión. No cambiar el user agent ni esquivar la protección (`N4`) |
| La subida de Stories o Reels no está disponible en la web móvil | El flujo de creación no aparece o falla | Verificar con galería y cámara, documentar qué tipos de contenido funcionan y preguntar a Harry si se acepta la limitación |
| Instagram cambia clases, rutas o estructura | `R13` avisa o aparece contenido que debería estar oculto | Seguir el procedimiento de la fase 4. Nunca relajar `C5` para que "funcione" |
| Un selector oculta contenido legítimo (por ejemplo, una colaboración con una cuenta no seguida) | Harry lo reporta | Aceptable por `C5`. Proponer un selector más preciso solo si no reduce lo que se bloquea |
| Sin notificaciones push | Inherente a la arquitectura | En Android, R16 (opcional). En iOS, aceptado: sugerir las notificaciones por correo de Instagram. No implementar soluciones con servidores (`N1`) |
| Fluidez peor que la app oficial | Harry lo reporta | Optimizar el WebView (caché, aceleración por hardware) y medir antes y después |
| Condiciones de uso de Meta | Aviso en la cuenta | Detenerse y avisar. Las restricciones `N3` y `N4` existen para minimizar este riesgo |
| Verificación de desarrolladores de Android, global en 2027 | El APK deja de instalarse en el móvil del amigo | Documentar la alternativa: cuenta gratuita de distribución limitada (hasta 20 dispositivos) o instalación por ADB |
| El permiso de acceso a notificaciones (R16) es sensible: permite leer las notificaciones de todas las apps | Usuarios desconfiados o avisos del sistema al concederlo | Ignorar en código cualquier notificación que no sea de com.instagram.android, no guardar ni registrar contenido (N2), explicarlo en la pantalla que pide el permiso y en la página de privacidad |
| Con la app oficial instalada, el bloqueo se salta con un toque | Inherente al modo notificaciones | Al activar R16, avisar de que el modo recomendado es sin la app oficial, y sugerir moverla fuera de la pantalla de inicio |

## 8. Entorno y distribución

Con decenas de usuarios, el cuello de botella es instalar sin tiendas oficiales. En Android basta una página de descarga; en iOS no hay una vía fácil y la estrategia depende del número de usuarios.

**Entorno de desarrollo:**

| Plataforma | Herramientas | Dónde se prueba |
|---|---|---|
| Android | Android Studio en el MacBook M1, Kotlin, minSdk 29, targetSdk 36 | Nothing Phone (2) con Android 16, por USB |
| iOS | Xcode en el MacBook M1, Swift / SwiftUI | Simulador de iOS (no hay iPhone propio) |

**Tiendas oficiales: descartadas.** Google Play y la App Store probablemente rechazarían una app cuya función principal es mostrar la web de un tercero.

**Android: página de descarga** (prioridad alta, resuelve la mayoría de casos):

1. Página propia (por ejemplo, GitHub Pages) con botón de descarga del APK alojado en GitHub Releases, un código QR y una guía con capturas: abrir el enlace, permitir que el navegador instale apps desconocidas, instalar.
2. Sin permisos especiales: al no usar accesibilidad, no hay que pasar por "Permitir ajustes restringidos".
3. Actualizaciones con Obtainium (app de código abierto que sigue las releases de GitHub y avisa de versiones nuevas). Así la app no necesita conectarse a ningún servidor propio (`N1`).
4. Firmar siempre con el mismo keystore: si cambia, los usuarios tienen que desinstalar y perder la sesión.
5. Verificación de desarrolladores (global en 2027): la cuenta gratuita de distribución limitada solo cubre 20 dispositivos, así que con más usuarios hará falta verificarse como desarrollador con identidad real. Sin registrar, los usuarios tendrían que usar el "flujo avanzado" de instalación.
6. A medio plazo, F-Droid si el código es abierto (puede exigir una etiqueta de "funcionalidad no libre" por depender de Instagram).

**iOS: sin coste (decisión de Harry, 3 dic 2026).** Cada usuario firma la app con su propio Apple ID gratuito; el proyecto solo publica el `.ipa` en las releases de GitHub y una guía paso a paso:

| Vía | Qué necesita el usuario | Inconveniente |
|---|---|---|
| AltStore o SideStore con la «source» del repo (JSON con las versiones, para actualizar desde la app) | Un ordenador (Mac o Windows) y cable la primera vez; con AltStore, el ordenador encendido en la misma wifi para renovar | La firma gratuita caduca cada 7 días y hay que renovarla; hay que activar el modo desarrollador; máximo 3 apps instaladas así |
| Compilar con Xcode | Un Mac con Xcode y cable | Caduca a los 7 días; pensado para gente técnica del repo |

No se puede instalar en un iPhone ajeno a distancia: con cuentas gratuitas la firma la hace cada usuario en su dispositivo. Para amigos sin ordenador no hay vía gratuita.

**Vías de pago descartadas por ahora** (cuenta de desarrollador de Apple, 99 $/año). Se reconsideran si las donaciones cubren el coste:

| Vía | Límite | Ventaja | Inconveniente |
|---|---|---|---|
| Ad Hoc | 100 iPhones por año | Instalación desde un enlace en la página; sin revisión de Apple | Hay que registrar el identificador (UDID) de cada iPhone y recompilar al añadir dispositivos |
| TestFlight con enlace público | 10.000 usuarios | Instalación muy sencilla con la app TestFlight | Pasa una revisión beta que podría rechazar la app; cada versión caduca a los 90 días |
| Distribución web o tiendas alternativas en la UE | Sin límite fijo | Instalación desde la web | Exige requisitos de empresa o depender de un marketplace alternativo, y notarización de Apple; incierto para este proyecto |

Plan para iOS: AltStore/SideStore con la source del repo como vía principal y la guía de Xcode para la gente técnica. Si algún día se paga la cuenta, enviar a TestFlight y tener Ad Hoc como plan B.

**Confianza y marca:**

- Los usuarios escriben su contraseña de Instagram dentro de la app. Publicar el código y una página de privacidad que explique `N1` y `N2` permite verificar que nada sale del móvil.
- No usar "Instagram" ni su logo en el nombre ni en el icono: son marcas de Meta.
- Página con preguntas frecuentes (instalación, actualización, qué se bloquea, cómo desactivarlo) e issues de GitHub para errores.

**Costes:** Android 0 € (salvo lo que exija la verificación de desarrollador); iOS 99 $/año.

## 9. Decisiones y preguntas abiertas

**Decisiones tomadas:**

| Decisión | Motivo |
|---|---|
| Arquitectura con WebView y reglas compartidas en lugar del servicio de accesibilidad | Una sola lógica para Android e iOS, sin retraso al hacer scroll y sin permisos sensibles |
| Por defecto la app oficial no se instala y no hay guardián; en Android se ofrece un modo notificaciones opcional (R16) | Saltarse el bloqueo debe exigir un acto deliberado (instalarla), no un ajuste |
| Sin la app oficial se pierden las notificaciones push; en iOS no hay alternativa | iOS no permite leer notificaciones de otras apps; en Android, R16 las recupera a cambio de mantener la app oficial instalada |
| La propia Story y la subida de contenido siempre funcionan | Son usos intencionados, no de consumo |
| Ante la duda, se oculta (`C5`) | Mejor tapar una colaboración legítima que dejar pasar una sugerencia |
| Distribución fuera de tiendas: página de descarga en Android, Ad Hoc y TestFlight en iOS | Hay decenas de interesados y las tiendas oficiales probablemente rechazarían la app |
| (Preparación) `applicationId` = `io.github.hhhhaaarry.reelblocker` | No hay dominio propio; `io.github.<usuario>` es la convención para proyectos alojados en GitHub. Es permanente: cambiarlo crea otra app |
| (Preparación) `versionName` = tag sin la "v"; `versionCode` = major·10⁶ + minor·10⁴ + patch·10² + etapa (beta.N → N, de 1 a 98; estable → 99) | Determinista en local y CI; una estable siempre supera a sus betas; Obtainium compara tag y `versionName` |
| (Preparación) Las notas de cada release son el mensaje del tag anotado | El agente las escribe al etiquetar; la release la crea la CI sin que el agente necesite permisos sobre releases |
| (Preparación) La app vacía no usa AndroidX ni Compose y no declara INTERNET | No adelantar fases (§0.2) y `N1`; las dependencias llegan con la fase que las necesita |
| (Preparación) `.claude/settings.json` deniega `rm` por completo, no solo fuera del repositorio | Una regla de Bash no distingue rutas dentro o fuera del repositorio; se elige la opción más restrictiva (§0.7). Dentro del repositorio se borra con `git rm` |
| (Preparación, 2 dic 2026, decisión de Harry) El repositorio es público | Obtainium no encontraba la release del repositorio privado aunque tenía un token *fine-grained* con acceso al repositorio. Además, publicar el código da confianza (§8) y es necesario para F-Droid. No hay secretos en el repositorio: el keystore y sus contraseñas solo están en los secretos de GitHub. El correo de autor del commit inicial y del tag `v0.0.1-beta.1` queda visible |
| (Fase 0) Safe Browsing y métricas del WebView desactivados en el manifest | N1: la app solo debe hablar con instagram.com. Safe Browsing consulta servidores de Google y las métricas se envían a Google |
| (Fase 0) Cookies de terceros desactivadas (valor por defecto de Android) | La spec las pide solo «si Instagram las necesita» y aún no consta que las necesite; se elige lo más restrictivo (§0.7). Si el inicio de sesión falla por ellas, se activan y se documenta |
| (Fase 0) Solo se navega dentro de `https://www.instagram.com` (y `instagram.com`, que redirige). Otras webs se abren en el navegador del sistema y los esquemas no web (`intent://`, `instagram://`) se ignoran | C1 y N6: nunca se abre la app oficial. Consecuencia: «Iniciar sesión con Facebook» sale al navegador; el inicio de sesión se hace con usuario y contraseña |
| (Fase 0) La cámara se abre con la app de cámara del sistema y la galería con el selector del sistema; la app no pide CAMERA ni permisos de almacenamiento. Los archivos temporales de la cámara se borran al arrancar la app | Mínimos permisos posibles en Android 16 y N2. No se usa `getUserMedia` (la cámara dentro de la web queda denegada) |
| (Fase 0) Si el WebView no permite inyectar al inicio del documento, la app no abre Instagram y muestra un aviso | C3 y C5: las reglas llegarían tarde y el contenido bloqueado se vería un instante |
| (Fase 0) La variante debug es otra app (`io.github.hhhhaaarry.reelblocker.debug`, «ReelBlocker debug») con depuración remota del WebView; la release nunca la activa | Convive con la release de Obtainium (firmas distintas) y permite observar el DOM real desde el Mac para verificar selectores (§0.6) |
| (Fase 0, 2 dic 2026) Decisión de viabilidad: se continúa con el WebView | En v0.0.2-beta.1 Harry inició sesión, la sesión sobrevivió a cerrar la app, publicó una foto desde la galería y una Story con la cámara, y la fluidez le pareció aceptable. La fase 0 sigue abierta hasta verificar R1 |
| (Fase 0, 2 dic 2026) Fase 0 cerrada: los cuatro criterios se cumplen (sesión, R1, R7 con foto y Story, fluidez) | R1 se verificó en «ReelBlocker debug», que usa el mismo rules.css, porque una caída de GitHub Actions retrasó la release v0.0.3-beta.1 |
| (Fase 1, 2 dic 2026) R5: en la web no existe el enlace «Publicaciones anteriores». Tras el aviso «Estás al día» se ocultan todas las publicaciones y el título «Publicaciones sugeridas», y se añade un texto que lo explica | El criterio de aceptación de §3 describe la app oficial. Todo lo que sigue al aviso es sugerido (observado); ocultarlo todo es la opción más restrictiva |
| (Fase 1) R5 oculta toda publicación del feed hasta clasificarla como de cuenta seguida, y solo la da por buena con la cabecera cargada (avatar del autor) y si Instagram está en español | C5: si rules.js falla o Instagram cambia, el feed queda vacío en vez de mostrar sugerencias |
| (Fase 1) R4: pasar de un Reel a otro solo se permite si los dos llevan la misma cuenta en la URL. Un Reel sin cuenta en la URL (`/reel/<id>/`, p. ej. desde mensajes) se abre, pero no se pasa al siguiente. `/reels/audio/…` cuenta como sección Reels | Sin la cuenta no se puede saber si es la misma; ante la duda, se bloquea (C5) |
| (Fase 1, 2 dic 2026) R4 en mensajes: al abrir un Reel recibido, Instagram no cambia la URL y monta debajo una lista de Reels de otras cuentas. rules.js oculta los de esa lista que no son de la cuenta del Reel enviado; solo en `/direct/…`, que es lo observado | Detectado por Harry en el móvil. No se aplica en otras pantallas para no tapar, por ejemplo, la Story que se está viendo si el visor precarga otras |
| (Fase 1) R3: las destacadas (`/stories/highlights/<id>/`) cuentan como una sola cuenta; de ellas no se puede saltar a las Stories de otra cuenta | La URL de las destacadas no lleva la cuenta; recorrer las de un perfil es intencionado |
| (Fase 1) Al bloquear en un visor (Stories, Reels) se vuelve a la pantalla desde la que se abrió, retrocediendo todas las entradas del visor, no solo una | Con un solo paso atrás se vuelve a la Story anterior, que puede avanzar sola otra vez a la cuenta siguiente |
| (Fase 1) Los eventos de rules.js solo llevan regla y motivo (nunca URL, cuenta ni texto) y, hasta la fase 2, solo se registran en el log de la variante debug | N2. Las estadísticas de R12 llegan en la fase 2 |
| (Fase 1) Pull-to-refresh solo en la home (`/`) y solo con la página arriba del todo | En otras pantallas el gesto de deslizar es de Instagram (Stories, mensajes) |
| (Fase 1) Tests de `shared/` con Chromium (playwright-core) sobre capturas anonimizadas; WebKit se añadirá en la fase 3 | Es el motor del WebView de Android; las capturas no contienen contenido del usuario (N2) |
| (Fase 1, 2 dic 2026, decisión de Harry) Icono: marco cuadrado redondeado blanco con una barra diagonal sobre fondo negro, con versión monocroma para los iconos temáticos | Diseño de Harry. Una primera versión con el glifo de cámara de Instagram y su degradado se descartó por la regla de no usar marcas de Meta; la definitiva quita el objetivo y el punto y queda como forma genérica |
| (Fase 1, 2 dic 2026, observado por Harry) R9: la web de Instagram no ofrece pantalla completa en ningún vídeo, así que esa parte del criterio no aplica | El soporte (`onShowCustomView`) queda implementado por si Instagram lo añade; si entonces falla, se trata como un fallo de R9 |
| (2 dic 2026, decisión de Harry) Se empieza la fase 2 antes de terminar la semana de uso de la fase 1, que sigue en paralelo hasta el 9 dic | Todos los demás criterios de la fase 1 se cumplen. Una fuga detectada esa semana se corrige con prioridad sobre la fase 2 |
| (2 dic 2026, decisión de Harry) Se publica `v0.1.0` estable (mismo código que v0.1.0-beta.3) y se comparte con un grupo pequeño de amigos | Con solo betas, el enlace «última versión» de GitHub no funciona y Obtainium exige activar las versiones preliminares. Los amigos reciben solo estables; Harry, también las betas. La guía de instalación está en el README (APK directo u Obtainium) |
| (Fase 1, 2 dic 2026, propuesta de Harry) R14: una publicación oculta por anuncio o sugerencia conserva su altura (`visibility: hidden`) con el aviso centrado, y las aún no clasificadas también reservan su espacio. Los vídeos que intenten reproducirse dentro se paran y silencian | El aviso pequeño provocaba saltos de scroll. Parar el reproductor local no es una acción sobre Instagram (N3) ni toca peticiones (N4). Lo posterior a «Estás al día» sigue desapareciendo del todo: está al final y no empuja nada |
| (Fase 2, 2 dic 2026, decisión de Harry) Ajustes de Stories en tres niveles en lugar de dos interruptores: carrusel oculto salvo «Tu historia» (R1 + R3), carrusel visible sin pasar de un perfil a otro (R3; al acabar o al pasar, vuelve a la pantalla de origen) y libre | Es más fácil de entender y evita combinaciones sin sentido |
| (Fase 2, 2 dic 2026, decisión de Harry) «Tu historia» sigue visible incluso en el nivel más estricto | N5 y R2: la Story propia y la subida de Stories deben funcionar siempre |
| (Fase 2, 2 dic 2026, decisión de Harry) R4 se configura en dos partes: R4a (sección y pestaña Reels) y R4b (Reels encadenados de otras cuentas) | Harry quiere poder bloquear una cosa sin la otra |
| (Fase 2, 2 dic 2026, decisión de Harry) Perfil Equilibrado: R3, R4a, R4b, R5 y R6 (carrusel visible, sin pasar de un perfil a otro), en lugar de carrusel y Stories libres | Corta el encadenado de Stories sin quitarlas. Resuelve la pregunta abierta sobre si Equilibrado debía incluir R3 |
| (Fase 2, 3 dic 2026) Los ajustes se abren con el atajo «Ajustes» al mantener pulsado el icono de la app (elección de Harry), y el primer arranque lo explica con un dibujo. El atajo es dinámico y la pantalla vive en su propia tarea, sin exportar | Los atajos estáticos exigen el applicationId, que cambia en la variante debug. Con tarea propia, el launcher no cierra el WebView al abrir el atajo; sin exportar, ninguna otra app puede abrir los ajustes |
| (Fase 2, 3 dic 2026) Quien actualiza desde la fase 1 ve el primer arranque una vez, con Estricto preseleccionado; los ajustes ausentes valen lo que en Estricto | C5: ante la duda, el perfil más restrictivo. Así nadie pierde bloqueos al actualizar |
| (Fase 2, 3 dic 2026, decisión de Harry) Los ajustes salen en la estable v0.2.0 sin la fricción de R11: relajar una regla es inmediato. R11 llegará como una opción más de los ajustes, con varias modalidades | Harry probó v0.2.0-beta.1 en el móvil y prefiere que sus amigos tengan ya los ajustes; la fricción no le preocupa de momento |
| (3 dic 2026, decisión de Harry) El proyecto se financia con donaciones voluntarias (GitHub Sponsors, Ko-fi o similar), no con venta | Vender exige tiendas que no admiten la app, aumenta el riesgo legal con Meta y obliga a mantenerla; el código abierto y N1 impiden además comprobar licencias |
| (3 dic 2026, decisión de Harry) En iOS, distribución gratuita: cada usuario firma con su Apple ID mediante AltStore/SideStore o Xcode | Evita los 99 $/año; a cambio, la instalación exige un ordenador y renovar cada 7 días |

**Preguntas abiertas** (el agente no las resuelve por su cuenta):

- [ ] ¿El amigo usa Android o iPhone? Si usa iPhone, la fase 3 puede ir antes que la 2.
- [ ] ¿Instagram web ofrece una URL que abra directamente el feed de cuentas seguidas? Si existe y funciona, `R5` puede apoyarse en ella.
- [ ] ¿La web móvil permite subir Stories y Reels, o solo publicaciones? Publicaciones y Stories sí (2 dic 2026, v0.0.2-beta.1); Reels sin probar.
- [ ] Espera de la fricción: ¿10 minutos por defecto es adecuado?
- [x] ¿Se publica el código como abierto? Sí: el repositorio es público desde el 2 dic 2026 (ver decisiones). Falta elegir licencia.
- [ ] Nombre e icono de la app, sin usar marcas de Meta. Icono resuelto el 2 dic 2026 (ver decisiones); falta el nombre.
- [x] ¿Cuántos interesados usan iPhone? Ya no decide la vía: iOS se distribuye gratis con AltStore/SideStore (decisión de Harry, 3 dic 2026).
- [x] Perfil Equilibrado: ¿R4, R5 y R6 es la combinación adecuada, o debería incluir R3? Incluye R3 (decisión de Harry, 2 dic 2026).
- [ ] R16: verificar en la fase 2 qué datos trae cada notificación de Instagram para decidir a qué sección abrir (mensajes, comentarios, likes).

**Anexo: aprendizajes del prototipo de accesibilidad** (observados en la app oficial; en la web pueden diferir y deben verificarse):

- El título de la home alterna entre el logo de Instagram y "Para ti ▾"; el menú ofrece "Siguiendo" y "Favoritos".
- "Siguiendo" se abre como pantalla aparte sin barra inferior. Forzarla impide usar búsqueda y mensajes: no repetir ese enfoque.
- Las publicaciones sugeridas llevan la etiqueta "Sugerencia para ti" y un botón "Seguir" en la cabecera; las de cuentas seguidas no.
- Tras las publicaciones nuevas aparece "Has visto las publicaciones más recientes de las cuentas que sigues" y, debajo, "Sugerencias para ti" con el enlace "Publicaciones anteriores". Al pasar el aviso, todo lo siguiente es sugerido.
- Bloquear por cambio de cuenta (autor del Reel o de la Story) funcionó bien para cortar el scroll infinito sin impedir ver contenido concreto.

## 10. Flujo de desarrollo con Claude Code

El agente trabaja en un repositorio local del MacBook de Harry, controlado a distancia con Remote Control, y entrega cada versión como una release de GitHub que el móvil instala solo. Nunca se entregan zips.

**Cómo funciona:**

- Harry deja el MacBook enchufado, con la tapa abierta y sin suspensión (`caffeinate -dims` en una terminal), y arranca `claude remote-control` en la carpeta del repositorio.
- Desde el móvil, Harry abre la sesión en la app de Claude (pestaña Code). El código y los comandos se ejecutan en el Mac.
- Permisos: Harry activa el modo automático en su configuración de usuario (`~/.claude/settings.json`, `"defaultMode": "auto"`). Las acciones normales se aprueban solas y solo pregunta por las arriesgadas. No usar `bypassPermissions`.
- El repositorio incluye `.claude/settings.json` con reglas de denegación, que se aplican en todos los modos: leer o modificar el keystore y los secretos, `git push --force`, borrar archivos fuera del repositorio.

**Normas para el agente:**

1. `CLAUDE.md` en la raíz resume este documento y enlaza la especificación completa en `docs/spec.md`. Es lo primero que lees en cada sesión.
2. Commits pequeños en `main` con mensajes que citan los requisitos (`feat(R4): …`). Rama aparte solo para cambios grandes.
3. Ejecuta los tests de `shared/` y la compilación de Android antes de cada commit.
4. Para lo que no puedes probar en el Mac, publica una versión de prueba y pide a Harry que la pruebe en el móvil, con pasos concretos.

**Versiones y releases:**

| Tipo | Etiqueta | Quién la recibe | Cómo |
|---|---|---|---|
| Prueba | `v0.4.0-beta.2` | Harry | Pre-release de GitHub; Obtainium en el Nothing Phone (2) con las pre-releases activadas la instala |
| Estable | `v0.4.0` | Amigos e interesados | Release de GitHub; Obtainium y la página de descarga (sección 8) |

- Un workflow de GitHub Actions se dispara con cada etiqueta `v*`: compila el APK de release, lo firma con el keystore guardado en los secretos de GitHub (nunca en el repositorio) y crea la release con el APK y las notas de cambios.
- Las notas de cada release listan los requisitos que cambian y qué debe probar Harry.
- Harry sigue el estado desde fuera de casa con la app de GitHub (Actions y Releases) y recibe la versión en el móvil con Obtainium. Si el repositorio es privado, Obtainium necesita un token de GitHub de solo lectura.
- Para iOS, más adelante, el mismo workflow puede compilar en un runner de macOS.

**Fase de preparación** (antes de la fase 0):

1. Crear el repositorio local y el privado en GitHub, con la estructura de la sección 4.
2. Copiar este documento a `docs/spec.md` y escribir `CLAUDE.md`.
3. Añadir `.claude/settings.json` con las reglas de denegación.
4. Generar el keystore con Harry, guardarlo fuera del repositorio y subirlo a los secretos de GitHub.
5. Crear el workflow de releases y publicar `v0.0.1-beta.1` con una app vacía.

**Criterio de aceptación:** Harry, desde fuera de casa, pide un cambio por Remote Control, el agente lo publica como pre-release sin pedir permisos y el Nothing Phone (2) la instala con Obtainium.
