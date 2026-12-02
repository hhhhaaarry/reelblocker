/*
 * Se ejecuta DENTRO de la página de Instagram (variante debug) y devuelve un HTML
 * anonimizado de la pantalla actual para usarlo como fixture de tests (fase 1).
 *
 * N2: nada de contenido del usuario sale de la página. Se conserva la estructura
 * (etiquetas y atributos estables: role, aria-*, href…) y solo los textos de interfaz:
 *  - nombres de usuario → USER1, USER2… (detectados en enlaces y etiquetas)
 *  - identificadores de publicaciones, Reels, Stories y chats → POST1, REEL1…
 *  - textos y etiquetas que no son de interfaz → [texto] / [etiqueta]
 *  - imágenes y vídeos sin src; alt descriptivos → [alt]
 *
 * Un texto cuenta como de interfaz si está en UI_STRINGS o, salvo en modo estricto,
 * si se repite al menos 3 veces en la página (los botones se repiten en cada
 * publicación; el contenido del usuario casi nunca).
 *
 * Se invoca como función: (strict) => string JSON con { html, stats }.
 */
(strict) => {
  const UI_STRINGS = new Set([
    'Tu historia', 'Sugerencia para ti', 'Sugerencias para ti', 'Publicidad', 'Patrocinado',
    'Seguir', 'Siguiendo', 'Seguir también', 'Ver todo', 'Ver todas', 'Publicaciones anteriores',
    'Has visto las publicaciones más recientes', 'Has visto todas las publicaciones nuevas',
    'Me gusta', 'Comentar', 'Compartir', 'Guardar', 'Más opciones', 'Opciones', 'Cerrar',
    'Inicio', 'Buscar', 'Explorar', 'Reels', 'Mensajes', 'Notificaciones', 'Crear', 'Perfil',
    'Nueva publicación', 'Para ti', 'Siguiendo', 'Favoritos', 'Ver traducción', 'más', 'Ver más',
    'Audio original', 'Enviar mensaje', 'Mensaje', 'Responder', 'Pausar', 'Reproducir',
    'Silenciar', 'Activar sonido', 'Atrás', 'Siguiente', 'Anterior', 'Volver', 'Publicaciones',
    'Seguidores', 'Seguidos', 'Etiquetadas', 'Guardado', 'Destacadas', 'Editar perfil',
    'Archivo', 'Configuración', 'Actividad', 'Instagram', 'Cargando...', 'Enviar', 'Me gusta:',
    'Estás al día', 'Publicaciones sugeridas',
  ]);
  // UI texts with a variable part (verified on 2 dic 2026).
  const UI_PATTERNS = [
    /^Has visto todas las publicaciones nuevas de los últimos \d+ días\.?$/,
  ];
  const RESERVED_SEGMENTS = new Set([
    'explore', 'reels', 'reel', 'p', 'tv', 'stories', 'highlights', 'direct', 'inbox', 't', 'new',
    'requests', 'accounts', 'activity', 'edit', 'settings', 'tags', 'locations', 'search',
    'create', 'tagged', 'saved', 'followers', 'following', 'notifications', 'archive', 'audio',
    'about', 'legal', 'privacy', 'terms', 'web', 'help', 'your_activity', 'channel', 'login',
    'emailsignup', 'password', 'onetap', 'comments', 'liked_by', 'all',
  ]);
  const DROP_TAGS = new Set(['SCRIPT', 'STYLE', 'NOSCRIPT', 'LINK', 'META', 'TEMPLATE', 'IFRAME']);
  const KEEP_ATTRS = ['role', 'aria-label', 'aria-hidden', 'aria-selected', 'aria-current',
    'aria-expanded', 'aria-haspopup', 'aria-roledescription', 'aria-disabled', 'aria-checked',
    'aria-pressed', 'aria-modal', 'href', 'type', 'tabindex', 'alt', 'title', 'dir',
    'data-visualcompletion'];

  // --- Placeholders ---------------------------------------------------------
  const maps = {};
  const alias = (kind, value) => {
    maps[kind] = maps[kind] || new Map();
    const m = maps[kind];
    if (!m.has(value)) m.set(value, kind + (m.size + 1));
    return m.get(value);
  };

  // --- Pass 1: collect usernames from links and labels ------------------------
  const isUsername = (s) => /^[A-Za-z0-9._]{1,30}$/.test(s) && !RESERVED_SEGMENTS.has(s);
  const usernames = new Set();
  for (const a of document.querySelectorAll('a[href]')) {
    const path = (a.getAttribute('href') || '').split(/[?#]/)[0];
    const seg = path.split('/').filter(Boolean);
    if (path.startsWith('/') && seg.length >= 1 && isUsername(seg[0])) usernames.add(seg[0]);
    if (seg[0] === 'stories' && seg[1] && isUsername(seg[1])) usernames.add(seg[1]);
  }
  const LABEL_PATTERNS = [
    /^Historia de (.+?)(?:, (?:no )?vista)?$/,
    /^Foto del perfil de (.+)$/,
  ];
  for (const el of document.querySelectorAll('[aria-label], img[alt]')) {
    for (const v of [el.getAttribute('aria-label'), el.getAttribute('alt')]) {
      if (!v) continue;
      for (const re of LABEL_PATTERNS) { const m = v.match(re); if (m && isUsername(m[1])) usernames.add(m[1]); }
    }
  }
  // Longest first so "ana.b" is replaced before "ana".
  const sortedUsers = [...usernames].sort((a, b) => b.length - a.length);
  const scrubUsers = (s) => {
    let out = s;
    for (const u of sortedUsers) {
      if (!out.includes(u)) continue;
      out = out.replace(new RegExp('(^|[^A-Za-z0-9._])' + u.replace(/\./g, '\\.') + '(?![A-Za-z0-9_]|\\.[A-Za-z0-9_])', 'g'),
        (_, pre) => pre + alias('USER', u));
    }
    return out;
  };

  // --- Pass 2: frequency of candidate UI strings --------------------------------
  const norm = (s) => s.replace(/\s+/g, ' ').trim();
  const counts = new Map();
  const bump = (s) => { if (s && s.length <= 60) counts.set(s, (counts.get(s) || 0) + 1); };
  const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  for (let n = walker.nextNode(); n; n = walker.nextNode()) bump(scrubUsers(norm(n.textContent)));
  for (const el of document.querySelectorAll('[aria-label]')) bump(scrubUsers(norm(el.getAttribute('aria-label'))));
  const isUi = (s) => {
    if (UI_STRINGS.has(s) || UI_PATTERNS.some((re) => re.test(s))) return true;
    if (/^(USER\d+[ ,.·•]*)+$/.test(s)) return true;          // only usernames
    if (/^[\s·•|,.:;()\-–—…!?¿¡+]*$/.test(s)) return true;      // punctuation only
    if (!strict && (counts.get(s) || 0) >= 3 && !/\d{3,}/.test(s)) return true;
    return false;
  };
  const kept = new Map();
  const keepOr = (s, placeholder) => {
    if (isUi(s)) { kept.set(s, (kept.get(s) || 0) + 1); return s; }
    return placeholder;
  };
  const scrubLabel = (raw) => {
    const s = scrubUsers(norm(raw));
    // Known label shapes keep their wording around the username placeholder.
    if (/^Historia de USER\d+(, (no )?vista)?$/.test(s) || /^Foto del perfil de USER\d+$/.test(s)) return s;
    return keepOr(s, '[etiqueta]');
  };

  // --- href anonymization --------------------------------------------------------
  const scrubHref = (raw) => {
    if (!raw) return raw;
    if (/^(mailto:|tel:|javascript:)/.test(raw)) return '[enlace]';
    let url;
    try { url = new URL(raw, location.origin); } catch (e) { return '[enlace]'; }
    if (url.hostname !== location.hostname) return 'EXTERNAL';
    const seg = url.pathname.split('/').filter(Boolean);
    const out = seg.map((s, i) => {
      if (RESERVED_SEGMENTS.has(s)) return s;
      const prev = seg[i - 1];
      if (prev === 'p') return alias('POST', s);
      if (prev === 'reel' || prev === 'reels' || prev === 'tv') return alias('REEL', s);
      if (prev === 't') return alias('THREAD', s);
      if (prev === 'tags') return alias('TAG', s);
      if (prev === 'locations') return alias('LOCATION', s);
      if (prev === 'audio') return alias('AUDIO', s);
      if (prev === 'highlights') return alias('HIGHLIGHT', s);
      if (seg[0] === 'stories' && i === 2) return alias('STORY', s);
      if (isUsername(s) && usernames.has(s)) return alias('USER', s);
      return 'X';
    });
    return '/' + out.join('/') + (url.pathname.endsWith('/') && out.length ? '/' : '');
  };

  // --- Serialize ------------------------------------------------------------------
  const esc = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  let nodeCount = 0;
  const MAX_NODES = 40000;
  const serialize = (el, depth) => {
    if (DROP_TAGS.has(el.nodeName) || nodeCount > MAX_NODES) return '';
    if (el.id === 'reelblocker-rules') return '';
    nodeCount++;
    const tag = el.nodeName.toLowerCase();
    let attrs = '';
    for (const a of KEEP_ATTRS) {
      if (!el.hasAttribute(a)) continue;
      let v = el.getAttribute(a);
      if (a === 'href') v = scrubHref(v);
      else if (a === 'aria-label' || a === 'title') v = scrubLabel(v);
      else if (a === 'alt') {
        const s = scrubUsers(norm(v));
        v = /^Foto del perfil de USER\d+$/.test(s) ? s : (s ? '[alt]' : '');
      }
      attrs += ` ${a}="${esc(v)}"`;
    }
    // Hidden by rules.css? Useful for tests that compare before/after.
    if (getComputedStyle(el).display === 'none') attrs += ' data-rb-hidden="true"';
    if (tag === 'svg') {
      // Icon labels name the icon ("Cerrar", "Pausar"…): they are interface, not user
      // content, so they are kept even in strict mode (usernames still scrubbed).
      const iconLabel = (raw) => {
        const s = scrubUsers(norm(raw || ''));
        return s.length <= 40 && !/\d{3,}/.test(s) ? s : '[etiqueta]';
      };
      const label = el.getAttribute('aria-label');
      const svgAttrs = attrs.replace(/ aria-label="[^"]*"/, label != null ? ` aria-label="${esc(iconLabel(label))}"` : '');
      const t = el.querySelector('title');
      return `<svg${svgAttrs}>${t ? `<title>${esc(iconLabel(t.textContent))}</title>` : ''}</svg>`;
    }
    if (['img', 'video', 'canvas', 'source', 'input', 'br', 'hr'].includes(tag)) return `<${tag}${attrs}>`;
    let inner = '';
    for (const c of el.childNodes) {
      if (c.nodeType === 3) {
        const s = scrubUsers(norm(c.textContent));
        if (s) inner += esc(keepOr(s, '[texto]'));
      } else if (c.nodeType === 1) {
        inner += serialize(c, depth + 1);
      }
    }
    return `<${tag}${attrs}>${inner}</${tag}>`;
  };
  const html = serialize(document.body, 0);
  return JSON.stringify({
    html,
    stats: {
      path: scrubHref(location.pathname),
      nodes: nodeCount,
      truncated: nodeCount > MAX_NODES,
      users: maps.USER ? maps.USER.size : 0,
      placeholders: Object.fromEntries(Object.entries(maps).map(([k, m]) => [k, m.size])),
      keptStrings: [...kept].sort((a, b) => b[1] - a[1]),
    },
  });
}
