/*
 * Tests del motor de reglas (fase 1, tarea 4).
 *
 *   cd shared/test && npm install && npm test
 *
 * Carga cada captura de fixtures/ como si fuera https://www.instagram.com/<ruta> en
 * Chromium, inyecta rules.css y rules.js al inicio del documento igual que el
 * envoltorio Android y comprueba qué queda visible y qué navegación se bloquea.
 * Ninguna petición sale a la red: todas se responden o se cancelan aquí (N1).
 *
 * Navegador: el Chromium que trae playwright-core o, si no está, CHROME_PATH.
 */
import { after, before, describe, test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { homedir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright-core';

const here = dirname(fileURLToPath(import.meta.url));
const shared = join(here, '..');
const RULES_CSS = readFileSync(join(shared, 'rules.css'), 'utf8');
const RULES_JS = readFileSync(join(shared, 'rules.js'), 'utf8');
const ORIGIN = 'https://www.instagram.com';

// Which fixture answers each path when the page navigates on its own (location.replace).
const FIXTURE_FOR_PATH = {
  '/': 'home',
  '/USER2/': 'perfil',
  '/direct/inbox/': 'mensajes',
  '/explore/': 'explorar',
};

function fixtureHtml(name) {
  const raw = readFileSync(join(here, 'fixtures', `${name}.html`), 'utf8');
  // data-rb-hidden only records what the old rules hid at capture time: drop it.
  const body = raw.replace(/ data-rb-hidden="true"/g, '');
  return `<!doctype html><html lang="es"><head><meta charset="utf-8"><title>fixture</title></head>${body}</html>`;
}

function chromePath() {
  if (process.env.CHROME_PATH) return process.env.CHROME_PATH;
  try {
    const bundled = chromium.executablePath();
    if (existsSync(bundled)) return undefined;
  } catch { /* not installed for this playwright-core version */ }
  const cached = join(homedir(), 'Library/Caches/ms-playwright/chromium-1248/chrome-mac-arm64/' +
    'Google Chrome for Testing.app/Contents/MacOS/Google Chrome for Testing');
  return existsSync(cached) ? cached : undefined;
}

let browser;
before(async () => { browser = await chromium.launch({ executablePath: chromePath() }); });
after(async () => { await browser?.close(); });

/**
 * Abre `fixture` en `path`. Opciones: rules (inyectar o no), config (se pasa a
 * configure() al inicio, como hace el envoltorio).
 */
async function open(fixture, path, { rules = true, config } = {}) {
  const context = await browser.newContext({ viewport: { width: 412, height: 915 } });
  const page = await context.newPage();
  await page.route('**/*', (route) => {
    const req = route.request();
    const url = new URL(req.url());
    if (url.origin !== ORIGIN || req.resourceType() !== 'document') return route.abort();
    const name = url.pathname === path ? fixture : FIXTURE_FOR_PATH[url.pathname];
    return route.fulfill({
      contentType: 'text/html; charset=utf-8',
      body: name ? fixtureHtml(name) : '<!doctype html><html><body><main></main></body></html>',
    });
  });
  // Bridge stub: records the events rules.js sends to the wrapper.
  await page.addInitScript(() => {
    window.__events = [];
    window.ReelBlockerBridge = { postMessage: (m) => window.__events.push(JSON.parse(m)) };
  });
  if (rules) {
    // Same logic as android RulesInjector: a <style> on <html>, waiting for <html> if
    // it does not exist yet at document start.
    await page.addInitScript((css) => {
      const ensureStyle = () => {
        if (!document.documentElement) return false;
        if (!document.getElementById('reelblocker-rules')) {
          const style = document.createElement('style');
          style.id = 'reelblocker-rules';
          style.textContent = css;
          document.documentElement.appendChild(style);
        }
        return true;
      };
      if (!ensureStyle()) {
        const wait = new MutationObserver(() => { if (ensureStyle()) wait.disconnect(); });
        wait.observe(document, { childList: true });
      }
    }, RULES_CSS);
    await page.addInitScript({ content: RULES_JS });
    if (config) await page.addInitScript((c) => window.ReelBlocker.configure(c), config);
  }
  await page.goto(ORIGIN + path);
  await settle(page);
  return page;
}

/** Espera dos frames: rules.js clasifica el feed en requestAnimationFrame. */
async function settle(page) {
  await page.evaluate(() => new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r))));
}

