#!/usr/bin/env node
/*
 * Captura anonimizada de la pantalla actual de «ReelBlocker debug» (fase 1, tarea 1).
 *
 *   node shared/test/tools/capture.mjs <nombre> [--strict]
 *
 * Requisitos: móvil conectado por USB con depuración activada y la app debug abierta.
 * Guarda shared/test/fixtures/<nombre>.html y muestra un resumen con los textos de
 * interfaz conservados, para revisarlo antes de hacer commit (N2).
 * --strict: solo conserva textos de la lista fija (para mensajes y Stories).
 */
import { execFileSync } from 'node:child_process';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { homedir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const name = process.argv[2];
const strict = process.argv.includes('--strict');
if (!name || !/^[a-z0-9-]+$/.test(name)) {
  console.error('Uso: node capture.mjs <nombre-en-minusculas> [--strict]');
  process.exit(1);
}

const adb = process.env.ADB || join(homedir(), 'Library/Android/sdk/platform-tools/adb');
const PORT = 9222;

// Forward a local port to the debug WebView's DevTools socket.
const sockets = execFileSync(adb, ['shell', 'cat', '/proc/net/unix'], { encoding: 'utf8' })
  .match(/webview_devtools_remote_\d+/g);
if (!sockets) {
  console.error('No hay ningún WebView depurable: abre «ReelBlocker debug» en el móvil.');
  process.exit(1);
}
execFileSync(adb, ['forward', `tcp:${PORT}`, `localabstract:${[...new Set(sockets)].pop()}`]);

const targets = await (await fetch(`http://127.0.0.1:${PORT}/json`)).json();
const target = targets.find((t) => t.type === 'page' && t.url.startsWith('https://www.instagram.com'));
if (!target) {
  console.error('La app debug no tiene Instagram abierto.');
  process.exit(1);
}

const snapshotFn = readFileSync(join(here, 'snapshot.js'), 'utf8');
const ws = new WebSocket(target.webSocketDebuggerUrl);
await new Promise((resolve) => ws.addEventListener('open', resolve));
const result = await new Promise((resolve, reject) => {
  ws.addEventListener('message', (ev) => {
    const msg = JSON.parse(ev.data);
    if (msg.id !== 1) return;
    if (msg.result?.exceptionDetails) reject(new Error(JSON.stringify(msg.result.exceptionDetails)));
    else resolve(JSON.parse(msg.result.result.value));
  });
  ws.send(JSON.stringify({
    id: 1,
    method: 'Runtime.evaluate',
    params: { expression: `(${snapshotFn})(${strict})`, returnByValue: true },
  }));
});
ws.close();

const webview = execFileSync(adb, ['shell', 'dumpsys', 'package', 'com.google.android.webview'], { encoding: 'utf8' })
  .match(/versionName=(\S+)/)?.[1] ?? 'desconocida';
const date = new Date().toISOString().slice(0, 10);
const header = `<!-- ReelBlocker fixture «${name}» · capturado el ${date} · ruta ${result.stats.path} · ` +
  `WebView ${webview} · anonimizado con shared/test/tools/snapshot.js${strict ? ' (estricto)' : ''} -->\n`;

const outDir = join(here, '..', 'fixtures');
mkdirSync(outDir, { recursive: true });
const outFile = join(outDir, `${name}.html`);
writeFileSync(outFile, header + result.html + '\n');

const { keptStrings, ...rest } = result.stats;
console.log(JSON.stringify(rest));
console.log(`Guardado: ${outFile} (${Math.round(result.html.length / 1024)} KB)`);
console.log('Textos de interfaz conservados (texto · veces):');
for (const [s, n] of keptStrings) console.log(`  ${s} · ${n}`);
