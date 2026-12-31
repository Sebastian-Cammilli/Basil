/* Basil for iPhone: the interface. Data lives in IndexedDB in the same table shapes as the Android app, so a backup
 * file moves between the two. */
(function () {
  'use strict';
  var t = B.t, f = B.f;

  /* ======================= storage ======================= */
  var DB = null, state = { tables: {}, prefs: {} }, saveTimer = null;
  function idb() {
    return new Promise(function (res, rej) {
      if (!window.indexedDB) return rej(new Error('no indexedDB'));
      var r = indexedDB.open('basil', 1);
      r.onupgradeneeded = function () { r.result.createObjectStore('kv'); };
      r.onsuccess = function () { res(r.result); };
      r.onerror = function () { rej(r.error); };
    });
  }
  function load() {
    return idb().then(function (db) {
      DB = db;
      return new Promise(function (res) {
        var q = db.transaction('kv').objectStore('kv').get('state');
        q.onsuccess = function () { res(q.result || null); };
        q.onerror = function () { res(null); };
      });
    }).catch(function () {
      DB = null;
      try { return JSON.parse(localStorage.getItem('basil-state') || 'null'); } catch (e) { return null; }
    });
  }
  function saveNow() {
    saveTimer = null;
    var copy = JSON.parse(JSON.stringify(state));
    if (DB) {
      try { DB.transaction('kv', 'readwrite').objectStore('kv').put(copy, 'state'); return; } catch (e) { /* fall back */ }
    }
    try { localStorage.setItem('basil-state', JSON.stringify(copy)); } catch (e) { toast(t('Couldn\'t save')); }
  }
  function save() { if (!saveTimer) saveTimer = setTimeout(saveNow, 250); }
  window.addEventListener('pagehide', function () { if (saveTimer) { clearTimeout(saveTimer); saveNow(); } });
  document.addEventListener('visibilitychange', function () {
    if (document.hidden && saveTimer) { clearTimeout(saveTimer); saveNow(); }
    if (document.hidden && state.prefs && state.prefs.autoSync && state.prefs.autoSync.v && S && meta('syncHash') !== dataHash()) syncNow(true);
  });

  function T(name) { if (!state.tables[name]) state.tables[name] = []; return state.tables[name]; }
  function meta(k) { var r = T('meta').filter(function (x) { return x.key === k; })[0]; return r ? r.value : null; }
  function setMeta(k, v) { var a = T('meta'), r = a.filter(function (x) { return x.key === k; })[0]; if (r) r.value = String(v); else a.push({ key: k, value: String(v) }); save(); }

  /* ======================= derived app state ======================= */
  var S, plan, tab = 'plan', detail = null, page = null;
  function loadSettings() { S = B.settings(meta('settings')); refreshDerived(); }
  function saveSettings() { setMeta('settings', B.settingsJson(S)); state.prefs.lang = { t: 'str', v: S.lang }; refreshDerived(); }
  function loadPlan() { var r = T('plan').filter(function (x) { return x.slot === 'current'; })[0]; plan = r ? B.plan(r.json) : null; }
  function savePlan() {
    var a = T('plan'), r = a.filter(function (x) { return x.slot === 'current'; })[0], j = plan ? B.planJson(plan) : null;
    if (!j) { state.tables.plan = a.filter(function (x) { return x.slot !== 'current'; }); }
    else if (r) r.json = j; else a.push({ slot: 'current', json: j });
    save();
    setTimeout(scheduleNative, 0);
  }
  function applyIngredients() {
    Object.keys(B.ING).forEach(function (id) { if (id.indexOf('c_') === 0) delete B.ING[id]; });
    B.ING_ORDER = B.ING_ORDER.filter(function (id) { return id.indexOf('c_') !== 0; });
    T('custom_ingredients').forEach(function (row) {
      try { var g = JSON.parse(row.json); if (g.id && g.id.indexOf('c_') === 0 && !B.ING[g.id]) { fillIng(g); B.ING[g.id] = g; B.ING_ORDER.push(g.id); } } catch (e) { /* skip */ }
    });
    B.USER_ALIASES = {};
    T('ingredient_aliases').forEach(function (a) { B.USER_ALIASES[a.alias] = [a.ing, +a.grams || 0]; });
  }
  function fillIng(g) {
    g.nameIt = g.nameIt || g.name; g.cat = g.cat || 'Other'; g.unit = g.unit || 'g'; g.flags = g.flags || '';
    ['pack', 'price', 'kcal', 'prot', 'carb', 'fat', 'fibre', 'sugar', 'salt', 'fv'].forEach(function (k) { g[k] = +g[k] || 0; });
    if (!g.pack) g.pack = g.unit === 'pc' ? 1 : 500;
  }
  function loadCustom() {
    var rows = T('custom_recipes').slice().sort(function (a, b) { return a.pos - b.pos; });
    B.setCustom(rows.map(function (r) { try { return B.recipeFromJson(JSON.parse(r.json)); } catch (e) { return null; } }).filter(Boolean));
  }
  function fridge() { var m = {}; T('fridge').forEach(function (r) { m[r.id] = r; }); return m; }
  function refreshDerived() {
    if (!S) return;
    var now = Date.now();
    S._fridge = {}; S._urgent = {};
    T('fridge').forEach(function (r) { S._fridge[r.id] = r.qty; if (B.daysLeft(r, now) <= 2) S._urgent[r.id] = 1; });
    S._ratings = {}; S._recent = {};
    var sum = {}, cnt = {};
    T('history').forEach(function (h) {
      if (h.stars > 0) { sum[h.rid] = (sum[h.rid] || 0) + h.stars; cnt[h.rid] = (cnt[h.rid] || 0) + 1; }
      if (now - h.time < 14 * B.DAY) S._recent[h.rid] = 1;
    });
    Object.keys(sum).forEach(function (k) { S._ratings[k] = sum[k] / cnt[k]; });
    S._own = {}; T('own_prices').forEach(function (r) { S._own[r.store + ':' + r.ing] = r.price; });
    S._aisles = T('aisle_order').filter(function (r) { return !r.store; }).sort(function (a, b) { return a.pos - b.pos; }).map(function (r) { return r.cat; });
  }
  function checked() { return T('checked').map(function (r) { return r.key; }); }
  function setChecked(key, on) {
    var a = T('checked'), i = a.findIndex(function (r) { return r.key === key; });
    if (on && i < 0) a.push({ key: key }); else if (!on && i >= 0) a.splice(i, 1);
    save();
  }
  function foodLog() { return T('food_log'); }
  function addLog(e) {
    var log = foodLog(), last = log.reduce(function (m, x) { return Math.max(m, x.time); }, 0);
    if (e.time <= last) e.time = last + 1;
    log.push(e); save();
  }
  function logEntry(day, meal, name, ref, n) {
    var e = { day: day, meal: meal, name: name, ref: ref || '', time: Date.now() };
    B.NUT_KEYS.forEach(function (k) { e[k] = Math.round((n[k] || 0) * 10) / 10; });
    return e;
  }
  function water(day) { var r = T('water').filter(function (x) { return x.day === day; })[0]; return r ? r.glasses : 0; }
  function setWater(day, g) { var a = T('water'), r = a.filter(function (x) { return x.day === day; })[0]; if (r) r.glasses = g; else a.push({ day: day, glasses: g }); save(); }

  /* ======================= tiny DOM toolkit ======================= */
  function h(tag, props) {
    var e = document.createElement(tag);
    if (props) Object.keys(props).forEach(function (k) {
      var v = props[k];
      if (v == null || v === false) return;
      if (k === 'text') e.textContent = v;
      else if (k === 'html') e.innerHTML = v;
      else if (k === 'class') e.className = v;
      else if (k === 'style') e.setAttribute('style', v);
      else if (k.indexOf('on') === 0) e.addEventListener(k.slice(2), v);
      else if (v === true) e.setAttribute(k, '');
      else e.setAttribute(k, v);
    });
    for (var i = 2; i < arguments.length; i++) add(e, arguments[i]);
    return e;
  }
  function add(e, c) {
    if (arguments.length > 2) { for (var i = 1; i < arguments.length; i++) add(e, arguments[i]); return e; }
    if (c == null || c === false) return e;
    if (Array.isArray(c)) { c.forEach(function (x) { add(e, x); }); return e; }
    e.appendChild(typeof c === 'string' || typeof c === 'number' ? document.createTextNode(String(c)) : c);
    return e;
  }
  function btn(label, onclick, cls) { return h('button', { class: 'btn ' + (cls || ''), onclick: onclick }, label); }
  function chip(label, on, onclick) { return h('button', { class: 'chip' + (on ? ' on' : ''), 'aria-pressed': String(!!on), onclick: onclick }, label); }
  function card() { var c = h('div', { class: 'card' }); for (var i = 0; i < arguments.length; i++) add(c, arguments[i]); return c; }
  function sec(title) { return h('h3', null, title); }
  function sub(text) { return h('div', { class: 'sub' }, text); }
  function numIn(v, step, onch) {
    var i = h('input', { type: 'number', class: 'num', inputmode: 'decimal', step: step || 'any', value: v == null ? '' : v });
    if (onch) i.addEventListener('change', function () { onch(parseFloat(i.value)); });
    return i;
  }
  function esc(s) { return String(s).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; }); }
  var toastTimer = null;
  function toast(msg, undo, actionLabel) {
    var el = document.getElementById('toast');
    el.innerHTML = '';
    add(el, h('span', null, msg));
    if (undo) add(el, h('button', { onclick: function () { undo(); el.classList.remove('on'); } }, actionLabel || t('Undo')));
    el.classList.add('on');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.classList.remove('on'); }, undo ? 5000 : 2600);
  }
  /** News from the background (saved offline, new version) must not push away an Undo that is still on offer. */
  function toastLater(msg, act, label) {
    var el = document.getElementById('toast');
    if (el.classList.contains('on') && el.querySelector('button')) { setTimeout(function () { toastLater(msg, act, label); }, 1000); return; }
    toast(msg, act, label);
  }
  /** An Undo belongs to what is on screen: once you move on, a late tap must not overwrite newer changes. */
  function dropToast() { document.getElementById('toast').classList.remove('on'); }
  /* bottom sheet: returns close() */
  var sheets = [];
  function sheet(title, body, okLabel, onOk, opts) {
    opts = opts || {};
    dropToast();
    var host = document.getElementById('sheetHost'), ov = document.getElementById('overlay');
    var el = h('div', { class: 'sheet', role: 'dialog', 'aria-label': title });
    function close() {
      el.classList.remove('on');
      sheets.splice(sheets.indexOf(close), 1);
      if (!sheets.length) ov.classList.remove('on');
      setTimeout(function () { el.remove(); }, 260);
      if (opts.onClose) opts.onClose();
    }
    add(el, h('div', { class: 'sh-head' }, h('b', null, title), iconBtn('close', t('Close'), close)));
    add(el, h('div', { class: 'sh-body' }, body));
    if (okLabel) add(el, h('div', { class: 'sh-foot' }, btn(t('Cancel'), close), btn(okLabel, function () { if (onOk && onOk() === false) return; close(); }, 'primary')));
    host.appendChild(el);
    ov.classList.add('on');
    ov.onclick = function () { if (sheets.length) sheets[sheets.length - 1](); };
    sheets.push(close);
    requestAnimationFrame(function () { requestAnimationFrame(function () { el.classList.add('on'); }); });
    return close;
  }
  function confirmSheet(title, msg, okLabel, onOk) { sheet(title, h('p', null, msg), okLabel, onOk); }
  function choose(title, options, onPick, intro) {
    var close, list = h('div', null, intro || null);
    options.forEach(function (o, i) {
      var obj = typeof o === 'object'; // (strings have a .sub() method of their own)
      add(list, h('div', { class: 'list-item row tap' + (obj && o.danger ? ' danger' : ''), role: 'button', tabindex: 0, onclick: function () { close(); onPick(i); }, onkeydown: function (e) { if (e.key === 'Enter') { close(); onPick(i); } } },
        obj && o.icon ? ic(o.icon, 20) : null, h('div', { class: 'grow' }, h('div', null, obj ? o.label : o), obj && o.sub ? sub(o.sub) : null), obj && o.on ? ic('check', 18) : null));
    });
    close = sheet(title, list);
  }

  /* ======================= look ======================= */
  var ACCENTS = ['#2F6B3A', '#B3402F', '#1F5F8B', '#6A3E7C', '#9A6410'], ACCENT_NAMES = ['Basil', 'Tomato', 'Ocean', 'Aubergine', 'Saffron'];
  var TINTS = ['#FFE3D3', '#FFF1C9', '#DDF2D8', '#D6ECF7', '#EEDDF6', '#FBD9E2'];
  function blend(a, b, k) {
    var pa = parseInt(a.slice(1), 16), pb = parseInt(b.slice(1), 16), o = 0;
    for (var s = 16; s >= 0; s -= 8) { var x = (pa >> s) & 255, y = (pb >> s) & 255; o |= Math.round(x + (y - x) * k) << s; }
    return '#' + ('000000' + o.toString(16)).slice(-6);
  }
  function applyLook() {
    var dark = S.theme === 'dark' || (S.theme === 'system' && window.matchMedia && matchMedia('(prefers-color-scheme: dark)').matches);
    document.documentElement.classList.toggle('dark', dark);
    document.body.classList.toggle('dark', dark);
    var base = ACCENTS[Math.max(0, Math.min(4, S.accent || 0))], st = document.documentElement.style;
    st.setProperty('--accent', dark ? blend(base, '#ffffff', 0.45) : base);
    st.setProperty('--accent-dark', dark ? blend(base, '#ffffff', 0.6) : blend(base, '#000000', 0.25));
    st.setProperty('--tint', dark ? blend(base, '#1C1F1C', 0.62) : blend(base, '#ffffff', 0.86));
    var meta = document.querySelector('meta[name=theme-color]'); if (meta) meta.setAttribute('content', dark ? '#121412' : '#F5F6F0');
    var lang = S.lang === 'auto' ? ((navigator.language || 'en').toLowerCase().indexOf('it') === 0 ? 'it' : 'en') : S.lang;
    B.it = lang === 'it';
    document.documentElement.lang = lang;
  }
  function emoji(r) {
    var n = (r.name + ' ' + (r.nameIt || '')).toLowerCase();
    function nm() { for (var i = 0; i < arguments.length; i++) if (n.indexOf(arguments[i]) >= 0) return true; return false; }
    function hs() { for (var i = 0; i < arguments.length; i++) for (var j = 0; j < r.items.length; j++) if (r.items[j].id === arguments[i]) return true; return false; }
    if (nm('pizza', 'focaccia')) return '🍕'; if (nm('sushi', 'poke', 'onigiri')) return '🍣'; if (nm('burger')) return '🍔';
    if (nm('taco', 'wrap', 'burrito', 'quesadilla', 'piadina')) return '🌯'; if (nm('pancake', 'crêpe', 'crepe')) return '🥞';
    if (nm('toast', 'bruschett', 'sandwich', 'panino', 'tramezzin')) return '🥪';
    if (nm('soup', 'zuppa', 'minestr', 'brodo', 'ribollita', 'vellutata', 'pasta e fagioli', 'broth')) return '🍲';
    if (nm('curry', 'dal', 'dhal', 'masala', 'korma', 'aloo')) return '🍛'; if (nm('salad', 'insalat', 'panzanella', 'caprese', 'slaw')) return '🥗';
    if (nm('risotto', 'fried rice', 'pilaf', 'paella', 'bibimbap')) return '🍚'; if (nm('noodle', 'ramen', 'udon', 'soba', 'pad thai')) return '🍜';
    if (nm('shakshuka', 'frittata', 'omelette', 'eggs', 'uova')) return '🍳'; if (nm('porridge', 'oats', 'overnight', 'granola', 'muesli', 'chia')) return '🥣';
    var light = r.meals.indexOf('L') < 0 && r.meals.indexOf('D') < 0;
    if (light && nm('yogurt', 'yoghurt', 'smoothie', 'parfait')) return '🥛';
    if (nm('cake', 'torta', 'muffin', 'biscott', 'cookie', 'brownie', 'ciambell')) return '🍰'; if (nm('chocolate', 'cioccolat', 'cocoa')) return '🍫';
    if (hs('spaghetti', 'penne', 'tagliatelle', 'orecchiette', 'lasagne_sheets', 'gnocchi', 'orzo') || nm('pasta', 'lasagn', 'gnocchi', 'tortellini', 'carbonara')) return '🍝';
    if (hs('prawns', 'mussels')) return '🦐'; if (hs('salmon', 'cod', 'sea_bream', 'tuna_tin', 'anchovies')) return '🐟';
    if (hs('chicken_breast', 'chicken_thigh', 'drumsticks', 'turkey')) return '🍗'; if (hs('beef_mince', 'beef_stew', 'beef_steak', 'pork_loin', 'sausage')) return '🥩';
    if (hs('egg') && r.meals.indexOf('B') >= 0) return '🍳'; if (hs('chickpeas', 'cannellini', 'black_beans', 'lentils_tin', 'red_lentils', 'borlotti')) return '🫘';
    if (hs('tofu')) return '🥢'; if (hs('couscous', 'farro', 'quinoa', 'polenta')) return '🥙';
    if (light) { if (hs('apple', 'pear', 'banana', 'orange', 'berries')) return '🍎'; if (hs('almonds', 'walnuts', 'peanut_butter')) return '🥜'; return '🥨'; }
    if (hs('bread', 'fette', 'wraps')) return '🥪';
    return '🥦';
  }
  function thumb(r) {
    var hsh = 0; for (var i = 0; i < r.id.length; i++) hsh = (hsh * 31 + r.id.charCodeAt(i)) | 0;
    var bg = TINTS[Math.abs(hsh) % TINTS.length];
    if (document.documentElement.classList.contains('dark')) bg = blend(bg, '#1C1F1C', 0.7);
    return h('div', { class: 'emoji', style: 'background:' + bg, 'aria-hidden': 'true' }, emoji(r));
  }
  function ring(frac, label, sublabel, onCard) {
    var r = 34, c = 2 * Math.PI * r, p = Math.max(0, Math.min(1, frac));
    return h('div', { class: 'ring' + (onCard ? ' oncard' : ''), html:
      '<svg width="92" height="92" viewBox="0 0 92 92"><circle cx="46" cy="46" r="' + r + '" class="track" stroke-width="9" fill="none"/>' +
      '<circle cx="46" cy="46" r="' + r + '" class="fill" stroke-width="9" fill="none" stroke-linecap="round" stroke-dasharray="' + (c * p) + ' ' + c + '" transform="rotate(-90 46 46)"/>' +
      '<text x="46" y="46" text-anchor="middle" font-size="17" font-weight="700" class="big">' + esc(label) + '</text>' +
      '<text x="46" y="62" text-anchor="middle" font-size="10" class="small">' + esc(sublabel) + '</text></svg>' });
  }
  function fmtDate(ms, opts) { return new Date(ms).toLocaleDateString(B.it ? 'it-IT' : 'en-GB', opts || { weekday: 'short', day: 'numeric', month: 'short' }); }

  /* ======================= icons (24×24 line icons; the Android app draws the same paths) ======================= */
  var ICONS = {
    plan: 'M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM3 10h18M8 3v4M16 3v4M8 14.5l2.5 2.5 5-5',
    shop: 'M3 4h2l2.4 11.2a2 2 0 0 0 2 1.6h7.8a2 2 0 0 0 2-1.5L21 8H6M10 21a.6.6 0 1 0 0-1.2.6.6 0 0 0 0 1.2zM17 21a.6.6 0 1 0 0-1.2.6.6 0 0 0 0 1.2z',
    recipes: 'M12 6.5C10 5 7 4.5 3 4.5v14c4 0 7 .5 9 2 2-1.5 5-2 9-2v-14c-4 0-7 .5-9 2zM12 6.5v14',
    kitchen: 'M7 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM5 10h14M9 6v1.5M9 13v3.5',
    nutrition: 'M4 20V12M10 20V5M16 20v-6M3 20h18M20.5 8.5V20',
    gear: 'M4 7h9M17 7h3M4 17h3M11 17h9M15 9.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5zM9 19.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z',
    more: 'M5 12.6a.6.6 0 1 0 0-1.2.6.6 0 0 0 0 1.2zM12 12.6a.6.6 0 1 0 0-1.2.6.6 0 0 0 0 1.2zM19 12.6a.6.6 0 1 0 0-1.2.6.6 0 0 0 0 1.2z',
    back: 'M15 5l-7 7 7 7', next: 'M9 5l7 7-7 7', down: 'M5 9l7 7 7-7', close: 'M6 6l12 12M18 6L6 18', plus: 'M12 5v14M5 12h14', check: 'M4.5 12.5l5 5 10-11',
    swap: 'M4 8h14M14 4l4 4-4 4M20 16H6M10 12l-4 4 4 4', share: 'M12 15V3M8 7l4-4 4 4M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7',
    pot: 'M4 10h16v6a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4v-6zM2 10h20M9 6V4M12 6.5V3M15 6V4', book: 'M6 3h12a1 1 0 0 1 1 1v17H7a2 2 0 0 1-2-2V4a1 1 0 0 1 1-1zM5 19a2 2 0 0 1 2-2h12M9 7h6',
    lock: 'M6 11h12a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1zM8 11V8a4 4 0 0 1 8 0v3', skip: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM5.8 5.8l12.4 12.4',
    people: 'M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6M16 4.5a3.5 3.5 0 0 1 0 6M18 14.5c2.200.9 3.500 2.900 3.500 5.500',
    box: 'M4 8h16l-1.200 11a2 2 0 0 1-2 1.800H7.200a2 2 0 0 1-2-1.800L4 8zM3 5h18v3H3zM10 12h4', snow: 'M12 3v18M4.200 7.500l15.600 9M19.800 7.500l-15.600 9M9.500 4.500L12 7l2.500-2.500M9.500 19.500L12 17l2.500 2.500',
    trash: 'M4 7h16M9 7V4h6v3M6.500 7l1 13h9l1-13M10 11v5.500M14 11v5.500', scan: 'M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3M8 8.500v7M11 8.500v7M13.500 8.500v7M16 8.500v7',
    drop: 'M12 3.500c3.500 4 6 7 6 10.300a6 6 0 0 1-12 0c0-3.300 2.500-6.300 6-10.300z', clock: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 7v5.500l3.500 2',
    edit: 'M4 20h4L19.500 8.500l-4-4L4 16v4zM13 7l4 4', pin: 'M12 21c4-4.500 7-7.800 7-11.200a7 7 0 0 0-14 0C5 13.200 8 16.500 12 21zM12 12.300a2.500 2.500 0 1 0 0-5 2.500 2.500 0 0 0 0 5z',
    receipt: 'M6 3h12v18l-2-1.500-2 1.500-2-1.500-2 1.500-2-1.500L6 21V3zM9 8h6M9 12h6', star: 'M12 3.500l2.600 5.400 5.900.8-4.300 4.100 1 5.900-5.200-2.800-5.200 2.800 1-5.900L3.500 9.700l5.900-.8L12 3.500z',
    dice: 'M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM8.500 8.500h.01M15.500 8.500h.01M12 12h.01M8.500 15.500h.01M15.500 15.500h.01', sort: 'M7 4v16M4 17l3 3 3-3M17 20V4M14 7l3-3 3 3',
    heart: 'M12 20C6 15.500 3 12.500 3 8.800A4.600 4.600 0 0 1 12 7a4.600 4.600 0 0 1 9 1.800C21 12.500 18 15.500 12 20z', cal: 'M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM3 10h18M8 3v4M16 3v4',
    goal: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 16.500a4.500 4.500 0 1 0 0-9 4.500 4.500 0 0 0 0 9zM12 12h.01', bell: 'M6 16V11a6 6 0 0 1 12 0v5l1.500 2h-15L6 16zM10 21h4',
    sync: 'M20 11a8 8 0 0 0-14.500-4L4 9M4 4v5h5M4 13a8 8 0 0 0 14.500 4L20 15M20 20v-5h-5', palette: 'M12 3a9 9 0 0 0 0 18c1.500 0 2-1 2-2 0-1.500-1-1.500-1-2.500s.8-1.500 2-1.500h2a4 4 0 0 0 4-4c0-4.500-4-8-9-8zM7.500 12h.01M9.500 8h.01M14.500 8h.01',
    home: 'M4 11l8-7 8 7v9h-5.5v-6h-5v6H4z',
    info: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 11v5.500M12 7.800h.01', leaf: 'M5 19C4 11 9 5 20 4c0 11-5 16-13 15M5 20c2-5 5-8 10-10', plate: 'M12 20a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM12 15.500a3.500 3.500 0 1 0 0-7 3.500 3.500 0 0 0 0 7z'
  };
  function ic(name, size) {
    var s = document.createElement('span');
    s.className = 'svg';
    s.innerHTML = '<svg viewBox="0 0 24 24" width="' + (size || 20) + '" height="' + (size || 20) + '" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="' + ICONS[name] + '"/></svg>';
    return s;
  }
  function ibtn(icon, label, onclick, cls) { return h('button', { class: 'btn ' + (cls || ''), onclick: onclick }, ic(icon, 18), h('span', null, label)); }
  function iconBtn(icon, label, onclick) { return h('button', { class: 'icon-btn', 'aria-label': label, title: label, onclick: onclick }, ic(icon, 22)); }
  /** A section that opens and closes; it stays the way it was left until Basil is closed. */
  var opened = {};
  function fold(key, title, summary, build, startOpen) {
    if (opened[key] == null) opened[key] = !!startOpen;
    var box = h('div', { class: 'fold card' }), body = h('div', { class: 'fold-body' });
    var head = h('button', { class: 'fold-head', 'aria-expanded': String(opened[key]), onclick: function () { opened[key] = !opened[key]; draw(); } }, h('span', { class: 'grow' }, h('b', null, title), summary ? sub(summary) : null), ic('down', 20));
    function draw() { box.classList.toggle('open', opened[key]); head.setAttribute('aria-expanded', String(opened[key])); body.innerHTML = ''; if (opened[key]) build(body); }
    add(box, head, body); draw();
    return box;
  }

  /* ======================= shell ======================= */
  var TABS = [['plan', 'Plan'], ['shop', 'Shop'], ['recipes', 'Recipes'], ['kitchen', 'Kitchen'], ['nutrition', 'Nutrition']];
  var scrollPos = {}, prevTab = 'plan', setPage = null;
  /** Two panes from here up: the unfolded Fold, tablets, landscape. Same limit as on Android. */
  function wide() { return window.innerWidth >= 600; }
  function renderTabs() {
    var nav = document.getElementById('tabs');
    nav.innerHTML = '';
    TABS.forEach(function (tb) {
      add(nav, h('button', { class: tab === tb[0] ? 'on' : '', 'aria-current': tab === tb[0] ? 'page' : null, onclick: function () { go(tb[0]); } }, h('span', { class: 'ic' }, ic(tb[0], 24)), h('span', null, t(tb[1]))));
    });
  }
  function go(name, sp) {
    dropToast();
    if (page) closePage(false, false, true);
    var main = document.getElementById('main');
    scrollPos[tab] = main.scrollTop;
    if (name === tab && name !== 'settings') scrollPos[tab] = 0; // tapping the open tab goes back to its top
    if (name === 'settings' && tab !== 'settings') prevTab = tab;
    if (name === 'plan') pday = null;
    if (name === 'settings') { setPage = sp || null; scrollPos.settings = 0; }
    tab = name;
    render(true);
  }
  function render(restore) {
    applyLook();
    renderTabs();
    var main = document.getElementById('main'), y = main.scrollTop;
    main.innerHTML = '';
    var w = h('div', { class: 'wrap t-' + tab });
    main.appendChild(w);
    document.getElementById('topAction').innerHTML = '';
    document.getElementById('topBack').innerHTML = '';
    document.body.classList.toggle('setup', !S.onboarded);
    if (!S.onboarded) { onboarding(w); return; }
    ({ plan: renderPlan, shop: renderShop, recipes: renderRecipes, nutrition: renderNutrition, kitchen: renderKitchen, settings: renderSettings })[tab](w);
    main.scrollTop = restore ? (scrollPos[tab] || 0) : y;
  }
  function setTitle(s, actions, onBack) {
    document.getElementById('title').textContent = s;
    var a = document.getElementById('topAction'), b = document.getElementById('topBack');
    a.innerHTML = ''; b.innerHTML = '';
    if (onBack) add(b, iconBtn('back', t('Back'), onBack));
    if (actions) add(a, actions);
    if (S.onboarded && tab !== 'settings') add(a, iconBtn('gear', t('Settings'), function () { go('settings'); }));
  }
  function rerender() { if (page && page.refresh) page.refresh(); render(false); }
  var wasWide = wide(), wasW = window.innerWidth;
  window.addEventListener('resize', function () { // fold, unfold, rotate; the keyboard only changes the height
    if (!S || window.innerWidth === wasW) return;
    wasW = window.innerWidth;
    if (wasWide !== wide()) { wasWide = wide(); render(false); }
    dockPage();
  });

  /* ======================= setup, one question at a time ======================= */
  var ob = 0;
  function onboarding(w) {
    var steps = [
      ['Welcome to Basil', function () {
        add(w, h('p', { class: 'lead' }, t('Weekly meal plans, a shopping list priced for your shops, your kitchen and nutrition. Everything stays on this iPhone.')));
        add(w, sec(t('Language')), languageChips());
        add(w, sec(t('Already use Basil?')), ibtn('share', t('Import a backup from Android'), importBackup, 'wide'));
      }],
      ['What do you eat?', function () { dietSection(w); }],
      ['Your week', function () { householdSection(w); workSection(w); }],
      ['Where do you shop?', function () { shopsSection(w); }]
    ];
    ob = Math.min(ob, steps.length - 1);
    setTitle('Basil', null, ob > 0 ? function () { step(-1); } : null);
    function step(k) { ob += k; render(); document.getElementById('main').scrollTop = 0; }
    add(w, h('div', { class: 'prog', role: 'img', 'aria-label': f('Step %d of %d', ob + 1, steps.length) }, steps.map(function (_, k) { return h('i', { class: k <= ob ? 'on' : '' }); })));
    add(w, h('h2', null, t(steps[ob][0])));
    steps[ob][1]();
    var last = ob === steps.length - 1;
    add(w, h('div', { class: 'setup-nav' }, ob > 0 ? btn(t('Back'), function () { step(-1); }) : null,
      btn(ob === 0 ? t('Set up my plan') : last ? t('Plan my week') : t('Next'), function () {
        if (!last) { step(1); return; }
        S.onboarded = true; saveSettings(); newWeek(true); tab = 'plan'; render(true);
      }, 'primary grow')));
  }
  function languageChips() {
    return h('div', { class: 'wrapflex' }, [['auto', 'Automatic'], ['en', 'English'], ['it', 'Italiano']].map(function (l) {
      return chip(t(l[1]), S.lang === l[0], function () { S.lang = l[0]; saveSettings(); render(); });
    }));
  }

  /* ======================= PLAN ======================= */
  var pday = null; // the day being looked at; null = today
  function todayIndex() { if (!plan) return -1; var d = Math.floor((B.mondayOf(Date.now()) - B.mondayOf(plan.start)) / B.DAY); return d === 0 ? (new Date().getDay() + 6) % 7 : -1; }
  function dayMs(d) { return plan.start + d * B.DAY; }
  function renderPlan(w) {
    setTitle(t('This week'), plan ? iconBtn('more', t('Week'), weekMenu) : null);
    if (!plan) {
      add(w, h('div', { class: 'card empty' }, h('h2', null, t('No plan yet')), sub(t('Basil picks meals that match your diet and builds the shopping list.')), btn(t('Plan my week'), function () { newWeek(); }, 'primary wide')));
      return;
    }
    var ti = todayIndex(), d = pday == null ? (ti >= 0 ? ti : 0) : pday;
    if (Date.now() > plan.start + 7 * B.DAY) add(w, h('div', { class: 'card note' }, h('b', null, t('This plan is for a past week.')), btn(t('Plan this week'), function () { newWeek(); }, 'primary wide')));
    backupNudge(w);
    var logged = loggedRefs();
    // the week in one row: tap a day
    add(w, h('div', { class: 'days', role: 'tablist' }, plan.days.map(function (day, k) {
      var act = day.filter(function (s) { return s.rid && !s.skip; }), all = act.length && act.every(function (s) { return logged[slotRef(k, s)]; });
      return h('button', { class: (k === d ? 'on' : '') + (k === ti ? ' today' : ''), role: 'tab', 'aria-selected': String(k === d), 'aria-label': B.day(k) + (k === ti ? ', ' + t('Today') : ''), onclick: function () { pday = k; render(); } },
        h('span', null, B.day(k).slice(0, 3)), h('b', null, String(new Date(dayMs(k)).getDate())), h('i', { class: all ? 'full' : k === ti ? 'dot' : '' }));
    })));
    var two = h('div', { class: 'two' }), left = h('div'), right = h('div');
    add(w, two); add(two, left, right);
    dayHead(left, d, ti, logged);
    plan.days[d].forEach(function (s) { add(left, mealCard(d, s, ti, logged)); });
    if (!plan.days[d].length) add(left, card(sub(t('Nothing planned'))));
    // the whole week, two lines a day
    add(right, sec(t('The whole week')));
    var wk = card();
    plan.days.forEach(function (day, k) {
      var mains = day.filter(function (s) { return B.isMain(s.meal); }); if (!mains.length) mains = day;
      add(wk, h('div', { class: 'list-item row tap wk' + (k === d ? ' sel' : ''), role: 'button', onclick: function () { pday = k; render(); document.getElementById('main').scrollTop = 0; } },
        h('div', { class: 'wk-day' + (k === ti ? ' today' : '') }, h('b', null, B.day(k).slice(0, 3)), sub(fmtDate(dayMs(k), { day: 'numeric', month: 'short' }))),
        h('div', { class: 'grow' }, mains.map(function (s) { var r = B.BY_ID[s.rid]; return h('div', { class: 'one' + (s.skip ? ' skipped' : '') }, r ? emoji(r) + '  ' + B.name(r) : t('Nothing planned')); })),
        mains.every(function (s) { return s.skip || logged[slotRef(k, s)]; }) ? h('span', { class: 'okc' }, ic('check', 18)) : null));
    });
    add(right, wk, sub(weekStats()));
    add(right, ibtn('sync', t('Plan a new week'), function () { newWeek(); }, 'wide'));
  }
  function weekStats() {
    var kcal = 0, cost = 0, meals = 0, days = 0, st = activeStore(), sum = 0, nd = 0;
    plan.days.forEach(function (day, d) {
      var any = false;
      day.forEach(function (s) { var r = s.skip ? null : B.BY_ID[s.rid]; if (!r) return; kcal += r.kcal; cost += r.cost; meals++; any = true; });
      if (any) days++;
      var dn = B.dayNut(plan, d); if (dn.share > 0) { sum += B.score(B.penalty(dn.n, B.targets(S), dn.share)); nd++; }
    });
    return f('%d meals · ≈%d kcal per person per day · ≈%s per serving', meals, Math.round(days ? kcal / days : 0), B.eur(meals ? cost / meals * (st ? st.index || 1 : 1) : 0)) + (nd ? ' · ' + f('Balance %d/100', Math.round(sum / nd)) : '');
  }
  /** Today: what was eaten so far. Other days: what the plan adds up to. */
  function dayHead(w, d, ti, logged) {
    var dn = B.dayNut(plan, d), score = dn.share > 0 ? B.score(B.penalty(dn.n, B.targets(S), dn.share)) : null;
    var title = (d === ti ? t('Today') + ' · ' : '') + fmtDate(dayMs(d), { weekday: 'long', day: 'numeric', month: 'short' });
    add(w, h('div', { class: 'row dayhead' }, h('h2', { class: 'grow' }, title), score != null && S.balanced ? h('span', { class: 'tag' + (score < 55 ? ' warn' : ''), title: t('Balance') }, f('Balance %d/100', score)) : null));
    if (d !== ti) { add(w, sub(f('%d kcal planned', Math.round(dn.n.kcal)) + ' · ' + f('%d g protein', Math.round(dn.n.prot)))); return; }
    var tg = B.targets(S), key = B.dayKey(Date.now()), eaten = B.nut();
    foodLog().forEach(function (e) { if (e.day === key) B.nadd(eaten, e, 1); });
    var todo = plan.days[d].filter(function (s) { return s.rid && !s.skip && !logged[slotRef(d, s)]; });
    add(w, h('div', { class: 'hero row' }, ring(eaten.kcal / tg.kcal, String(Math.round(eaten.kcal)), f('of %d', tg.kcal)),
      h('div', { class: 'grow' }, h('b', null, eaten.kcal ? f('%d kcal left today', Math.max(0, Math.round(tg.kcal - eaten.kcal))) : f('%d kcal planned', Math.round(dn.n.kcal))),
        h('div', { class: 'sub' }, f('%d of %d g protein', Math.round(eaten.prot), Math.round(tg.protMin))),
        h('div', { class: 'wrapflex' }, h('button', { class: 'pill', 'aria-label': t('Water') + ' +1', onclick: function () { setWater(key, water(key) + 1); render(); } }, ic('drop', 16), water(key) + ' / ' + tg.water, ic('plus', 14)),
          todo.length > 1 ? h('button', { class: 'pill', onclick: function () { snapshot(); todo.forEach(function (s) { logSlot(d, s, 1); }); rerender(); toast(t('Logged'), undo); } }, ic('check', 16), t('Log all as eaten')) : null))));
  }
  /** Once a fortnight: iOS can still clear web-app data in rare cases, so suggest a copy in iCloud Drive or Files. */
  function backupNudge(w) {
    var now = Date.now(), first = +meta('firstUse') || 0;
    if (!first) { setMeta('firstUse', now); return; }
    var last = Math.max(+meta('backupAt') || 0, +meta('syncAt') || 0, +meta('nudgeAt') || 0);
    if (now - first < 7 * B.DAY || now - last < 14 * B.DAY || foodLog().length + T('custom_recipes').length < 3) return;
    add(w, h('div', { class: 'ok-banner row' }, h('span', { class: 'grow' }, t('Keep a copy of your Basil data in iCloud Drive or Files.')),
      btn(t('Back up'), exportBackup, 'small'), iconBtn('close', t('Close'), function () { setMeta('nudgeAt', Date.now()); render(false); })));
  }
  function slotRef(d, s) { return 'plan:' + plan.start + ':' + d + ':' + s.meal; }
  function loggedRefs() { var m = {}; foodLog().forEach(function (e) { if (e.ref) m[e.ref] = 1; }); return m; }
  function logSlot(d, s, servings) {
    var r = B.BY_ID[s.rid]; if (!r) return;
    var n = B.nadd(B.nut(), B.ofRecipe(r), servings);
    addLog(logEntry(B.dayKey(dayMs(d)), s.meal, B.name(r) + (servings !== 1 ? ' ×' + servings : ''), slotRef(d, s), n));
  }
  /** One line that says where the food comes from, when it isn't simply "cook it". */
  function mealNote(d, s) {
    if (s.freezer) return t('From your freezer — thaw in the fridge the night before. Not on the shopping list.');
    var bi = B.batchInfo(plan, d, s);
    if (bi) {
      var span = bi[0] === bi[1] ? B.day(bi[0]) : B.day(bi[0]).slice(0, 3) + '–' + B.day(bi[1]).slice(0, 3);
      return bi[0] === d ? f('Batch: cook %d portions the evening before, for %s. Keeps in the fridge in sealed boxes.', B.cookPortions(S, plan, d, s), span) : f('From your batch cooked for %s — just reheat', span);
    }
    if (s.srcDay >= 0) return f('Extra portion cooked on %s — just reheat', B.day(s.srcDay));
    if (s.leftover) return t('Leftovers from yesterday\'s dinner — nothing extra to cook');
    var n = B.cookPortions(S, plan, d, s), own = B.servings(S, d, s);
    if (!s.cooked && n > own) return f('Cook %d portions: %d are for later', n, n - own);
    return '';
  }
  function mealCard(d, s, ti, logged) {
    var r = s.rid ? B.BY_ID[s.rid] : null, eaten = r && logged[slotRef(d, s)], earlier = B.fromEarlier(plan, d, s), now = d <= ti || ti < 0;
    var c = h('div', { class: 'card meal' + (s.skip ? ' skipped' : '') + (eaten ? ' eaten' : '') });
    var label = B.mealName(s.meal) + (B.workLunch(S, d, s.meal) ? ' · ' + t('packed') : '') + (s.serv > 0 ? ' · ' + s.serv + ' ' + (s.serv === 1 ? t('person') : t('people')) : '');
    function open() { if (r) openRecipe(r.id, { day: d, slot: s }); else slotMenu(d, s); }
    add(c, h('div', { class: 'row top' }, h('button', { class: 'plainbtn', 'aria-hidden': 'true', tabindex: '-1', onclick: open }, r ? thumb(r) : h('div', { class: 'emoji none' })),
      h('div', { class: 'grow tap', role: 'button', tabindex: 0, onclick: open }, h('div', { class: 'label' }, label, s.locked ? ic('lock', 13) : null),
        h('div', { class: 'name' }, r ? B.name(r) : t('Nothing planned')), r ? sub(r.time + ' min · ' + Math.round(r.kcal) + ' kcal') : null),
      iconBtn('more', t('More'), function () { slotMenu(d, s); })));
    if (s.skip) { add(c, h('div', { class: 'acts' }, btn(t('Plan it again'), function () { toggleSkip(d, s); }, 'small'))); return c; }
    var note = r ? mealNote(d, s) : '';
    if (note) add(c, h('div', { class: 'hint' }, note));
    var a = h('div', { class: 'acts' }), quick = s.meal === 'B' || B.isSnack(s.meal);
    if (r && eaten) add(a, h('span', { class: 'donemark' }, ic('check', 18), s.cooked ? t('Cooked and eaten') : t('Eaten')));
    else if (r && (s.cooked || earlier || r.ready)) add(a, ibtn('check', t('Eaten'), function () { eatenSheet(r, function (sv) { snapshot(); logSlot(d, s, sv); rerender(); toast(t('Logged'), undo); }); }, 'small ' + (now ? 'primary' : '')));
    else if (r) add(a, ibtn(quick ? 'check' : 'pot', quick ? t('Eaten') : t('Cook'), function () { cookSheet(d, s); }, 'small ' + (now ? 'primary' : '')));
    if (!eaten && !s.cooked) add(a, ibtn('swap', r ? t('Swap') : t('Choose a recipe…'), function () { swapSheet(d, s); }, 'small'));
    add(c, a);
    return c;
  }
  /* Undo puts back everything an action on the plan can touch, not just the plan. */
  var UNDO_TABLES = ['plan', 'past_plans', 'checked', 'fridge', 'freezer', 'food_log', 'history', 'extras'], undoState = null;
  function snapshot() { savePlan(); undoState = JSON.stringify(UNDO_TABLES.map(T)); }
  function undo() {
    if (!undoState) return;
    var old = JSON.parse(undoState); undoState = null;
    UNDO_TABLES.forEach(function (n, i) { state.tables[n] = old[i]; });
    loadPlan(); save(); refreshDerived(); setTimeout(scheduleNative, 0);
    if (page && page.slotPage) closePage(); else rerender();
  }
  function relinkDinner(d, s) { if (s.meal === 'D') B.relink(S, plan, d); }
  function setMeal(d, s, rid, msg) {
    snapshot();
    B.replace(S, plan, d, s, rid); relinkDinner(d, s);
    savePlan(); refreshDerived(); rerender(); toast(msg || t('Swapped'), undo);
  }
  /** Names of what a recipe uses that should be eaten within two days (never food already past its use-by). */
  function usesUp(r) {
    var fr = fridge(), now = Date.now();
    return r.items.filter(function (it) { var x = fr[it.id], n = x ? B.daysLeft(x, now) : 9; return n >= 0 && n <= 2; }).map(function (it) { return B.name(B.ING[it.id]).toLowerCase(); });
  }
  /** Swap: a few good choices, best first, instead of one random meal. */
  function swapSheet(d, s) {
    var box = h('div'), close, cur = s.rid ? B.BY_ID[s.rid] : null;
    if (cur) add(box, sub(f('Now: %s', B.name(cur))));
    var ids = B.options(S, plan, d, s.meal, s.rid, 4);
    ids.forEach(function (id) {
      var r = B.BY_ID[id], uses = usesUp(r);
      add(box, h('div', { class: 'list-item row tap', role: 'button', onclick: function () { close(); setMeal(d, s, id); } }, thumb(r),
        h('div', { class: 'grow' }, h('div', { class: 'name' }, (B.has(S.favs, id) ? '♥ ' : '') + B.name(r)), sub(r.time + ' min · ' + Math.round(r.kcal) + ' kcal · ' + t(r.cuisine)), uses.length ? h('div', { class: 'sub ok' }, f('Uses up: %s', uses.join(', '))) : null)));
    });
    if (!ids.length) add(box, h('p', { class: 'sub' }, t('No other recipe fits your settings for this meal.')));
    add(box, h('div', { class: 'wrapflex', style: 'margin-top:12px' }, ids.length ? ibtn('dice', t('Surprise me'), function () { close(); setMeal(d, s, B.pick(S, plan, d, s.meal, s.rid)); }) : null,
      ibtn('recipes', t('All recipes…'), function () { close(); pickRecipe(B.mealName(s.meal), s.meal, function (r) { setMeal(d, s, r.id); }); })));
    close = sheet(cur ? t('Swap') : t('Choose a recipe…'), box);
  }
  function toggleSkip(d, s) { snapshot(); s.skip = !s.skip; relinkDinner(d, s); savePlan(); rerender(); toast(s.skip ? t('Skipped') : t('Back in the plan'), undo); }
  function slotMenu(d, s) {
    var r = s.rid ? B.BY_ID[s.rid] : null, opts = [], acts = [], earlier = B.fromEarlier(plan, d, s), main = B.isMain(s.meal);
    function o(icon, label, fn, extra) { opts.push({ icon: icon, label: label, sub: extra }); acts.push(fn); }
    if (r) o('book', t('Open recipe'), function () { openRecipe(r.id, { day: d, slot: s }); });
    if (r && !s.cooked && !earlier && !r.ready) o('pot', t('Cook & Log'), function () { cookSheet(d, s); });
    if (r && !loggedRefs()[slotRef(d, s)]) o('check', t('Eaten'), function () { eatenSheet(r, function (sv) { snapshot(); logSlot(d, s, sv); rerender(); toast(t('Logged'), undo); }); }, t('Only logs it: nothing leaves the kitchen.'));
    if (!s.cooked) o('swap', t('Swap'), function () { swapSheet(d, s); });
    if (r) o('lock', s.locked ? t('Unlock') : t('Lock'), function () { s.locked = !s.locked; savePlan(); rerender(); }, t('Locked meals stay when you plan a new week.'));
    o('skip', s.skip ? t('Plan it again') : t('Skip this meal'), function () { toggleSkip(d, s); });
    if (r && !s.cooked && !earlier) o('people', t('Servings') + (s.serv > 0 ? ': ' + s.serv : ''), function () {
      var usual = B.workLunch(S, d, s.meal) ? S.workLunches : S.people, list = [f('As usual (%d)', usual)];
      for (var i = 1; i <= 12; i++) list.push(String(i) + (i === usual ? ' ✓' : ''));
      choose(t('How many people for this meal?'), list, function (w) {
        snapshot(); s.serv = w === 0 || w === usual ? 0 : w; savePlan(); rerender();
        toast(s.serv > 0 ? f('%d people for this meal', s.serv) : t('Back to the usual servings'), undo);
      });
    }, t('Guests, or someone away: only this meal changes.'));
    if (r && main && !s.cooked && !earlier && !r.ready) o('box', t('Extra portions'), function () { extraSheet(d, s); }, t('Cook once, eat again later or freeze some.'));
    var fz = T('freezer').filter(function (x) { return x.portions > 0 && B.BY_ID[x.rid]; });
    if (fz.length && main && !s.freezer && !s.cooked) o('snow', t('Eat from the freezer'), function () {
      choose(t('From the freezer'), fz.map(function (x) { return { label: B.name(B.BY_ID[x.rid]), sub: B.pl('portions', x.portions, '%d portion', '%d portions') }; }), function (i) {
        snapshot(); var x = fz[i], need = B.servings(S, d, s);
        B.replace(S, plan, d, s, x.rid); s.freezer = true; s.locked = true; relinkDinner(d, s);
        x.portions -= Math.min(x.portions, need); state.tables.freezer = T('freezer').filter(function (y) { return y.portions > 0; });
        savePlan(); rerender(); toast(t('Freezer portion planned'), undo);
      });
    });
    choose(B.day(d) + ' · ' + B.mealName(s.meal), opts, function (i) { acts[i](); });
  }
  function weekMenu() {
    var past = T('past_plans').slice().sort(function (a, b) { return b.start - a.start; });
    choose(t('Week'), [{ icon: 'sync', label: t('Plan a new week') }, { icon: 'cal', label: t('Repeat a past week') }, { icon: 'share', label: t('Share the week as text') }], function (i) {
      if (i === 0) newWeek();
      else if (i === 1) {
        if (!past.length) { toast(t('No past weeks yet')); return; }
        choose(t('Repeat a past week'), past.slice(0, 12).map(function (p) { return f('Week of %s', fmtDate(p.start, { day: 'numeric', month: 'long' })); }), function (k) {
          var old = B.plan(past[k].json); if (!old) return;
          snapshot(); moveOn(B.weekStart(Date.now())); old.start = B.weekStart(Date.now()); old.created = Date.now();
          // the food of that week is long gone: nothing is cooked, frozen or left over from it
          old.days.forEach(function (day) { day.forEach(function (sl) { sl.cooked = false; sl.skip = false; if (sl.freezer) sl.freezer = false; }); });
          plan = old; pday = null; savePlan(); clearChecked(); rerender(); toast(t('Week repeated'), undo);
        });
      } else shareText(weekText());
    });
  }
  /** 4 random hex digits for new ids, so two phones never pick the same one offline. */
  function randHex() {
    try { return ('000' + (crypto.getRandomValues(new Uint16Array(1))[0]).toString(16)).slice(-4); } catch (e) { return ('000' + Math.floor(Math.random() * 65536).toString(16)).slice(-4); }
  }
  // same text as Android's "Share the week" (B.weekText, checked by the parity test)
  function weekText() { return B.weekText(plan, S); }
  function archive() {
    if (!plan) return;
    var a = T('past_plans').filter(function (x) { return x.start !== plan.start; });
    a.push({ start: plan.start, json: B.planJson(plan), saved: Date.now() });
    a.sort(function (x, y) { return y.start - x.start; });
    state.tables.past_plans = a.slice(0, 12);
  }
  /** Leaving a week behind: its leftovers go to the kitchen and it can be repeated later. Replanning the same week does neither, as on Android. */
  function moveOn(start) {
    if (!plan || start <= plan.start) return;
    var rolled = B.rollover(S, plan, fridge(), checked(), Date.now());
    state.tables.fridge = Object.keys(rolled).map(function (k) { return rolled[k]; });
    archive();
  }
  function clearChecked() { state.tables.checked = []; save(); }
  function newWeek(first) {
    var fr = fridge(), lastAudit = +meta('auditAt') || 0;
    if (!first && Object.keys(fr).length >= 3 && Date.now() - lastAudit > 5 * B.DAY) {
      setMeta('auditAt', Date.now());
      kitchenAudit(function () { newWeek(true); });
      return;
    }
    var start = B.weekStart(Date.now());
    function make(st) {
      var had = !!plan;
      snapshot(); moveOn(st); refreshDerived();
      plan = B.generate(S, plan, st); pday = null;
      savePlan(); clearChecked(); rerender();
      document.getElementById('main').scrollTop = 0;
      toast(t('New week planned'), had ? undo : null);
    }
    if (plan && plan.start === start) {
      choose(t('Plan a new week'), [{ label: t('Replace this week'), sub: t('Locked meals stay.') }, { label: t('Plan next week') }], function (i) { make(i === 0 ? start : start + 7 * B.DAY); });
    } else make(start);
  }
  /** What the meal takes out of the kitchen (adjustable), your portion and a rating. Covers everything cooked in one go. */
  function cookSheet(d, s) {
    var r = B.BY_ID[s.rid], n = B.cookPortions(S, plan, d, s), b = h('div'), fr = fridge(), rows = [], away = [];
    add(b, sub(B.pl('portions', n, '%d portion', '%d portions') + (n > B.servings(S, d, s) ? ' · ' + t('with the portions for later') : '')));
    var need = {};
    r.items.forEach(function (it) { need[it.id] = (need[it.id] || 0) + it.qty * n / 2; });
    Object.keys(need).forEach(function (id) {
      var g = B.ING[id]; if (!g) return;
      if (!fr[id]) { if (!B.has(S.pantry, id)) away.push(B.name(g).toLowerCase()); return; }
      var cb = h('input', { type: 'checkbox', checked: true }), q = numIn(B.round(need[id], g.unit) || need[id], g.unit === 'pc' ? 0.25 : 5);
      rows.push([id, cb, q]);
      add(b, h('div', { class: 'list-item row' }, h('label', { class: 'check grow' }, cb, h('span', null, B.name(g), sub(f('at home: %s', B.qty(fr[id].qty, g.unit))))), q, h('span', { class: 'sub unit' }, g.unit === 'pc' ? '' : g.unit)));
    });
    if (rows.length) b.insertBefore(sec(t('Taken out of the kitchen')), b.children[1]);
    if (away.length) add(b, h('p', { class: 'sub' }, f('Not in your kitchen list: %s', away.join(', '))));
    var mine = loggedRefs()[slotRef(d, s)] ? 0 : 1, pr = h('div', { class: 'wrapflex' });
    function drawMine() { pr.innerHTML = ''; [[0, t('None')], [0.5, '½'], [1, '1'], [1.5, '1½'], [2, '2']].forEach(function (x) { add(pr, chip(x[1], mine === x[0], function () { mine = x[0]; drawMine(); })); }); }
    drawMine();
    var stars = 0, st = h('div', { class: 'stars' });
    function drawStars() { st.innerHTML = ''; for (var i = 1; i <= 5; i++) (function (k) { add(st, h('button', { 'aria-label': k + ' / 5', onclick: function () { stars = stars === k ? 0 : k; drawStars(); } }, k <= stars ? '★' : '☆')); })(i); }
    drawStars();
    add(b, sec(t('Your portion')), pr, sec(t('How was it?')), st);
    sheet(B.name(r), b, t('Done'), function () {
      snapshot();
      var used = {}, k = 0;
      rows.forEach(function (x) { var q = parseFloat(x[2].value); if (x[1].checked && q > 0) { used[x[0]] = q; k++; } });
      state.tables.fridge = B.deduct(T('fridge'), used);
      B.markCooked(plan, d, s);
      if (mine > 0) logSlot(d, s, mine);
      T('history').push({ rid: r.id, time: Date.now(), stars: stars });
      savePlan(); save(); refreshDerived(); rerender();
      toast(k ? f('Cooked & logged · %d items taken from the kitchen', k) : t('Cooked & logged'), undo);
    });
  }
  /** Cook more now: portions for later meals this week (nothing more to buy or cook for them) and for the freezer. */
  function extraSheet(d, s) {
    var b = h('div'), picks = [], r = B.BY_ID[s.rid], had = B.frozen(S, plan, d, s);
    add(b, sub(t('Pick the meals you\'ll eat this on. Basil cooks it once, shops for it once, takes it out of the kitchen once, and reminds you only on the cooking day.')));
    for (var dd = d + 1; dd < 7 && dd <= d + 4; dd++) plan.days[dd].forEach(function (sl) {
      if (!B.isMain(sl.meal) || sl.cooked || (sl.locked && sl.srcDay !== d)) return;
      var cb = h('input', { type: 'checkbox', checked: sl.srcDay === d && sl.rid === s.rid }), rr = sl.rid ? B.BY_ID[sl.rid] : null;
      picks.push([cb, dd, sl]);
      add(b, h('label', { class: 'check' }, cb, h('span', null, B.day(dd) + ' · ' + B.mealName(sl.meal), rr ? sub(B.name(rr)) : null)));
    });
    var fz = h('input', { type: 'number', class: 'num', min: 0, max: 20, inputmode: 'numeric', value: had });
    add(b, h('div', { class: 'row', style: 'margin-top:8px' }, h('span', { class: 'grow' }, t('Portions to freeze')), fz));
    sheet(f('Extra portions of %s', B.name(r)), b, t('Save'), function () {
      snapshot();
      var n = 0, fzn = Math.max(0, Math.min(20, parseInt(fz.value, 10) || 0));
      picks.forEach(function (p) {
        var sl = p[2];
        if (p[0].checked) { if (sl.srcDay !== d) B.replace(S, plan, p[1], sl, s.rid); sl.srcDay = d; sl.locked = true; n += B.servings(S, p[1], sl); }
        else if (sl.srcDay === d) { sl.srcDay = -1; sl.locked = false; sl.rid = B.pick(S, plan, p[1], sl.meal, s.rid); }
      });
      if (fzn !== had) { // the freezer list follows the number, whichever way it changes
        var row = T('freezer').filter(function (x) { return x.rid === s.rid; }).sort(function (x, y) { return y.added - x.added; })[0];
        if (row) row.portions = Math.max(0, row.portions + fzn - had); else if (fzn > had) T('freezer').push({ rid: s.rid, portions: fzn - had, added: Date.now() });
        state.tables.freezer = T('freezer').filter(function (x) { return x.portions > 0; });
      }
      s.extra = n + fzn; if (s.extra) s.locked = true;
      savePlan(); refreshDerived(); rerender();
      toast(s.extra ? B.pl('portions', s.extra, '%d portion', '%d portions') + ' ' + t('extra for later in the week') : t('No extra portions'), undo);
    });
  }
  function eatenSheet(r, done) {
    var b = h('div'), sv = 1, pot = 0, potFor = S.people, share = 1 / 3;
    var row = h('div', { class: 'wrapflex' }), potBox = h('div');
    function draw() {
      row.innerHTML = ''; potBox.innerHTML = '';
      [0.5, 1, 1.5, 2].forEach(function (x) { add(row, chip(f('%s serving', B.trim(x)), !pot && sv === x, function () { sv = x; pot = 0; draw(); })); });
      add(row, chip(t('A share of the whole pot…'), !!pot, function () { pot = 1; draw(); }));
      if (pot) {
        add(potBox, h('div', { class: 'row', style: 'margin-top:8px' }, h('span', { class: 'grow' }, t('The pot was for (servings):')), numIn(potFor, 1, function (v) { potFor = Math.max(1, Math.min(40, Math.round(v || 1))); })));
        add(potBox, h('div', { class: 'wrapflex', style: 'margin-top:6px' }, [[0.25, '¼'], [1 / 3, '⅓'], [0.5, '½'], [2 / 3, '⅔'], [0.75, '¾'], [1, t('All of it')]].map(function (x) {
          return chip(x[1], share === x[0], function () { share = x[0]; draw(); });
        })));
      }
    }
    draw();
    add(b, sub(t('How much did you eat?')), row, potBox);
    sheet(B.name(r), b, t('Log it'), function () { done(pot ? Math.round(potFor * share * 100) / 100 : sv); });
  }

  /* ======================= RECIPES ======================= */
  var rq = '', rf = { diet: true }, rmeal = '', rsort = 'name', rsel = null;
  var SORTS = [['name', 'A–Z'], ['time', 'Quickest'], ['cost', 'Cheapest'], ['useup', 'Use it up'], ['rating', 'Top rated']];
  function renderRecipes(w) {
    setTitle(t('Recipes'), iconBtn('plus', t('Add a recipe'), function () { choose(t('Add a recipe'), [{ icon: 'edit', label: t('Write my own recipe') }, { icon: 'share', label: t('Import a recipe (paste text or page)') }], function (i) { if (i === 0) openEditor(null); else importSheet(); }); }));
    var search = h('input', { type: 'search', placeholder: t('Search recipes or ingredients'), value: rq });
    search.addEventListener('input', function () { rq = search.value; drawList(); });
    add(w, search);
    var bar = h('div', { class: 'chiprow' });
    add(w, bar);
    function drawBar() {
      var x = bar.scrollLeft; bar.innerHTML = '';
      [['B', 'Breakfast'], ['L', 'Lunch'], ['D', 'Dinner'], ['A', 'Snacks']].forEach(function (m) { add(bar, chip(t(m[1]), rmeal === m[0], function () { rmeal = rmeal === m[0] ? '' : m[0]; drawBar(); drawList(); })); });
      add(bar, h('i', { class: 'vr' }));
      [['diet', 'Matches my diet'], ['favs', 'Favourites'], ['quick', '≤ 30 min'], ['balanced', 'Balanced'], ['mine', 'Mine'], ['ready', 'Ready meals']].forEach(function (m) { add(bar, chip(t(m[1]), !!rf[m[0]], function () { rf[m[0]] = !rf[m[0]]; drawBar(); drawList(); })); });
      bar.scrollLeft = x;
    }
    var list = h('div');
    add(w, list);
    if (wide()) add(w, h('div', { class: 'dockhint' }, t('Pick a recipe to see it here.')));
    function drawList() {
      list.innerHTML = '';
      var q = B.norm(rq.trim()), fr = fridge();
      var rs = B.RECIPES.filter(function (r) {
        if (rf.ready ? !r.ready : r.ready && !rf.mine) return false;
        if (rf.diet && !B.fits(r, S)) return false;
        if (rf.favs && !B.has(S.favs, r.id)) return false;
        if (rf.mine && !r.custom) return false;
        if (rf.balanced && !B.balancedPlate(r)) return false;
        if (rf.quick && r.time > 30) return false;
        if (rmeal && (rmeal === 'A' ? r.meals.indexOf('A') < 0 && r.meals.indexOf('E') < 0 : r.meals.indexOf(rmeal) < 0)) return false;
        if (q) {
          var hay = B.norm(r.name + ' ' + (r.nameIt || '') + ' ' + r.cuisine + ' ' + t(r.cuisine) + ' ' + r.items.map(function (it) { var g = B.ING[it.id]; return g.name + ' ' + g.nameIt; }).join(' '));
          if (q.split(/\s+/).some(function (w) { return hay.indexOf(w) < 0; })) return false;
        }
        return true;
      });
      function stock(r) { return r.items.filter(function (it) { return fr[it.id] || B.has(S.pantry, it.id); }).length / Math.max(1, r.items.length); }
      rs.sort(function (a, b) {
        var k = rsort === 'time' ? a.time - b.time : rsort === 'cost' ? a.cost - b.cost : rsort === 'useup' ? stock(b) - stock(a) : rsort === 'rating' ? (S._ratings[b.id] || 0) - (S._ratings[a.id] || 0) : 0;
        return k || B.name(a).localeCompare(B.name(b));
      });
      var sn = SORTS.filter(function (x) { return x[0] === rsort; })[0][1];
      add(list, h('div', { class: 'row countrow' }, h('span', { class: 'grow sub' }, f('%d recipes', rs.length)),
        h('button', { class: 'linkbtn', onclick: function () { choose(t('Sort by'), SORTS.map(function (x) { return { label: t(x[1]), on: x[0] === rsort }; }), function (i) { rsort = SORTS[i][0]; drawList(); }); } }, ic('sort', 16), t(sn))));
      if (!rs.length) {
        add(list, h('div', { class: 'card empty' }, h('b', null, t('No recipe found')), sub(t('Try fewer filters or another word.')), btn(t('Clear filters'), function () { rq = search.value = ''; rf = {}; rmeal = ''; drawBar(); drawList(); }, 'small')));
        return;
      }
      var c = card();
      rs.forEach(function (r) {
        var extra = rsort === 'useup' ? f('%d%% at home', Math.round(stock(r) * 100)) : rsort === 'cost' ? '≈' + B.eur(r.cost) : t(r.cuisine);
        add(c, h('div', { class: 'list-item row tap' + (rsel === r.id && page ? ' sel' : ''), role: 'button', 'data-rid': r.id, onclick: function () { openRecipe(r.id); } }, thumb(r),
          h('div', { class: 'grow' }, h('div', { class: 'name' }, (B.has(S.favs, r.id) ? '♥ ' : '') + B.name(r)),
            sub(r.time + ' min · ' + Math.round(r.kcal) + ' kcal · ' + extra + (S._ratings[r.id] ? ' · ★ ' + B.trim(Math.round(S._ratings[r.id] * 10) / 10) : '')))));
      });
      add(list, c);
    }
    drawBar(); drawList();
  }

  /* recipe page: full screen on a phone, beside the list when unfolded */
  var detailServings = 2;
  function openPage(title, build, opts) {
    var had = !!page;
    if (had) closePage(true, true); // replacing one page with another keeps the same history entry
    opts = opts || {};
    var el = h('div', { class: 'page' + (opts.cls ? ' ' + opts.cls : '') });
    var head = h('div', { class: 'pg-head' }, iconBtn('back', t('Back'), function () { closePage(); }), h('b', null, title));
    var right = h('div', { class: 'row' });
    add(head, right);
    var body = h('div', { class: 'pg-body' });
    add(el, head); add(el, body);
    document.body.appendChild(el);
    page = { el: el, dock: !!opts.dock, slotPage: !!opts.slotPage, refresh: function () { var y = body.scrollTop; body.innerHTML = ''; right.innerHTML = ''; build(body, right); body.scrollTop = y; }, onClose: opts.onClose };
    dockPage();
    build(body, right);
    if (!had) history.pushState({ page: 1 }, '');
  }
  /** The recipe page sits in the right half of the Recipes tab on a wide screen, between the title bar and the tabs. */
  function dockPage() {
    if (!page) return;
    var on = page.dock && tab === 'recipes' && wide(), st = page.el.style, m = document.getElementById('main').getBoundingClientRect();
    page.el.classList.toggle('docked', on);
    st.top = on ? m.top + 'px' : ''; st.bottom = on ? (window.innerHeight - m.bottom) + 'px' : '';
    st.left = on ? (m.left + m.width * 0.44) + 'px' : '';
  }
  function closePage(fromPop, keepHistory, quiet) {
    if (!page) return;
    var p = page; page = null; rsel = null;
    p.el.remove();
    if (p.onClose) p.onClose();
    if (keepHistory) return;
    if (!fromPop && history.state && history.state.page) { ignorePop = true; history.back(); }
    if (!quiet) render(false);
  }
  var ignorePop = false;
  window.addEventListener('popstate', function () {
    if (ignorePop) { ignorePop = false; return; }
    if (sheets.length) { sheets[sheets.length - 1](); history.pushState({ page: 1 }, ''); return; }
    if (page) closePage(true);
  });
  function openRecipe(rid, ctx) {
    var r = B.BY_ID[rid]; if (!r) return;
    detailServings = ctx && ctx.slot ? (B.fromEarlier(plan, ctx.day, ctx.slot) ? B.servings(S, ctx.day, ctx.slot) : B.cookPortions(S, plan, ctx.day, ctx.slot)) || 2 : S.people;
    var doneIng = {}, doneStep = {};
    openPage(B.name(r), function (b, right) {
      add(right, h('button', { class: 'icon-btn', 'aria-label': t('Favourite'), 'aria-pressed': B.has(S.favs, r.id) ? 'true' : 'false', style: B.has(S.favs, r.id) ? 'color:var(--warn)' : '', onclick: function () {
        if (B.has(S.favs, r.id)) S.favs = S.favs.filter(function (x) { return x !== r.id; }); else S.favs.push(r.id);
        saveSettings(); page.refresh();
      } }, B.has(S.favs, r.id) ? '♥' : '♡'));
      add(right, iconBtn('more', t('More'), function () { recipeMenu(r, ctx); }));
      add(b, h('div', { class: 'row' }, thumb(r), h('div', { class: 'grow' }, h('h2', { style: 'margin:0' }, B.name(r)),
        sub(r.time + ' min · ' + t(r.cuisine) + (S._ratings[r.id] ? ' · ' + '★'.repeat(Math.round(S._ratings[r.id])) : '')))));
      var why = B.whyNot(r, S);
      if (why) add(b, h('div', { class: 'banner' }, '⚠ ' + f('Not for you: %s', why)));
      if (r.custom && r.unverified && r.unverified.length) {
        add(b, card(h('b', null, '⚠️ ' + t('Allergens not checked')),
          sub(t('Basil couldn\'t read these lines, so it can\'t tell what\'s in them. With allergies or a diet set, this recipe isn\'t planned automatically until you check them:')),
          h('div', null, r.unverified.map(function (l) { return h('div', null, '• ' + l); })),
          h('div', { class: 'wrapflex', style: 'margin-top:8px' }, btn(t('I\'ve checked them'), function () {
            var row = T('custom_recipes').filter(function (x) { return x.id === r.id; })[0];
            if (row) { var o = JSON.parse(row.json); delete o.unverified; o.items = (o.items || []).filter(function (e) { return B.ING[e[0]]; }); row.json = JSON.stringify(o); save(); loadCustom(); r = B.BY_ID[rid]; }
            toast(t('Marked as checked')); page.refresh();
          }, 'small'), btn(t('Edit recipe'), function () { openEditor(r, false); }, 'small'))));
      }
      add(b, h('div', null, B.labels(r).map(function (l) { return h('span', { class: 'tag' }, t(l)); })));
      var ctl = h('div', { class: 'row', style: 'margin:12px 0' }, h('span', { class: 'grow' }, t('Servings')),
        stepper(detailServings, function (v) { detailServings = Math.max(1, v); page.refresh(); }));
      add(b, ctl);
      add(b, h('div', { class: 'row' }, ibtn('pot', t('Cook mode'), function () { cookMode(r, detailServings, ctx); }, 'primary grow'),
        ctx && ctx.slot ? (ctx.slot.cooked ? null : ibtn('swap', t('Swap'), function () { swapSheet(ctx.day, ctx.slot); })) : ibtn('cal', t('Add to plan'), function () { addToPlan(r); })));
      add(b, card(h('div', { class: 'row' }, ['kcal', 'prot', 'carb', 'fat', 'fibre'].map(function (k, i) {
        return h('div', { class: 'grow', style: 'text-align:center' }, h('b', null, String(Math.round(r[k]))), h('div', { class: 'sub' }, [t('kcal'), t('protein'), t('carbs'), t('fat'), t('fibre')][i]));
      })), h('div', { class: 'sub', style: 'text-align:center;margin-top:4px' }, t('per serving') + ' · ≈' + B.eur(r.cost) + ' · ' + f('%s portions fruit & veg', B.portions(r.fv)))));
      var two = h('div', { class: 'two' });
      add(b, two);
      var ings = h('div');
      add(ings, sec(t('Ingredients')));
      var ingCard = card();
      r.items.forEach(function (it) {
        var g = B.ING[it.id], have = B.has(S.pantry, it.id) || S._fridge[it.id];
        add(ingCard, h('div', { class: 'list-item row tap' + (doneIng[it.id] ? ' done' : ''), onclick: function () { doneIng[it.id] = !doneIng[it.id]; page.refresh(); } },
          h('b', { style: 'min-width:70px' }, B.qty(it.qty * detailServings / 2, g.unit)), h('span', { class: 'grow name' }, B.name(g)), have ? h('span', { class: 'ok', title: t('At home') }, ic('home', 16)) : null));
      });
      add(ings, ingCard);
      // swaps that suit this household (assets/substitutions.txt); tap = "my version" with it
      var swaps = [];
      r.items.forEach(function (it) {
        if (B.has(S.pantry, it.id)) return;
        B.swaps(it.id, S).forEach(function (w) { if (swaps.length < 6 && !r.items.some(function (o) { return o.id === w.to; })) swaps.push({ it: it, w: w }); });
      });
      if (swaps.length) {
        add(ings, sec(t('Swaps that suit you')));
        add(ings, card(swaps.map(function (x) {
          var from = B.ING[x.it.id], to = B.ING[x.w.to], q = x.it.qty * detailServings / 2 * x.w.ratio;
          return h('div', { class: 'list-item tap', onclick: function () {
            openEditor(r, true);
            var d = page && page.draft && page.draft.d; if (!d) return;
            d.items.forEach(function (y) { if (y.id === x.it.id) { y.id = x.w.to; y.qty = B.round(y.qty * x.w.ratio, to.unit) || y.qty * x.w.ratio; } });
            d.name = B.name(r) + ' · ' + f('with %s', B.name(to).toLowerCase());
            page.refresh(); toast(t('Check the steps: they may still name the old ingredient'));
          } }, h('b', null, B.name(from) + ' → ' + B.qty(q, to.unit) + ' ' + B.name(to).toLowerCase()), sub((B.it ? x.w.noteIt : x.w.note) + ' · ' + t('tap to make your version')));
        })));
      }
      add(two, ings);
      var sc = h('div');
      add(sc, sec(t('Method')));
      var stepCard = card();
      B.steps(r).forEach(function (st, i) {
        var text = B.step(st, detailServings);
        var row = h('div', { class: 'list-item' + (doneStep[i] ? ' done' : '') },
          h('div', { class: 'row top tap', onclick: function () { doneStep[i] = !doneStep[i]; page.refresh(); } }, h('b', { style: 'color:var(--accent)' }, (i + 1) + '.'), h('div', { class: 'grow' }, text)));
        var times = B.stepTimes(text);
        if (times.length) add(row, h('div', null, times.map(function (m) { return h('button', { class: 'timerchip', style: 'font-size:14px;padding:6px 12px', onclick: function () { startTimer(m, B.name(r) + ' · ' + (i + 1)); } }, [ic('clock', 18), ' ' + timeLabel(m)]); })));
        add(stepCard, row);
      });
      add(sc, stepCard);
      add(two, sc);
      var lead = B.leadHours(r);
      if (lead.hours) add(b, h('div', { class: 'ok-banner' }, f('Start step %d about %d hours ahead.', lead.step + 1, lead.hours)));
      add(b, sec(t('Your notes')));
      var note = (T('notes').filter(function (n) { return n.rid === r.id; })[0] || {}).text || '';
      var ta = h('textarea', { placeholder: t('e.g. less chilli, double the garlic') });
      ta.value = note;
      ta.addEventListener('change', function () {
        state.tables.notes = T('notes').filter(function (n) { return n.rid !== r.id; });
        if (ta.value.trim()) T('notes').push({ rid: r.id, text: ta.value.trim() });
        save();
      });
      add(b, ta);
      if (r.source) add(b, h('p', { class: 'sub' }, t('Source') + ': ' + r.source));
      add(b, h('div', { class: 'wrapflex', style: 'margin-top:12px' },
        ctx && ctx.slot ? ibtn('cal', t('Add to plan'), function () { addToPlan(r); }, 'small') : null,
        ibtn('check', t('Eaten'), function () { eatenSheet(r, function (sv) { var n = B.nadd(B.nut(), B.ofRecipe(r), sv); addLog(logEntry(B.dayKey(Date.now()), guessMeal(), B.name(r) + (sv !== 1 ? ' ×' + sv : ''), r.id, n)); toast(t('Logged')); }); }, 'small'),
        ibtn('star', t('Rate'), function () { rateSheet(r); }, 'small')));
    }, { dock: true, slotPage: !!(ctx && ctx.slot) });
    rsel = r.id;
    Array.prototype.forEach.call(document.querySelectorAll('[data-rid]'), function (x) { x.classList.toggle('sel', x.getAttribute('data-rid') === r.id); });
  }
  function guessMeal() { var hr = new Date().getHours(); return hr < 10 ? 'B' : hr < 12 ? 'A' : hr < 15 ? 'L' : hr < 18 ? 'E' : 'D'; }
  function timeLabel(m) { return m >= 60 ? (Math.floor(m / 60) + ' h' + (m % 60 ? ' ' + (m % 60) + ' min' : '')) : m + ' min'; }
  function recipeMenu(r, ctx) {
    var opts = [], acts = [];
    function o(icon, l, fn, danger) { opts.push({ icon: icon, label: l, danger: danger }); acts.push(fn); }
    if (r.custom) o('edit', t('Edit'), function () { openEditor(r); });
    o('recipes', t('Make my own version'), function () { openEditor(r, true); });
    o('skip', B.has(S.hidden, r.id) ? t('Show in plans again') : t('Never suggest this'), function () {
      if (B.has(S.hidden, r.id)) S.hidden = S.hidden.filter(function (x) { return x !== r.id; }); else S.hidden.push(r.id);
      saveSettings(); toast(B.has(S.hidden, r.id) ? t('Hidden') : t('Shown again'));
    });
    o('share', t('Share recipe'), function () { shareText(recipeText(r)); });
    if (r.custom) o('trash', t('Delete'), function () {
      confirmSheet(t('Delete this recipe?'), B.name(r), t('Delete'), function () {
        state.tables.custom_recipes = T('custom_recipes').filter(function (x) { return x.id !== r.id; });
        if (r.forkOf) { S.hidden = S.hidden.filter(function (x) { return x !== r.forkOf; }); saveSettings(); }
        save(); loadCustom(); closePage();
      });
    }, true);
    choose(B.name(r), opts, function (i) { acts[i](); });
  }
  function recipeText(r) {
    var out = [B.name(r), r.time + ' min', ''];
    r.items.forEach(function (it) { var g = B.ING[it.id]; out.push('• ' + B.qty(it.qty * detailServings / 2, g.unit) + ' ' + B.name(g)); });
    out.push('');
    B.steps(r).forEach(function (s, i) { out.push((i + 1) + '. ' + B.step(s, detailServings)); });
    return out.join('\n');
  }
  function rateSheet(r) {
    var stars = 0, st = h('div', { class: 'stars' });
    function draw() { st.innerHTML = ''; for (var i = 1; i <= 5; i++) (function (k) { add(st, h('button', { onclick: function () { stars = k; draw(); } }, k <= stars ? '★' : '☆')); })(i); }
    draw();
    sheet(B.name(r), h('div', null, sub(t('Ratings steer future plans: 1 star means never again.')), st), t('Save'), function () {
      if (!stars) return false;
      T('history').push({ rid: r.id, time: Date.now(), stars: stars }); save(); refreshDerived(); toast(t('Thanks!'));
    });
  }
  function addToPlan(r) {
    if (!plan) { toast(t('Plan a week first')); return; }
    var opts = [], slots = [];
    plan.days.forEach(function (day, d) { day.forEach(function (s) { if (r.meals.indexOf(s.meal) >= 0 || (B.isMain(s.meal) && (r.meals.indexOf('L') >= 0 || r.meals.indexOf('D') >= 0))) { var cur = s.rid ? B.BY_ID[s.rid] : null; opts.push({ label: B.day(d) + ' · ' + B.mealName(s.meal), sub: cur ? B.name(cur) : '' }); slots.push([d, s]); } }); });
    choose(t('Add to plan'), opts, function (i) {
      snapshot(); var d = slots[i][0], s = slots[i][1];
      B.replace(S, plan, d, s, r.id); s.locked = true; // chosen by hand: a new plan for this week keeps it
      relinkDinner(d, s); savePlan(); rerender(); toast(t('Added to the plan'), undo);
    });
  }

  /* cook mode */
  var wakeLock = null;
  function keepAwake(on) {
    try {
      if (on && navigator.wakeLock) navigator.wakeLock.request('screen').then(function (l) { wakeLock = l; }).catch(function () { });
      else if (!on && wakeLock) { wakeLock.release(); wakeLock = null; }
    } catch (e) { /* not supported */ }
  }
  function cookMode(r, servings, ctx) {
    var steps = B.steps(r), i = 0, doneIng = {}, split = localStorage.getItem('cookSplit') === '1';
    openPage(B.name(r), function (b, right) {
      add(right, h('button', { class: 'icon-btn', 'aria-label': t('Ingredients'), 'aria-pressed': String(split), onclick: function () { split = !split; localStorage.setItem('cookSplit', split ? '1' : '0'); page.refresh(); } }, ic('book', 22)));
      add(right, h('b', { style: 'color:var(--accent)' }, (i + 1) + ' / ' + steps.length));
      add(b, h('div', { class: 'prog' }, steps.map(function (_, k) { return h('div', { class: k <= i ? 'on' : '' }); })));
      var text = B.step(steps[i], servings), st = h('div', { class: 'step' }, text);
      add(b, st);
      // messy hands: tap the left third to go back, the rest to go on; swipe works too
      var x0 = 0, y0 = 0;
      st.addEventListener('touchstart', function (e) { x0 = e.touches[0].clientX; y0 = e.touches[0].clientY; }, { passive: true });
      st.addEventListener('touchend', function (e) {
        var dx = e.changedTouches[0].clientX - x0, dy = e.changedTouches[0].clientY - y0;
        if (Math.abs(dx) > 70 && Math.abs(dx) > 1.5 * Math.abs(dy)) { if (dx < 0) next(); else back(); }
        else if (Math.abs(dx) < 12 && Math.abs(dy) < 12) { var rect = st.getBoundingClientRect(); if (x0 - rect.left < rect.width / 3) back(); else next(); }
        e.preventDefault();
      });
      var times = B.stepTimes(text);
      if (times.length) add(b, h('div', null, times.map(function (m) { return h('button', { class: 'timerchip', onclick: function () { startTimer(m, B.name(r) + ' · ' + (i + 1)); } }, [ic('clock', 18), ' ' + timeLabel(m)]); })));
      if (split) add(b, h('div', { class: 'wrapflex', style: 'margin:14px 0;border-top:2px solid var(--line);padding-top:12px' }, r.items.map(function (it) {
        var g = B.ING[it.id];
        return h('button', { class: 'chip' + (doneIng[it.id] ? ' on' : ''), style: 'font-size:16px', onclick: function () { doneIng[it.id] = !doneIng[it.id]; page.refresh(); } }, B.qty(it.qty * servings / 2, g.unit) + ' ' + B.name(g));
      })));
      add(b, h('div', { class: 'nav', style: 'margin-top:20px' }, btn(t('Back'), back), btn(i === steps.length - 1 ? t('Finish') : t('Next'), next, 'primary')));
      add(b, h('p', { class: 'sub' }, t('Tap the right of the step (or swipe left) to go on, the left to go back. The screen stays on.')));
    }, { cls: 'cook', onClose: function () { keepAwake(false); } });
    keepAwake(true);
    function back() { if (i > 0) { i--; page.refresh(); } }
    function next() {
      if (i < steps.length - 1) { i++; page.refresh(); return; }
      closePage();
      var sl = ctx && ctx.slot;
      if (sl && !sl.cooked && sl.rid === r.id && !B.fromEarlier(plan, ctx.day, sl)) { cookSheet(ctx.day, sl); return; }
      confirmSheet(t('Enjoy your meal!'), t('Log a portion to Nutrition now?'), t('Log it'), function () {
        addLog(logEntry(B.dayKey(Date.now()), guessMeal(), B.name(r), r.id, B.ofRecipe(r)));
        T('history').push({ rid: r.id, time: Date.now(), stars: 0 }); save(); refreshDerived(); toast(t('Logged'));
      });
    }
  }

  /* the iOS app shell (if Basil runs inside it) adds notifications and the share sheet */
  function nativeBridge() { return window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.basil; }
  function native(msg) { var n = nativeBridge(); if (!n) return false; try { n.postMessage(msg); return true; } catch (e) { return false; } }

  /* timers: in-app (iPhone web apps can't post notifications without a server; the app shell can) */
  var timers = [], audioCtx = null;
  function startTimer(mins, label) {
    try { audioCtx = audioCtx || new (window.AudioContext || window.webkitAudioContext)(); audioCtx.resume(); } catch (e) { /* no audio */ }
    var id = 'timer-' + Date.now();
    timers.push({ id: id, end: Date.now() + mins * 60000, label: label, ring: false });
    native({ type: 'timer', id: id, seconds: mins * 60, title: label, body: t('Timer done') });
    toast(f('Timer: %s', timeLabel(mins)));
    tickTimers();
  }
  function beep() {
    if (!audioCtx) return;
    try {
      var o = audioCtx.createOscillator(), g = audioCtx.createGain();
      o.frequency.value = 880; o.connect(g); g.connect(audioCtx.destination);
      g.gain.setValueAtTime(0.25, audioCtx.currentTime); g.gain.exponentialRampToValueAtTime(0.001, audioCtx.currentTime + 0.5);
      o.start(); o.stop(audioCtx.currentTime + 0.5);
    } catch (e) { /* ignore */ }
  }
  setInterval(tickTimers, 1000);
  function tickTimers() {
    var el = document.getElementById('timers');
    el.innerHTML = '';
    var now = Date.now();
    timers.forEach(function (tm, k) {
      var left = Math.max(0, Math.round((tm.end - now) / 1000));
      if (left === 0 && !tm.ring) tm.ring = true;
      if (tm.ring) beep();
      var lab = left > 0 ? Math.floor(left / 60) + ':' + ('0' + left % 60).slice(-2) : t('Done');
      add(el, h('div', { class: 't' + (tm.ring ? ' ring' : ''), onclick: function () {
        // +1 min works while it runs and after it rang (the pot needed a bit longer)
        choose(tm.label, ['+1 min', tm.ring ? t('Done') : t('Stop timer')], function (w) {
          if (w === 0) {
            tm.end = Math.max(tm.end, Date.now()) + 60000; tm.ring = false;
            native({ type: 'cancelTimer', id: tm.id }); native({ type: 'timer', id: tm.id, seconds: Math.round((tm.end - Date.now()) / 1000), title: tm.label, body: t('Timer done') });
          } else { timers.splice(timers.indexOf(tm), 1); native({ type: 'cancelTimer', id: tm.id }); }
          tickTimers();
        });
      } }, lab + ' · ' + tm.label.slice(0, 22)));
    });
  }

  /* editor (own recipes, forks) */
  function openEditor(r, fork) {
    var d = r ? { name: fork ? (B.name(r) + ' (' + t('my version') + ')') : r.name, meals: r.meals, time: r.time, cuisine: r.cuisine === 'Ready meal' ? 'Ready meal' : (r.custom ? r.cuisine : 'My recipe'),
      pack: r.pack || '', items: r.items.map(function (x) { return { id: x.id, qty: x.qty }; }), steps: B.steps(r).slice(), source: r.source } :
      { name: '', meals: 'LD', time: 30, cuisine: 'My recipe', pack: '', items: [], steps: [''], source: null };
    var servings = 2, unmatched = [], skipped = r && r.custom && !fork && r.unverified ? r.unverified.slice() : [];
    openPage(r && !fork ? t('Edit recipe') : t('New recipe'), function (b) {
      var nm = h('input', { type: 'text', placeholder: t('Recipe name'), value: d.name });
      nm.addEventListener('input', function () { d.name = nm.value; });
      add(b, nm);
      add(b, sec(t('Meals')));
      add(b, h('div', { class: 'wrapflex' }, [['B', 'Breakfast'], ['A', 'Morning snack'], ['L', 'Lunch'], ['E', 'Evening snack'], ['D', 'Dinner']].map(function (m) {
        return chip(t(m[1]), d.meals.indexOf(m[0]) >= 0, function () { d.meals = d.meals.indexOf(m[0]) >= 0 ? d.meals.replace(m[0], '') : d.meals + m[0]; page.refresh(); });
      })));
      add(b, h('div', { class: 'row', style: 'margin-top:10px' }, h('span', { class: 'grow' }, t('Minutes')), numIn(d.time, 5, function (v) { d.time = Math.max(1, Math.round(v || 0)); })));
      add(b, h('div', { class: 'wrapflex', style: 'margin-top:8px' },
        chip(t('Good cold (packed lunch)'), d.pack.indexOf('C') >= 0, function () { d.pack = d.pack.indexOf('C') >= 0 ? d.pack.replace('C', '') : d.pack + 'C'; page.refresh(); }),
        chip(t('Reheats well'), d.pack.indexOf('W') >= 0, function () { d.pack = d.pack.indexOf('W') >= 0 ? d.pack.replace('W', '') : d.pack + 'W'; page.refresh(); }),
        chip(t('Ready meal'), d.cuisine === 'Ready meal', function () { d.cuisine = d.cuisine === 'Ready meal' ? 'My recipe' : 'Ready meal'; page.refresh(); })));
      add(b, sec(t('Ingredients') + ' (' + f('for %d', servings) + ')'));
      add(b, h('div', { class: 'row' }, h('span', { class: 'grow sub' }, t('Amounts are for')), btn('−', function () { if (servings > 1) { scale((servings - 1) / servings); servings--; page.refresh(); } }, 'small'), h('b', null, ' ' + servings + ' '), btn('＋', function () { scale((servings + 1) / servings); servings++; page.refresh(); }, 'small')));
      var ings = card(), n = B.nut();
      d.items.forEach(function (it, k) {
        var g = B.ING[it.id]; if (!g) return;
        B.nadd(n, B.ofIng(g, it.qty), 1 / servings);
        var q = numIn(it.qty, g.unit === 'pc' ? 0.25 : 5, function (v) { it.qty = v > 0 ? v : it.qty; page.refresh(); });
        add(ings, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, B.name(g)), q, h('span', { class: 'sub', style: 'width:24px' }, g.unit), iconBtn('close', t('Remove'), function () { d.items.splice(k, 1); page.refresh(); })));
      });
      add(ings, ibtn('plus', t('Add ingredient'), function () { pickIngredient(t('Add ingredient'), function (g) { askQty(g, g.unit === 'pc' ? 1 : 100, function (q) { d.items.push({ id: g.id, qty: q }); page.refresh(); }); }); }, 'small'));
      add(b, ings);
      add(b, sub(f('Per serving: %d kcal · %d g protein · %d g carbs · %d g fat', Math.round(n.kcal), Math.round(n.prot), Math.round(n.carb), Math.round(n.fat))));
      if (unmatched.length) {
        var uc = card(h('b', null, t('Not matched yet')), sub(t('Link each line to an ingredient, create it as your own, or skip it.')));
        unmatched.slice().forEach(function (line) {
          add(uc, h('div', { class: 'list-item' }, h('div', null, line), h('div', { class: 'wrapflex', style: 'margin-top:4px' },
            btn(t('Link to…'), function () { pickIngredient(t('Which ingredient is this?'), function (g) { saveAlias(line, g.id); resolve(line); }); }, 'small'),
            ibtn('plus', t('New ingredient'), function () { ingredientSheet(null, B.aliasKey(line), function (g) { saveAlias(line, g.id); resolve(line); }); }, 'small'),
            btn(t('Skip'), function () { unmatched.splice(unmatched.indexOf(line), 1); if (skipped.indexOf(line) < 0) skipped.push(line); page.refresh(); }, 'small'))));
        });
        add(b, uc);
      }
      add(b, sec(t('Steps')));
      add(b, sub(t('Write amounts in steps as {200 ml} or {50 g} and they scale with the servings.')));
      d.steps.forEach(function (st, k) {
        var ta = h('textarea', { style: 'min-height:64px;margin-top:6px', placeholder: f('Step %d', k + 1) });
        ta.value = st;
        ta.addEventListener('input', function () { d.steps[k] = ta.value; });
        add(b, h('div', { class: 'row top' }, ta, iconBtn('close', t('Remove'), function () { d.steps.splice(k, 1); page.refresh(); })));
      });
      add(b, ibtn('plus', t('Add step'), function () { d.steps.push(''); page.refresh(); }, 'small'));
      add(b, btn(t('Save recipe'), saveDraft, 'primary wide'));
    });
    function scale(k) { d.items.forEach(function (it) { it.qty = B.round(it.qty * k, B.ING[it.id].unit) || it.qty * k; }); }
    function resolve(line) {
      var m = B.match(line);
      if (m.id) d.items.push({ id: m.id, qty: m.qty });
      unmatched.splice(unmatched.indexOf(line), 1);
      page.refresh();
    }
    function saveDraft() {
      if (!d.name.trim()) { toast(t('Give it a name')); return; }
      if (!d.items.length) { toast(t('Add at least one ingredient')); return; }
      if (!d.meals) d.meals = 'LD';
      var k = 2 / servings;
      var id = r && r.custom && !fork ? r.id : 'u_' + B.norm(d.name).replace(/[^a-z0-9]+/g, '_').slice(0, 24) + '_' + Date.now().toString(36) + randHex();
      var o = { id: id, name: d.name.trim(), meals: d.meals, time: d.time, pack: d.pack, items: d.items.map(function (x) { return [x.id, B.round(x.qty * k, B.ING[x.id].unit) || x.qty * k]; }),
        steps: d.steps.map(function (s) { return s.trim(); }).filter(Boolean) };
      if (d.cuisine && d.cuisine !== 'My recipe') o.cuisine = d.cuisine;
      if (d.source) o.source = d.source;
      var uv = unmatched.concat(skipped.filter(function (x) { return unmatched.indexOf(x) < 0; }));
      if (uv.length) o.unverified = uv;
      if (fork && r) o.forkOf = r.forkOf || (r.custom ? null : r.id);
      if (!o.forkOf) delete o.forkOf;
      var rows = T('custom_recipes'), ex = rows.filter(function (x) { return x.id === id; })[0];
      if (ex) ex.json = JSON.stringify(o); else rows.push({ id: id, pos: rows.length, json: JSON.stringify(o) });
      save(); loadCustom();
      function done() { closePage(); openRecipe(id); toast(t('Recipe saved')); }
      if (o.forkOf && !B.has(S.hidden, o.forkOf)) {
        sheet(t('Use your version in plans?'), h('p', null, t('Basil will suggest your version instead of the original.')), t('Use mine'), function () { S.hidden.push(o.forkOf); saveSettings(); done(); }, { onClose: function () { if (page) done(); } });
      } else done();
    }
    page.draft = { d: d, setUnmatched: function (u) { unmatched = u; }, setServings: function (s) { servings = s; } };
  }
  function saveAlias(line, id) {
    var k = B.aliasKey(line); if (!k) return;
    state.tables.ingredient_aliases = T('ingredient_aliases').filter(function (a) { return a.alias !== k; });
    T('ingredient_aliases').push({ alias: k, ing: id, grams: 0 });
    B.USER_ALIASES[k] = [id, 0]; save();
  }
  function importSheet() {
    var ta = h('textarea', { style: 'min-height:180px', placeholder: t('Paste the recipe: a title line, then the ingredients one per line, then the steps. Or paste the page source of a recipe site.') });
    var paste = navigator.clipboard && navigator.clipboard.readText ? btn(t('Paste from clipboard'), function () {
      navigator.clipboard.readText().then(function (x) { ta.value = x; }).catch(function () { toast(t('Tap in the box and paste instead')); });
    }, 'small') : null;
    sheet(t('Import a recipe'), h('div', null, sub(t('Safari can\'t read other websites from here, so copy the recipe text (or the page source) and paste it. The "Copy for Basil" Shortcut does that from any recipe page: see the guide.')), paste, ta), t('Import'), function () {
      importText(ta.value.trim());
    });
  }
  /** A pasted recipe (text, page source or just its JSON-LD) → the editor with ingredients matched. */
  function importText(txt) {
    {
      if (!txt) return false;
      if (/^\s*[\[{]/.test(txt) && txt.indexOf('Recipe') >= 0 && txt.indexOf('<script') < 0) txt = '<script type="application/ld+json">' + txt + '</script>';
      var p = B.parseRecipePage(txt);
      if (!p) {
        var lines = txt.split(/\n+/).map(function (s) { return s.replace(/^[-•*\s]+/, '').trim(); }).filter(Boolean);
        var name = lines.shift() || t('Imported recipe'), ings = [], steps = [], inSteps = false;
        lines.forEach(function (l) {
          var ln = B.norm(l);
          if (/^(ingredienti|ingredients)\b/.test(ln)) { inSteps = false; return; }
          if (/^(procedimento|preparazione|method|instructions|directions|steps)\b/.test(ln)) { inSteps = true; return; }
          if (!inSteps && (l.length < 70 && (/^\d|^[½¼¾]/.test(l) || B.match(l).id))) ings.push(l); else { inSteps = true; steps.push(l.replace(/^\d+[.)]\s*/, '')); }
        });
        p = { name: name, ingredients: ings, steps: steps, minutes: 30, servings: 2 };
      }
      var items = [], un = [];
      p.ingredients.forEach(function (l) { var m = B.match(l); if (m.id) items.push({ id: m.id, qty: m.qty }); else un.push(l); });
      openEditor(null);
      var d = page.draft.d;
      d.name = p.name || ''; d.time = p.minutes || 30; d.steps = p.steps.length ? p.steps : ['']; d.items = items;
      page.draft.setServings(Math.max(1, p.servings || 2)); page.draft.setUnmatched(un);
      page.refresh();
    }
  }
  // the iOS app shell passes recipes shared to basil://import
  window.basilImport = function (txt) { if (S && S.onboarded) { tab = 'recipes'; render(true); importText(String(txt || '').trim()); } };

  /* ======================= pickers ======================= */
  function pickIngredient(title, done) {
    var q = h('input', { type: 'search', placeholder: t('Search ingredients') }), list = h('div'), close;
    function draw() {
      list.innerHTML = '';
      var s = B.norm(q.value.trim());
      B.ING_ORDER.map(function (id) { return B.ING[id]; }).filter(function (g) { return !s || B.norm(g.name + ' ' + g.nameIt).indexOf(s) >= 0; })
        .sort(function (a, b) { return B.name(a).localeCompare(B.name(b)); }).slice(0, 80).forEach(function (g) {
          add(list, h('div', { class: 'list-item tap', onclick: function () { close(); done(g); } }, B.name(g), h('span', { class: 'sub' }, '  ' + t(g.cat))));
        });
      add(list, h('div', { class: 'list-item tap', onclick: function () { close(); ingredientSheet(null, q.value.trim(), done); } }, '＋ ' + t('New ingredient')));
    }
    q.addEventListener('input', draw);
    draw();
    close = sheet(title, h('div', null, q, list));
    setTimeout(function () { q.focus(); }, 300);
  }
  function askQty(g, def, done) {
    var i = numIn(def, g.unit === 'pc' ? 0.25 : 5);
    sheet(B.name(g), h('div', { class: 'row' }, h('span', { class: 'grow' }, t('Amount') + ' (' + g.unit + ')'), i), t('OK'), function () { var v = parseFloat(i.value); if (!(v > 0)) return false; done(v); });
    setTimeout(function () { i.focus(); i.select(); }, 300);
  }
  function pickRecipe(title, meal, done) {
    var q = h('input', { type: 'search', placeholder: t('Search recipes') }), list = h('div'), close;
    function draw() {
      list.innerHTML = '';
      var s = B.norm(q.value.trim());
      B.RECIPES.filter(function (r) { return (!meal || r.meals.indexOf(meal) >= 0 || (B.isMain(meal) && /[LD]/.test(r.meals))) && B.fitsCore(r, S) && (!s || B.norm(r.name + ' ' + (r.nameIt || '')).indexOf(s) >= 0); })
        .sort(function (a, b) { return B.name(a).localeCompare(B.name(b)); }).slice(0, 120).forEach(function (r) {
          add(list, h('div', { class: 'list-item row tap', onclick: function () { close(); done(r); } }, thumb(r), h('div', { class: 'grow' }, B.name(r), sub(r.time + ' min · ' + Math.round(r.kcal) + ' kcal'))));
        });
    }
    q.addEventListener('input', draw);
    draw();
    close = sheet(title, h('div', null, q, list));
  }
  function ingredientSheet(edit, name, done) {
    var g = edit ? JSON.parse(JSON.stringify(edit)) : { id: null, name: name || '', nameIt: '', cat: 'Other', unit: 'g', pack: 500, price: 0, kcal: 0, prot: 0, carb: 0, fat: 0, fibre: 0, sugar: 0, salt: 0, fv: 0, flags: '' };
    var b = h('div'), nm = h('input', { type: 'text', placeholder: t('Name'), value: g.name }), it = h('input', { type: 'text', placeholder: t('Italian name (optional)'), value: g.nameIt && g.nameIt !== g.name ? g.nameIt : '' });
    add(b, nm, h('div', { style: 'height:6px' }), it);
    add(b, sub(t('Aisle')));
    var cats = h('div', { class: 'wrapflex' });
    function drawCats() { cats.innerHTML = ''; B.CATS.forEach(function (c) { add(cats, chip(t(c), g.cat === c, function () { g.cat = c; drawCats(); })); }); }
    drawCats(); add(b, cats);
    add(b, sub(t('Sold by')));
    var units = h('div', { class: 'wrapflex' });
    function drawUnits() { units.innerHTML = ''; [['g', 'weight (g)'], ['ml', 'volume (ml)'], ['pc', 'pieces']].forEach(function (u) { add(units, chip(t(u[1]), g.unit === u[0], function () { g.unit = u[0]; drawUnits(); })); }); }
    drawUnits(); add(b, units);
    var fields = {};
    [['pack', 'Pack size (in g, ml or pieces)'], ['price', 'Pack price (€)'], ['kcal', 'Energy (kcal)'], ['prot', 'Protein'], ['carb', 'Carbs'], ['fat', 'Fat'], ['fibre', 'Fibre'], ['sugar', 'Sugars'], ['salt', 'Salt']].forEach(function (x, k) {
      if (k === 2) add(b, sub(t('Nutrition per 100 g/ml, or per piece (optional)')));
      fields[x[0]] = numIn(g[x[0]]);
      add(b, h('div', { class: 'row', style: 'margin-top:6px' }, h('span', { class: 'grow' }, t(x[1])), fields[x[0]]));
    });
    add(b, sub(t('Contains / is')));
    var fl = h('div', { class: 'wrapflex' }), FL = [['M', 'Meat'], ['H', 'Honey']].concat(ALLERGY, DONTEAT);
    function drawFl() { fl.innerHTML = ''; FL.forEach(function (x) { add(fl, chip(t(x[1]), g.flags.indexOf(x[0]) >= 0, function () { g.flags = g.flags.indexOf(x[0]) >= 0 ? g.flags.replace(x[0], '') : g.flags + x[0]; drawFl(); })); }); }
    drawFl(); add(b, fl);
    sheet(edit ? t('Edit ingredient') : t('New ingredient'), b, t('Save'), function () {
      var n = nm.value.trim(); if (!n) { toast(t('Give it a name')); return false; }
      g.name = n; g.nameIt = it.value.trim() || n;
      Object.keys(fields).forEach(function (k) { g[k] = Math.max(0, parseFloat(fields[k].value) || 0); });
      if (!(g.pack > 0)) g.pack = g.unit === 'pc' ? 1 : 500;
      g.fv = g.cat === 'Produce' ? (g.unit === 'pc' ? 80 : 100) : 0;
      if (!g.id) {
        var base = 'c_' + B.norm(n).replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '').slice(0, 30) || 'c_item', id = base, k = 2;
        while (B.ING[id]) id = base + '_' + k++;
        g.id = id;
      }
      state.tables.custom_ingredients = T('custom_ingredients').filter(function (x) { return x.id !== g.id; });
      var o = {}; ['id', 'name', 'nameIt', 'cat', 'unit', 'flags', 'pack', 'price', 'kcal', 'prot', 'carb', 'fat', 'fibre', 'sugar', 'salt', 'fv'].forEach(function (k) { o[k] = g[k]; });
      T('custom_ingredients').push({ id: g.id, json: JSON.stringify(o) });
      save(); applyIngredients(); loadCustom();
      if (done) done(B.ING[g.id]); else rerender();
    });
  }

  /* ======================= SHOP ======================= */
  function activeStore() { var st = B.store(S.activeStore); if (st && B.has(S.stores, st.id)) return st; return S.stores.length ? B.store(S.stores[0]) : null; }
  function renderShop(w) {
    setTitle(t('Shopping list'), plan ? iconBtn('share', t('Share the list'), function () { shareText(listText()); }) : null);
    if (!plan) { add(w, h('div', { class: 'card empty' }, h('b', null, t('No plan yet')), sub(t('The list is made from the meals in your plan.')), btn(t('Plan my week'), function () { go('plan'); newWeek(); }, 'primary wide'))); return; }
    var lines = B.buildList(S, plan), ck = checked(), act = activeStore(), waste = oftenWasted();
    if (S.bulkStaples) lines = lines.map(function (l) { return B.STAPLE_CATS.indexOf(l.ing.cat) >= 0 ? B.weeks(l, 4) : l; });
    var buyLines = lines.filter(function (l) { return !l.covered; }), covered = lines.filter(function (l) { return l.covered; });
    var toBuy = buyLines.filter(function (l) { return ck.indexOf(l.ing.id) < 0; }), inTrolley = buyLines.filter(function (l) { return ck.indexOf(l.ing.id) >= 0; });
    var extras = T('extras').slice().sort(function (a, b) { return a.pos - b.pos; }), xBuy = extras.filter(function (x) { return ck.indexOf('x:' + x.text) < 0; }), xGot = extras.filter(function (x) { return ck.indexOf('x:' + x.text) >= 0; });
    var two = h('div', { class: 'two' }), left = h('div'), right = wide() ? h('div') : left;
    add(w, two); add(two, left); if (right !== left) add(two, right);

    // add anything
    var inp = h('input', { type: 'text', placeholder: t('Add something: coffee, cat food…'), enterkeyhint: 'done' });
    function addExtra() { var v = inp.value.trim(); if (!v) return; if (!extras.some(function (x) { return x.text === v; })) T('extras').push({ pos: extras.length ? extras[extras.length - 1].pos + 1 : 0, text: v }); setChecked('x:' + v, false); save(); render(); var n = document.querySelector('.quickadd input'); if (n) n.focus(); }
    inp.addEventListener('keydown', function (e) { if (e.key === 'Enter') addExtra(); });
    add(left, h('div', { class: 'row quickadd' }, inp, h('button', { class: 'btn primary', 'aria-label': t('Add'), onclick: addExtra }, ic('plus', 20))));

    // which days this list is for (Shopping window, same as Android)
    var today = Math.floor((Date.now() - plan.start) / 86400000), wins = [[0, 6, t('Whole week')], [0, 2, B.day(0).slice(0, 3) + '–' + B.day(2).slice(0, 3)], [3, 6, B.day(3).slice(0, 3) + '–' + B.day(6).slice(0, 3)]];
    if (today > 0 && today <= 6) wins.splice(1, 0, [today, 6, t('From today')]);
    var curWin = S.shopStart === plan.start ? [S.shopFrom, S.shopTo] : [0, 6], hit = false;
    add(left, h('div', { class: 'chiprow' }, wins.map(function (x) {
      var on = !hit && curWin[0] === x[0] && curWin[1] === x[1]; if (on) hit = true;
      return chip(x[2], on, function () { S.shopFrom = x[0]; S.shopTo = x[1]; S.shopStart = plan.start; saveSettings(); render(); });
    })));

    // how far along, what it costs, where
    var all = buyLines.length + extras.length, got = inTrolley.length + xGot.length, sc = card();
    add(sc, h('div', { class: 'row' }, h('div', { class: 'grow' }, h('b', { class: 'big' }, act ? '≈ ' + B.eur(B.total(S, buyLines, act)) : f('%d things', all)), sub(f('%d of %d in the trolley', got, all)))));
    add(sc, h('div', { class: 'bar', style: 'margin-top:8px' }, h('div', { style: 'width:' + (all ? got / all * 100 : 0) + '%' })));
    if (S.stores.length) {
      var cheapest = S.stores.map(B.store).filter(Boolean).sort(function (a, b) { return B.total(S, buyLines, a) - B.total(S, buyLines, b); })[0];
      add(sc, h('div', { class: 'chiprow in' }, S.stores.map(function (id) {
        var st = B.store(id); if (!st) return null;
        return chip(st.name + ' ' + B.eur(B.total(S, buyLines, st)) + (S.stores.length > 1 && cheapest && cheapest.id === id ? ' ✓' : ''), act && act.id === id, function () { S.activeStore = id; saveSettings(); render(); });
      })));
      if (S.stores.length > 1 && cheapest) add(sc, sub('✓ ' + f('Cheapest: %s', cheapest.name)));
      if (B.split(S, act)) {
        var tot = {}, order = [];
        buyLines.forEach(function (l) { var st = B.storeFor(S, l, act); if (!tot[st.id]) { tot[st.id] = 0; order.push(st); } tot[st.id] += B.cost(S, l, st); });
        add(sc, h('div', { class: 'ok', style: 'margin-top:6px' }, f('Split shop: %s', B.eur(order.reduce(function (s, st) { return s + tot[st.id]; }, 0)))), sub(order.map(function (st) { return st.name + ' ' + B.eur(tot[st.id]); }).join(' + ')));
      }
    } else add(sc, sub(t('Pick your shops to see prices and compare them.')), btn(t('Choose shops'), function () { go('settings', 'shops'); }, 'small'));
    add(right, sc);

    // the list, by aisle; your own additions first
    var listBox = left;
    if (xBuy.length) { add(listBox, h('div', { class: 'aisle' }, t('Your additions'))); var xc = card(); xBuy.forEach(function (x) { add(xc, extraRow(x, false)); }); add(listBox, xc); }
    var cat = null, lc = null;
    toBuy.forEach(function (l) {
      if (l.ing.cat !== cat) {
        cat = l.ing.cat;
        var at = B.split(S, act) ? B.storeFor(S, l, act) : null;
        add(listBox, h('div', { class: 'aisle' }, t(cat) + (at ? ' · ' + at.name : '')));
        lc = card(); add(listBox, lc);
      }
      add(lc, lineRow(l, false, act, waste));
    });
    if (!toBuy.length && !xBuy.length) add(listBox, h('div', { class: 'ok-banner' }, all ? t('Everything is in the trolley.') : t('Nothing to buy for these days.')));

    if (inTrolley.length || xGot.length) {
      var toMove = inTrolley.filter(function (l) { return ck.indexOf('moved:' + l.ing.id) < 0 && l.ing.cat !== 'Oils, Spices & Condiments'; }), tc = card();
      add(right, sec(f('In the trolley (%d)', got)));
      if (toMove.length) add(tc, ibtn('kitchen', f('Put %d items in the Kitchen', toMove.length), function () { moveToKitchen(toMove); }, 'primary wide'));
      if (act) add(tc, ibtn('receipt', t('What did I pay?'), function () { paid(buyLines, act); }, 'wide'));
      inTrolley.forEach(function (l) { add(tc, lineRow(l, true, act, waste)); });
      xGot.forEach(function (x) { add(tc, extraRow(x, true)); });
      add(right, tc);
    }
    if (covered.length) add(right, fold('covered', f('Already at home (%d)', covered.length), null, function (b) {
      covered.forEach(function (l) { add(b, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, B.name(l.ing)), sub(B.qty(l.fromFridge, l.ing.unit) + ' ' + t('needed')))); });
    }));
    if (S.stores.length) add(right, fold('shops', t('Shops, prices and receipts'), null, function (b) { shopTools(b, buyLines, act); }));
    add(right, h('p', { class: 'sub' }, t('Prices are rough estimates: typical Italian shelf prices adjusted by each chain\'s general price level. They are not live prices or current offers.')));
  }
  function receiptShops(buyLines, act) {
    var shops = [];
    if (act && B.split(S, act)) buyLines.forEach(function (l) { var st = B.storeFor(S, l, act); if (st && shops.indexOf(st) < 0) shops.push(st); });
    else if (act) shops.push(act);
    return shops;
  }
  function shopTools(b, buyLines, act) {
    add(b, h('div', { class: 'wrapflex' }, S.stores.length > 1 ? ibtn('shop', t('Split by aisle…'), splitSheet, 'small') : null,
      ibtn('pin', t('Nearest & cheapest'), function () { nearestShops(buyLines); }, 'small'),
      chip(t('Bulk staples (4 weeks)'), S.bulkStaples, function () { S.bulkStaples = !S.bulkStaples; saveSettings(); render(); })));
    // receipts: each belongs to one shop and is compared with that shop's part of the list; typed prices stay exact
    var recs = T('receipts').slice().sort(function (a, b) { return b.time - a.time; }), shops = receiptShops(buyLines, act), likely = 0, calibrated = false;
    shops.forEach(function (st) { var bk = B.basket(S, buyLines, act, st), rf = B.storeReceiptFactor(recs, st.id); if (rf !== 1) calibrated = true; likely += B.calibratedTotal(bk.known, bk.model, rf); });
    add(b, sec(t('Receipts')));
    if (calibrated) {
      if (shops.length === 1) { var pct = Math.round((B.storeReceiptFactor(recs, shops[0].id) - 1) * 100); add(b, sub(pct >= 0 ? f('Your receipts run %d%% above Basil\'s estimates.', pct) : f('Your receipts run %d%% below Basil\'s estimates.', -pct))); }
      else add(b, sub(t('Corrected shop by shop from your receipts.')));
      add(b, h('div', { class: 'ok' }, f('This list will likely cost about %s.', B.eur(likely))));
    } else add(b, sub(t('After shopping, note what you paid: Basil learns how close its estimates are.')));
    recs.slice(0, 5).forEach(function (x) {
      var st = B.store(x.store);
      add(b, h('div', { class: 'row' }, h('span', { class: 'grow sub' }, fmtDate(x.time) + ' · ' + (st ? st.name : x.store) + ' · ' + B.eur(x.actual) + '  (' + f('estimate %s', B.eur(x.estimate)) + ')'),
        iconBtn('trash', t('Delete this receipt?'), function () { // at once, with Undo (puts it back with the same time, so sync sees no change)
          state.tables.receipts = T('receipts').filter(function (y) { return y.time !== x.time; }); save(); render();
          toast(t('Receipt deleted'), function () { state.tables.receipts = T('receipts').filter(function (y) { return y.time !== x.time; }).concat([x]); save(); render(); });
        })));
    });
    add(b, ibtn('receipt', t('What did I pay?'), function () { paid(buyLines, act); }, 'small'));
  }
  function paid(buyLines, act) {
    var shops = receiptShops(buyLines, act);
    function askPaid(st) {
      var bk = B.basket(S, buyLines, act, st), est = bk.known + bk.model;
      var i = h('input', { type: 'number', inputmode: 'decimal', step: '0.01', placeholder: '€' });
      sheet(t('What did I pay?'), h('div', null, sub(f('Basil estimated %s at %s.', B.eur(est), st ? st.name : t('your shop'))), i), t('Save'), function () {
        var v = parseFloat(String(i.value).replace(',', '.'));
        if (!(v > 0 && v <= 5000)) { toast(t('Enter a number')); return false; }
        var tm = Date.now(); T('receipts').forEach(function (x) { if (x.time >= tm) tm = x.time + 1; });
        T('receipts').push({ time: tm, store: st ? st.id : '', estimate: Math.round(est * 100) / 100, actual: v, known_est: Math.round(bk.known * 100) / 100 }); save(); toast(t('Receipt saved')); render();
      });
      setTimeout(function () { i.focus(); }, 300);
    }
    if (shops.length <= 1) { askPaid(shops[0] || act || null); return; }
    choose(t('Which shop is this receipt from?'), shops.map(function (st) { var bk = B.basket(S, buyLines, act, st); return st.name + ' · ' + f('estimate %s', B.eur(bk.known + bk.model)); }), function (k) { askPaid(shops[k]); });
  }
  /** Tapping anywhere on the line ticks it: easier with one hand in a shop. Price and ⋯ have their own targets. */
  function tickRow(done, name, below, onTick, tail) {
    return h('div', { class: 'list-item row tick' + (done ? ' done' : ''), role: 'checkbox', 'aria-checked': String(done), tabindex: 0, onclick: function (e) { if (!e.target.closest('button')) onTick(); }, onkeydown: function (e) { if (e.target === e.currentTarget && (e.key === ' ' || e.key === 'Enter')) { e.preventDefault(); onTick(); } } },
      h('span', { class: 'box' }, done ? ic('check', 16) : null), h('div', { class: 'grow' }, h('div', { class: 'name' }, name), below), tail);
  }
  function lineRow(l, done, act, waste) {
    var st = B.storeFor(S, l, act), own = st && S._own[st.id + ':' + l.ing.id] != null;
    return tickRow(done, B.name(l.ing), [sub(B.buyText(l)), !done && waste.indexOf(l.ing.id) >= 0 ? h('div', { class: 'sub warntext' }, t('You often throw this away: buy a smaller pack or freeze some')) : null],
      function () { dropToast(); setChecked(l.ing.id, !done); render(); },
      [st ? h('button', { class: 'pricebtn' + (own ? ' own' : ''), 'aria-label': t('Price') + ' ' + B.name(l.ing), onclick: function () { askPrice(l, st); } }, (own ? '' : '≈') + B.eur(B.cost(S, l, st))) : null, iconBtn('more', t('More'), function () { lineMenu(l, st); })]);
  }
  function extraRow(x, done) {
    return tickRow(done, x.text, null, function () { dropToast(); setChecked('x:' + x.text, !done); render(); }, iconBtn('close', t('Remove'), function () {
      state.tables.extras = T('extras').filter(function (y) { return y !== x; }); setChecked('x:' + x.text, false); save(); render();
      toast(t('Removed'), function () { T('extras').push(x); if (done) setChecked('x:' + x.text, true); save(); render(); });
    }));
  }
  // thrown away twice or more in the last 60 days (Kitchen.oftenWasted on Android)
  function oftenWasted() { var since = Date.now() - 60 * B.DAY; return B.oftenWasted(T('waste').filter(function (x) { return x.time >= since; }), 2); }
  function lineMenu(l, st) {
    var opts = [{ icon: 'home', label: t('I always have this (pantry staple)') }, { icon: 'leaf', label: t('Use what I have first') }];
    if (st) opts.unshift({ icon: 'receipt', label: t('Set my price') });
    choose(B.name(l.ing), opts, function (i) {
      if (!st) i++;
      if (i === 0) { askPrice(l, st); return; }
      var list = i === 1 ? 'pantry' : 'useUp', id = l.ing.id;
      if (!B.has(S[list], id)) S[list].push(id); saveSettings(); render();
      toast(i === 1 ? t('Added to your staples') : t('Off the list: plans use what you have first'), function () { S[list] = S[list].filter(function (x) { return x !== id; }); saveSettings(); render(); });
    }, h('div', null, sub(B.packText(l)), sub(t('Used in') + ': ' + (l.usedIn || []).join(', '))));
  }
  function askPrice(l, st) {
    var i = numIn(S._own[st.id + ':' + l.ing.id] || '', 0.01);
    var pk = l.ing.unit === 'pc' ? (l.ing.pack > 1 ? t('pack of') + ' ' + B.qty(l.ing.pack, 'pc') : '1') : B.qty(l.ing.pack, l.ing.unit);
    sheet(B.name(l.ing) + ' · ' + st.name, h('div', null, sub(f('Price for one pack (%s) at %s', pk, st.name)), h('div', { class: 'row' }, h('span', { class: 'grow' }, '€'), i),
      btn(t('Use the estimate again'), function () { state.tables.own_prices = T('own_prices').filter(function (r) { return !(r.store === st.id && r.ing === l.ing.id); }); save(); refreshDerived(); render(); sheets[sheets.length - 1](); }, 'small')),
      t('Save'), function () {
        var v = parseFloat(String(i.value).replace(',', '.')); if (!(v >= 0)) return false;
        state.tables.own_prices = T('own_prices').filter(function (r) { return !(r.store === st.id && r.ing === l.ing.id); });
        T('own_prices').push({ store: st.id, ing: l.ing.id, price: v }); save(); refreshDerived(); render();
      });
    setTimeout(function () { i.focus(); }, 300);
  }
  function splitSheet() {
    var b = h('div');
    add(b, sub(t('Pick where you buy each aisle. Aisles left on “Main shop” follow the shop you tap above.')));
    S.catStore = S.catStore || {};
    B.CATS.forEach(function (c) {
      var row = h('div', { class: 'wrapflex' });
      function draw() {
        row.innerHTML = '';
        add(row, chip(t('Main shop'), !S.catStore[c], function () { delete S.catStore[c]; draw(); }));
        S.stores.forEach(function (id) { var st = B.store(id); add(row, chip(st.name, S.catStore[c] === id, function () { S.catStore[c] = id; draw(); })); });
      }
      draw();
      add(b, h('div', { style: 'margin-top:10px;font-weight:600' }, t(c)), row);
    });
    sheet(t('Split by aisle'), b, t('Done'), function () { saveSettings(); render(); });
  }
  function moveToKitchen(lines) {
    var b = h('div'), exp = {};
    add(b, sub(t('Add an expiry date if the pack shows one; otherwise Basil uses a rough guide.')));
    lines.forEach(function (l) {
      var d = h('input', { type: 'date', style: 'width:160px' });
      exp[l.ing.id] = d;
      add(b, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, B.name(l.ing) + ' · ' + B.qty(l.packs * l.ing.pack, l.ing.unit)), d));
    });
    sheet(f('Put %d items in the Kitchen', lines.length), b, t('Put away'), function () {
      snapshot();
      var fr = fridge(), now = Date.now();
      lines.forEach(function (l) {
        var q = l.packs * l.ing.pack, e = exp[l.ing.id].value ? new Date(exp[l.ing.id].value + 'T12:00').getTime() : 0;
        if (fr[l.ing.id]) { fr[l.ing.id].qty += q; fr[l.ing.id].added = now; if (e) fr[l.ing.id].expires = e; }
        else T('fridge').push({ id: l.ing.id, qty: q, added: now, expires: e });
        setChecked('moved:' + l.ing.id, true);
      });
      save(); refreshDerived(); render(); toast(f('%d items moved', lines.length), undo);
    });
  }
  function listText() {
    if (!plan) return '';
    var lines = B.buildList(S, plan).filter(function (l) { return !l.covered && checked().indexOf(l.ing.id) < 0; }), out = ['🛒 Basil'], cat = null;
    lines.forEach(function (l) { if (l.ing.cat !== cat) { cat = l.ing.cat; out.push('', t(cat)); } out.push('☐ ' + B.name(l.ing) + ' — ' + (l.ing.unit === 'pc' ? l.packs : l.packs + ' × ' + B.qty(l.ing.pack, l.ing.unit))); });
    T('extras').forEach(function (x) { if (checked().indexOf('x:' + x.text) < 0) out.push('☐ ' + x.text); });
    return out.join('\n');
  }
  function shareText(txt) {
    if (native({ type: 'share', text: txt })) return;
    if (navigator.share) navigator.share({ text: txt }).catch(function () { });
    else if (navigator.clipboard) navigator.clipboard.writeText(txt).then(function () { toast(t('Copied')); });
  }
  function nearestShops(lines) {
    if (!navigator.geolocation) { toast(t('Location isn\'t available here')); return; }
    if (!window.isSecureContext) { toast(t('Location needs the app opened over https')); return; }
    toast(t('Finding shops near you…'));
    navigator.geolocation.getCurrentPosition(function (pos) {
      var la = pos.coords.latitude, lo = pos.coords.longitude;
      fetch('https://overpass-api.de/api/interpreter', { method: 'POST', body: 'data=' + encodeURIComponent(B.overpassQuery(la, lo, 4000)), headers: { 'Content-Type': 'application/x-www-form-urlencoded' } })
        .then(function (r) { return r.json(); }).then(function (j) {
          var ranked = B.rankShops(j, la, lo, S, lines);
          if (!ranked.length) { toast(t('No known supermarket chains within 4 km')); return; }
          var b = h('div', null, sub(t('Estimated cost of this week\'s list, plus about €1 per km to get there.')));
          ranked.slice(0, 8).forEach(function (x, k) {
            add(b, h('div', { class: 'list-item' }, h('div', { class: 'row' }, h('b', { class: 'grow' }, (k === 0 ? '✓ ' : '') + x.name), h('span', { class: 'price' }, B.eur(x.total))),
              sub(x.km.toFixed(1) + ' km' + (x.address ? ' · ' + x.address : '')),
              h('a', { href: 'https://maps.apple.com/?daddr=' + x.lat + ',' + x.lon, target: '_blank', class: 'small' }, t('Directions'))));
          });
          sheet(t('Nearest & cheapest'), b);
        }).catch(function () { toast(t('Couldn\'t reach the map service. Check your connection.')); });
    }, function () { toast(t('Location permission was refused')); }, { enableHighAccuracy: false, timeout: 15000 });
  }

  /* ======================= KITCHEN ======================= */
  function levelName(l) { return l >= 3 ? t('Full') : l === 2 ? t('Half') : l === 1 ? t('Low') : t('Out'); }
  function thrownAway(r, g) {
    choose(f('Threw away %s', B.name(g).toLowerCase()), [f('All of it (%s)', B.qty(r.qty, g.unit)), t('About half')], function (i) {
      var q = i === 0 ? r.qty : (B.round(r.qty / 2, g.unit) || r.qty / 2), now = Date.now(), wt = T('waste');
      var tm = now; wt.forEach(function (x) { if (x.time >= tm) tm = x.time + 1; });
      var before = JSON.stringify(r), tmK = tm; // as it was, for Undo
      wt.push({ time: tm, ing: g.id, qty: q, reason: B.daysLeft(r, now) < 0 ? 'expired' : '' });
      if (i === 0 || r.qty - q <= 0) state.tables.fridge = T('fridge').filter(function (x) { return x.id !== r.id; }); else r.qty -= q;
      save(); refreshDerived(); render();
      toast(t('Noted'), function () {
        state.tables.waste = T('waste').filter(function (x) { return x.time !== tmK; });
        var back = JSON.parse(before), rest = T('fridge').filter(function (x) { return x.id !== back.id; }); rest.push(back); state.tables.fridge = rest;
        save(); refreshDerived(); render();
      });
    });
  }
  function renderKitchen(w) {
    setTitle(t('Kitchen'), [iconBtn('scan', t('Scan'), function () { scan('kitchen'); }), iconBtn('plus', t('Add food'), addFridgeItem)]);
    var now = Date.now(), items = T('fridge').filter(function (r) { return B.ING[r.id]; }).sort(function (a, b) { return B.useBy(a) - B.useBy(b); });
    var soon = items.filter(function (r) { return B.daysLeft(r, now) <= 2; }), rest = items.filter(function (r) { return soon.indexOf(r) < 0; });
    var two = h('div', { class: 'two' }), left = h('div'), right = h('div');
    add(w, two); add(two, left, right);
    if (!items.length) add(left, h('div', { class: 'card empty' }, h('b', null, t('Nothing in the kitchen yet')), sub(t('Things you put away from the shopping list show up here, and plans use them first.')), ibtn('plus', t('Add food'), addFridgeItem, 'primary small')));
    if (soon.length) {
      add(left, sec(f('Use soon (%d)', soon.length)));
      var sc = card(); soon.forEach(function (r) { add(sc, foodRow(r, now)); }); add(left, sc);
      var ideas = B.ideas(S, fridge(), now, 3);
      if (ideas.length) {
        add(left, sec(t('Cook with these')));
        add(left, card(ideas.map(function (x) {
          var uses = usesUp(x.r);
          return h('div', { class: 'list-item row tap', role: 'button', onclick: function (e) { if (!e.target.closest('button')) openRecipe(x.r.id); } }, thumb(x.r),
            h('div', { class: 'grow' }, h('div', { class: 'name' }, B.name(x.r)), h('div', { class: 'sub ok' }, f('Uses up: %s', uses.join(', '))), sub(f('%d of %d ingredients at home', x.st.have, x.st.total))),
            plan ? iconBtn('cal', t('Add to plan'), function () { addToPlan(x.r); }) : null);
        })));
      }
    }
    if (rest.length) {
      add(left, h('div', { class: 'row' }, h('h3', { class: 'grow' }, f('Fridge & cupboard (%d)', rest.length)), h('button', { class: 'linkbtn', onclick: function () { kitchenAudit(null); } }, ic('check', 16), t('Quick check'))));
      var c = card(); rest.forEach(function (r) { add(c, foodRow(r, now)); }); add(left, c);
      add(left, sub(t('Oils, spices and sauces show Full / Half / Low.') + ' ' + t('Use-by dates are rough guides for opened food. Always check the pack and trust your nose.')));
    }
    var fz = T('freezer').filter(function (x) { return x.portions > 0; });
    add(right, h('div', { class: 'row' }, h('h3', { class: 'grow' }, t('Freezer')), h('button', { class: 'linkbtn', onclick: function () { pickRecipe(t('What did you freeze?'), null, function (r) { T('freezer').push({ rid: r.id, portions: 2, added: Date.now() }); save(); render(); }); } }, ic('plus', 16), t('Add portions'))));
    var fc = card();
    if (!fz.length) add(fc, sub(t('Extra portions you freeze appear here; plans can use them on busy days.')));
    fz.forEach(function (x) {
      var r = B.BY_ID[x.rid];
      add(fc, h('div', { class: 'list-item row' }, h('span', { class: 'grow name' }, r ? B.name(r) : x.rid), stepper(x.portions, function (v) {
        var was = JSON.stringify(T('freezer')); x.portions = v; state.tables.freezer = T('freezer').filter(function (y) { return y.portions > 0; }); save(); render();
        if (!v) toast(t('Removed'), function () { state.tables.freezer = JSON.parse(was); save(); render(); });
      })));
    });
    add(right, fc);
    var wl = T('waste').filter(function (x) { return x.time >= now - 30 * B.DAY; });
    if (wl.length) add(right, fold('waste', t('Thrown away'), f('Thrown away in the last 30 days: %d items, about %s', wl.length, B.eur(B.wasteValue(wl))), function (b) {
      wl.slice().sort(function (x, y) { return y.time - x.time; }).slice(0, 12).forEach(function (x) { var g = B.ING[x.ing]; add(b, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, g ? B.name(g) : x.ing), sub((g ? B.qty(x.qty, g.unit) + ' · ' : '') + fmtDate(x.time)))); });
      var ow = B.oftenWasted(wl, 2).slice(0, 4).map(function (id) { return B.ING[id] ? B.name(B.ING[id]) : id; });
      if (ow.length) add(b, sub(f('Most often: %s', ow.join(', '))));
    }));
    var hist = T('history').slice().sort(function (a, b) { return b.time - a.time; }).filter(function (x) { return B.BY_ID[x.rid]; });
    if (hist.length) add(right, fold('history', t('Recently cooked'), B.name(B.BY_ID[hist[0].rid]) + ' · ' + fmtDate(hist[0].time), function (b) {
      hist.slice(0, 12).forEach(function (x) { add(b, h('div', { class: 'list-item row tap', role: 'button', onclick: function () { openRecipe(x.rid); } }, h('span', { class: 'grow' }, B.name(B.BY_ID[x.rid])), sub((x.stars ? '★'.repeat(x.stars) + ' · ' : '') + fmtDate(x.time)))); });
    }));
    var own = T('own_prices').filter(function (x) { return B.ING[x.ing] && B.store(x.store); });
    if (own.length) add(right, fold('prices', f('My prices (%d)', own.length), t('Prices you typed replace Basil\'s estimates.'), function (b) {
      own.forEach(function (x) {
        add(b, h('div', { class: 'list-item row' }, h('div', { class: 'grow' }, B.name(B.ING[x.ing]), sub(B.store(x.store).name)), h('b', null, B.eur(x.price)), iconBtn('close', t('Remove'), function () {
          state.tables.own_prices = T('own_prices').filter(function (y) { return y !== x; }); save(); refreshDerived(); render();
          toast(t('Removed'), function () { T('own_prices').push(x); save(); refreshDerived(); render(); });
        })));
      });
    }));
  }
  function stepper(v, onSet) {
    return h('div', { class: 'stepper' }, h('button', { 'aria-label': '−', onclick: function () { onSet(Math.max(0, v - 1)); } }, '−'), h('b', null, String(v)), h('button', { 'aria-label': '+', onclick: function () { onSet(v + 1); } }, '+'));
  }
  function foodRow(r, now) {
    var g = B.ING[r.id], dl = B.daysLeft(r, now), coarse = B.coarse(g);
    var when = dl < 0 ? t('past its use-by') : dl === 0 ? t('use today') : B.pl('days_left', dl, '%d day left', '%d days left');
    return h('div', { class: 'list-item row tap', role: 'button', onclick: function () { editFridge(r, g); } },
      h('div', { class: 'grow' }, h('div', { class: 'name' }, B.name(g), B.has(S.useUp, r.id) ? h('span', { class: 'tag' }, t('Use first')) : null), h('div', { class: 'sub' + (dl <= 1 ? ' warntext' : '') }, when)),
      h('span', { class: 'qty' }, coarse ? levelName(B.level(r, g)) : B.qty(r.qty, g.unit)), ic('next', 16));
  }
  function addFridgeItem() {
    pickIngredient(t('Add to the kitchen'), function (g) {
      askQty(g, g.pack, function (q) {
        var fr = fridge();
        if (fr[g.id]) fr[g.id].qty += q; else T('fridge').push({ id: g.id, qty: q, added: Date.now(), expires: 0 });
        save(); refreshDerived(); render(); toast(t('Added to the kitchen'));
      });
    });
  }
  function dropFood(r, msg, before) {
    before = before || JSON.stringify(r);
    state.tables.fridge = T('fridge').filter(function (x) { return x.id !== r.id; }); save(); refreshDerived(); render();
    toast(msg, function () { state.tables.fridge = T('fridge').filter(function (x) { return x.id !== r.id; }).concat([JSON.parse(before)]); save(); refreshDerived(); render(); });
  }
  /** One sheet for everything about a food: how much, use-by, use first, eaten up or thrown away. */
  function editFridge(r, g) {
    var coarse = B.coarse(g), lvl = coarse ? Math.max(1, B.level(r, g)) : 0, lvl0 = lvl, q = numIn(r.qty, g.unit === 'pc' ? 0.25 : 5), d = h('input', { type: 'date' }), use = h('input', { type: 'checkbox', checked: B.has(S.useUp, r.id) }), close;
    if (r.expires > 0) { var dt = new Date(r.expires); d.value = dt.getFullYear() + '-' + ('0' + (dt.getMonth() + 1)).slice(-2) + '-' + ('0' + dt.getDate()).slice(-2); }
    var lv = h('div', { class: 'wrapflex' });
    function drawLv() { lv.innerHTML = ''; [3, 2, 1].forEach(function (k) { add(lv, chip(levelName(k), lvl === k, function () { lvl = k; drawLv(); })); }); }
    drawLv();
    close = sheet(B.name(g), h('div', null, coarse ? lv : h('div', { class: 'row' }, h('span', { class: 'grow' }, t('Amount') + ' (' + g.unit + ')'), q),
      h('div', { class: 'row', style: 'margin-top:10px' }, h('span', { class: 'grow' }, t('Use by')), h('div', { style: 'width:170px' }, d)),
      h('label', { class: 'check' }, use, t('Use this up first in plans')),
      h('div', { class: 'wrapflex', style: 'margin-top:6px' }, ibtn('check', t('Finished'), function () { close(); dropFood(r, t('Removed')); }, 'small'), ibtn('trash', t('Threw it away'), function () { close(); thrownAway(r, g); }, 'warn small'))),
      t('Save'), function () {
        var v = parseFloat(q.value);
        if (coarse) { if (lvl !== lvl0) r.qty = Math.max(B.round(B.LEVEL_FRACTION[lvl] * g.pack, g.unit), g.unit === 'pc' ? 0.25 : 1); }
        else if (v === 0) { dropFood(r, t('Removed')); return; }
        else if (v > 0) r.qty = v;
        r.expires = d.value ? new Date(d.value + 'T12:00').getTime() : 0;
        S.useUp = S.useUp.filter(function (x) { return x !== r.id; }); if (use.checked) S.useUp.push(r.id);
        saveSettings(); save(); render();
      });
  }
  function kitchenAudit(after) {
    var choice = {}, b = h('div', null, sub(t('Is it still there? Anything you don\'t touch stays as it is.'))), doneFlag = false;
    T('fridge').slice().sort(function (a, b2) { return B.useBy(a) - B.useBy(b2); }).forEach(function (r) {
      var g = B.ING[r.id]; if (!g) return;
      var row = h('div', { class: 'wrapflex' });
      function draw() { row.innerHTML = ''; [t('Keep'), t('Half'), t('Gone')].forEach(function (lab, k) { add(row, chip(lab, (choice[r.id] || 0) === k, function () { choice[r.id] = k; draw(); })); }); }
      draw();
      add(b, h('div', { class: 'list-item' }, h('div', { class: 'row' }, h('b', { class: 'grow' }, B.name(g)), h('span', { class: 'sub' }, B.coarse(g) ? levelName(B.level(r, g)) : B.qty(r.qty, g.unit))), row));
    });
    sheet(t('Quick kitchen check'), b, t('Done'), function () {
      doneFlag = true;
      var n = 0;
      Object.keys(choice).forEach(function (id) {
        var k = choice[id]; if (!k) return; n++;
        if (k === 2) state.tables.fridge = T('fridge').filter(function (x) { return x.id !== id; });
        else { var r = fridge()[id], g = B.ING[id]; var q = B.round(r.qty / 2, g.unit); if (q <= 0) state.tables.fridge = T('fridge').filter(function (x) { return x.id !== id; }); else r.qty = q; }
      });
      setMeta('auditAt', Date.now()); save(); refreshDerived();
      toast(n ? f('%d items updated', n) : t('Kitchen checked'));
      if (after) after(); else render();
    }, { onClose: function () { if (!doneFlag && after) setTimeout(after, 0); } });
  }

  /* ======================= NUTRITION ======================= */
  var nday = null;
  function renderNutrition(w) {
    var day = nday || Date.now(), key = B.dayKey(day), isToday = key === B.dayKey(Date.now()), tg = B.targets(S), log = foodLog().filter(function (e) { return e.day === key; }).sort(function (a, b) { return a.time - b.time; });
    setTitle(t('Nutrition'));
    add(w, h('div', { class: 'row daynav' }, iconBtn('back', t('Previous day'), function () { nday = day - B.DAY; render(); }), h('button', { class: 'grow plainbtn', onclick: function () { nday = null; render(); } }, h('b', null, isToday ? t('Today') : fmtDate(day))),
      isToday ? h('span', { style: 'width:38px' }) : iconBtn('next', t('Next day'), function () { nday = B.dayKey(day + B.DAY) === B.dayKey(Date.now()) ? null : day + B.DAY; render(); })));
    var two = h('div', { class: 'two' }), left = h('div'), right = h('div');
    add(w, two); add(two, left, right);
    var n = B.nut(); log.forEach(function (e) { B.nadd(n, e, 1); });
    var bd = B.breakdown(S), week = weekAvg(day), gl = water(key);
    function bar(k, name, target, unit, limit) {
      var v = n[k], frac = v / target, salt = k === 'salt' ? 10 : 1;
      var label = k === 'fv' ? f('%s of %s portions', B.portions(v), B.portions(target)) : Math.round(v * salt) / salt + ' / ' + Math.round(target) + ' ' + unit;
      var b = h('div', { class: 'bar' }, h('div', { class: limit && frac > 1.05 ? 'over' : '', style: 'width:' + Math.min(100, frac * 100) + '%' }));
      if (week.days) add(b, h('i', { class: 'mark', style: 'left:' + Math.min(99, week.n[k] / target * 100) + '%' }));
      return h('div', { class: 'nbar' }, h('div', { class: 'row' }, h('span', { class: 'grow' }, t(name)), sub(label)), b);
    }
    var hero = card(h('div', { class: 'row' }, ring(n.kcal / tg.kcal, String(Math.round(n.kcal)), f('of %d', tg.kcal), true),
      h('div', { class: 'grow' }, bar('prot', 'Protein', tg.protMin, 'g'), bar('carb', 'Carbs', tg.carbHi, 'g', true), bar('fat', 'Fat', tg.fatHi, 'g', true))));
    add(hero, h('div', { class: 'row line' }, ic('drop', 20), h('span', { class: 'grow' }, t('Water') + ' · ' + gl + ' / ' + tg.water), stepper(gl, function (v) { setWater(key, v); render(); })));
    add(left, hero);
    add(left, fold('nutrients', t('All nutrients'), t('Fibre') + ' ' + Math.round(n.fibre) + ' g · ' + t('Salt') + ' ' + Math.round(n.salt * 10) / 10 + ' g · ' + f('%s portions fruit & veg', B.portions(n.fv)), function (b) {
      add(b, bar('fibre', 'Fibre', tg.fibreMin, 'g'), bar('sugar', 'Sugars', tg.sugarMax, 'g', true), bar('salt', 'Salt', tg.saltMax, 'g', true), bar('fv', 'Fruit & veg', tg.fvMin, 'g'));
      if (week.days) add(b, sub(f('Marks show your 7-day average (%d days logged).', week.days)));
      add(b, sub(bd.custom ? f('Your own target: %d kcal', bd.total) : t('Base') + ' ' + bd.base + (bd.goal ? (bd.goal > 0 ? ' + ' : ' − ') + t('Goal') + ' ' + Math.abs(bd.goal) : '') + ' = ' + bd.total + ' kcal'));
    }));
    // still on the plan for this day
    var d = plan && Math.round((B.mondayOf(day) - B.mondayOf(plan.start)) / B.DAY) === 0 ? (new Date(day).getDay() + 6) % 7 : -1;
    if (d >= 0) {
      var refs = loggedRefs(), todo = plan.days[d].filter(function (s) { return s.rid && B.BY_ID[s.rid] && !s.skip && !refs[slotRef(d, s)]; });
      if (todo.length) {
        add(left, sec(isToday ? t('Planned today') : t('Planned')));
        add(left, card(todo.map(function (s) {
          return h('div', { class: 'list-item row' }, h('div', { class: 'grow' }, h('div', { class: 'label' }, B.mealName(s.meal)), h('div', null, B.name(B.BY_ID[s.rid]))), ibtn('check', t('Eaten'), function () { snapshot(); logSlot(d, s, 1); render(); toast(t('Logged'), undo); }, 'small'));
        })));
      }
    }
    // log
    add(left, sec(t('Food log')));
    var lc = card();
    if (!log.length) add(lc, sub(t('Nothing logged for this day.')));
    log.forEach(function (e) {
      add(lc, h('div', { class: 'list-item row' }, h('div', { class: 'grow' }, h('div', null, e.name), sub(B.mealName(e.meal) + ' · ' + Math.round(e.kcal) + ' kcal · ' + Math.round(e.prot) + ' g ' + t('protein'))),
        iconBtn('close', t('Remove'), function () { state.tables.food_log = foodLog().filter(function (x) { return x !== e; }); save(); render(); toast(t('Removed'), function () { foodLog().push(e); save(); render(); }); })));
    });
    add(lc, h('div', { class: 'wrapflex', style: 'margin-top:10px' },
      ibtn('plus', t('Food'), function () { pickIngredient(t('Add food'), function (g) { askQty(g, g.unit === 'pc' ? 1 : 100, function (q) { chooseMeal(function (m) { addLog(logEntry(key, m, B.name(g) + ' · ' + B.qty(q, g.unit), g.id, B.ofIng(g, q))); render(); }); }); }); }, 'small'),
      ibtn('recipes', t('Recipe'), function () { pickRecipe(t('Add a recipe'), null, function (r) { eatenSheet(r, function (sv) { chooseMeal(function (m) { addLog(logEntry(key, m, B.name(r) + (sv !== 1 ? ' ×' + sv : ''), r.id, B.nadd(B.nut(), B.ofRecipe(r), sv))); render(); }); }); }); }, 'small'),
      ibtn('scan', t('Scan'), function () { scan('log', key); }, 'small'),
      ibtn('edit', t('Quick entry'), function () { quickEntry(key); }, 'small')));
    add(left, lc);
    var freq = B.frequent(foodLog(), B.dayKey(day - 30 * B.DAY), 6), yest = foodLog().filter(function (e) { return e.day === B.dayKey(day - B.DAY) && !(e.ref && e.ref.indexOf('plan:') === 0); });
    if (freq.length || yest.length) {
      var ql = h('div', { class: 'wrapflex' });
      freq.forEach(function (e) { add(ql, chip(e.name + ' · ' + Math.round(e.kcal), false, function () { var c = JSON.parse(JSON.stringify(e)); delete c.id; c.day = key; c.time = Date.now(); addLog(c); render(); toast(f('Logged %s', e.name)); })); });
      if (yest.length) add(ql, chip(f('Same as yesterday (%d)', yest.length), false, function () { yest.forEach(function (e, i) { var c = JSON.parse(JSON.stringify(e)); delete c.id; c.day = key; c.time = Date.now() + i; addLog(c); }); render(); }));
      add(left, sec(t('Log again with one tap')), ql);
    }
    // trends
    add(right, sec(t('Last 7 days')));
    var ch = h('div', { class: 'chart' });
    for (var i = 6; i >= 0; i--) {
      var k = B.dayKey(day - i * B.DAY), kc = foodLog().filter(function (e) { return e.day === k; }).reduce(function (s, e) { return s + e.kcal; }, 0);
      add(ch, h('div', { title: fmtDate(day - i * B.DAY) + ': ' + Math.round(kc) + ' kcal' }, h('span', null, kc ? String(Math.round(kc)) : ''), h('i', { class: kc > tg.kcal * 1.1 ? 'over' : kc ? '' : 'none', style: 'height:' + Math.min(100, kc / tg.kcal * 70) + '%' }), h('em', null, fmtDate(day - i * B.DAY, { weekday: 'narrow' }))));
    }
    var tc = card(ch);
    // adaptive estimate from 4 weeks of eating and weighing (same maths as Android)
    var now = Date.now(), from = now - 28 * B.DAY, fromKey = B.dayKey(from), todayKey = B.dayKey(now), dk = {};
    foodLog().forEach(function (e) { if (e.day >= fromKey && e.day < todayKey) dk[e.day] = (dk[e.day] || 0) + (+e.kcal || 0); });
    var ad = B.adaptiveTdee(dk, T('weights').filter(function (x) { return x.time >= from; }).sort(function (a, b) { return a.time - b.time; }));
    if (ad) {
      var target = B.adaptiveTarget(S, ad[0]);
      add(tc, h('div', { class: 'row line' }, h('span', { class: 'grow sub' }, f('From your log: you use about %d kcal a day (%d days logged, weight over %d days).', ad[0], ad[1], ad[2])),
        Math.abs(target - tg.kcal) >= 50 ? btn(f('Use %d', target), function () { S.kcalCustom = target; saveSettings(); toast(f('Daily target set to %d kcal (change it in Settings)', target)); render(); }, 'small') : null));
    }
    add(right, tc);
    var waterMap = {}; T('water').forEach(function (x) { waterMap[x.day] = x.glasses; });
    if (S.gapFlags) {
      var gp = B.gaps(foodLog(), waterMap, tg, day);
      if (gp.length) add(right, card(h('b', null, t('Worth a look')), gp.map(function (g) {
        var txt = { protein: 'Protein low', fibre: 'Fibre low', fv: 'Fruit & veg low', kcal_low: 'Eating well under your target', water: 'Water low' }[g.what];
        return h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, t(txt)), sub(f('%d of the last %d days', g.days, g.of)));
      })));
    }
    var ws = T('weights').slice().sort(function (a, b) { return a.time - b.time; });
    var wc = card(h('div', { class: 'row' }, h('div', { class: 'grow' }, h('b', null, t('Weight')), sub(ws.length ? ws[ws.length - 1].kg + ' kg · ' + fmtDate(ws[ws.length - 1].time) : t('Not logged yet'))), ibtn('plus', t('Log weight'), function () {
      var i = numIn(ws.length ? ws[ws.length - 1].kg : S.weightKg, 0.1);
      sheet(t('Log weight'), h('div', { class: 'row' }, h('span', { class: 'grow' }, 'kg'), i), t('Save'), function () { var v = parseFloat(i.value); if (!(v > 20 && v < 400)) { toast(t('Enter a number')); return false; } T('weights').push({ time: Date.now(), kg: v }); S.weightKg = Math.round(v); saveSettings(); save(); render(); });
    }, 'small')));
    if (ws.length > 1) {
      var last = ws.slice(-12), mn = Math.min.apply(null, last.map(function (x) { return x.kg; })) - 0.5, mx = Math.max.apply(null, last.map(function (x) { return x.kg; })) + 0.5;
      var pts = last.map(function (x, k) { return (4 + k / (last.length - 1) * 292) + ',' + (60 - (x.kg - mn) / (mx - mn) * 56); }).join(' ');
      add(wc, h('div', { html: '<svg viewBox="0 0 300 64" width="100%" height="64" preserveAspectRatio="none"><polyline points="' + pts + '" fill="none" stroke="currentColor" stroke-width="2.5" vector-effect="non-scaling-stroke" stroke-linejoin="round" style="color:var(--accent)"/></svg>' }));
    }
    add(right, wc);
  }
  function weekAvg(day) {
    var sum = B.nut(), days = 0;
    for (var i = 1; i <= 7; i++) {
      var k = B.dayKey(day - i * B.DAY), es = foodLog().filter(function (e) { return e.day === k; });
      if (es.length) { days++; es.forEach(function (e) { B.nadd(sum, e, 1); }); }
    }
    if (days) B.NUT_KEYS.forEach(function (k) { sum[k] /= days; });
    return { n: sum, days: days };
  }
  function chooseMeal(done) {
    var ms = ['B', 'A', 'L', 'E', 'D', 'X'];
    choose(t('Which meal?'), ms.map(B.mealName), function (i) { done(ms[i]); });
  }
  function quickEntry(key) {
    var nm = h('input', { type: 'text', placeholder: t('What was it?') }), fields = {}, b = h('div', null, nm);
    [['kcal', 'Energy (kcal)'], ['prot', 'Protein'], ['carb', 'Carbs'], ['fat', 'Fat'], ['fibre', 'Fibre']].forEach(function (x) { fields[x[0]] = numIn(''); add(b, h('div', { class: 'row', style: 'margin-top:6px' }, h('span', { class: 'grow' }, t(x[1])), fields[x[0]])); });
    sheet(t('Quick entry'), b, t('Next'), function () {
      var n = B.nut(); Object.keys(fields).forEach(function (k) { n[k] = parseFloat(fields[k].value) || 0; });
      if (!nm.value.trim() || !n.kcal) { toast(t('Add a name and the calories')); return false; }
      setTimeout(function () { chooseMeal(function (m) { addLog(logEntry(key, m, nm.value.trim(), '', n)); render(); }); }, 300);
    });
  }

  /* ======================= barcode scanning ======================= */
  function scan(purpose, key) {
    if (nativeBridge()) {
      // the app shell uses the iPhone's own barcode scanner and calls back with the code
      window.basilScanResult = function (code) { var c = B.normaliseCode(code); if (c) lookup(c, function (p) { afterScan(p, purpose, key); }); else if (code) toast(t('That isn\'t a valid barcode')); };
      if (native({ type: 'scan' })) return;
    }
    var b = h('div', { class: 'scan' }), typed = h('input', { type: 'text', inputmode: 'numeric', placeholder: t('Or type the barcode number') }), stream = null, stopped = false, close;
    var video = h('video', { playsinline: true, autoplay: true, muted: true });
    var status = sub(t('Point the camera at the barcode, about 15 cm away.'));
    var canUse = window.isSecureContext && navigator.mediaDevices && navigator.mediaDevices.getUserMedia;
    if (canUse) add(b, video, status); else add(b, h('div', { class: 'banner' }, t('The camera needs the app opened over https. You can still type the number.')));
    add(b, h('div', { class: 'row', style: 'margin-top:10px' }, typed, btn(t('Look up'), function () { var c = B.normaliseCode(typed.value); if (!c) { toast(t('That isn\'t a valid barcode')); return; } found(c); }, 'small')));
    function stop() { stopped = true; if (stream) stream.getTracks().forEach(function (tr) { tr.stop(); }); }
    close = sheet(t('Scan a barcode'), b, null, null, { onClose: stop });
    function found(code) { stop(); close(); lookup(code, function (p) { afterScan(p, purpose, key); }); }
    if (!canUse) return;
    navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment', width: { ideal: 1280 } }, audio: false }).then(function (s) {
      stream = s; video.srcObject = s;
      var cv = document.createElement('canvas'), cx = cv.getContext('2d', { willReadFrequently: true }), last = null;
      function frame() {
        if (stopped) return;
        if (video.videoWidth) {
          var W = 640, H = Math.round(video.videoHeight / video.videoWidth * W);
          cv.width = W; cv.height = H; cx.drawImage(video, 0, 0, W, H);
          var px = cx.getImageData(0, 0, W, H).data, y = new Uint8Array(W * H);
          for (var i = 0, j = 0; i < y.length; i++, j += 4) y[i] = (px[j] * 77 + px[j + 1] * 150 + px[j + 2] * 29) >> 8;
          var c = B.decodeImage(y, W, H);
          if (c && c === last) { found(c.length === 12 ? '0' + c : c); return; }
          last = c;
        }
        setTimeout(frame, 120);
      }
      video.addEventListener('playing', frame, { once: true });
    }).catch(function () { status.textContent = t('Camera permission was refused. Type the number instead.'); });
  }
  function lookup(code, done) {
    var cached = T('products').filter(function (p) { return p.code === code; })[0];
    if (cached) { try { var p = JSON.parse(cached.json); p.ing = cached.ing || p.ing; return done(p); } catch (e) { /* refetch */ } }
    toast(t('Looking it up…'));
    fetch(B.offUrl(code)).then(function (r) { return r.json(); }).then(function (j) {
      var p = B.parseOff(j, code);
      if (!p) { toast(t('Product not found in Open Food Facts')); return; }
      state.tables.products = T('products').filter(function (x) { return x.code !== code; });
      T('products').push({ code: code, name: p.name, brand: p.brand, json: JSON.stringify(p), ing: p.ing || null, fetched: Date.now() });
      save(); done(p);
    }).catch(function () { toast(t('No connection: Open Food Facts is online only')); });
  }
  function afterScan(p, purpose, key) {
    var g = p.ing ? B.ING[p.ing] : null;
    if (purpose === 'log') {
      var grams = numIn(p.servingG || 100, 5);
      sheet(p.name + (p.brand ? ' · ' + p.brand : ''), h('div', null, p.hasNutrition ? sub(f('%d kcal per 100 g', Math.round(p.per100.kcal))) : h('div', { class: 'banner' }, t('No nutrition data for this product.')),
        h('div', { class: 'row', style: 'margin-top:8px' }, h('span', { class: 'grow' }, t('Amount') + ' (g/ml)'), grams)), t('Log it'), function () {
        var q = parseFloat(grams.value) || 100, n = B.nadd(B.nut(), p.per100, q / 100);
        if (g && g.fv && g.unit !== 'pc') n.fv = q * g.fv / 100;
        setTimeout(function () { chooseMeal(function (m) { addLog(logEntry(key, m, p.name + ' · ' + Math.round(q) + ' g', 'off:' + p.code, n)); render(); }); }, 300);
      });
      return;
    }
    function toKitchen(ing) {
      askQty(ing, ing.pack, function (q) { var fr = fridge(); if (fr[ing.id]) fr[ing.id].qty += q; else T('fridge').push({ id: ing.id, qty: q, added: Date.now(), expires: 0 }); save(); refreshDerived(); render(); toast(t('Added to the kitchen')); });
    }
    if (g) confirmSheet(p.name, f('Add it to the kitchen as %s?', B.name(g)), t('Add'), function () { toKitchen(g); });
    else pickIngredient(f('Which ingredient is %s?', p.name), function (ing) { var row = T('products').filter(function (x) { return x.code === p.code; })[0]; if (row) row.ing = ing.id; save(); toKitchen(ing); });
  }

  /* ======================= SETTINGS ======================= */
  var DIETS = [['omnivore', 'Everything'], ['pescatarian', 'Pescatarian'], ['vegetarian', 'Vegetarian'], ['vegan', 'Vegan']];
  var ALLERGY = [['G', 'Gluten'], ['D', 'Dairy / lactose'], ['E', 'Eggs'], ['K', 'Peanuts'], ['N', 'Tree nuts'], ['Z', 'Sesame'], ['Y', 'Soy'], ['F', 'Fish & seafood'], ['S', 'Shellfish & molluscs'], ['C', 'Celery']];
  var DONTEAT = [['P', 'Pork'], ['B', 'Beef'], ['O', 'Onion & garlic'], ['U', 'Mushrooms'], ['T', 'Nightshades'], ['X', 'Spicy food']];
  var RELIGION = [['halal', 'Halal-friendly'], ['kosher', 'Kosher-style']], STYLES = [['lowcarb', 'Low-carb'], ['light', 'Lighter meals'], ['protein', 'High-protein']];
  function toggleIn(arr, v) { var i = arr.indexOf(v); if (i >= 0) arr.splice(i, 1); else arr.push(v); }
  function chips(container, list, isOn, onTap) { add(container, h('div', { class: 'wrapflex' }, list.map(function (x) { return chip(t(x[1]), isOn(x[0]), function () { onTap(x[0]); saveSettings(); render(); }); }))); }
  function toggleRow(label, key, help) {
    var cb = h('input', { type: 'checkbox', checked: !!S[key] });
    cb.addEventListener('change', function () { S[key] = cb.checked; saveSettings(); render(); });
    return h('label', { class: 'check' }, cb, h('div', { class: 'grow' }, t(label), help ? sub(t(help)) : null));
  }
  function numRow(label, key, step, min, max) {
    if (max <= 14) return h('div', { class: 'row numrow' }, h('span', { class: 'grow' }, t(label)), stepper(S[key], function (v) { S[key] = Math.max(min, Math.min(max, v)); saveSettings(); render(); }));
    var i = numIn(S[key], step, function (v) { if (isFinite(v)) { S[key] = Math.max(min, Math.min(max, Math.round(v))); saveSettings(); render(); } });
    return h('div', { class: 'row numrow' }, h('span', { class: 'grow' }, t(label)), i);
  }
  function dietSection(w) {
    var c = card();
    add(c, h('b', null, t('Diet'))); chips(c, DIETS, function (k) { return S.diet === k; }, function (k) { S.diet = k; });
    add(c, h('b', { style: 'display:block;margin-top:12px' }, t('Allergies & intolerances'))); chips(c, ALLERGY, function (k) { return B.has(S.excl, k); }, function (k) { toggleIn(S.excl, k); });
    add(c, h('b', { style: 'display:block;margin-top:12px' }, t('Things I don\'t eat'))); chips(c, DONTEAT, function (k) { return B.has(S.excl, k); }, function (k) { toggleIn(S.excl, k); });
    add(c, h('b', { style: 'display:block;margin-top:12px' }, t('Religious'))); chips(c, RELIGION, function (k) { return B.has(S.religion, k); }, function (k) { toggleIn(S.religion, k); });
    add(c, h('b', { style: 'display:block;margin-top:12px' }, t('Eating style'))); chips(c, STYLES, function (k) { return B.has(S.style, k); }, function (k) { toggleIn(S.style, k); });
    add(w, c);
  }
  function householdSection(w) {
    var c = card();
    add(c, numRow('People', 'people', 1, 1, 12));
    add(c, h('b', null, t('Meals to plan')));
    chips(c, [['breakfast', 'Breakfast'], ['snackMorning', 'Morning snack'], ['lunch', 'Lunch'], ['snackEvening', 'Evening snack'], ['dinner', 'Dinner']], function (k) { return !!S[k]; }, function (k) { S[k] = !S[k]; });
    add(c, numRow('Weekday cooking time limit (min, 0 = none)', 'weekdayMax', 5, 0, 240));
    add(w, c);
  }
  function workSection(w) {
    var c = card(h('b', null, t('Work lunches')), sub(t('On these days lunch is packed.')));
    add(c, h('div', { class: 'wrapflex', style: 'margin-top:6px' }, [0, 1, 2, 3, 4, 5, 6].map(function (d) {
      return chip(B.day(d).slice(0, 3), B.has(S.workDays, d), function () { toggleIn(S.workDays, d); S.workDays.sort(); saveSettings(); render(); });
    })));
    if (S.workDays.length) {
      add(c, numRow('Packed lunches per work day (0 = buy lunch)', 'workLunches', 1, 0, 6));
      add(c, toggleRow('No microwave at work', 'workCold', 'Only dishes that are good cold.'));
      add(c, toggleRow('Cook extra at dinner for the next day\'s lunch', 'leftovers'));
      add(c, toggleRow('Batch-cook work lunches', 'batch', 'One dish covers 2–3 work days.'));
    }
    add(w, c);
  }
  function shopsSection(w) {
    var c = card(sub(t('Prices use each chain\'s general price level.')));
    add(c, h('div', { class: 'wrapflex', style: 'margin-top:6px' }, B.STORES.map(function (st) {
      return chip(st.name, B.has(S.stores, st.id), function () { toggleIn(S.stores, st.id); saveSettings(); render(); });
    })));
    add(w, c);
  }
  /* Settings: a short list of topics, each on its own page (side by side when unfolded). */
  function onOff(v) { return v ? t('On') : t('Off'); }
  function dietLine() {
    var out = [t(DIETS.filter(function (x) { return x[0] === S.diet; }).concat([DIETS[0]])[0][1])];
    ALLERGY.concat(DONTEAT).forEach(function (x) { if (B.has(S.excl, x[0])) out.push(t('no') + ' ' + t(x[1]).toLowerCase()); });
    RELIGION.forEach(function (x) { if (B.has(S.religion, x[0])) out.push(t(x[1])); });
    return out.join(' · ');
  }
  var TOPICS = [
    ['diet', 'leaf', 'Diet & allergies', dietLine, setDiet],
    ['week', 'people', 'Household & meals', function () { return S.people + ' ' + (S.people === 1 ? t('person') : t('people')) + (S.workDays.length ? ' · ' + t('Work lunches') + ': ' + S.workDays.map(function (d) { return B.day(d).slice(0, 3); }).join(', ') : ''); }, function (w) { householdSection(w); workSection(w); }],
    ['taste', 'heart', 'Taste & planning', function () { return [S.budget ? t('Budget mode') : '', S.seasonal ? t('Seasonal produce') : '', S.balanced ? t('Balanced suggestions') : ''].filter(Boolean).join(' · ') || t('Cuisines, dislikes, how weeks are planned'); }, setTaste],
    ['goals', 'goal', 'You & your goals', function () { return f('%d kcal a day', B.targets(S).kcal); }, setGoals],
    ['shops', 'shop', 'Shops, aisles & staples', function () { return S.stores.map(function (id) { var st = B.store(id); return st ? st.name : ''; }).filter(Boolean).join(', ') || t('No shops yet'); }, setShops],
    ['foods', 'box', 'My ingredients', function () { var n = T('custom_ingredients').length; return n ? String(n) : t('Foods Basil doesn\'t know yet'); }, setFoods],
    ['remind', 'bell', 'Reminders', function () { return onOff(S.remindPrep || S.remindDinner || S.remindLead); }, setReminders],
    ['data', 'sync', 'Sync & backup', function () { if (meta('syncConflict') === '1') return t('Waiting for your choice'); var l = Math.max(+meta('syncAt') || 0, +meta('backupAt') || 0); return l ? f('Last saved elsewhere: %s', fmtDate(l)) : t('No copy outside this iPhone yet'); }, setData],
    ['look', 'palette', 'Language & look', function () { return (S.lang === 'auto' ? t('Automatic') : S.lang === 'it' ? 'Italiano' : 'English') + ' · ' + t(ACCENT_NAMES[S.accent || 0]); }, setLook],
    ['about', 'info', 'About', function () { return 'Basil ' + BASIL_VERSION; }, setAbout]
  ];
  function renderSettings(w) {
    var two = wide(), cur = setPage || (two ? 'diet' : null), tp = TOPICS.filter(function (x) { return x[0] === cur; })[0];
    setTitle(!two && tp ? t(tp[2]) : t('Settings'), null, function () { if (!two && setPage) { setPage = null; render(); document.getElementById('main').scrollTop = 0; } else go(prevTab); });
    function list(host) {
      add(host, card(TOPICS.map(function (x) {
        return h('div', { class: 'list-item row tap' + (two && x[0] === cur ? ' sel' : ''), role: 'button', 'data-topic': x[0], onclick: function () { setPage = x[0]; render(); document.getElementById('main').scrollTop = 0; } },
          h('span', { class: 'setic' }, ic(x[1], 20)), h('div', { class: 'grow' }, h('div', { class: 'name' }, t(x[2])), h('div', { class: 'sub one' }, x[3]())), ic('next', 16));
      })));
    }
    if (two) {
      var g = h('div', { class: 'two set' }), l = h('div'), r = h('div');
      add(w, g); add(g, l, r); list(l); add(r, h('h2', null, t(tp[2]))); tp[4](r);
    } else if (tp) tp[4](w); else list(w);
  }
  function setLook(w) {
    add(w, sec(t('Language')), languageChips());
    add(w, sec(t('Theme')), h('div', { class: 'wrapflex' }, [['system', 'System'], ['light', 'Light'], ['dark', 'Dark']].map(function (l) { return chip(t(l[1]), S.theme === l[0], function () { S.theme = l[0]; saveSettings(); render(); }); })));
    add(w, sec(t('Colour')), h('div', { class: 'wrapflex' }, ACCENTS.map(function (col, k) { return h('button', { class: 'chip swatch' + (S.accent === k ? ' on' : ''), onclick: function () { S.accent = k; saveSettings(); render(); } }, h('i', { style: 'background:' + col }), t(ACCENT_NAMES[k])); })));
  }
  function setDiet(w) {
    dietSection(w);
    add(w, card(h('b', null, t('Never use')), sub(t('Ingredients you dislike: no recipe with them is planned.')),
      h('div', { class: 'wrapflex', style: 'margin-top:8px' }, S.dislikes.map(function (id) { return chip((B.ING[id] ? B.name(B.ING[id]) : id) + ' ✕', false, function () { toggleIn(S.dislikes, id); saveSettings(); render(); }); }),
        ibtn('plus', t('Add'), function () { pickIngredient(t('Never use'), function (g) { if (!B.has(S.dislikes, g.id)) S.dislikes.push(g.id); saveSettings(); render(); }); }, 'small'))));
  }
  function setTaste(w) {
    var mc = card();
    add(mc, numRow('Vegetarian days per week', 'veggieDays', 1, 0, 7), numRow('Fish meals per week', 'fishPerWeek', 1, 0, 14), toggleRow('I love spicy food', 'loveSpicy'));
    add(w, mc);
    var pc = card();
    add(pc, toggleRow('Balanced suggestions', 'balanced', 'Balance each day\'s calories, protein, carbs, fat, fibre and veg.'));
    add(pc, toggleRow('Plan from what\'s in the kitchen', 'planFromFridge'));
    add(pc, toggleRow('Seasonal produce', 'seasonal', 'Favour fruit and veg in season in Italy.'));
    add(pc, toggleRow('Budget mode', 'budget', 'Favour cheaper recipes.'));
    add(pc, toggleRow('Prefer ingredients that keep', 'keepsWell', 'Tins, grains and frozen food.'));
    add(w, pc);
    var cuisines = []; B.RECIPES.forEach(function (r) { if (!r.custom && !r.ready && cuisines.indexOf(r.cuisine) < 0) cuisines.push(r.cuisine); }); cuisines.sort();
    add(w, card(h('b', null, t('Cuisines')), sub(t('Tap once to love, twice to avoid.')), h('div', { class: 'wrapflex', style: 'margin-top:8px' }, cuisines.map(function (cu) {
      var love = B.has(S.cuisinesLove, cu), avoid = B.has(S.cuisinesAvoid, cu);
      return h('button', { class: 'chip' + (love ? ' on' : ''), style: avoid ? 'text-decoration:line-through;opacity:.6' : '', onclick: function () {
        if (love) { toggleIn(S.cuisinesLove, cu); S.cuisinesAvoid.push(cu); } else if (avoid) toggleIn(S.cuisinesAvoid, cu); else S.cuisinesLove.push(cu);
        saveSettings(); render();
      } }, (love ? '♥ ' : '') + t(cu));
    }))));
    if (S.hidden.length) add(w, card(h('b', null, t('Hidden recipes')), sub(t('Tap one to have it planned again.')), h('div', { class: 'wrapflex', style: 'margin-top:8px' }, S.hidden.map(function (id) { var r = B.BY_ID[id]; return chip((r ? B.name(r) : id) + ' ✕', false, function () { toggleIn(S.hidden, id); saveSettings(); render(); }); }))));
  }
  function setGoals(w) {
    var fc = card();
    add(fc, h('div', { class: 'wrapflex' }, [['f', 'Female'], ['m', 'Male'], ['x', 'Prefer not to say']].map(function (x) { return chip(t(x[1]), S.sex === x[0], function () { S.sex = x[0]; saveSettings(); render(); }); })));
    add(fc, numRow('Age', 'age', 1, 14, 100), numRow('Height (cm)', 'heightCm', 1, 120, 230), numRow('Weight (kg)', 'weightKg', 1, 30, 300));
    add(w, fc);
    function group(title, list, on, set) { add(w, sec(t(title)), h('div', { class: 'wrapflex' }, list.map(function (x) { return chip(t(x[1]), on(x[0]), function () { set(x[0]); saveSettings(); render(); }); }))); }
    group('Activity', [[0, 'Sedentary'], [1, 'Lightly active'], [2, 'Active'], [3, 'Very active']], function (k) { return S.activity === k; }, function (k) { S.activity = k; });
    group('Goal', [['keep', 'Keep my weight'], ['lose', 'Lose weight'], ['gain', 'Gain weight']], function (k) { return S.weightGoal === k; }, function (k) { S.weightGoal = k; });
    group('Gym', [['none', 'Off'], ['muscle', 'Build muscle'], ['cut', 'Cut']], function (k) { return S.fitness === k; }, function (k) { S.fitness = k; });
    add(w, card(numRow('Own calorie target (0 = estimate)', 'kcalCustom', 10, 0, 6000), sub(f('Estimated: %d kcal a day', B.estimateKcal(S))), toggleRow('Show recurring nutrient gaps', 'gapFlags')));
  }
  function setShops(w) {
    add(w, sec(t('Your shops'))); shopsSection(w);
    var stc = card(h('b', null, t('Pantry staples')), sub(t('Always at home, so never on the list.')));
    add(stc, h('div', { class: 'wrapflex', style: 'margin-top:8px' }, S.pantry.map(function (id) { var g = B.ING[id]; return chip((g ? B.name(g) : id) + ' ✕', false, function () { toggleIn(S.pantry, id); saveSettings(); render(); }); }),
      ibtn('plus', t('Add'), function () { pickIngredient(t('Pantry staples'), function (g) { if (!B.has(S.pantry, g.id)) S.pantry.push(g.id); saveSettings(); render(); }); }, 'small')));
    add(w, stc);
    add(w, fold('aisles', t('Aisle order'), t('The shopping list follows this order.'), function (ac) {
      var order = B.categoryOrder(S);
      order.forEach(function (c, k) {
        add(ac, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, t(c)),
          h('button', { class: 'btn small', 'aria-label': t('Move up') + ' ' + t(c), disabled: k === 0, onclick: function () { var o = order.slice(); o.splice(k - 1, 0, o.splice(k, 1)[0]); setAisles(o); } }, '↑'),
          h('button', { class: 'btn small', 'aria-label': t('Move down') + ' ' + t(c), disabled: k === order.length - 1, onclick: function () { var o = order.slice(); o.splice(k + 1, 0, o.splice(k, 1)[0]); setAisles(o); } }, '↓')));
      });
    }));
  }
  function setFoods(w) {
    var oc = card(sub(t('Things Basil doesn\'t know yet. They work everywhere: recipes, the shopping list, prices, allergens and nutrition.')));
    T('custom_ingredients').forEach(function (row) {
      var g = B.ING[row.id]; if (!g) return;
      add(oc, h('div', { class: 'list-item row tap', role: 'button', onclick: function (e) { if (!e.target.closest('button')) ingredientSheet(g, null, null); } }, h('span', { class: 'grow' }, B.name(g)), sub(B.qty(g.pack, g.unit) + ' · ' + B.eur(g.price)),
        iconBtn('trash', t('Delete'), function () { confirmSheet(t('Delete this ingredient?'), t('Recipes that use it will lose that line.'), t('Delete'), function () { state.tables.custom_ingredients = T('custom_ingredients').filter(function (x) { return x.id !== row.id; }); save(); applyIngredients(); loadCustom(); render(); }); })));
    });
    add(oc, ibtn('plus', t('Add an ingredient'), function () { ingredientSheet(null, '', function () { render(); }); }, 'small'));
    add(w, oc);
    var als = T('ingredient_aliases');
    if (als.length) add(w, card(h('b', null, t('Your links (tap to remove)')), als.map(function (a) {
      var g = B.ING[a.ing]; return h('div', { class: 'list-item tap', role: 'button', onclick: function () { state.tables.ingredient_aliases = als.filter(function (x) { return x !== a; }); save(); applyIngredients(); render(); } }, '“' + a.alias + '” → ' + (g ? B.name(g) : a.ing));
    })));
  }
  function setReminders(w) {
    var rc = card(sub(nativeBridge() ? t('Basil sends these as notifications.') : t('iPhone web apps can\'t send notifications, so Basil puts them in your Calendar instead, each with an alert. Add them again after you change the plan.')));
    function timeRow(label, flag, key) {
      var cb = h('input', { type: 'checkbox', checked: !!S[flag] }), tm = h('input', { type: 'time', style: 'width:110px', 'aria-label': t(label), value: ('0' + Math.floor(S[key] / 60)).slice(-2) + ':' + ('0' + S[key] % 60).slice(-2) });
      cb.addEventListener('change', function () { S[flag] = cb.checked; saveSettings(); scheduleNative(); });
      tm.addEventListener('change', function () { var m = /(\d+):(\d+)/.exec(tm.value); if (m) { S[key] = +m[1] * 60 + +m[2]; saveSettings(); scheduleNative(); } });
      return h('div', { class: 'row', style: 'margin:6px 0' }, h('label', { class: 'check grow' }, cb, t(label)), tm);
    }
    add(rc, timeRow('Evening: what\'s on tomorrow', 'remindPrep', 'prepTime'), timeRow('What\'s for dinner', 'remindDinner', 'dinnerTime'));
    var lc2 = h('input', { type: 'checkbox', checked: !!S.remindLead });
    lc2.addEventListener('change', function () { S.remindLead = lc2.checked; saveSettings(); scheduleNative(); });
    add(rc, h('label', { class: 'check' }, lc2, h('div', null, t('Advance prep (soaking, marinating, thawing)'), sub(t('8–12 hours ahead for overnight jobs, never between 23:00 and 07:00.')))));
    if (!nativeBridge()) add(rc, ibtn('cal', t('Add this week to Calendar'), exportCalendar, 'primary wide'));
    add(w, rc);
  }
  function setData(w) {
    var syc = card(h('b', null, t('Sync')), sub(t('Keeps Basil on this iPhone and on Android the same, through the Basil server on your computer (serve.py) over the hotspot or Wi-Fi. No cloud account.')));
    var last = +meta('syncAt') || 0;
    if (meta('syncConflict') === '1') add(syc, h('div', { class: 'banner' }, t('Both phones changed since the last sync. Tap Sync now to choose what to keep.')));
    add(syc, sub(last ? f('Last synced: %s', new Date(last).toLocaleString(B.it ? 'it-IT' : 'en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })) : t('Not synced yet.')));
    var auto = h('input', { type: 'checkbox', checked: !!(state.prefs.autoSync && state.prefs.autoSync.v) });
    auto.addEventListener('change', function () { state.prefs.autoSync = { t: 'bool', v: auto.checked }; save(); });
    add(syc, h('label', { class: 'check' }, auto, h('div', { class: 'grow' }, t('Sync by itself when the server is reachable'), sub(t('When Basil opens and when you leave it. If both phones changed, it waits for you.')))));
    add(syc, h('div', { class: 'wrapflex' }, ibtn('sync', t('Sync now'), function () { syncNow(false); }, 'primary small'), btn(t('How to set it up'), function () {
      sheet(t('Sync'), h('div', null,
        h('p', null, t('1. On the computer, start the Basil server (the same one used to install Basil).')),
        h('p', null, t('2. On Android: Basil → Settings → WebDAV, address http://<computer address>:8000/dav/ (the server prints it), user and password empty. Use Upload and Restore there.')),
        h('p', null, t('3. On this iPhone: open Basil while connected and tap Sync now.')),
        sub(t('The server keeps the last 20 versions in its sync/history folder, so nothing is lost if the wrong copy wins.'))));
    }, 'small')));
    add(w, syc);
    var bl = +meta('backupAt') || 0;
    add(w, card(h('b', null, t('Backup')), sub(t('One file with everything: plans, food log, kitchen, prices, recipes, your own ingredients and settings. The same file works in Basil on Android.')), bl ? sub(f('Last backup: %s', fmtDate(bl))) : null,
      h('div', { class: 'wrapflex', style: 'margin-top:10px' }, btn(t('Export backup'), exportBackup, 'small'), btn(t('Import backup'), importBackup, 'small'))));
    add(w, card(h('b', null, t('Reset Basil')), sub(t('Erases everything on this iPhone.')), h('div', { style: 'margin-top:10px' }, btn(t('Erase everything?'), function () { confirmSheet(t('Erase everything?'), t('This deletes all your data on this iPhone. Export a backup first if you want to keep it.'), t('Erase'), function () { state = { tables: {}, prefs: {} }; saveNow(); location.reload(); }); }, 'warn small'))));
  }
  function setAbout(w) {
    add(w, card(h('b', null, 'Basil ' + BASIL_VERSION + ' · ' + t('for iPhone')),
      h('p', { class: 'sub' }, standalone() ? '✓ ' + t('Installed on the Home Screen') : t('Not installed yet: in Safari tap Share → Add to Home Screen, or iOS may clear data you haven\'t used for a while.')),
      h('p', { class: 'sub' }, window.isSecureContext ? '✓ ' + t('Works offline') : t('Opened over plain http: offline use, camera and location need https (see the guide).')),
      h('p', { class: 'sub' }, t('Not available on iPhone: Health and Galaxy Watch sync and the home-screen widget.'))));
  }
  function exportCalendar() {
    var ev = B.reminders(S, plan, Date.now());
    if (!ev.length) { toast(plan ? t('Turn on a reminder above first') : t('Plan a week first')); return; }
    var txt = B.ics(ev, Date.now()), name = 'basil-week-' + B.dayKey(plan.start) + '.ics';
    // Safari shows "Add all to Calendar" for a calendar file it opens
    var url = URL.createObjectURL(new Blob([txt], { type: 'text/calendar' }));
    var a = h('a', { href: url, download: standalone() ? null : name, target: '_blank' });
    document.body.appendChild(a); a.click(); a.remove();
    toast(f(ev.length === 1 ? '%d reminder' : '%d reminders', ev.length));
  }
  /** In the iOS app shell: (re)schedule this week's reminders as notifications. */
  function scheduleNative() {
    if (!nativeBridge() || !S) return;
    native({ type: 'reminders', items: B.reminders(S, plan, Date.now()).map(function (e) { return { id: 'basil-rem-' + e.id, at: e.at, title: e.title, body: e.body }; }) });
  }
  function setAisles(o) { state.tables.aisle_order = T('aisle_order').filter(function (r) { return r.store; }).concat(o.map(function (c, i) { return { store: '', pos: i, cat: c }; })); save(); refreshDerived(); render(); }
  /** Once, in Safari only: Basil works best from the Home Screen (own window, and iOS keeps its data). */
  function installHint() {
    if (standalone() || nativeBridge() || !/iPhone|iPad|iPod/.test(navigator.userAgent)) return;
    try { if (localStorage.getItem('basil-a2hs')) return; localStorage.setItem('basil-a2hs', '1'); } catch (e) { return; }
    setTimeout(function () { toast(t('Tip: tap Share → Add to Home Screen so Basil opens like an app and iOS keeps your data.'), null); }, 2500);
  }
  function standalone() { return window.navigator.standalone === true || (window.matchMedia && matchMedia('(display-mode: standalone)').matches); }

  /** Export, optionally locked with a passphrase (same encryption as Basil on Android). Needs WebCrypto: https or the app shell. */
  function exportBackup() {
    if (!B.canEncrypt()) return writeBackup(null);
    var p1 = h('input', { type: 'password', placeholder: t('Passphrase'), autocomplete: 'new-password' }), p2 = h('input', { type: 'password', placeholder: t('Repeat passphrase'), autocomplete: 'new-password' });
    var close = sheet(t('Export backup'), h('div', null,
      sub(t('A passphrase encrypts the file, so it\'s safe to keep in the cloud or send to yourself. Without it the file can\'t be opened: Basil can\'t recover it.')), p1, p2,
      h('div', { class: 'wrapflex', style: 'margin-top:8px' }, btn(t('Without passphrase'), function () { close(); writeBackup(null); }, 'small'))),
      t('Encrypt and export'), function () {
        if (p1.value.length < 6) { toast(t('At least 6 characters')); return false; }
        if (p1.value !== p2.value) { toast(t('The two passphrases differ')); return false; }
        writeBackup(p1.value);
      });
  }
  function writeBackup(pass) {
    var root = backupRoot();
    var plain = JSON.stringify(root, null, 1);
    if (pass) { toast(t('Encrypting…')); return B.encryptBackup(plain, pass).then(function (enc) { shareBackup(enc, true); }, function () { toast(t('Couldn\'t encrypt here: open Basil over https or use the app.')); }); }
    shareBackup(plain, false);
  }
  function shareBackup(txt, locked) {
    setMeta('backupAt', Date.now());
    var name = 'basil-backup-' + B.dayKey(Date.now()) + (locked ? '-locked' : '') + '.json';
    if (native({ type: 'share', text: txt, filename: name })) return;
    var file = null;
    try { file = new File([txt], name, { type: 'application/json' }); } catch (e) { file = null; }
    if (file && navigator.canShare && navigator.canShare({ files: [file] })) { navigator.share({ files: [file], title: name }).catch(function () { }); return; }
    var a = h('a', { href: URL.createObjectURL(new Blob([txt], { type: 'application/json' })), download: name });
    document.body.appendChild(a); a.click(); a.remove();
  }
  function backupRoot() {
    var root = { app: 'Basil', format: 3, schema: 4, device: 'iPhone', appVersion: BASIL_VERSION, created: Date.now(), prefs: JSON.parse(JSON.stringify(state.prefs || {})), tables: {} };
    root.prefs.lang = { t: 'str', v: S.lang };
    B.TABLES.forEach(function (n) { if (n !== 'cache') root.tables[n] = T(n); });
    return root;
  }
  function applyBackup(root) {
    var keep = { syncEtag: meta('syncEtag'), syncHash: meta('syncHash') }, prefs = state.prefs || {};
    var tables = {};
    B.TABLES.forEach(function (n) { tables[n] = (root.tables[n] || []).slice(); });
    state = { tables: tables, prefs: root.prefs || {}, syncBase: state.syncBase };
    ['autoSync'].forEach(function (k) { if (prefs[k]) state.prefs[k] = prefs[k]; });
    // sync bookkeeping belongs to this phone, not to the data
    state.tables.meta = T('meta').filter(function (r) { return r.key !== 'syncEtag' && r.key !== 'syncHash'; });
    if (keep.syncEtag != null) state.tables.meta.push({ key: 'syncEtag', value: keep.syncEtag });
    if (keep.syncHash != null) state.tables.meta.push({ key: 'syncHash', value: keep.syncHash });
    saveNow();
    boot2();
  }

  /* ======================= sync over the hotspot (serve.py /dav/, same file as Basil on Android) ======================= */
  var SYNC_FILE = 'dav/basil-backup.json', syncBusy = false;
  function dataHash() {
    var txt = JSON.stringify(B.TABLES.filter(function (n) { return n !== 'cache'; }).map(function (n) {
      return n === 'meta' ? T(n).filter(function (r) { return ['syncEtag', 'syncHash', 'auditAt', 'backupAt', 'syncAt'].indexOf(r.key) < 0; }) : T(n);
    }));
    var h = 2166136261;
    for (var i = 0; i < txt.length; i++) { h ^= txt.charCodeAt(i); h = Math.imul(h, 16777619); }
    return (h >>> 0).toString(16) + ':' + txt.length;
  }
  function syncHeaders(extra) {
    var hd = extra || {}, pw = localStorage.getItem('basil-sync-pass');
    if (pw) hd.Authorization = 'Basic ' + btoa('basil:' + pw);
    return hd;
  }
  function syncFetch(url, opts) {
    opts = opts || {};
    opts.headers = syncHeaders(opts.headers);
    opts.cache = 'no-store';
    return fetch(url, opts).then(function (r) {
      if (r.status === 401) {
        return new Promise(function (res, rej) {
          var i = h('input', { type: 'password', placeholder: t('Sync password') });
          sheet(t('Sync password'), h('div', null, sub(t('The Basil server asks for the password it was started with.')), i), t('OK'), function () {
            localStorage.setItem('basil-sync-pass', i.value); syncFetch(url, opts).then(res, rej);
          }, { onClose: function () { rej(new Error('cancelled')); } });
        });
      }
      return r;
    });
  }
  // syncBase = the data as it was at the last sync on both sides: what the three-way merge compares against
  function syncSetMark(etag, tables) {
    state.syncBase = JSON.parse(JSON.stringify(tables || backupRoot().tables));
    setMeta('syncEtag', etag || ''); setMeta('syncHash', dataHash()); setMeta('syncAt', Date.now());
  }
  /** Both phones changed: merge record by record against syncBase. preferRemote = the other phone wins clashes. */
  function syncMerge(quiet, preferRemote) {
    return syncFetch(SYNC_FILE).then(function (r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      var etag = r.headers.get('ETag');
      return r.text().then(function (txt) {
        var remote = B.upgradeBackup(JSON.parse(txt), Date.now()), local = backupRoot().tables;
        var m = preferRemote ? B.mergeTables(state.syncBase || null, remote.tables, local) : B.mergeTables(state.syncBase || null, local, remote.tables);
        if (preferRemote) m.changedLocal = true;
        if (m.clashes.length && !preferRemote && quiet !== 'force') {
          if (quiet) { setMeta('syncConflict', '1'); render(false); return null; }
          return new Promise(function (res) {
            var areas = [];
            m.clashes.forEach(function (c) { var a = clashArea(c.split(':')[0]); if (areas.indexOf(a) < 0) areas.push(a); });
            choose(f('%d changes clash with %s', m.clashes.length, remote.device || t('another device')) + ' · ' + areas.join(', '),
              [t('Merge: this phone wins where both changed'), t('Merge: the other phone wins where both changed'), t('Keep this iPhone\'s data (replace the server copy)'), t('Keep the server copy (replace this iPhone\'s data)')], function (i) {
                setMeta('syncConflict', '');
                (i === 0 ? syncMerge('force', false) : i === 1 ? syncMerge(false, true) : i === 2 ? syncUpload(etag) : syncDownload()).then(res, res);
              });
          });
        }
        if (m.changedLocal) {
          try { localStorage.setItem('basil-before-sync', JSON.stringify({ tables: state.tables, prefs: state.prefs })); } catch (e) { /* too big: no undo */ }
          var root = backupRoot(); root.tables = m.tables; applyBackup(root);
        }
        var body = backupRoot();
        return syncFetch(SYNC_FILE, { method: 'PUT', headers: { 'Content-Type': 'application/json', 'If-Match': etag || '*' }, body: JSON.stringify(body) }).then(function (pr) {
          if (pr.status === 412) { syncBusy = false; return quiet ? null : syncNow(false); }
          if (!pr.ok) throw new Error('HTTP ' + pr.status);
          setMeta('syncConflict', '');
          syncSetMark(pr.headers.get('ETag'), body.tables);
          toast(t('Merged the changes from both phones'));
          render(false);
        });
      });
    });
  }
  function clashArea(tb) {
    if (tb === 'plan' || tb === 'past_plans') return t('Plan');
    if (['checked', 'extras', 'own_prices', 'aisle_order', 'receipts'].indexOf(tb) >= 0) return t('Shopping list');
    if (['fridge', 'freezer', 'waste'].indexOf(tb) >= 0) return t('Kitchen');
    if (['food_log', 'water', 'weights'].indexOf(tb) >= 0) return t('Nutrition');
    if (tb === 'meta') return t('Settings');
    return t('Recipes');
  }
  function syncUpload(ifMatch, quiet) {
    var hd = { 'Content-Type': 'application/json' };
    if (ifMatch) hd['If-Match'] = ifMatch; else hd['If-None-Match'] = '*';
    var root = backupRoot();
    return syncFetch(SYNC_FILE, { method: 'PUT', headers: hd, body: JSON.stringify(root) }).then(function (r) {
      if (r.status === 412) return syncNow(quiet);
      if (!r.ok) throw new Error('HTTP ' + r.status);
      syncSetMark(r.headers.get('ETag'), root.tables);
      if (!quiet) toast(t('Synced: your changes are on the Basil server'));
      render(false);
    });
  }
  function syncDownload(quiet) {
    return syncFetch(SYNC_FILE).then(function (r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      var etag = r.headers.get('ETag');
      return r.text().then(function (txt) {
        var root = B.upgradeBackup(JSON.parse(txt), Date.now());
        try { localStorage.setItem('basil-before-sync', JSON.stringify(state)); } catch (e) { /* too big: no undo */ }
        applyBackup(root);
        syncSetMark(etag, root.tables);
        toast(f('Synced: got the newer data from %s', root.device || t('another device')), localStorage.getItem('basil-before-sync') ? function () {
          var old = JSON.parse(localStorage.getItem('basil-before-sync')); state = old; saveNow(); boot2(); setMeta('syncHash', ''); toast(t('Undone'));
        } : null);
      });
    });
  }
  /** Decides like Basil on Android: upload if the server still has what this phone last saw, get theirs if only they
   * changed, ask if both changed. quiet = automatic run: never asks, a conflict waits for the user. */
  function syncNow(quiet) {
    if (syncBusy) return Promise.resolve();
    syncBusy = true;
    return syncFetch('dav/').then(function (r) {
      if (!r.ok) throw new Error('noserver');
      return r.json();
    }).then(function (info) {
      if (!info || !info.basil) throw new Error('noserver');
      if ((info.files || []).indexOf('basil-backup.json') < 0) return null; // nothing on the server yet
      return syncFetch(SYNC_FILE, { method: 'HEAD' });
    }).then(function (r) {
      var remote = !r || r.status === 404 ? '' : (r.headers.get('ETag') || '?'), last = meta('syncEtag') || '', changed = dataHash() !== (meta('syncHash') || '');
      syncBusy = false;
      if (!remote) return syncUpload(null, quiet);
      var same = B.beforeUpload(remote, last) === 0;
      if (same) return changed ? syncUpload(remote, quiet) : (quiet ? null : toast(t('Already in sync')));
      if (!changed && last) return syncDownload(quiet);
      if (state.syncBase || quiet) return syncMerge(quiet, false); // merge record by record; asks only about real clashes
      return new Promise(function (res) {
        choose(t('Both phones changed'), [t('Merge both phones\' changes'), t('Keep this iPhone\'s data (replace the server copy)'), t('Keep the server copy (replace this iPhone\'s data)'), t('Save this iPhone\'s data as a separate copy')], function (i) {
          setMeta('syncConflict', '');
          var name = 'dav/basil-conflict-iphone-' + B.dayKey(Date.now()) + '-' + Date.now() % 100000 + '.json';
          (i === 0 ? syncMerge(false, false) : i === 1 ? syncUpload(remote) : i === 2 ? syncDownload() :
            syncFetch(name, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(backupRoot()) }).then(function () { toast(f('Saved as %s', name.slice(4))); })).then(res, res);
        });
      });
    }).catch(function (e) {
      syncBusy = false;
      if (quiet || (e && e.message === 'cancelled')) return;
      // fetch() rejects with a TypeError when the computer can't be reached at all (off, asleep, other Wi-Fi)
      toast(e && e.message === 'noserver' ? t('Sync works when Basil was opened from the Basil server (serve.py) and it is running.')
        : e instanceof TypeError ? t('Can\'t reach the Basil server. Check that the computer is on, the server window is open and this iPhone is on the same Wi-Fi or hotspot.')
        : f('Sync failed: %s', e && e.message || e));
    });
  }

  function unlockBackup(enc) {
    if (!B.canEncrypt()) { toast(t('Couldn\'t encrypt here: open Basil over https or use the app.')); return; }
    var p = h('input', { type: 'password', placeholder: t('Passphrase'), autocomplete: 'current-password' });
    sheet(t('This backup is locked'), h('div', null, p), t('Open'), function () {
      toast(t('Unlocking…'));
      B.decryptBackup(enc, p.value).then(function (plain) {
        var root = B.upgradeBackup(JSON.parse(plain), Date.now());
        confirmSheet(t('Restore this backup?'), t('It replaces everything currently in Basil: settings, plan, list, notes and your recipes.'), t('Restore'), function () { applyBackup(root); toast(t('Backup restored')); });
      }, function (e) { toast(e && e.message === 'wrongpass' ? t('Wrong passphrase') : t('This isn\'t a Basil backup file')); });
    });
  }
  function importBackup() {
    var inp = h('input', { type: 'file', accept: '.json,application/json,text/plain' });
    inp.addEventListener('change', function () {
      var fl = inp.files && inp.files[0]; if (!fl) return;
      var rd = new FileReader();
      rd.onload = function () {
        try {
          if (B.isEncrypted(rd.result)) return unlockBackup(rd.result);
          var root = B.upgradeBackup(JSON.parse(rd.result), Date.now());
          confirmSheet(t('Restore this backup?'), t('It replaces everything currently in Basil: settings, plan, list, notes and your recipes.'), t('Restore'), function () {
            applyBackup(root); toast(t('Backup restored'));
          });
        } catch (e) { toast(t('This isn\'t a Basil backup file')); }
      };
      rd.readAsText(fl);
    });
    inp.click();
  }

  /* ======================= start ======================= */
  function fetchText(p) { return fetch(p).then(function (r) { if (!r.ok) throw new Error(p); return r.text(); }); }
  function boot2() {
    loadSettings(); applyLook(); applyIngredients(); loadCustom(); loadPlan(); refreshDerived();
    if (S.onboarded && !plan) plan = null;
    render(true);
  }
  // recipe data comes bundled in data.js (works the same in Safari and inside the iOS app shell)
  var D = window.BASIL_DATA || null;
  Promise.all(D ? [D.ingredients, D.recipes, D.recipes_it, load()] : [fetchText('data/ingredients.txt'), fetchText('data/recipes.txt'), fetchText('data/recipes_it.txt'), load()]).then(function (a) {
    B.parseIngredients(a[0]); B.parseRecipes(a[1]); B.parseItalian(a[2]); B.parseSwaps(D && D.substitutions || '');
    if (a[3]) state = a[3];
    if (!state.tables) state.tables = {}; if (!state.prefs) state.prefs = {};
    boot2();
    if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(function () { });
    if (state.prefs.autoSync && state.prefs.autoSync.v) setTimeout(function () { syncNow(true); }, 1500);
    installHint();
  }).catch(function (e) {
    document.getElementById('main').innerHTML = '<div class="card"><b>Basil couldn\'t start.</b><p class="sub">' + esc(e && e.message || e) + '</p></div>';
  });
  if ('serviceWorker' in navigator && window.isSecureContext) {
    var hadController = !!navigator.serviceWorker.controller;
    navigator.serviceWorker.register('sw.js').catch(function () { });
    navigator.serviceWorker.ready.then(function () {
      if (!localStorage.getItem('basil-offline-ready')) { localStorage.setItem('basil-offline-ready', '1'); setTimeout(function () { toastLater('✓ ' + t('Basil is saved on this iPhone and works offline')); }, 2500); }
    });
    // a newer version arrived from the server: offer to switch now
    navigator.serviceWorker.addEventListener('controllerchange', function () {
      if (hadController) toastLater(t('A new version of Basil is ready'), function () { location.reload(); }, t('Reload'));
      hadController = true;
    });
  }
  if (window.matchMedia) matchMedia('(prefers-color-scheme: dark)').addEventListener('change', function () { if (S) render(false); });
  history.replaceState({ root: 1 }, '');
})();