const pathname = (page) => new URL(page.url()).pathname;

async function waitForPath(page, expected, timeout = 2000) {
  await page.waitForFunction((p) => location.pathname === p, expected, { timeout });
}

/** Comprueba que la ruta sigue siendo la misma tras dar tiempo a un posible bloqueo. */
async function staysOn(page, expected) {
  await page.waitForTimeout(600);
  assert.equal(pathname(page), expected);
}

/** Resumen de cada <article>: si es visible, si su contenido lo es y su texto clave. */
function articles(page) {
  return page.$$eval('main article', (list) => list.map((a) => ({
    state: a.getAttribute('data-reelblocker'),
    visible: a.checkVisibility({ visibilityProperty: true }),
    // Takes up space in the layout (visibility: hidden still does; display: none does not).
    displayed: a.getClientRects().length > 0,
    contentVisible: [...a.children].some((c) => c.checkVisibility({ visibilityProperty: true })),
    note: getComputedStyle(a, '::before').content,
    ad: /(^|>)Publicidad</.test(a.innerHTML),
    follow: [...a.querySelectorAll('[role="button"]')].some((b) => b.textContent.trim() === 'Seguir'),
  })));
}

/**
 * Elementos que rules.css oculta: ocultos con la hoja activa, visibles con ella
 * desactivada, y cuyo padre sigue visible (solo la raíz de cada zona oculta). Así no
 * cuentan los que el navegador nunca pinta (<title> de un SVG, contenido de <canvas>).
 */
function hiddenRoots(page) {
  return page.evaluate(() => {
    const all = [...document.body.querySelectorAll('*')];
    const style = document.getElementById('reelblocker-rules');
    const visibleWithout = new Set();
    if (style) style.disabled = true;
    for (const el of all) if (el.checkVisibility({ visibilityProperty: true })) visibleWithout.add(el);
    if (style) style.disabled = false;
    const out = [];
    for (const el of all) {
      if (!visibleWithout.has(el) || el.checkVisibility({ visibilityProperty: true }) || !el.parentElement.checkVisibility({ visibilityProperty: true })) continue;
      if (el.matches('[role="button"][aria-label^="Historia de "]')) out.push('story-bubble');
      else if (el.matches('div:has(> span > div > a[href="/reels/"])')) out.push('reels-nav');
      else out.push(el.outerHTML.slice(0, 120));
    }
    return out;
  });
}

// ---------------------------------------------------------------------------

describe('inyección', () => {
  // In Playwright init scripts run before <html> exists, so the <style> is added by
  // the MutationObserver once the parser has created <html> (still before the first
  // paint, since observers run as microtasks). On the device <html> already exists and
  // the <style> is its first child (checked over CDP, phase 0).
  test('rules.css está en <html> y rules.js expone la API', async () => {
    const page = await open('home', '/');
    const info = await page.evaluate(() => ({
      style: document.getElementById('reelblocker-rules')?.parentElement === document.documentElement,
      api: typeof window.ReelBlocker?.configure,
      route: document.documentElement.getAttribute('data-rb-route'),
    }));
    assert.deepEqual(info, { style: true, api: 'function', route: 'home' });
  });
});

describe('R1 · carrusel de Stories', () => {
  test('en la home solo queda visible «Tu historia»', async () => {
    const page = await open('home', '/');
    const visible = await page.$$eval('[role="button"][aria-label^="Historia de "]',
      (list) => list.filter((b) => b.checkVisibility({ visibilityProperty: true })).map((b) => b.textContent.trim()));
    assert.deepEqual(visible, ['Tu historia']);
  });

  test('con R1 desactivada se ven todas las burbujas', async () => {
    const page = await open('home', '/', { config: { rules: { R1: false } } });
    const counts = await page.$$eval('[role="button"][aria-label^="Historia de "]',
      (list) => [list.length, list.filter((b) => b.checkVisibility({ visibilityProperty: true })).length]);
    assert.equal(counts[1], counts[0]);
  });
});

describe('R4a · enlace a Reels', () => {
  test('el icono de Reels de la barra no se ve y el resto sí', async () => {
    const page = await open('home', '/');
    const nav = await page.evaluate(() => ['/reels/', '/explore/', '/direct/inbox/', '/']
      .map((h) => document.querySelector(`a[href="${h}"]`)?.checkVisibility({ visibilityProperty: true })));
    assert.deepEqual(nav, [false, true, true, true]);
  });
});

