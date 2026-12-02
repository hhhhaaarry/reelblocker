/*
 * ReelBlocker · motor de reglas JS compartido por Android e iOS (C2).
 *
 * Se inyecta al inicio del documento, después de rules.css. Hace lo que CSS no puede:
 *  - Marca la ruta actual en <html data-rb-route="…"> para que rules.css aplique
 *    reglas por pantalla (R5, R6) desde el primer pintado (C3).
 *  - Observa la navegación de la SPA (pushState, replaceState, popstate) y vuelve
 *    a la pantalla de origen cuando hace falta: R3 (salto de Stories a otra cuenta) y
 *    R4a (sección Reels) y R4b (paso a un Reel de otra cuenta).
 *  - Clasifica las publicaciones del feed con un MutationObserver (R5). rules.css
 *    oculta toda publicación que este archivo no haya marcado como permitida (C5).
 *
 * API: window.ReelBlocker.configure(config) (contrato en config.schema.json).
 * Eventos al envoltorio: { type: "blocked", rule, reason } y
 * { type: "diagnostic", rule, message } (R12, R13). Nunca incluyen URLs, nombres ni
 * textos de la página (N2).
 *
 * Selectores y textos verificados el 2 dic 2026 (docs/selectors.md, shared/test/fixtures).
 */
