# ReelBlocker — guía para el agente

App Android/iOS que muestra Instagram web en un WebView propio y oculta los mecanismos de enganche (Stories ajenas, Reels, contenido sugerido) mediante reglas compartidas en `shared/`.

**La especificación completa es [`docs/spec.md`](docs/spec.md).** Léela al empezar cada sesión: como mínimo §0 (instrucciones), §2 (restricciones) y la fase activa de §5. §2 y §3 prevalecen sobre todo lo demás.

> Las preferencias del `CLAUDE.md` global de Harry (rol de examen oral, palabra «banana», no hacer commits, comentarios en inglés) **no se aplican en este proyecto**. Aquí mandan este archivo y `docs/spec.md`.

## Fase activa

**Fase 2** (app completa en Android, §5), empezada el 2 dic 2026 por decisión de Harry. La fase 1 tiene todos sus criterios cumplidos salvo la semana de uso sin fugas, que sigue en paralelo hasta el 9 dic: una fuga se corrige antes que cualquier tarea de la fase 2. No adelantes tareas de la fase 3.

Los amigos de Harry usan las versiones **estables** (`vX.Y.Z`); las betas son solo para Harry. Guía de instalación para ellos: `README.md`.

## Restricciones (resumen de §2; en caso de duda, manda la spec)

- **C1** Solo `https://www.instagram.com` en un WebView propio. **C2** Todas las reglas en `shared/rules.css` y `shared/rules.js`; los envoltorios solo inyectan y configuran. **C3** CSS al inicio del documento; JS solo para lo que dependa de la navegación. **C4** Selectores por `aria-label`, `role`, `href` o texto visible, con fecha de verificación. **C5** Ante la duda, ocultar. **C6** Sesión persistente.
- **N1** Sin red salvo instagram.com (sin analítica ni servidores). **N2** No leer, guardar ni transmitir contenido del usuario. **N3** No automatizar acciones. **N4** Sin APIs privadas, sin tocar peticiones y sin suplantar la app oficial (tampoco cambiar el user agent para esquivar bloqueos). **N5** Nunca bloquear subida, Story propia, mensajes, búsqueda ni perfiles. **N6** No depender de la app oficial.
- No inventes selectores ni comportamientos de Instagram: lo que no se haya observado en el DOM real se marca `SIN VERIFICAR` (§0.6).

## Idioma

Código e identificadores en inglés. Comentarios, textos de interfaz, commits, notas de release y resúmenes en español. Harry es desarrollador web con poca experiencia en Android: explica los pasos de Android Studio y Xcode con detalle.

## Estructura

```
shared/   rules.css · rules.js · config.schema.json · test/   ← única fuente de las reglas
android/  proyecto Gradle (Kotlin). Las copias de shared/ se generan al compilar; nunca se editan
ios/      proyecto Xcode (fase 3)
docs/     spec.md (fuente de verdad) · selectors.md (selectores verificados)
.github/workflows/release.yml   ← release firmada por cada tag v*
```

## Comandos

```bash
cd android && ./gradlew assembleDebug                                 # compilación local
cd android && ./gradlew assembleRelease -PappVersion=0.0.1-beta.1     # comprueba versionCode/versionName (sale sin firmar en local)
```

```bash
cd shared/test && npm install && npm test                             # tests de shared/ (Chromium con playwright-core)
adb logcat -s ReelBlocker                                             # eventos de rules.js en la variante debug (R13)
```

Antes de cada commit: tests de `shared/` y `./gradlew assembleDebug`.

## Commits

Commits pequeños en `main`, en español, citando el requisito: `feat(R4): …`, `fix(R5): …`. Sin requisito: `chore(setup): …`, `docs: …`, `ci: …`. Rama aparte solo para cambios grandes.

## Publicar una versión (sin pedir permiso a Harry)

1. Elige la versión: `vX.Y.Z-beta.N` para pruebas de Harry (pre-release) y `vX.Y.Z` para estables (amigos). Consulta la última con `git tag --sort=-v:refname | head -3`. Las betas van de 1 a 98.
2. Asegúrate de que `main` compila y está subido: `git push origin main`.
3. Crea un **tag anotado**: su mensaje son las notas de la release. Formato:
   ```
   git tag -a v0.1.0-beta.3 -m "Cambios
   - R4: …

   Qué probar
   1. …"
   ```
4. `git push origin v0.1.0-beta.3`. El workflow compila, firma y publica la release (pre-release si el tag lleva `-`).
5. Vigila la ejecución con `gh run watch $(gh run list --workflow release.yml -L1 --json databaseId -q '.[0].databaseId') --exit-status` y confirma con `gh release view <tag>`.
6. Pide a Harry que lo pruebe en el móvil con pasos concretos (Obtainium → actualizar).

Nunca reutilices ni muevas un tag publicado: si una release sale mal, publica la siguiente beta.

`versionName` es el tag sin la "v". `versionCode` = major·10⁶ + minor·10⁴ + patch·10² + etapa (beta.N → N, estable → 99); lo calcula `android/app/build.gradle.kts`.

## Prohibido

- Leer, copiar o modificar el keystore (`~/.android-keys/`) o los secretos de GitHub (`gh secret`). La firma solo ocurre en CI.
- `git push --force`, borrar tags, ramas remotas o releases, `rm` (usa `git rm`).
- `bypassPermissions`. Esquivar las protecciones de Meta (§7): si Instagram bloquea algo, detente y documéntalo en §9.

## Cerrar una tarea o fase

- Informa de cada criterio de aceptación como `cumple` / `no cumple` con su evidencia (log, captura, test). Lo que exija el móvil o iniciar sesión en Instagram lo prueba Harry: dale los pasos exactos.
- Actualiza el checklist de `docs/spec.md` §6 y, si tomaste una decisión ante una ambigüedad (eligiendo siempre la opción más restrictiva), añádela a §9.