describe('R5 · feed solo con cuentas seguidas', () => {
  test('anuncios y publicaciones con «Seguir» se ocultan con un aviso discreto', async () => {
    const page = await open('home-sugerencias', '/');
    const list = await articles(page);
    assert.ok(list.length >= 4);
    for (const a of list) {
      const shouldHide = a.ad || a.follow;
      assert.equal(a.state, shouldHide ? 'hidden' : 'ok');
      assert.equal(a.contentVisible, !shouldHide);
      if (shouldHide) assert.match(a.note, /oculto/);
    }
    assert.ok(list.some((a) => a.state === 'ok'), 'debe quedar alguna publicación de cuentas seguidas');
  });

  test('una publicación oculta conserva su altura: no hay saltos de scroll (R14)', async () => {
    const heights = async (page) => page.$$eval('main article', (l) => l.map((a) => Math.round(a.getBoundingClientRect().height)));
    const hidden = await heights(await open('home-sugerencias', '/'));
    const shown = await heights(await open('home-sugerencias', '/', { config: { rules: { R5: false } } }));
    assert.deepEqual(hidden, shown);
    assert.ok(hidden.every((h) => h > 0));
  });

  test('un vídeo dentro de una publicación oculta no se reproduce', async () => {
    const page = await open('home-sugerencias', '/');
    const state = await page.evaluate(async () => {
      const ad = document.querySelector('main article[data-reelblocker="hidden"]');
      const v = document.createElement('video');
      ad.append(v);
      v.muted = false;
      v.dispatchEvent(new Event('play'));
      return { muted: v.muted, paused: v.paused };
    });
    assert.deepEqual(state, { muted: true, paused: true });
  });

  test('tras «Estás al día» no queda ninguna publicación', async () => {
    const page = await open('home-fin-feed', '/');
    const list = await articles(page);
    assert.deepEqual(list.map((a) => a.state), ['ok', 'ok', 'hidden', 'hidden', 'hidden', 'hidden', 'hidden']);
    // The ad before the notice keeps its space and its note; the ones after vanish entirely.
    assert.equal(list[2].displayed, true);
    assert.match(list[2].note, /oculto/);
    assert.ok(list.slice(3).every((a) => !a.displayed));
    const notice = await page.evaluate(() => {
      const end = document.querySelector('[data-reelblocker-end]');
      const heading = [...document.querySelectorAll('span')].find((s) => s.textContent.trim() === 'Publicaciones sugeridas');
      return { end: end?.textContent, after: getComputedStyle(end, '::after').content, heading: heading.checkVisibility({ visibilityProperty: true }) };
    });
    // The note hangs from the whole notice (title and body), not from the one-line title.
    assert.match(notice.end, /^Estás al día.*Has visto todas las publicaciones nuevas/);
    assert.match(notice.after, /sugeridas/);
    assert.equal(notice.heading, false);
  });

  test('una publicación que aún no se puede clasificar está oculta (C5)', async () => {
    const page = await open('home', '/');
    await page.evaluate(() => {
      const a = document.createElement('article');
      a.id = 'late';
      a.innerHTML = '<div><span>[texto]</span></div>';
      document.querySelector('main article').after(a);
    });
    await settle(page);
    assert.equal(await page.$eval('#late', (a) => a.checkVisibility({ visibilityProperty: true })), false);
    // Once the header (avatar) renders, it is classified and shown.
    await page.evaluate(() => {
      document.querySelector('#late').insertAdjacentHTML('afterbegin', '<img alt="Foto del perfil de USER9">');
    });
    await settle(page);
    assert.equal(await page.$eval('#late', (a) => a.getAttribute('data-reelblocker')), 'ok');
  });

  test('si React reutiliza un nodo permitido para un anuncio, se vuelve a ocultar', async () => {
    const page = await open('home', '/');
    await page.evaluate(() => {
      const ok = document.querySelector('main article[data-reelblocker="ok"]');
      ok.id = 'reused';
      ok.insertAdjacentHTML('beforeend', '<span>Publicidad</span>');
    });
    await settle(page);
    assert.equal(await page.$eval('#reused', (a) => a.getAttribute('data-reelblocker')), 'hidden');
  });

  test('si Instagram no está en español, no se da ninguna publicación por buena (C5)', async () => {
    const page = await open('home-sugerencias', '/');
    await page.evaluate(() => {
      document.documentElement.lang = 'en';
      document.querySelector('main').append(document.createElement('div'));
    });
    await settle(page);
    assert.ok((await articles(page)).every((a) => !a.contentVisible));
  });

  test('con R5 desactivada se ve todo el feed', async () => {
    const page = await open('home-sugerencias', '/', { config: { rules: { R5: false } } });
    assert.ok((await articles(page)).every((a) => a.contentVisible));
  });

  test('con el interruptor general apagado no se oculta nada', async () => {
    const page = await open('home-fin-feed', '/', { config: { enabled: false } });
    assert.deepEqual(await hiddenRoots(page), []);
  });
});