(function () {
  'use strict';
  if (window.ReelBlocker) return;

  // R4 se configura en dos partes (spec §9): R4a sección Reels, R4b Reels encadenados.
  var RULES = ['R1', 'R3', 'R4a', 'R4b', 'R5', 'R6'];
  var config = { enabled: true, rules: {}, diagnostic: false };
  RULES.forEach(function (id) { config.rules[id] = true; });

  // Al inicio del documento puede que <html> aún no exista (document.documentElement
  // es null). Todo lo que escribe en él espera a que aparezca, en orden.
  var pendingRoot = [];
  function withRoot(fn) {
    if (document.documentElement) fn(document.documentElement);
    else pendingRoot.push(fn);
  }
  if (!document.documentElement) {
    var waitForRoot = new MutationObserver(function () {
      if (!document.documentElement) return;
      waitForRoot.disconnect();
      pendingRoot.splice(0).forEach(function (fn) { fn(document.documentElement); });
    });
    waitForRoot.observe(document, { childList: true });
  }

  // ---------------------------------------------------------------------------
  // Configuración y eventos
  // ---------------------------------------------------------------------------

  function isOn(rule) {
    return config.enabled && config.rules[rule] !== false;
  }

  // rules.css lee las reglas desactivadas de <html data-rb-off="R1 R4a…">.
  // Sin atributo, todo está activo: es el estado antes de configure() (C5).
  function applyConfigToDom() {
    var off = config.enabled ? RULES.filter(function (id) { return config.rules[id] === false; }) : ['all'];
    withRoot(function (root) {
      if (off.length) root.setAttribute('data-rb-off', off.join(' '));
      else root.removeAttribute('data-rb-off');
    });
  }

  function bridge() {
    if (window.ReelBlockerBridge && window.ReelBlockerBridge.postMessage) return window.ReelBlockerBridge;
    var handlers = window.webkit && window.webkit.messageHandlers;
    return handlers && handlers.reelblocker ? handlers.reelblocker : null;
  }

  function emit(event) {
    var target = bridge();
    if (!target) return;
    try { target.postMessage(JSON.stringify(event)); } catch (e) { /* the wrapper may be gone */ }
  }

  function blocked(rule, reason) {
    emit({ type: 'blocked', rule: rule, reason: reason });
    diagnostic(rule, 'actúa: ' + reason);
  }

  function diagnostic(rule, message) {
    if (config.diagnostic) emit({ type: 'diagnostic', rule: rule, message: message });
  }

  // ---------------------------------------------------------------------------
  // Rutas
  // ---------------------------------------------------------------------------

  /**
   * Clasifica una ruta de Instagram. Solo se guarda el tipo de pantalla y, para
   * Stories y Reels, la cuenta de la URL (necesaria para R3 y R4; nunca se envía).
   */
  function routeOf(pathname) {
    var seg = pathname.split('/').filter(Boolean);
    if (seg.length === 0) return { kind: 'home' };
    if (seg[0] === 'stories') {
      // Las destacadas no llevan la cuenta en la URL: cuentan como una sola cuenta.
      if (seg[1] === 'highlights') return { kind: 'story', owner: '#highlights' };
      return { kind: 'story', owner: seg[1] || null };
    }
    // /reels/… es la sección Reels; /reels/audio/… lista Reels de un audio: igual de infinito.
    if (seg[0] === 'reels') return { kind: 'reels' };
    // Reel suelto: /<autor>/reel/<id>/ (desde un perfil) o /reel/<id>/ (sin autor).
    if (seg[0] === 'reel' || seg[0] === 'tv') return { kind: 'reel', owner: null };
    if (seg[1] === 'reel' || seg[1] === 'tv') return { kind: 'reel', owner: seg[0] };
    if (seg[0] === 'explore') return { kind: 'explore' };
    if (seg[0] === 'direct') return { kind: 'direct' };
    if (seg[0] === 'p' || seg[1] === 'p') return { kind: 'post' };
    if (seg[0] === 'accounts') return { kind: 'accounts' };
    if (seg.length === 1 || (seg.length === 2 && ['reels', 'tagged', 'saved'].indexOf(seg[1]) >= 0)) {
      return { kind: 'profile' };
    }
    return { kind: 'other' };
  }

  var current = routeOf(location.pathname);

  /*
   * Visor abierto (Stories o Reels): cuenta con la que se abrió, pantalla de origen y
   * cuántas entradas de historial ha añadido desde entonces. Al bloquear se vuelve al
   * origen de una vez: con history.back() se volvería a la Story anterior, que puede
   * avanzar sola otra vez a la cuenta siguiente.
   */
  var viewer = null;
  var leaving = false;

  function markRoute(route) {
    withRoot(function (root) { root.setAttribute('data-rb-route', route.kind); });
  }

  /** Sale de la pantalla bloqueada hacia `origin` retrocediendo `steps` entradas. */
  function leave(rule, reason, steps, origin) {
    if (leaving) return;
    leaving = true;
    blocked(rule, reason);
    var blockedKind = current.kind;
    if (steps > 0 && history.length > steps) history.go(-steps);
    else location.replace(origin || '/');
    // If going back did not leave the viewer (unexpected history), force the origin.
    setTimeout(function () {
      leaving = false;
      if (routeOf(location.pathname).kind === blockedKind) location.replace(origin || '/');
    }, 400);
  }

  /**
   * Decide qué hacer al cambiar de ruta. `how` es "push", "replace", "pop" o "initial";
   * `from` es la URL anterior. Devuelve true si se ha bloqueado.
   */
  function onRoute(next, how, from) {
    current = next;
    markRoute(next);
    if (leaving) return false;

    // R4a: la sección Reels nunca se muestra, se llegue como se llegue.
    if (next.kind === 'reels') {
      viewer = null;
      if (isOn('R4a')) {
        leave('R4a', how === 'initial' ? 'reels-url' : 'reels-section', how === 'push' ? 1 : 0, how === 'initial' ? '/' : from);
        return true;
      }
      return false;
    }

    if (next.kind === 'story' || next.kind === 'reel') {
      if (viewer && viewer.kind === next.kind && how !== 'initial') {
        if (how === 'push') viewer.entries++;
        // R3 y R4b: dentro del visor no se cambia de cuenta. Un Reel sin autor en la URL
        // no permite saberlo y se bloquea (C5); en Stories siempre hay cuenta.
        var rule = next.kind === 'story' ? 'R3' : 'R4b';
        var sameOwner = viewer.owner && next.owner && viewer.owner === next.owner;
        if (!sameOwner && isOn(rule)) {
          leave(rule, next.kind === 'story' ? 'story-other-account' : 'reel-other-account', viewer.entries, viewer.origin);
          return true;
        }
      } else {
        // Abrir una Story o un Reel desde fuera del visor siempre se permite.
        viewer = {
          kind: next.kind,
          owner: next.owner,
          origin: how === 'initial' ? null : from,
          entries: how === 'push' ? 1 : 0,
        };
      }
    } else {
      viewer = null;
    }

    scheduleScans();
    scheduleExpectations();
    return false;
  }

  // Wrap the History API: Instagram is a SPA and moves between screens with it.
  ['pushState', 'replaceState'].forEach(function (method) {
    var original = history[method];
    var how = method === 'pushState' ? 'push' : 'replace';
    history[method] = function () {
      var from = location.href;
      var result = original.apply(this, arguments);
      if (location.href !== from) onRoute(routeOf(location.pathname), how, from);
      return result;
    };
  });
  window.addEventListener('popstate', function () {
    onRoute(routeOf(location.pathname), 'pop', null);
  });

  // ---------------------------------------------------------------------------
  // R5 · Feed solo con cuentas seguidas
  // ---------------------------------------------------------------------------

  var AD_TEXTS = ['Publicidad', 'Patrocinado'];
  var SUGGESTED_TEXTS = ['Sugerencia para ti', 'Sugerencias para ti'];
  var FOLLOW_TEXT = 'Seguir';
  var END_OF_FEED_TEXTS = ['Estás al día', 'Publicaciones sugeridas'];
  var END_OF_FEED_PATTERN = /^Has visto todas las publicaciones nuevas/;
  var NOTICE_BODY = /Has visto todas las publicaciones nuevas/;
  var SUGGESTED_HEADING = 'Publicaciones sugeridas';
  var SUPPORTED_LANG = /^es\b/;

  function eachText(scope, fn) {
    var walker = document.createTreeWalker(scope, NodeFilter.SHOW_TEXT);
    for (var n = walker.nextNode(); n; n = walker.nextNode()) {
      var t = n.textContent.trim();
      if (t && fn(t, n) === false) return;
    }
  }

  /** Primer elemento del aviso de fin del feed («Estás al día»…), o null. */
  function findEndOfFeed(scope) {
    var found = null;
    eachText(scope, function (t, n) {
      if (END_OF_FEED_TEXTS.indexOf(t) >= 0 || END_OF_FEED_PATTERN.test(t)) {
        found = n.parentElement;
        return false;
      }
    });
    return found;
  }

  /**
   * Contenedor del aviso entero (icono, «Estás al día» y «Has visto todas…»): el texto
   * de R14 va debajo de él. Colgado del propio «Estás al día», que mide una línea, se
   * solapaba con el texto siguiente (visto en el móvil el 2 dic 2026).
   */
  function noticeOf(endOfFeed) {
    var el = endOfFeed;
    for (var i = 0; i < 6 && el.parentElement; i++) {
      if (NOTICE_BODY.test(el.textContent)) return el;
      el = el.parentElement;
    }
    return endOfFeed;
  }

  /**
   * Decide si una publicación es de una cuenta seguida. Devuelve "ok", el motivo para
   * ocultarla o null si aún no se puede saber (la cabecera no ha cargado). Mientras
   * sea null sigue oculta por rules.css (C5).
   */
  function classifyArticle(article, endOfFeed) {
    // The texts above are Spanish (<html lang="es">, verified 2 dic 2026). In another
    // language an ad would not be recognised and would pass: nothing is approved (C5).
    if (!SUPPORTED_LANG.test(document.documentElement.lang || '')) return null;
    // Everything after the end-of-feed notice is suggested content (verified 2 dic 2026).
    if (endOfFeed && (endOfFeed.compareDocumentPosition(article) & Node.DOCUMENT_POSITION_FOLLOWING)) {
      return 'after-end-of-feed';
    }
    var verdict = null;
    eachText(article, function (t) {
      if (AD_TEXTS.indexOf(t) >= 0) verdict = 'ad';
      else if (SUGGESTED_TEXTS.indexOf(t) >= 0) verdict = 'suggested';
      return verdict ? false : undefined;
    });
    if (verdict) return verdict;
    var buttons = article.querySelectorAll('[role="button"], button');
    for (var j = 0; j < buttons.length; j++) {
      if (buttons[j].textContent.trim() === FOLLOW_TEXT) return 'not-followed';
    }
    // The author's avatar marks a fully rendered header; before that we cannot tell.
    if (!article.querySelector('img[alt^="Foto del perfil de "]')) return null;
    return 'ok';
  }

  var scanQueued = false;

  function scanFeed() {
    scanQueued = false;
    if (current.kind !== 'home' || !document.body) return;
    var main = document.querySelector('main') || document.body;
    var endOfFeed = findEndOfFeed(main);
    if (endOfFeed) {
      noticeOf(endOfFeed).setAttribute('data-reelblocker-end', 'true');
      eachText(main, function (t, n) {
        if (t === SUGGESTED_HEADING) n.parentElement.setAttribute('data-reelblocker', 'hidden');
      });
    }
    var articles = main.querySelectorAll('article');
    for (var i = 0; i < articles.length; i++) {
      var article = articles[i];
      var verdict = isOn('R5') ? classifyArticle(article, endOfFeed) : 'ok';
      var previous = article.getAttribute('data-reelblocker');
      if (verdict === 'ok') {
        if (previous !== 'ok') {
          article.setAttribute('data-reelblocker', 'ok');
          article.removeAttribute('data-reelblocker-note');
        }
      } else if (verdict) {
        if (previous !== 'hidden') {
          article.setAttribute('data-reelblocker', 'hidden');
          // Lo de después del aviso no lleva texto propio: el aviso ya lo explica (R14).
          if (verdict === 'after-end-of-feed') article.removeAttribute('data-reelblocker-note');
          else article.setAttribute('data-reelblocker-note', 'true');
          blocked('R5', verdict);
        }
      } else if (previous) {
        // React reused the node for another post: hidden again until classified.
        article.removeAttribute('data-reelblocker');
        article.removeAttribute('data-reelblocker-note');
      }
    }
  }

  function scheduleFeedScan() {
    if (scanQueued) return;
    scanQueued = true;
    // One pass per frame at most: Instagram mutates the feed constantly.
    (window.requestAnimationFrame || setTimeout)(scanFeed);
  }

  /*
   * Las publicaciones ocultas conservan su altura (visibility: hidden en rules.css), así
   * que sus vídeos siguen en la página e Instagram podría reproducirlos sin verse, con
   * sonido incluido. Se paran y silencian al intentar reproducirse. Solo actúa sobre el
   * reproductor local: no toca Instagram ni envía nada (N3, N4).
   */
  document.addEventListener('play', function (event) {
    var video = event.target;
    if (!video || video.tagName !== 'VIDEO' || current.kind !== 'home' || !isOn('R5')) return;
    var article = video.closest('article');
    if (article && article.getAttribute('data-reelblocker') !== 'ok') {
      video.muted = true;
      video.pause();
    }
  }, true); // 'play' does not bubble: listen in the capture phase.

  // ---------------------------------------------------------------------------
  // R4b · Reels abiertos desde mensajes
  // ---------------------------------------------------------------------------

  /*
   * Verificado el 2 dic 2026 (fixture mensajes-reel): al abrir un Reel recibido, la URL
   * sigue en /direct/t/<id>/ y Instagram monta en una <section> el Reel enviado y, a
   * continuación, una lista de Reels de otras cuentas por la que se desliza. Cada Reel
   * es el ancestro más alto que contiene un solo <video> y lleva el enlace de su autor
   * /<cuenta>/reels/. Se ocultan los de la lista que no sean de la cuenta del Reel
   * enviado; sin autor reconocible, también (C5).
   */
  var REEL_OWNER_HREF = /^\/([^\/?#]+)\/reels\/$/;
  var reelScanQueued = false;

  function reelItemOf(video) {
    var item = video;
    while (item.parentElement && item.parentElement !== document.body &&
      item.parentElement.getElementsByTagName('video').length === 1) {
      item = item.parentElement;
    }
    return item;
  }

  function reelOwnerOf(item) {
    var links = item.querySelectorAll('a[href$="/reels/"]');
    for (var i = 0; i < links.length; i++) {
      var m = REEL_OWNER_HREF.exec(links[i].getAttribute('href'));
      if (m) return m[1];
    }
    return null;
  }

  function scanReelLists() {
    reelScanQueued = false;
    if (current.kind !== 'direct' || !document.body) return;
    var on = isOn('R4b');
    var videos = document.body.getElementsByTagName('video');
    var items = [];
    for (var i = 0; i < videos.length; i++) {
      var it = reelItemOf(videos[i]);
      if (items.indexOf(it) < 0) items.push(it);
    }
    // Reels that share a parent form a swipeable list; a lone Reel is the one opened.
    var countByParent = new Map();
    items.forEach(function (it) {
      countByParent.set(it.parentElement, (countByParent.get(it.parentElement) || 0) + 1);
    });
    var openedOwner = null;
    var openedSeen = false;
    items.forEach(function (it) {
      var owner = reelOwnerOf(it);
      var inList = countByParent.get(it.parentElement) > 1;
      var allowed;
      if (!inList) {
        openedOwner = owner;
        openedSeen = true;
        allowed = true;
      } else if (!openedSeen) {
        // A list with no lone Reel before it: the first one is the Reel that was opened.
        openedOwner = owner;
        openedSeen = true;
        allowed = true;
      } else {
        allowed = !!owner && owner === openedOwner;
      }
      var hidden = it.getAttribute('data-reelblocker') === 'hidden-r4';
      if (on && !allowed && !hidden) {
        it.setAttribute('data-reelblocker', 'hidden-r4');
        it.parentElement.setAttribute('data-reelblocker-reel-list', 'true');
        blocked('R4b', 'reel-other-account-in-messages');
      } else if ((!on || allowed) && hidden) {
        it.removeAttribute('data-reelblocker');
      }
    });
  }

  function scheduleReelScan() {
    if (reelScanQueued) return;
    reelScanQueued = true;
    (window.requestAnimationFrame || setTimeout)(scanReelLists);
  }

  // ---------------------------------------------------------------------------
  // R13 · Diagnóstico: avisa si una regla no encuentra lo que espera
  // ---------------------------------------------------------------------------

  var EXPECTATIONS = {
    home: [
      ['R1', '[role="button"][aria-label^="Historia de "]', 'no hay burbujas de Stories en la home'],
      ['R5', 'main article', 'no hay publicaciones en el feed'],
      ['R5', 'html[lang|="es"]', 'Instagram no está en español: el feed queda oculto'],
    ],
    explore: [['R6', 'main input[type="search"]', 'no está el buscador de Explorar']],
  };
  var expectationTimer = null;

  function checkExpectations() {
    if (!config.diagnostic) return;
    (EXPECTATIONS[current.kind] || []).forEach(function (item) {
      if (isOn(item[0]) && !document.querySelector(item[1])) {
        diagnostic(item[0], 'elemento esperado no encontrado: ' + item[2]);
      }
    });
  }

  function scheduleExpectations() {
    clearTimeout(expectationTimer);
    // Instagram needs a few seconds to render a screen after navigating.
    expectationTimer = setTimeout(checkExpectations, 5000);
  }

  // ---------------------------------------------------------------------------
  // Arranque
  // ---------------------------------------------------------------------------

  // A blocked deep link (a /reels/ URL opened from outside) is handled right away,
  // before Instagram renders anything.
  onRoute(current, 'initial', null);

  function scheduleScans() {
    if (current.kind === 'home') scheduleFeedScan();
    else if (current.kind === 'direct') scheduleReelScan();
  }

  var domObserver = new MutationObserver(scheduleScans);
  withRoot(function (root) {
    // href too: a recycled node can change author without adding or removing nodes.
    domObserver.observe(root, { childList: true, subtree: true, attributes: true, attributeFilter: ['href'] });
    scheduleScans();
  });

  window.ReelBlocker = {
    /** Aplica la configuración del envoltorio (config.schema.json). */
    configure: function (next) {
      next = next || {};
      config.enabled = next.enabled !== false;
      config.diagnostic = next.diagnostic === true;
      RULES.forEach(function (id) {
        config.rules[id] = !(next.rules && next.rules[id] === false);
      });
      applyConfigToDom();
      scheduleScans();
      scheduleExpectations();
    },
    /** Tipo de pantalla actual (tests y diagnóstico). */
    route: function () { return current.kind; },
  };
})();