describe('R10 · cambios en caliente', () => {
  // The wrapper calls configure() again on the open page when a setting changes.
  test('desactivar y volver a activar R5 sin recargar la página', async () => {
    const page = await open('home-sugerencias', '/');
    const anyHidden = async () => (await articles(page)).some((a) => !a.contentVisible);
    assert.equal(await anyHidden(), true);
    await page.evaluate(() => window.ReelBlocker.configure({ rules: { R5: false } }));
    await settle(page);
    assert.equal(await anyHidden(), false);
    await page.evaluate(() => window.ReelBlocker.configure({ rules: { R5: true } }));
    await settle(page);
    assert.equal(await anyHidden(), true);
  });

  test('apagar el interruptor general muestra el carrusel al momento', async () => {
    const page = await open('home', '/');
    const visibleBubbles = () => page.$$eval('[role="button"][aria-label^="Historia de "]',
      (list) => list.filter((b) => b.checkVisibility({ visibilityProperty: true })).length);
    assert.equal(await visibleBubbles(), 1);
    await page.evaluate(() => window.ReelBlocker.configure({ enabled: false }));
    assert.ok(await visibleBubbles() > 1);
  });
});

describe('R6 · Explorar', () => {
  test('la cuadrícula no se ve y el buscador sí', async () => {
    const page = await open('explorar', '/explore/');
    const info = await page.evaluate(() => ({
      search: document.querySelector('main input[type="search"]').checkVisibility({ visibilityProperty: true }),
      posts: [...document.querySelectorAll('main a[href^="/p/"]')].filter((a) => a.checkVisibility({ visibilityProperty: true })).length,
      total: document.querySelectorAll('main a[href^="/p/"]').length,
      note: getComputedStyle(document.querySelector('main'), '::after').content,
    }));
    assert.equal(info.search, true);
    assert.ok(info.total > 0);
    assert.equal(info.posts, 0);
    assert.match(info.note, /buscador/);
  });

  test('con R6 desactivada se ve la cuadrícula', async () => {
    const page = await open('explorar', '/explore/', { config: { rules: { R6: false } } });
    const posts = await page.$$eval('main a[href^="/p/"]', (l) => l.filter((a) => a.checkVisibility({ visibilityProperty: true })).length);
    assert.ok(posts > 0);
  });
});

describe('N5 · pantallas que no se tocan', () => {
  // Only the Reels icon (R4a) and, behind the own Story, the carousel (R1) may be hidden.
  for (const [fixture, path] of [
    ['mensajes', '/direct/inbox/'],
    ['perfil', '/USER2/'],
    ['story-ajena', '/stories/USER2/'],
    ['story-propia', '/stories/USER1/'],
    ['reel', '/USER2/reel/REEL1/'],
  ]) {
    test(`${fixture}: solo se oculta el icono de Reels`, async () => {
      const page = await open(fixture, path);
      const roots = (await hiddenRoots(page)).filter((r) => !(fixture === 'story-propia' && r === 'story-bubble'));
      assert.deepEqual([...new Set(roots)], fixture === 'mensajes' ? [] : ['reels-nav']);
      assert.equal(await page.evaluate(() => window.ReelBlocker.route()), new Map([
        ['mensajes', 'direct'], ['perfil', 'profile'], ['story-ajena', 'story'], ['story-propia', 'story'], ['reel', 'reel'],
      ]).get(fixture));
    });
  }

  test('sin reglas, las capturas no tienen nada oculto (control del test)', async () => {
    const page = await open('home-fin-feed', '/', { rules: false });
    assert.deepEqual(await hiddenRoots(page), []);
  });
});

describe('R4a y R4b · navegación por Reels', () => {
  test('entrar en la sección Reels desde la app vuelve atrás', async () => {
    const page = await open('home', '/');
    await page.evaluate(() => history.pushState({}, '', '/reels/REEL1/'));
    await waitForPath(page, '/');
  });

  test('abrir una URL de la sección Reels lleva a la home', async () => {
    const page = await open('reels', '/reels/REEL1/');
    await waitForPath(page, '/');
    await page.waitForSelector('main article');
  });

  test('los Reels de la misma cuenta se pueden pasar', async () => {
    const page = await open('perfil', '/USER2/');
    await page.evaluate(() => {
      history.pushState({}, '', '/USER2/reel/REEL1/');
      history.pushState({}, '', '/USER2/reel/REEL2/');
    });
    await staysOn(page, '/USER2/reel/REEL2/');
  });

  test('pasar a un Reel de otra cuenta vuelve al perfil de origen', async () => {
    const page = await open('perfil', '/USER2/');
    await page.evaluate(() => {
      history.pushState({}, '', '/USER2/reel/REEL1/');
      history.pushState({}, '', '/USER2/reel/REEL2/');
      history.pushState({}, '', '/USER3/reel/REEL3/');
    });
    await waitForPath(page, '/USER2/');
  });

  test('un Reel recibido por mensaje se abre, pero no se pasa al siguiente (R8)', async () => {
    const page = await open('mensajes', '/direct/inbox/');
    await page.evaluate(() => history.pushState({}, '', '/reel/REEL1/'));
    await staysOn(page, '/reel/REEL1/');
    await page.evaluate(() => history.pushState({}, '', '/reel/REEL2/'));
    await waitForPath(page, '/direct/inbox/');
  });

  test('un Reel abierto desde mensajes se ve, pero no la lista de Reels de otras cuentas', async () => {
    const page = await open('mensajes-reel', '/direct/t/THREAD1/');
    const reels = await page.$$eval('video', (list) => list.map((v) => v.checkVisibility({ visibilityProperty: true })));
    assert.equal(reels.length, 15);
    assert.deepEqual(reels, [true, ...Array(14).fill(false)]);
    const note = await page.$eval('[data-reelblocker-reel-list]', (l) => getComputedStyle(l, '::before').content);
    assert.match(note, /otras cuentas/);
    // The chat itself (composer, header) stays usable (N5).
    assert.equal(await page.$eval('svg[aria-label="Añadir foto o vídeo"]', (s) => s.closest('div').checkVisibility({ visibilityProperty: true })), true);
    const events = await page.evaluate(() => window.__events);
    assert.ok(events.some((e) => e.rule === 'R4b' && e.reason === 'reel-other-account-in-messages'));
  });

  test('en esa lista, los Reels de la misma cuenta que el enviado sí se ven', async () => {
    const page = await open('mensajes-reel', '/direct/t/THREAD1/');
    await page.evaluate(() => {
      const second = document.querySelectorAll('video')[1];
      // Make the second Reel's author the same as the sent one's.
      const sentOwner = document.querySelector('a[href$="/reels/"]').getAttribute('href');
      let item = second;
      while (item.parentElement.getElementsByTagName('video').length === 1) item = item.parentElement;
      item.querySelectorAll('a[href$="/reels/"]').forEach((a) => a.setAttribute('href', sentOwner));
    });
    await settle(page);
    const reels = await page.$$eval('video', (list) => list.map((v) => v.checkVisibility({ visibilityProperty: true })));
    assert.deepEqual(reels.slice(0, 3), [true, true, false]);
  });

  test('con R4b desactivada se ve la lista de Reels de mensajes', async () => {
    const page = await open('mensajes-reel', '/direct/t/THREAD1/', { config: { rules: { R4b: false } } });
    const reels = await page.$$eval('video', (list) => list.filter((v) => v.checkVisibility({ visibilityProperty: true })).length);
    assert.equal(reels, 15);
  });

  test('R4a y R4b son independientes: sin R4a, los Reels encadenados siguen bloqueados', async () => {
    const page = await open('perfil', '/USER2/', { config: { rules: { R4a: false } } });
    assert.equal(await page.$eval('a[href="/reels/"]', (a) => a.checkVisibility({ visibilityProperty: true })), true);
    await page.evaluate(() => {
      history.pushState({}, '', '/USER2/reel/REEL1/');
      history.pushState({}, '', '/USER3/reel/REEL2/');
    });
    await waitForPath(page, '/USER2/');
  });

  test('R4a y R4b son independientes: sin R4b, la sección Reels sigue bloqueada', async () => {
    const page = await open('home', '/', { config: { rules: { R4b: false } } });
    assert.equal(await page.$eval('a[href="/reels/"]', (a) => a.checkVisibility({ visibilityProperty: true })), false);
    await page.evaluate(() => history.pushState({}, '', '/reels/REEL1/'));
    await waitForPath(page, '/');
  });

  test('con R4a desactivada no se bloquea la sección Reels', async () => {
    const page = await open('home', '/', { config: { rules: { R4a: false } } });
    await page.evaluate(() => history.pushState({}, '', '/reels/REEL1/'));
    await staysOn(page, '/reels/REEL1/');
  });
});

describe('R3 · Stories sin salto de cuenta', () => {
  test('abrir la Story desde el perfil funciona', async () => {
    const page = await open('perfil', '/USER2/');
    await page.evaluate(() => history.pushState({}, '', '/stories/USER2/STORY1/'));
    await staysOn(page, '/stories/USER2/STORY1/');
  });

  test('avanzar a la Story de otra cuenta vuelve al perfil (pushState)', async () => {
    const page = await open('perfil', '/USER2/');
    await page.evaluate(() => {
      history.pushState({}, '', '/stories/USER2/STORY1/');
      history.pushState({}, '', '/stories/USER2/STORY2/');
      history.pushState({}, '', '/stories/USER3/STORY3/');
    });
    await waitForPath(page, '/USER2/');
  });

  test('avanzar a la Story de otra cuenta vuelve al perfil (replaceState)', async () => {
    const page = await open('perfil', '/USER2/');
    await page.evaluate(() => {
      history.pushState({}, '', '/stories/USER2/STORY1/');
      history.replaceState({}, '', '/stories/USER3/STORY2/');
    });
    await waitForPath(page, '/USER2/');
  });

  test('las destacadas se recorren, pero no saltan a Stories de otra cuenta', async () => {
    const page = await open('perfil', '/USER2/');
    await page.evaluate(() => {
      history.pushState({}, '', '/stories/highlights/HIGHLIGHT1/');
      history.pushState({}, '', '/stories/highlights/HIGHLIGHT2/');
    });
    await staysOn(page, '/stories/highlights/HIGHLIGHT2/');
    await page.evaluate(() => history.pushState({}, '', '/stories/USER3/STORY1/'));
    await waitForPath(page, '/USER2/');
  });

  test('con R3 desactivada se puede saltar de cuenta', async () => {
    const page = await open('perfil', '/USER2/', { config: { rules: { R3: false } } });
    await page.evaluate(() => {
      history.pushState({}, '', '/stories/USER2/STORY1/');
      history.pushState({}, '', '/stories/USER3/STORY2/');
    });
    await staysOn(page, '/stories/USER3/STORY2/');
  });
});

describe('eventos al envoltorio (R12, R13, N2)', () => {
  test('un bloqueo emite «blocked» sin URLs ni nombres', async () => {
    const page = await open('perfil', '/USER2/', { config: { diagnostic: true } });
    await page.evaluate(() => {
      history.pushState({}, '', '/stories/USER2/STORY1/');
      history.pushState({}, '', '/stories/USER3/STORY2/');
    });
    await waitForPath(page, '/USER2/');
    const events = await page.evaluate(() => window.__events);
    assert.deepEqual(events[0], { type: 'blocked', rule: 'R3', reason: 'story-other-account' });
    assert.ok(events.some((e) => e.type === 'diagnostic' && e.rule === 'R3'));
    assert.doesNotMatch(JSON.stringify(events), /USER|STORY|instagram|\//);
  });

  test('sin modo diagnóstico no se emiten eventos «diagnostic»', async () => {
    const page = await open('home-sugerencias', '/');
    const events = await page.evaluate(() => window.__events);
    assert.ok(events.some((e) => e.type === 'blocked' && e.rule === 'R5'));
    assert.ok(events.every((e) => e.type !== 'diagnostic'));
  });

  test('el diagnóstico avisa si falta un elemento esperado', async () => {
    const page = await open('explorar', '/explore/', { config: { diagnostic: true } });
    await page.evaluate(() => document.querySelector('main input[type="search"]').remove());
    await page.waitForFunction(() => window.__events.some((e) => e.type === 'diagnostic' && e.rule === 'R6'),
      null, { timeout: 7000 });
  });
});
