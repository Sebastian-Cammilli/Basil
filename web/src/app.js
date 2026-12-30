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
  function chip(label, on, onclick) { return h('button', { class: 'chip' + (on ? ' on' : ''), onclick: onclick }, label); }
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
  /* bottom sheet: returns close() */
  var sheets = [];
  function sheet(title, body, okLabel, onOk, opts) {
    opts = opts || {};
    var host = document.getElementById('sheetHost'), ov = document.getElementById('overlay');
    var el = h('div', { class: 'sheet' });
    function close() {
      el.classList.remove('on');
      sheets.splice(sheets.indexOf(close), 1);
      if (!sheets.length) ov.classList.remove('on');
      setTimeout(function () { el.remove(); }, 260);
      if (opts.onClose) opts.onClose();
    }
    add(el, h('div', { class: 'sh-head' }, h('b', null, title), h('button', { class: 'icon-btn', onclick: close, 'aria-label': t('Close') }, '✕')));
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
  function choose(title, options, onPick) {
    var close, list = h('div');
    options.forEach(function (o, i) {
      var obj = typeof o === 'object'; // (strings have a .sub() method of their own)
      add(list, h('div', { class: 'list-item tap', onclick: function () { close(); onPick(i); } }, h('div', { class: obj && o.danger ? 'danger' : '' }, obj ? o.label : o), obj && o.sub ? sub(o.sub) : null));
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
  function ring(frac, label, sublabel) {
    var r = 34, c = 2 * Math.PI * r, p = Math.max(0, Math.min(1, frac));
    return h('div', { class: 'ring', html:
      '<svg width="92" height="92" viewBox="0 0 92 92"><circle cx="46" cy="46" r="' + r + '" stroke="rgba(255,255,255,.25)" stroke-width="9" fill="none"/>' +
      '<circle cx="46" cy="46" r="' + r + '" stroke="#fff" stroke-width="9" fill="none" stroke-linecap="round" stroke-dasharray="' + (c * p) + ' ' + c + '" transform="rotate(-90 46 46)"/>' +
      '<text x="46" y="46" text-anchor="middle" font-size="17" font-weight="700" fill="#fff">' + esc(label) + '</text>' +
      '<text x="46" y="62" text-anchor="middle" font-size="10" fill="rgba(255,255,255,.85)">' + esc(sublabel) + '</text></svg>' });
  }
  function fmtDate(ms, opts) { return new Date(ms).toLocaleDateString(B.it ? 'it-IT' : 'en-GB', opts || { weekday: 'short', day: 'numeric', month: 'short' }); }

  /* ======================= shell ======================= */
  var TABS = [['plan', '📅', 'Plan'], ['shop', '🛒', 'Shop'], ['recipes', '📖', 'Recipes'], ['nutrition', '🥗', 'Nutrition'], ['kitchen', '🧊', 'Kitchen'], ['settings', '⚙️', 'Settings']];
  var scrollPos = {};
  function renderTabs() {
    var nav = document.getElementById('tabs');
    nav.innerHTML = '';
    TABS.forEach(function (tb) {
      add(nav, h('button', { class: tab === tb[0] ? 'on' : '', onclick: function () { go(tb[0]); } }, h('span', { class: 'ic' }, tb[1]), t(tb[2])));
    });
  }
  function go(name) {
    scrollPos[tab] = document.getElementById('main').scrollTop;
    tab = name;
    render(true);
  }
  function render(restore) {
    applyLook();
    renderTabs();
    var main = document.getElementById('main'), y = main.scrollTop;
    main.innerHTML = '';
    var w = h('div', { class: 'wrap' });
    main.appendChild(w);
    document.getElementById('topAction').innerHTML = '';
    if (!S.onboarded) { onboarding(w); document.getElementById('tabs').style.display = 'none'; return; }
    document.getElementById('tabs').style.display = '';
    ({ plan: renderPlan, shop: renderShop, recipes: renderRecipes, nutrition: renderNutrition, kitchen: renderKitchen, settings: renderSettings })[tab](w);
    main.scrollTop = restore ? (scrollPos[tab] || 0) : y;
  }
  function setTitle(s, action) {
    document.getElementById('title').textContent = s;
    var a = document.getElementById('topAction');
    a.innerHTML = '';
    if (action) add(a, action);
  }
  function rerender() { if (page && page.refresh) page.refresh(); render(false); }

  /* ======================= onboarding ======================= */
  var ob = 0;
  function onboarding(w) {
    setTitle('🌿 Basil');
    if (ob === 0) {
      add(w, h('h2', null, t('Welcome to Basil')));
      add(w, sub(t('Weekly meal plans, a shopping list priced for your shops, your kitchen and nutrition. Everything stays on this iPhone.')));
      add(w, sec(t('Language')));
      add(w, h('div', { class: 'wrapflex' }, [['auto', 'Automatic'], ['en', 'English'], ['it', 'Italiano']].map(function (l) {
        return chip(t(l[1]), S.lang === l[0], function () { S.lang = l[0]; saveSettings(); render(); });
      })));
      add(w, btn(t('Set up my plan') + '  ›', function () { ob = 1; render(); }, 'primary wide'));
      add(w, btn('📥  ' + t('Import a backup from Android'), importBackup, 'wide'));
      return;
    }
    if (ob === 1) {
      add(w, h('h2', null, t('What do you eat?')));
      dietSection(w);
      add(w, btn(t('Next') + '  ›', function () { ob = 2; render(); }, 'primary wide'));
      return;
    }
    if (ob === 2) {
      add(w, h('h2', null, t('Your week')));
      householdSection(w);
      workSection(w);
      add(w, btn(t('Next') + '  ›', function () { ob = 3; render(); }, 'primary wide'));
      return;
    }
    add(w, h('h2', null, t('Where do you shop?')));
    shopsSection(w);
    add(w, btn('✓  ' + t('Plan my week'), function () {
      S.onboarded = true; saveSettings(); newWeek(true); tab = 'plan'; render(true);
    }, 'primary wide'));
  }

  /* ======================= PLAN ======================= */
  function todayIndex() { if (!plan) return -1; var d = Math.floor((B.mondayOf(Date.now()) - B.mondayOf(plan.start)) / B.DAY); return d === 0 ? (new Date().getDay() + 6) % 7 : -1; }
  function renderPlan(w) {
    setTitle(t('This week'), h('button', { class: 'btn small', 'aria-label': t('Week'), onclick: weekMenu }, '⋯'));
    if (!plan) {
      add(w, card(h('p', null, t('No plan yet.')), btn(t('Plan my week'), function () { newWeek(); }, 'primary wide')));
      return;
    }
    add(w, sub(fmtDate(plan.start, { day: 'numeric', month: 'long' }) + ' – ' + fmtDate(plan.start + 6 * B.DAY, { day: 'numeric', month: 'long' })));
    backupNudge(w);
    var ti = todayIndex();
    if (ti >= 0) add(w, heroCard(ti));
    var grid = h('div', { class: 'two' });
    add(w, grid);
    for (var d = 0; d < 7; d++) add(grid, dayCard(d, d === ti));
    add(w, btn('🔄  ' + t('Plan a new week'), function () { newWeek(); }, 'wide'));
  }
  function heroCard(d) {
    var tg = B.targets(S), key = B.dayKey(Date.now()), eaten = B.nut();
    foodLog().forEach(function (e) { if (e.day === key) B.nadd(eaten, e, 1); });
    var c = h('div', { class: 'hero' });
    var meals = plan.days[d].filter(function (s) { return s.rid && !s.skip; });
    add(c, h('div', { class: 'row' }, ring(eaten.kcal / tg.kcal, String(Math.round(eaten.kcal)), f('of %d', tg.kcal)),
      h('div', { class: 'grow' }, h('div', { style: 'font-size:13px;opacity:.85' }, t('Today')), h('div', { style: 'font-size:20px;font-weight:700' }, B.day(d)),
        h('div', { class: 'sub' }, f('%d g protein', Math.round(eaten.prot)) + ' · ' + water(key) + ' 💧'),
        h('div', { class: 'sub' }, meals.map(function (s) { return B.name(B.BY_ID[s.rid]); }).join(' · ')))));
    var todo = meals.filter(function (s) { return !loggedRefs()[slotRef(d, s)]; });
    if (todo.length) add(c, h('div', { class: 'wrapflex', style: 'margin-top:10px' }, btn('🍽 ' + (todo.length > 1 ? t('Log all as eaten') : t('Eaten')), function () {
      todo.forEach(function (s) { logSlot(d, s, 1); }); toast(t('Logged')); rerender();
    }, 'small')));
    return c;
  }
  /** Once a fortnight: iOS can still clear web-app data in rare cases, so suggest a copy in iCloud Drive or Files. */
  function backupNudge(w) {
    var now = Date.now(), first = +meta('firstUse') || 0;
    if (!first) { setMeta('firstUse', now); return; }
    var last = Math.max(+meta('backupAt') || 0, +meta('syncAt') || 0, +meta('nudgeAt') || 0);
    if (now - first < 7 * B.DAY || now - last < 14 * B.DAY || foodLog().length + T('custom_recipes').length < 3) return;
    add(w, h('div', { class: 'ok-banner row' }, h('span', { class: 'grow' }, '💾 ' + t('Keep a copy of your Basil data in iCloud Drive or Files.')),
      btn(t('Back up'), exportBackup, 'small'), h('button', { class: 'icon-btn', 'aria-label': t('Close'), onclick: function () { setMeta('nudgeAt', Date.now()); render(false); } }, '✕')));
  }
  function slotRef(d, s) { return 'plan:' + plan.start + ':' + d + ':' + s.meal; }
  function loggedRefs() { var m = {}; foodLog().forEach(function (e) { if (e.ref) m[e.ref] = 1; }); return m; }
  function logSlot(d, s, servings) {
    var r = B.BY_ID[s.rid]; if (!r) return;
    var n = B.nadd(B.nut(), B.ofRecipe(r), servings);
    addLog(logEntry(B.dayKey(plan.start + d * B.DAY), s.meal, B.name(r) + (servings !== 1 ? ' ×' + servings : ''), slotRef(d, s), n));
  }
  function dayCard(d, today) {
    var c = card();
    var dn = B.dayNut(plan, d), score = dn.share > 0 ? B.score(B.penalty(dn.n, B.targets(S), dn.share)) : null;
    add(c, h('div', { class: 'row' }, h('b', { class: 'grow', style: today ? 'color:var(--accent)' : '' }, B.day(d) + '  ', h('span', { class: 'sub' }, fmtDate(plan.start + d * B.DAY, { day: 'numeric', month: 'short' }))),
      score != null && S.balanced ? h('span', { class: 'tag' + (score < 55 ? ' warn' : '') }, '⚖ ' + score) : null));
    var logged = loggedRefs();
    plan.days[d].forEach(function (s) {
      var r = s.rid ? B.BY_ID[s.rid] : null;
      var tags = [];
      if (s.locked) tags.push('🔒'); if (s.leftover) tags.push(t('Leftovers')); if (s.batch) tags.push(t('Batch'));
      if (s.freezer) tags.push('❄️ ' + t('From the freezer')); if (s.cooked) tags.push('🍳 ' + t('Cooked'));
      if (s.srcDay >= 0) tags.push(f('Cooked on %s', B.day(s.srcDay))); if (s.extra > 0) tags.push('🍱 +' + s.extra);
      if (B.workLunch(S, d, s.meal)) tags.push('💼 ' + t('Work'));
      if (r && logged[slotRef(d, s)]) tags.push('✓ ' + t('Eaten'));
      add(c, h('div', { class: 'slot row tap' + (s.skip ? ' skip' : ''), onclick: function () { if (r) openRecipe(r.id, { day: d, slot: s }); else slotMenu(d, s); } },
        r ? thumb(r) : h('div', { class: 'emoji', style: 'background:var(--line)' }, '·'),
        h('div', { class: 'grow' }, h('div', { class: 'meal' }, B.mealName(s.meal)), h('div', { class: 'name' }, r ? B.name(r) : t('Nothing planned')),
          r ? h('div', { class: 'sub' }, r.time + ' min · ' + Math.round(r.kcal) + ' kcal' + (S.people !== 2 ? '' : '')) : null,
          tags.length ? h('div', null, tags.map(function (x) { return h('span', { class: 'tag' }, x); })) : null),
        h('button', { class: 'icon-btn', onclick: function (ev) { ev.stopPropagation(); slotMenu(d, s); }, 'aria-label': t('More') }, '⋯')));
    });
    return c;
  }
  var undoPlan = null;
  function snapshot() { undoPlan = B.planJson(plan); }
  function undo() { if (undoPlan) { plan = B.plan(undoPlan); savePlan(); rerender(); } }
  function slotMenu(d, s) {
    var r = s.rid ? B.BY_ID[s.rid] : null, opts = [], acts = [];
    function o(label, fn, extra) { opts.push(extra ? { label: label, sub: extra } : label); acts.push(fn); }
    if (r) o('🔀  ' + t('Swap'), function () { swap(d, s); });
    o('📖  ' + t('Choose a recipe…'), function () { pickRecipe(B.mealName(s.meal), s.meal, function (rr) { snapshot(); s.rid = rr.id; s.leftover = false; s.batch = false; s.freezer = false; s.cooked = false; if (s.meal === 'D') B.relink(S, plan, d); savePlan(); rerender(); }); });
    if (r) o((s.locked ? '🔓  ' + t('Unlock') : '🔒  ' + t('Lock')), function () { s.locked = !s.locked; savePlan(); rerender(); }, t('Locked meals stay when you plan a new week.'));
    o(s.skip ? '↩️  ' + t('Plan it again') : '⏭  ' + t('Skip this meal'), function () { snapshot(); s.skip = !s.skip; if (s.meal === 'D') B.relink(S, plan, d); savePlan(); rerender(); toast(s.skip ? t('Skipped') : t('Back in the plan'), undo); });
    if (r && !s.cooked) o('👥  ' + (s.serv > 0 ? s.serv + ' ' + (s.serv === 1 ? t('person') : t('people')) : t('Servings')), function () {
      var usual = B.workLunch(S, d, s.meal) ? S.workLunches : S.people, list = [f('As usual (%d)', usual)];
      for (var i = 1; i <= 12; i++) list.push(String(i) + (i === usual ? ' ✓' : ''));
      choose(t('How many people for this meal?'), list, function (w) {
        snapshot(); s.serv = w === 0 || w === usual ? 0 : w; savePlan(); rerender();
        toast(s.serv > 0 ? f('%d people for this meal', s.serv) : t('Back to the usual servings'), undo);
      });
    }, t('Guests, or someone away: only this meal changes.'));
    if (r && !s.cooked) o('🍳  ' + t('Cook & Log'), function () { cookSheet(d, s); });
    if (r) o('🍽  ' + t('Eaten'), function () { eatenSheet(r, function (sv) { logSlot(d, s, sv); toast(t('Logged')); rerender(); }); });
    if (r && s.meal !== 'B') o('🍱  ' + t('Extra portions'), function () { extraSheet(d, s); });
    var fz = T('freezer').filter(function (x) { return x.portions > 0; });
    if (fz.length && !s.freezer) o('❄️  ' + t('Eat from the freezer'), function () {
      choose(t('From the freezer'), fz.map(function (x) { var rr = B.BY_ID[x.rid]; return (rr ? B.name(rr) : x.rid) + ' · ' + x.portions; }), function (i) {
        snapshot(); var x = fz[i]; s.rid = x.rid; s.freezer = true; s.leftover = false; x.portions--; if (x.portions <= 0) state.tables.freezer = T('freezer').filter(function (y) { return y.portions > 0; });
        savePlan(); save(); rerender();
      });
    });
    choose(B.day(d) + ' · ' + B.mealName(s.meal), opts, function (i) { acts[i](); });
  }
  function swap(d, s) {
    snapshot();
    var old = s.rid;
    s.rid = B.pick(S, plan, d, s.meal, old); s.leftover = false; s.batch = false; s.freezer = false; s.cooked = false;
    if (s.meal === 'D') B.relink(S, plan, d);
    savePlan(); rerender();
    toast(t('Swapped'), undo);
  }
  function weekMenu() {
    var past = T('past_plans').slice().sort(function (a, b) { return b.start - a.start; });
    var opts = [t('Plan a new week'), t('Repeat a past week'), t('Share the week as text')];
    choose(t('Week'), opts, function (i) {
      if (i === 0) newWeek();
      else if (i === 1) {
        if (!past.length) { toast(t('No past weeks yet')); return; }
        choose(t('Repeat a past week'), past.slice(0, 12).map(function (p) { return f('Week of %s', fmtDate(p.start, { day: 'numeric', month: 'long' })); }), function (k) {
          var old = B.plan(past[k].json); if (!old) return;
          archive(); old.start = B.weekStart(Date.now()); old.created = Date.now();
          old.days.forEach(function (day) { day.forEach(function (sl) { sl.cooked = false; }); });
          plan = old; savePlan(); clearChecked(); rerender(); toast(t('Week repeated'));
        });
      } else shareText(weekText());
    });
  }
  // same text as Android's "Share the week" (B.weekText, checked by the parity test)
  /** 4 random hex digits for new ids, so two phones never pick the same one offline. */
  function randHex() {
    try { return ('000' + (crypto.getRandomValues(new Uint16Array(1))[0]).toString(16)).slice(-4); } catch (e) { return ('000' + Math.floor(Math.random() * 65536).toString(16)).slice(-4); }
  }
  function weekText() { return B.weekText(plan, S); }
  function archive() {
    if (!plan) return;
    var a = T('past_plans').filter(function (x) { return x.start !== plan.start; });
    a.push({ start: plan.start, json: B.planJson(plan), saved: Date.now() });
    a.sort(function (x, y) { return y.start - x.start; });
    state.tables.past_plans = a.slice(0, 12);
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
      if (plan) {
        var rolled = B.rollover(S, plan, fridge(), checked(), Date.now());
        state.tables.fridge = Object.keys(rolled).map(function (k) { return rolled[k]; });
        archive();
      }
      refreshDerived();
      var old = plan;
      plan = B.generate(S, old, st);
      savePlan(); clearChecked(); rerender();
      toast(t('New week planned'));
    }
    if (plan && plan.start === start) {
      choose(t('Plan a new week'), [t('Replace this week'), t('Plan next week')], function (i) { make(i === 0 ? start : start + 7 * B.DAY); });
    } else make(start);
  }
  function cookSheet(d, s) {
    var r = B.BY_ID[s.rid], sv = B.servings(S, d, s) + (s.extra || 0), b = h('div');
    add(b, sub(t('Takes what the recipe uses out of your kitchen, logs your portion and asks for a rating.')));
    var deduct = h('input', { type: 'checkbox', checked: true }), logIt = h('input', { type: 'checkbox', checked: true });
    add(b, h('label', { class: 'check' }, deduct, t('Take the ingredients out of the kitchen')));
    add(b, h('label', { class: 'check' }, logIt, t('Log one portion to Nutrition')));
    var stars = 0, st = h('div', { class: 'stars' });
    function drawStars() { st.innerHTML = ''; for (var i = 1; i <= 5; i++) (function (k) { add(st, h('button', { onclick: function () { stars = k; drawStars(); } }, k <= stars ? '★' : '☆')); })(i); }
    drawStars();
    add(b, h('div', { class: 'sub' }, t('How was it?')), st);
    sheet('🍳 ' + B.name(r), b, t('Done'), function () {
      if (deduct.checked) deductRecipe(r, sv / 2);
      if (logIt.checked) logSlot(d, s, 1);
      s.cooked = true;
      T('history').push({ rid: r.id, time: Date.now(), stars: stars });
      savePlan(); save(); refreshDerived(); rerender(); toast(t('Enjoy your meal!'));
    });
  }
  function deductRecipe(r, scale) {
    var fr = fridge();
    r.items.forEach(function (it) {
      var row = fr[it.id]; if (!row) return;
      var g = B.ING[it.id];
      row.qty = B.round(row.qty - it.qty * scale, g.unit);
      if (row.qty <= (g.unit === 'pc' ? 0 : 4)) state.tables.fridge = T('fridge').filter(function (x) { return x.id !== it.id; });
    });
    save(); refreshDerived();
  }
  function extraSheet(d, s) {
    var b = h('div'), picks = [];
    add(b, sub(t('Cook more now and eat it later this week. Pick the meals it covers; they won\'t be bought again.')));
    for (var dd = d + 1; dd < 7; dd++) plan.days[dd].forEach(function (sl) {
      if (sl.meal === 'B' || B.isSnack(sl.meal)) return;
      var cb = h('input', { type: 'checkbox', checked: sl.srcDay === d && sl.rid === s.rid });
      picks.push([cb, dd, sl]);
      var rr = sl.rid ? B.BY_ID[sl.rid] : null;
      add(b, h('label', { class: 'check' }, cb, h('span', null, B.day(dd) + ' · ' + B.mealName(sl.meal) + (rr ? ' — ' + B.name(rr) : ''))));
    });
    var fz = h('input', { type: 'number', class: 'num', min: 0, value: 0 });
    add(b, h('div', { class: 'row', style: 'margin-top:8px' }, h('span', { class: 'grow' }, t('Portions to freeze')), fz));
    sheet('🍱 ' + t('Extra portions'), b, t('Save'), function () {
      snapshot();
      var n = 0;
      picks.forEach(function (p) {
        var sl = p[2];
        if (p[0].checked) { sl.rid = s.rid; sl.srcDay = d; sl.leftover = false; sl.batch = false; sl.freezer = false; n++; }
        else if (sl.srcDay === d) { sl.srcDay = -1; sl.rid = B.pick(S, plan, p[1], sl.meal, null); }
      });
      var fzn = parseInt(fz.value, 10) || 0;
      if (fzn > 0) T('freezer').push({ rid: s.rid, portions: fzn, added: Date.now() });
      s.extra = n + fzn;
      savePlan(); save(); rerender();
    });
  }
  function eatenSheet(r, done) {
    var b = h('div'), sv = 1, pot = 0, potFor = S.people, share = 1 / 3;
    var row = h('div', { class: 'wrapflex' }), potBox = h('div');
    function draw() {
      row.innerHTML = ''; potBox.innerHTML = '';
      [0.5, 1, 1.5, 2].forEach(function (x) { add(row, chip(f('%s serving', B.trim(x)), !pot && sv === x, function () { sv = x; pot = 0; draw(); })); });
      add(row, chip('🍲 ' + t('A share of the whole pot…'), !!pot, function () { pot = 1; draw(); }));
      if (pot) {
        add(potBox, h('div', { class: 'row', style: 'margin-top:8px' }, h('span', { class: 'grow' }, t('The pot was for (servings):')), numIn(potFor, 1, function (v) { potFor = Math.max(1, Math.min(40, Math.round(v || 1))); })));
        add(potBox, h('div', { class: 'wrapflex', style: 'margin-top:6px' }, [[0.25, '¼'], [1 / 3, '⅓'], [0.5, '½'], [2 / 3, '⅔'], [0.75, '¾'], [1, t('All of it')]].map(function (x) {
          return chip(x[1], share === x[0], function () { share = x[0]; draw(); });
        })));
      }
    }
    draw();
    add(b, sub(t('How much did you eat?')), row, potBox);
    sheet('🍽 ' + B.name(r), b, t('Log it'), function () { done(pot ? Math.round(potFor * share * 100) / 100 : sv); });
  }

  /* ======================= RECIPES ======================= */
  var rq = '', rf = { diet: true }, rmeal = '', rsort = 'name';
  function renderRecipes(w) {
    setTitle(t('Recipes'), h('button', { class: 'btn small', onclick: function () { choose(t('Add a recipe'), [t('Write my own recipe'), t('Import a recipe (paste text or page)')], function (i) { if (i === 0) openEditor(null); else importSheet(); }); } }, '＋'));
    var search = h('input', { type: 'search', placeholder: t('Search recipes or ingredients'), value: rq });
    search.addEventListener('input', function () { rq = search.value; drawList(); });
    add(w, search);
    var filters = h('div', { class: 'wrapflex', style: 'margin:8px 0' });
    [['diet', 'Matches my diet'], ['favs', 'Favourites'], ['mine', 'Mine'], ['balanced', 'Balanced'], ['quick', '≤ 30 min'], ['ready', 'Ready meals']].forEach(function (x) {
      add(filters, chip(t(x[1]), !!rf[x[0]], function () { rf[x[0]] = !rf[x[0]]; render(); }));
    });
    add(w, filters);
    var meals = h('div', { class: 'wrapflex' });
    [['', 'All'], ['B', 'Breakfast'], ['L', 'Lunch'], ['D', 'Dinner'], ['A', 'Snacks']].forEach(function (x) { add(meals, chip(t(x[1]), rmeal === x[0], function () { rmeal = x[0]; render(); })); });
    add(meals, h('select', { style: 'width:auto;margin-left:auto', onchange: function (e) { rsort = e.target.value; drawList(); } },
      [['name', 'A–Z'], ['time', 'Quickest'], ['useup', 'Use it up'], ['rating', 'Top rated']].map(function (x) { return h('option', { value: x[0], selected: rsort === x[0] }, t(x[1])); })));
    add(w, meals);
    var list = h('div');
    add(w, list);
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
          var hay = B.norm(r.name + ' ' + (r.nameIt || '') + ' ' + r.cuisine + ' ' + r.items.map(function (it) { var g = B.ING[it.id]; return g.name + ' ' + g.nameIt; }).join(' '));
          if (q.split(/\s+/).some(function (w) { return hay.indexOf(w) < 0; })) return false;
        }
        return true;
      });
      function stock(r) { return r.items.filter(function (it) { return fr[it.id] || B.has(S.pantry, it.id); }).length / Math.max(1, r.items.length); }
      rs.sort(function (a, b) {
        if (rsort === 'time') return a.time - b.time;
        if (rsort === 'useup') return stock(b) - stock(a);
        if (rsort === 'rating') return (S._ratings[b.id] || 0) - (S._ratings[a.id] || 0);
        return B.name(a).localeCompare(B.name(b));
      });
      add(list, sub(f('%d recipes', rs.length)));
      var c = card();
      rs.slice(0, 400).forEach(function (r) {
        var extra = rsort === 'useup' ? ' · ' + f('%d%% at home', Math.round(stock(r) * 100)) : '';
        add(c, h('div', { class: 'list-item row tap', onclick: function () { openRecipe(r.id); } }, thumb(r),
          h('div', { class: 'grow' }, h('div', { style: 'font-weight:600' }, (B.has(S.favs, r.id) ? '♥ ' : '') + B.name(r)),
            h('div', { class: 'sub' }, r.time + ' min · ' + Math.round(r.kcal) + ' kcal · ' + t(r.cuisine) + extra))));
      });
      add(list, c);
    }
    drawList();
  }

  /* recipe page */
  var detailServings = 2;
  function openPage(title, build, opts) {
    var had = !!page;
    if (had) closePage(true, true); // replacing one page with another keeps the same history entry
    opts = opts || {};
    var el = h('div', { class: 'page' + (opts.cls ? ' ' + opts.cls : '') });
    var head = h('div', { class: 'pg-head' }, h('button', { class: 'icon-btn', onclick: closePage, 'aria-label': t('Back') }, '‹'), h('b', null, title));
    var right = h('div', { class: 'row' });
    add(head, right);
    var body = h('div', { class: 'pg-body' });
    add(el, head); add(el, body);
    document.body.appendChild(el);
    page = { el: el, refresh: function () { var y = body.scrollTop; body.innerHTML = ''; right.innerHTML = ''; build(body, right); body.scrollTop = y; }, onClose: opts.onClose };
    build(body, right);
    if (!had) history.pushState({ page: 1 }, '');
  }
  function closePage(fromPop, keepHistory) {
    if (!page) return;
    var p = page; page = null;
    p.el.remove();
    if (p.onClose) p.onClose();
    if (keepHistory) return;
    if (!fromPop && history.state && history.state.page) { ignorePop = true; history.back(); }
    render(false);
  }
  var ignorePop = false;
  window.addEventListener('popstate', function () { if (ignorePop) { ignorePop = false; return; } if (sheets.length) { sheets[sheets.length - 1](); history.pushState({ page: 1 }, ''); return; } if (page) closePage(true); });

  function openRecipe(rid, ctx) {
    var r = B.BY_ID[rid]; if (!r) return;
    detailServings = ctx && ctx.slot ? B.servings(S, ctx.day, ctx.slot) || 2 : S.people;
    var doneIng = {}, doneStep = {};
    openPage(B.name(r), function (b, right) {
      add(right, h('button', { class: 'icon-btn', 'aria-label': t('Favourite'), 'aria-pressed': B.has(S.favs, r.id) ? 'true' : 'false', style: B.has(S.favs, r.id) ? 'color:var(--warn)' : '', onclick: function () {
        if (B.has(S.favs, r.id)) S.favs = S.favs.filter(function (x) { return x !== r.id; }); else S.favs.push(r.id);
        saveSettings(); page.refresh();
      } }, B.has(S.favs, r.id) ? '♥' : '♡'));
      add(right, h('button', { class: 'icon-btn', 'aria-label': t('More'), onclick: function () { recipeMenu(r, ctx); } }, '⋯'));
      add(b, h('div', { class: 'row' }, thumb(r), h('div', { class: 'grow' }, h('h2', { style: 'margin:0' }, B.name(r)),
        sub(r.time + ' min · ' + t(r.cuisine) + (S._ratings[r.id] ? ' · ' + '★'.repeat(Math.round(S._ratings[r.id])) : '')))));
      var why = B.whyNot(r, S);
      if (why) add(b, h('div', { class: 'banner' }, '⚠ ' + f('Not for you: %s', why)));
      if (r.custom && r.unverified && r.unverified.length) {
        add(b, card(h('b', null, '⚠️ ' + t('Allergens not checked')),
          sub(t('Basil couldn\'t read these lines, so it can\'t tell what\'s in them. With allergies or a diet set, this recipe isn\'t planned automatically until you check them:')),
          h('div', null, r.unverified.map(function (l) { return h('div', null, '• ' + l); })),
          h('div', { class: 'wrapflex', style: 'margin-top:8px' }, btn('✓ ' + t('I\'ve checked them'), function () {
            var row = T('custom_recipes').filter(function (x) { return x.id === r.id; })[0];
            if (row) { var o = JSON.parse(row.json); delete o.unverified; row.json = JSON.stringify(o); save(); loadCustom(); r = B.BY_ID[rid]; }
            toast(t('Marked as checked')); page.refresh();
          }, 'small'), btn('✎ ' + t('Edit recipe'), function () { openEditor(r, false); }, 'small'))));
      }
      add(b, h('div', null, B.labels(r).map(function (l) { return h('span', { class: 'tag' }, t(l)); })));
      var ctl = h('div', { class: 'row', style: 'margin:12px 0' }, h('span', { class: 'grow' }, t('Servings')),
        btn('−', function () { detailServings = Math.max(1, detailServings - 1); page.refresh(); }, 'small'),
        h('b', { style: 'min-width:28px;text-align:center' }, String(detailServings)),
        btn('＋', function () { detailServings++; page.refresh(); }, 'small'));
      add(b, ctl);
      add(b, btn('👩‍🍳  ' + t('Cook mode'), function () { cookMode(r, detailServings); }, 'primary wide'));
      add(b, card(h('div', { class: 'row' }, ['kcal', 'prot', 'carb', 'fat', 'fibre'].map(function (k, i) {
        return h('div', { class: 'grow', style: 'text-align:center' }, h('b', null, String(Math.round(r[k]))), h('div', { class: 'sub' }, [t('kcal'), t('protein'), t('carbs'), t('fat'), t('fibre')][i]));
      })), h('div', { class: 'sub', style: 'text-align:center;margin-top:4px' }, t('per serving') + ' · ≈' + B.eur(r.cost) + ' · ' + f('%s portions fruit & veg', B.portions(r.fv)))));
      var two = h('div', { class: 'two' });
      add(b, two);
      var ic = h('div');
      add(ic, sec(t('Ingredients')));
      var ingCard = card();
      r.items.forEach(function (it) {
        var g = B.ING[it.id], have = B.has(S.pantry, it.id) || S._fridge[it.id];
        add(ingCard, h('div', { class: 'list-item row tap' + (doneIng[it.id] ? ' done' : ''), onclick: function () { doneIng[it.id] = !doneIng[it.id]; page.refresh(); } },
          h('b', { style: 'min-width:70px' }, B.qty(it.qty * detailServings / 2, g.unit)), h('span', { class: 'grow name' }, B.name(g)), have ? h('span', { class: 'sub' }, '🏠') : null));
      });
      add(ic, ingCard);
      // swaps that suit this household (assets/substitutions.txt); tap = "my version" with it
      var swaps = [];
      r.items.forEach(function (it) {
        if (B.has(S.pantry, it.id)) return;
        B.swaps(it.id, S).forEach(function (w) { if (swaps.length < 6 && !r.items.some(function (o) { return o.id === w.to; })) swaps.push({ it: it, w: w }); });
      });
      if (swaps.length) {
        add(ic, sec('⇄ ' + t('Swaps that suit you')));
        add(ic, card(swaps.map(function (x) {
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
      add(two, ic);
      var sc = h('div');
      add(sc, sec(t('Method')));
      var stepCard = card();
      B.steps(r).forEach(function (st, i) {
        var text = B.step(st, detailServings);
        var row = h('div', { class: 'list-item' + (doneStep[i] ? ' done' : '') },
          h('div', { class: 'row top tap', onclick: function () { doneStep[i] = !doneStep[i]; page.refresh(); } }, h('b', { style: 'color:var(--accent)' }, (i + 1) + '.'), h('div', { class: 'grow' }, text)));
        var times = B.stepTimes(text);
        if (times.length) add(row, h('div', null, times.map(function (m) { return h('button', { class: 'timerchip', style: 'font-size:14px;padding:6px 12px', onclick: function () { startTimer(m, B.name(r) + ' · ' + (i + 1)); } }, '⏱ ' + timeLabel(m)); })));
        add(stepCard, row);
      });
      add(sc, stepCard);
      add(two, sc);
      var lead = B.leadHours(r);
      if (lead.hours) add(b, h('div', { class: 'ok-banner' }, '⏰ ' + f('Start step %d about %d hours ahead.', lead.step + 1, lead.hours)));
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
        btn('📅 ' + t('Add to plan'), function () { addToPlan(r); }, 'small'),
        btn('🍽 ' + t('Eaten'), function () { eatenSheet(r, function (sv) { var n = B.nadd(B.nut(), B.ofRecipe(r), sv); addLog(logEntry(B.dayKey(Date.now()), guessMeal(), B.name(r) + (sv !== 1 ? ' ×' + sv : ''), r.id, n)); toast(t('Logged')); }); }, 'small'),
        btn('⭐ ' + t('Rate'), function () { rateSheet(r); }, 'small')));
    });
  }
  function guessMeal() { var hr = new Date().getHours(); return hr < 10 ? 'B' : hr < 12 ? 'A' : hr < 15 ? 'L' : hr < 18 ? 'E' : 'D'; }
  function timeLabel(m) { return m >= 60 ? (Math.floor(m / 60) + ' h' + (m % 60 ? ' ' + (m % 60) + ' min' : '')) : m + ' min'; }
  function recipeMenu(r, ctx) {
    var opts = [], acts = [];
    function o(l, fn) { opts.push(l); acts.push(fn); }
    if (r.custom) o('✏️  ' + t('Edit'), function () { openEditor(r); });
    o('🍴  ' + t('Make my own version'), function () { openEditor(r, true); });
    o(B.has(S.hidden, r.id) ? '👁  ' + t('Show in plans again') : '🙈  ' + t('Never suggest this'), function () {
      if (B.has(S.hidden, r.id)) S.hidden = S.hidden.filter(function (x) { return x !== r.id; }); else S.hidden.push(r.id);
      saveSettings(); toast(B.has(S.hidden, r.id) ? t('Hidden') : t('Shown again'));
    });
    o('🔗  ' + t('Share recipe'), function () { shareText(recipeText(r)); });
    if (r.custom) o({ label: '🗑  ' + t('Delete'), danger: true }, function () {
      confirmSheet(t('Delete this recipe?'), B.name(r), t('Delete'), function () {
        state.tables.custom_recipes = T('custom_recipes').filter(function (x) { return x.id !== r.id; });
        if (r.forkOf) { S.hidden = S.hidden.filter(function (x) { return x !== r.forkOf; }); saveSettings(); }
        save(); loadCustom(); closePage();
      });
    });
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
      s.rid = r.id; s.leftover = false; s.batch = false; s.freezer = false; s.cooked = false; s.skip = false;
      if (s.meal === 'D') B.relink(S, plan, d);
      savePlan(); toast(t('Added to the plan'), undo);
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
  function cookMode(r, servings) {
    var steps = B.steps(r), i = 0, doneIng = {}, split = localStorage.getItem('cookSplit') === '1';
    openPage('👩‍🍳 ' + B.name(r), function (b, right) {
      add(right, h('button', { class: 'icon-btn', onclick: function () { split = !split; localStorage.setItem('cookSplit', split ? '1' : '0'); page.refresh(); } }, split ? '⬓' : '⬒'));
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
      if (times.length) add(b, h('div', null, times.map(function (m) { return h('button', { class: 'timerchip', onclick: function () { startTimer(m, B.name(r) + ' · ' + (i + 1)); } }, '⏱ ' + timeLabel(m)); })));
      if (split) add(b, h('div', { class: 'wrapflex', style: 'margin:14px 0;border-top:2px solid var(--line);padding-top:12px' }, r.items.map(function (it) {
        var g = B.ING[it.id];
        return h('button', { class: 'chip' + (doneIng[it.id] ? ' on' : ''), style: 'font-size:16px', onclick: function () { doneIng[it.id] = !doneIng[it.id]; page.refresh(); } }, B.qty(it.qty * servings / 2, g.unit) + ' ' + B.name(g));
      })));
      add(b, h('div', { class: 'nav', style: 'margin-top:20px' }, btn('‹ ' + t('Back'), back), btn(i === steps.length - 1 ? '✓ ' + t('Finish') : t('Next') + ' ›', next, 'primary')));
      add(b, h('p', { class: 'sub' }, t('Tap the right of the step (or swipe left) to go on, the left to go back. The screen stays on.')));
    }, { cls: 'cook', onClose: function () { keepAwake(false); } });
    keepAwake(true);
    function back() { if (i > 0) { i--; page.refresh(); } }
    function next() {
      if (i < steps.length - 1) { i++; page.refresh(); return; }
      closePage();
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
      var lab = left > 0 ? Math.floor(left / 60) + ':' + ('0' + left % 60).slice(-2) : '⏰ ' + t('Done');
      add(el, h('div', { class: 't' + (tm.ring ? ' ring' : ''), onclick: function () {
        // +1 min works while it runs and after it rang (the pot needed a bit longer)
        choose(tm.label, ['+1 min', tm.ring ? t('Done') : t('Stop timer')], function (w) {
          if (w === 0) {
            tm.end = Math.max(tm.end, Date.now()) + 60000; tm.ring = false;
            native({ type: 'cancelTimer', id: tm.id }); native({ type: 'timer', id: tm.id, seconds: Math.round((tm.end - Date.now()) / 1000), title: tm.label, body: t('Timer done') });
          } else { timers.splice(timers.indexOf(tm), 1); native({ type: 'cancelTimer', id: tm.id }); }
          tickTimers();
        });
      } }, '⏱ ' + lab + ' · ' + tm.label.slice(0, 22)));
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
      var ic = card(), n = B.nut();
      d.items.forEach(function (it, k) {
        var g = B.ING[it.id]; if (!g) return;
        B.nadd(n, B.ofIng(g, it.qty), 1 / servings);
        var q = numIn(it.qty, g.unit === 'pc' ? 0.25 : 5, function (v) { it.qty = v > 0 ? v : it.qty; page.refresh(); });
        add(ic, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, B.name(g)), q, h('span', { class: 'sub', style: 'width:24px' }, g.unit), h('button', { class: 'icon-btn', 'aria-label': t('Remove'), onclick: function () { d.items.splice(k, 1); page.refresh(); } }, '✕')));
      });
      add(ic, btn('＋ ' + t('Add ingredient'), function () { pickIngredient(t('Add ingredient'), function (g) { askQty(g, g.unit === 'pc' ? 1 : 100, function (q) { d.items.push({ id: g.id, qty: q }); page.refresh(); }); }); }, 'small'));
      add(b, ic);
      add(b, sub(f('Per serving: %d kcal · %d g protein · %d g carbs · %d g fat', Math.round(n.kcal), Math.round(n.prot), Math.round(n.carb), Math.round(n.fat))));
      if (unmatched.length) {
        var uc = card(h('b', null, t('Not matched yet')), sub(t('Link each line to an ingredient, create it as your own, or skip it.')));
        unmatched.slice().forEach(function (line) {
          add(uc, h('div', { class: 'list-item' }, h('div', null, line), h('div', { class: 'wrapflex', style: 'margin-top:4px' },
            btn('🔗 ' + t('Link to…'), function () { pickIngredient(t('Which ingredient is this?'), function (g) { saveAlias(line, g.id); resolve(line); }); }, 'small'),
            btn('＋ ' + t('New ingredient'), function () { ingredientSheet(null, B.aliasKey(line), function (g) { saveAlias(line, g.id); resolve(line); }); }, 'small'),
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
        add(b, h('div', { class: 'row top' }, ta, h('button', { class: 'icon-btn', 'aria-label': t('Remove'), onclick: function () { d.steps.splice(k, 1); page.refresh(); } }, '✕')));
      });
      add(b, btn('＋ ' + t('Add step'), function () { d.steps.push(''); page.refresh(); }, 'small'));
      add(b, btn('✓  ' + t('Save recipe'), saveDraft, 'primary wide'));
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
    var paste = navigator.clipboard && navigator.clipboard.readText ? btn('📋 ' + t('Paste from clipboard'), function () {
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
    setTitle(t('Shopping list'), h('button', { class: 'btn small', onclick: function () { shareText(listText()); } }, '⤴'));
    if (!plan) { add(w, card(t('Plan a week first.'))); return; }
    // which days this list is for (Shopping window, same as Android)
    var today = Math.floor((Date.now() - plan.start) / 86400000), wins = [[0, 6, t('Whole week')], [0, 2, B.day(0) + '–' + B.day(2)], [3, 6, B.day(3) + '–' + B.day(6)]];
    if (today > 0 && today <= 6) wins.push([today, 6, t('From today')]);
    var curWin = S.shopStart === plan.start ? [S.shopFrom, S.shopTo] : [0, 6];
    add(w, h('div', { class: 'wrapflex', style: 'margin-bottom:6px' }, wins.map(function (x, i) {
      return chip(x[2], curWin[0] === x[0] && curWin[1] === x[1] && (i !== 3 || x[0] !== 0), function () { S.shopFrom = x[0]; S.shopTo = x[1]; S.shopStart = plan.start; saveSettings(); render(); });
    })));
    if (curWin[0] > 0 || curWin[1] < 6) add(w, sub('📅 ' + f('Only meals from %s to %s', B.day(curWin[0]), B.day(curWin[1]))));
    var lines = B.buildList(S, plan), ck = checked(), act = activeStore();
    if (S.bulkStaples) lines = lines.map(function (l) { return B.STAPLE_CATS.indexOf(l.ing.cat) >= 0 ? B.weeks(l, 4) : l; });
    var toBuy = lines.filter(function (l) { return !l.covered && ck.indexOf(l.ing.id) < 0; }), inTrolley = lines.filter(function (l) { return !l.covered && ck.indexOf(l.ing.id) >= 0; }), covered = lines.filter(function (l) { return l.covered; });
    var buyLines = lines.filter(function (l) { return !l.covered; });
    var two = h('div', { class: 'two' });
    add(w, two);
    var left = h('div'), right = h('div');
    add(two, left, right);
    // shops & totals
    var sc = card();
    if (!S.stores.length) add(sc, h('p', null, t('Pick your shops in Settings to compare prices.')), btn(t('Choose shops'), function () { go('settings'); }, 'small'));
    else {
      add(sc, h('div', { class: 'wrapflex' }, S.stores.map(function (id) {
        var st = B.store(id); if (!st) return null;
        return chip(st.name + ' ' + B.eur(B.total(S, buyLines, st)), act && act.id === id, function () { S.activeStore = id; saveSettings(); render(); });
      })));
      var cheapest = S.stores.map(B.store).filter(Boolean).sort(function (a, b) { return B.total(S, buyLines, a) - B.total(S, buyLines, b); })[0];
      add(sc, h('div', { style: 'margin-top:8px;font-weight:700;font-size:18px' }, '≈ ' + B.eur(B.total(S, buyLines, act))), sub(cheapest ? f('Cheapest: %s', cheapest.name) : ''));
      if (B.split(S, act)) {
        var tot = {}, order = [];
        buyLines.forEach(function (l) { var st = B.storeFor(S, l, act); if (!tot[st.id]) { tot[st.id] = 0; order.push(st); } tot[st.id] += B.cost(S, l, st); });
        add(sc, h('div', { style: 'margin-top:6px;font-weight:600;color:var(--accent)' }, f('Split shop: %s', B.eur(order.reduce(function (s, st) { return s + tot[st.id]; }, 0)))),
          sub(order.map(function (st) { return st.name + ' ' + B.eur(tot[st.id]); }).join(' + ')));
      }
      add(sc, h('div', { class: 'wrapflex', style: 'margin-top:8px' },
        S.stores.length > 1 ? btn('🏪 ' + t('Split by aisle…'), splitSheet, 'small') : null,
        btn('📍 ' + t('Nearest & cheapest'), function () { nearestShops(buyLines); }, 'small'),
        btn((S.bulkStaples ? '✓ ' : '') + t('Bulk staples (4 weeks)'), function () { S.bulkStaples = !S.bulkStaples; saveSettings(); render(); }, 'small')));
    }
    // receipts: each belongs to one shop and is compared with that shop's part of the list; typed prices stay exact
    var recs = T('receipts').slice().sort(function (a, b) { return b.time - a.time; }), shops = [];
    if (act && B.split(S, act)) buyLines.forEach(function (l) { var st = B.storeFor(S, l, act); if (st && shops.indexOf(st) < 0) shops.push(st); });
    else if (act) shops.push(act);
    var likely = 0, calibrated = false;
    shops.forEach(function (st) { var bk = B.basket(S, buyLines, act, st), rf = B.storeReceiptFactor(recs, st.id); if (rf !== 1) calibrated = true; likely += B.calibratedTotal(bk.known, bk.model, rf); });
    var rc = h('div', { style: 'margin-top:10px;border-top:1px solid var(--line);padding-top:8px' }, h('b', null, '🧾 ' + t('Receipts')));
    if (calibrated) {
      if (shops.length === 1) { var pct = Math.round((B.storeReceiptFactor(recs, shops[0].id) - 1) * 100); add(rc, sub(pct >= 0 ? f('Your receipts run %d%% above Basil\'s estimates.', pct) : f('Your receipts run %d%% below Basil\'s estimates.', -pct))); }
      else add(rc, sub(t('Corrected shop by shop from your receipts.')));
      add(rc, h('div', { style: 'font-weight:600;color:var(--accent)' }, f('This list will likely cost about %s.', B.eur(likely))));
    } else add(rc, sub(t('After shopping, note what you paid: Basil learns how close its estimates are.')));
    // 🗑 deletes at once, with Undo (puts it back with the same time, so sync sees no change)
    recs.slice(0, 3).forEach(function (x) {
      var st = B.store(x.store);
      add(rc, h('div', { class: 'row' }, h('span', { class: 'grow sub' }, fmtDate(x.time) + ' · ' + (st ? st.name : x.store) + ' · ' + B.eur(x.actual) + '  (' + f('estimate %s', B.eur(x.estimate)) + ')'),
        h('button', { class: 'icon-btn', 'aria-label': t('Delete this receipt?'), onclick: function () {
          state.tables.receipts = T('receipts').filter(function (y) { return y.time !== x.time; }); save(); render();
          toast(t('Receipt deleted'), function () { state.tables.receipts = T('receipts').filter(function (y) { return y.time !== x.time; }).concat([x]); save(); render(); });
        } }, '🗑')));
    });
    function askPaid(st) {
      var bk = B.basket(S, buyLines, act, st), est = bk.known + bk.model;
      var i = h('input', { type: 'number', inputmode: 'decimal', step: '0.01', placeholder: '€' });
      sheet(t('What did I pay?'), h('div', null, sub(f('Basil estimated %s at %s.', B.eur(est), st ? st.name : t('your shop'))), i), t('Save'), function () {
        var v = parseFloat(String(i.value).replace(',', '.'));
        if (!(v > 0 && v <= 5000)) { toast(t('Enter a number')); return false; }
        var tm = Date.now(); T('receipts').forEach(function (x) { if (x.time >= tm) tm = x.time + 1; });
        T('receipts').push({ time: tm, store: st ? st.id : '', estimate: Math.round(est * 100) / 100, actual: v, known_est: Math.round(bk.known * 100) / 100 }); save(); toast(t('Receipt saved')); render();
      });
    }
    add(rc, btn('＋ ' + t('What did I pay?'), function () {
      if (shops.length <= 1) { askPaid(shops[0] || act || null); return; }
      choose(t('Which shop is this receipt from?'), shops.map(function (st) { var bk = B.basket(S, buyLines, act, st); return st.name + ' · ' + f('estimate %s', B.eur(bk.known + bk.model)); }), function (k) { askPaid(shops[k]); });
    }, 'small'));
    add(sc, rc);
    // totals first on a phone; on a wide screen they head the right-hand column
    if (window.innerWidth >= 820) add(right, sec(t('Shops & trolley')), sc); else w.insertBefore(sc, two);
    // the list
    add(left, sec(f('To buy (%d)', toBuy.length)));
    var cat = null, lc = null;
    toBuy.forEach(function (l) {
      if (l.ing.cat !== cat) {
        cat = l.ing.cat;
        var at = B.split(S, act) ? B.storeFor(S, l, act) : null;
        add(left, h('div', { class: 'sub', style: 'margin:12px 0 2px;font-weight:600' }, t(cat) + (at ? '  ·  🏪 ' + at.name : '')));
        lc = card(); add(left, lc);
      }
      add(lc, lineRow(l, false, act));
    });
    if (!toBuy.length) add(left, card(h('div', { class: 'ok-banner' }, '✓ ' + t('Everything is in the trolley.'))));
    // extras
    var extras = T('extras').slice().sort(function (a, b) { return a.pos - b.pos; });
    var ec = card(), inp = h('input', { type: 'text', placeholder: t('e.g. coffee, cat food') });
    function addExtra() { var v = inp.value.trim(); if (!v) return; T('extras').push({ pos: extras.length ? extras[extras.length - 1].pos + 1 : 0, text: v }); save(); render(); }
    inp.addEventListener('keydown', function (e) { if (e.key === 'Enter') addExtra(); });
    add(ec, h('div', { class: 'row' }, inp, btn(t('Add'), addExtra, 'small')));
    extras.forEach(function (x) {
      var key = 'x:' + x.text, on = ck.indexOf(key) >= 0, cb = h('input', { type: 'checkbox', checked: on });
      cb.addEventListener('change', function () { setChecked(key, cb.checked); render(); });
      add(ec, h('div', { class: 'list-item row' + (on ? ' done' : '') }, cb, h('span', { class: 'grow name' }, x.text),
        h('button', { class: 'icon-btn', onclick: function () { state.tables.extras = T('extras').filter(function (y) { return y !== x; }); save(); render(); } }, '✕')));
    });
    add(right, sec(t('Other things to buy')), ec);
    if (covered.length) {
      var hc = card();
      covered.forEach(function (l) { add(hc, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, B.name(l.ing)), h('span', { class: 'sub' }, B.qty(l.fromFridge, l.ing.unit) + ' ' + t('needed')))); });
      add(right, sec('🧊 ' + f('Already at home (%d)', covered.length)), hc);
    }
    if (inTrolley.length) {
      var toMove = inTrolley.filter(function (l) { return ck.indexOf('moved:' + l.ing.id) < 0 && l.ing.cat !== 'Oils, Spices & Condiments'; });
      add(right, sec('✓ ' + f('In the trolley (%d)', inTrolley.length)));
      if (toMove.length) add(right, btn('🧊  ' + f('Put %d items in the Kitchen', toMove.length), function () { moveToKitchen(toMove); }, 'primary wide'));
      var tc = card();
      inTrolley.forEach(function (l) { add(tc, lineRow(l, true, act)); });
      add(right, tc);
    }
    add(w, h('p', { class: 'sub' }, t('Prices are rough estimates: typical Italian shelf prices adjusted by each chain\'s general price level. They are not live prices or current offers.')));
  }
  function lineRow(l, done, act) {
    var st = B.storeFor(S, l, act), cb = h('input', { type: 'checkbox', checked: done });
    cb.addEventListener('change', function () { setChecked(l.ing.id, cb.checked); render(); });
    var own = st && S._own[st.id + ':' + l.ing.id] != null;
    var price = h('button', { class: 'chip price', style: own ? 'color:var(--accent)' : '', onclick: function () { if (st) askPrice(l, st); } }, (own ? '' : '≈') + B.eur(B.cost(S, l, st)) + (st ? ' ✎' : ''));
    return h('div', { class: 'list-item row' + (done ? ' done' : '') }, cb,
      h('div', { class: 'grow tap', onclick: function () { lineMenu(l); } }, h('div', { class: 'name' }, B.name(l.ing)), h('div', { class: 'sub' }, B.packText(l)),
        !done && oftenWasted().indexOf(l.ing.id) >= 0 ? h('div', { class: 'sub', style: 'color:var(--warn)' }, '🗑 ' + t('You often throw this away: buy a smaller pack or freeze some')) : null), price);
  }
  // thrown away twice or more in the last 60 days (Kitchen.oftenWasted on Android)
  function oftenWasted() { var since = Date.now() - 60 * B.DAY; return B.oftenWasted(T('waste').filter(function (x) { return x.time >= since; }), 2); }
  function lineMenu(l) {
    choose(B.name(l.ing), [{ label: t('Used in'), sub: (l.usedIn || []).join(', ') }, t('I always have this (pantry staple)'), t('Use what I have first')], function (i) {
      if (i === 1) { if (!B.has(S.pantry, l.ing.id)) S.pantry.push(l.ing.id); saveSettings(); render(); toast(t('Added to your staples')); }
      if (i === 2) { if (!B.has(S.useUp, l.ing.id)) S.useUp.push(l.ing.id); saveSettings(); render(); }
    });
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
      var fr = fridge(), now = Date.now();
      lines.forEach(function (l) {
        var q = l.packs * l.ing.pack, e = exp[l.ing.id].value ? new Date(exp[l.ing.id].value + 'T12:00').getTime() : 0;
        if (fr[l.ing.id]) { fr[l.ing.id].qty += q; fr[l.ing.id].added = now; if (e) fr[l.ing.id].expires = e; }
        else T('fridge').push({ id: l.ing.id, qty: q, added: now, expires: e });
        setChecked('moved:' + l.ing.id, true);
      });
      save(); refreshDerived(); render(); toast(f('%d items moved', lines.length));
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
            add(b, h('div', { class: 'list-item' }, h('div', { class: 'row' }, h('b', { class: 'grow' }, (k === 0 ? '⭐ ' : '') + x.name), h('span', { class: 'price' }, B.eur(x.total))),
              sub(x.km.toFixed(1) + ' km' + (x.address ? ' · ' + x.address : '')),
              h('a', { href: 'https://maps.apple.com/?daddr=' + x.lat + ',' + x.lon, target: '_blank', class: 'small' }, t('Directions'))));
          });
          sheet('📍 ' + t('Nearest & cheapest'), b);
        }).catch(function () { toast(t('Couldn\'t reach the map service. Check your connection.')); });
    }, function () { toast(t('Location permission was refused')); }, { enableHighAccuracy: false, timeout: 15000 });
  }

  /* ======================= KITCHEN ======================= */
  function levelName(l) { return l >= 3 ? t('Full') : l === 2 ? t('Half') : l === 1 ? t('Low') : t('Out'); }
  function thrownAway(r, g) {
    choose('🗑 ' + f('Threw away %s', B.name(g).toLowerCase()), [f('All of it (%s)', B.qty(r.qty, g.unit)), t('About half')], function (i) {
      var q = i === 0 ? r.qty : (B.round(r.qty / 2, g.unit) || r.qty / 2), now = Date.now(), wt = T('waste');
      var tm = now; wt.forEach(function (x) { if (x.time >= tm) tm = x.time + 1; });
      wt.push({ time: tm, ing: g.id, qty: q, reason: B.daysLeft(r, now) < 0 ? 'expired' : '' });
      if (i === 0 || r.qty - q <= 0) state.tables.fridge = T('fridge').filter(function (x) { return x.id !== r.id; }); else r.qty -= q;
      var before = JSON.stringify(r), tmK = tm;
      save(); refreshDerived(); render();
      toast(t('Noted'), function () {
        state.tables.waste = T('waste').filter(function (x) { return x.time !== tmK; });
        var back = JSON.parse(before), rest = T('fridge').filter(function (x) { return x.id !== back.id; }); rest.push(back); state.tables.fridge = rest;
        save(); refreshDerived(); render();
      });
    });
  }
  function renderKitchen(w) {
    setTitle(t('Kitchen'), h('button', { class: 'btn small', onclick: addFridgeItem }, '＋'));
    var now = Date.now(), items = T('fridge').slice().sort(function (a, b) { return B.useBy(a) - B.useBy(b); });
    add(w, h('div', { class: 'wrapflex' }, btn('＋ ' + t('Add food'), addFridgeItem, 'small'), btn('📷 ' + t('Scan'), function () { scan('kitchen'); }, 'small'),
      items.length ? btn('✓ ' + t('Quick check'), function () { kitchenAudit(null); }, 'small') : null));
    add(w, sec(f('Fridge & cupboard (%d)', items.length)));
    var c = card();
    if (!items.length) add(c, sub(t('Nothing here yet. Things you put away from the shopping list show up here, and plans use them first.')));
    items.forEach(function (r) {
      var g = B.ING[r.id]; if (!g) return;
      var dl = B.daysLeft(r, now), coarse = B.coarse(g);
      var when = dl < 0 ? t('past its use-by') : dl === 0 ? t('use today') : B.pl('days_left', dl, '%d day left', '%d days left');
      add(c, h('div', { class: 'list-item row tap', onclick: function () { coarse ? stepLevel(r, g) : editFridge(r, g); } },
        h('div', { class: 'grow' }, h('div', { style: 'font-weight:600' }, B.name(g) + (B.has(S.useUp, r.id) ? '  ⭐' : '')), h('div', { class: 'sub', style: dl <= 1 ? 'color:var(--warn)' : '' }, when)),
        h('b', { style: 'color:var(--accent)' }, coarse ? levelName(B.level(r, g)) : B.qty(r.qty, g.unit)),
        h('button', { class: 'icon-btn', 'aria-label': t('Threw it away'), onclick: function (ev) { ev.stopPropagation(); thrownAway(r, g); } }, '🗑')));
    });
    var wl = T('waste').filter(function (x) { return x.time >= now - 30 * B.DAY; });
    if (wl.length) add(c, h('div', { class: 'sub', style: 'color:var(--warn);margin-top:6px' }, '🗑 ' + f('Thrown away in the last 30 days: %d items, about %s', wl.length, B.eur(B.wasteValue(wl)))));
    var ow = B.oftenWasted(wl, 2).slice(0, 4).map(function (id) { return B.ING[id] ? B.name(B.ING[id]) : id; });
    if (ow.length) add(c, sub(f('Most often: %s', ow.join(', '))));
    add(w, c);
    add(w, sub(t('Oils, spices and sauces show Full / Half / Low: tap to step down when one runs low.')));
    add(w, sub(t('Use-by dates are rough guides for opened food. Always check the pack and trust your nose.')));
    var fz = T('freezer').filter(function (x) { return x.portions > 0; });
    add(w, sec('❄️ ' + t('Freezer')));
    var fc = card();
    if (!fz.length) add(fc, sub(t('Extra portions you freeze appear here; plans can use them on busy days.')));
    fz.forEach(function (x) {
      var r = B.BY_ID[x.rid];
      add(fc, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, r ? B.name(r) : x.rid), btn('−', function () { x.portions--; state.tables.freezer = T('freezer').filter(function (y) { return y.portions > 0; }); save(); render(); }, 'small'),
        h('b', null, ' ' + x.portions + ' '), btn('＋', function () { x.portions++; save(); render(); }, 'small')));
    });
    add(fc, btn('＋ ' + t('Add portions'), function () { pickRecipe(t('What did you freeze?'), null, function (r) { T('freezer').push({ rid: r.id, portions: 2, added: Date.now() }); save(); render(); }); }, 'small'));
    add(w, fc);
  }
  function stepLevel(r, g) {
    var l = B.level(r, g) - 1;
    if (l <= 0) state.tables.fridge = T('fridge').filter(function (x) { return x !== r; });
    else r.qty = Math.max(B.round(B.LEVEL_FRACTION[l] * g.pack, g.unit), g.unit === 'pc' ? 0.25 : 1);
    save(); refreshDerived(); render(); toast(B.name(g) + ': ' + levelName(Math.max(0, l)));
  }
  function addFridgeItem() {
    pickIngredient(t('Add to the kitchen'), function (g) {
      askQty(g, g.pack, function (q) {
        var fr = fridge();
        if (fr[g.id]) fr[g.id].qty += q; else T('fridge').push({ id: g.id, qty: q, added: Date.now(), expires: 0 });
        save(); refreshDerived(); render();
      });
    });
  }
  function editFridge(r, g) {
    var q = numIn(r.qty, g.unit === 'pc' ? 0.25 : 5), d = h('input', { type: 'date' }), use = h('input', { type: 'checkbox', checked: B.has(S.useUp, r.id) });
    if (r.expires > 0) { var dt = new Date(r.expires); d.value = dt.getFullYear() + '-' + ('0' + (dt.getMonth() + 1)).slice(-2) + '-' + ('0' + dt.getDate()).slice(-2); }
    sheet(B.name(g), h('div', null, h('div', { class: 'row' }, h('span', { class: 'grow' }, t('Amount') + ' (' + g.unit + ')'), q),
      h('div', { class: 'row', style: 'margin-top:8px' }, h('span', { class: 'grow' }, t('Use by')), h('div', { style: 'width:170px' }, d)),
      h('label', { class: 'check' }, use, t('Use this up first in plans')),
      btn('🗑 ' + t('Remove'), function () { state.tables.fridge = T('fridge').filter(function (x) { return x !== r; }); save(); refreshDerived(); render(); sheets[sheets.length - 1](); }, 'warn small')),
      t('Save'), function () {
        var v = parseFloat(q.value); if (v > 0) r.qty = v;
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
    var day = nday || Date.now(), key = B.dayKey(day), tg = B.targets(S), log = foodLog().filter(function (e) { return e.day === key; }).sort(function (a, b) { return a.time - b.time; });
    setTitle(t('Nutrition'));
    add(w, h('div', { class: 'row' }, btn('‹', function () { nday = day - B.DAY; render(); }, 'small'), h('b', { class: 'grow', style: 'text-align:center' }, key === B.dayKey(Date.now()) ? t('Today') : fmtDate(day)),
      btn('›', function () { nday = day + B.DAY; render(); }, 'small')));
    var n = B.nut(); log.forEach(function (e) { B.nadd(n, e, 1); });
    var bd = B.breakdown(S);
    var tc = card(h('div', { class: 'row' }, h('b', { class: 'grow', style: 'font-size:22px' }, Math.round(n.kcal) + ' / ' + tg.kcal + ' kcal')),
      sub(bd.custom ? f('Your own target: %d kcal', bd.total) : t('Base') + ' ' + bd.base + (bd.goal ? (bd.goal > 0 ? ' + ' : ' − ') + t('Goal') + ' ' + Math.abs(bd.goal) : '') + ' = ' + bd.total + ' kcal'));
    var week = weekAvg(day);
    [['kcal', 'Energy', tg.kcal, 'kcal'], ['prot', 'Protein', tg.protMin, 'g'], ['carb', 'Carbs', tg.carbHi, 'g'], ['fat', 'Fat', tg.fatHi, 'g'], ['fibre', 'Fibre', tg.fibreMin, 'g'],
      ['sugar', 'Sugars', tg.sugarMax, 'g'], ['salt', 'Salt', tg.saltMax, 'g'], ['fv', 'Fruit & veg', tg.fvMin, 'g']].forEach(function (x) {
      var v = n[x[0]], frac = v / x[2], limit = x[0] === 'sugar' || x[0] === 'salt' || x[0] === 'fat' || x[0] === 'carb';
      var label = x[0] === 'fv' ? f('%s of %s portions', B.portions(v), B.portions(x[2])) : Math.round(v * (x[0] === 'salt' ? 10 : 1)) / (x[0] === 'salt' ? 10 : 1) + ' / ' + Math.round(x[2]) + ' ' + x[3];
      var bar = h('div', { class: 'bar' }, h('div', { class: limit && frac > 1.05 ? 'over' : '', style: 'width:' + Math.min(100, frac * 100) + '%' }));
      if (week.days) add(bar, h('i', { class: 'mark', style: 'left:' + Math.min(99, week.n[x[0]] / x[2] * 100) + '%' }));
      add(tc, h('div', { style: 'margin-top:8px' }, h('div', { class: 'row small' }, h('span', { class: 'grow' }, t(x[1])), h('span', { class: 'sub' }, label)), bar));
    });
    if (week.days) add(tc, sub(f('Marks show your 7-day average (%d days logged).', week.days)));
    // adaptive estimate from 4 weeks of eating and weighing (same maths as Android)
    var now = Date.now(), from = now - 28 * B.DAY, fromKey = B.dayKey(from), todayKey = B.dayKey(now), dk = {};
    foodLog().forEach(function (e) { if (e.day >= fromKey && e.day < todayKey) dk[e.day] = (dk[e.day] || 0) + (+e.kcal || 0); });
    var ad = B.adaptiveTdee(dk, T('weights').filter(function (x) { return x.time >= from; }).sort(function (a, b) { return a.time - b.time; }));
    if (ad) {
      var target = B.adaptiveTarget(S, ad[0]);
      add(tc, h('div', { class: 'row', style: 'margin-top:10px' }, h('span', { class: 'grow sub' }, '📈 ' + f('From your log: you use about %d kcal a day (%d days logged, weight over %d days).', ad[0], ad[1], ad[2])),
        Math.abs(target - tg.kcal) >= 50 ? btn(f('Use %d', target), function () { S.kcalCustom = target; saveSettings(); toast(f('Daily target set to %d kcal (change it in Settings)', target)); render(); }, 'small') : null));
    }
    add(w, tc);
    // water
    var gl = water(key);
    add(w, card(h('div', { class: 'row' }, h('span', { class: 'grow' }, '💧 ' + t('Water') + ': ' + gl + ' / ' + tg.water), btn('−', function () { setWater(key, Math.max(0, gl - 1)); render(); }, 'small'), btn('＋', function () { setWater(key, gl + 1); render(); }, 'small'))));
    // log
    add(w, sec(t('Food log')));
    var lc = card();
    if (!log.length) add(lc, sub(t('Nothing logged for this day.')));
    log.forEach(function (e) {
      add(lc, h('div', { class: 'list-item row' }, h('div', { class: 'grow' }, h('div', null, e.name), sub(B.mealName(e.meal) + ' · ' + Math.round(e.kcal) + ' kcal · ' + Math.round(e.prot) + ' g ' + t('protein'))),
        h('button', { class: 'icon-btn', onclick: function () { var a = foodLog(), i = a.indexOf(e); a.splice(i, 1); save(); render(); toast(t('Removed'), function () { a.push(e); save(); render(); }); } }, '✕')));
    });
    add(lc, h('div', { class: 'wrapflex', style: 'margin-top:8px' },
      btn('＋ ' + t('Food'), function () { pickIngredient(t('Add food'), function (g) { askQty(g, g.unit === 'pc' ? 1 : 100, function (q) { chooseMeal(function (m) { addLog(logEntry(key, m, B.name(g) + ' · ' + B.qty(q, g.unit), g.id, B.ofIng(g, q))); render(); }); }); }); }, 'small'),
      btn('＋ ' + t('Recipe'), function () { pickRecipe(t('Add a recipe'), null, function (r) { eatenSheet(r, function (sv) { chooseMeal(function (m) { addLog(logEntry(key, m, B.name(r) + (sv !== 1 ? ' ×' + sv : ''), r.id, B.nadd(B.nut(), B.ofRecipe(r), sv))); render(); }); }); }); }, 'small'),
      btn('📷 ' + t('Scan'), function () { scan('log', key); }, 'small'),
      btn('＋ ' + t('Quick entry'), function () { quickEntry(key); }, 'small')));
    add(w, lc);
    // planned meals for this day
    if (plan) {
      var d = Math.round((B.mondayOf(day) - B.mondayOf(plan.start)) / B.DAY) === 0 ? (new Date(day).getDay() + 6) % 7 : -1;
      if (d >= 0) {
        var refs = loggedRefs(), todo = plan.days[d].filter(function (s) { return s.rid && !s.skip && !refs[slotRef(d, s)]; });
        if (todo.length) {
          var pc = card(h('b', null, t('Planned today')));
          todo.forEach(function (s) { add(pc, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, B.mealName(s.meal) + ': ' + B.name(B.BY_ID[s.rid])), btn('✓ ' + t('Eaten'), function () { logSlot(d, s, 1); render(); }, 'small'))); });
          add(w, pc);
        }
      }
    }
    // quick log
    var freq = B.frequent(foodLog(), B.dayKey(day - 30 * B.DAY), 6), yest = foodLog().filter(function (e) { return e.day === B.dayKey(day - B.DAY) && !(e.ref && e.ref.indexOf('plan:') === 0); });
    if (freq.length || yest.length) {
      var ql = h('div', { class: 'wrapflex' });
      freq.forEach(function (e) { add(ql, chip('↺ ' + e.name + ' · ' + Math.round(e.kcal), false, function () { var c = JSON.parse(JSON.stringify(e)); delete c.id; c.day = key; c.time = Date.now(); addLog(c); toast(f('Logged %s', e.name)); render(); })); });
      if (yest.length) add(ql, chip('📋 ' + f('Same as yesterday (%d)', yest.length), false, function () { yest.forEach(function (e, i) { var c = JSON.parse(JSON.stringify(e)); delete c.id; c.day = key; c.time = Date.now() + i; addLog(c); }); render(); }));
      add(w, sec(t('Log again with one tap')), ql);
    }
    // gaps & last 7 days
    var waterMap = {}; T('water').forEach(function (x) { waterMap[x.day] = x.glasses; });
    if (S.gapFlags) B.gaps(foodLog(), waterMap, tg, day).forEach(function (g) {
      var txt = { protein: 'Protein low', fibre: 'Fibre low', fv: 'Fruit & veg low', kcal_low: 'Eating well under your target', water: 'Water low' }[g.what];
      add(w, h('div', { class: 'banner' }, '📌 ' + t(txt) + ' — ' + f('%d of the last %d days', g.days, g.of)));
    });
    add(w, sec('📈 ' + t('Last 7 days')));
    var ch = h('div', { class: 'chart' });
    for (var i = 6; i >= 0; i--) {
      var k = B.dayKey(day - i * B.DAY), kc = foodLog().filter(function (e) { return e.day === k; }).reduce(function (s, e) { return s + e.kcal; }, 0);
      add(ch, h('div', null, h('span', null, kc ? String(Math.round(kc)) : ''), h('i', { style: 'height:' + Math.min(100, kc / tg.kcal * 80) + '%' + (kc > tg.kcal * 1.1 ? ';background:var(--warn)' : '') }), fmtDate(day - i * B.DAY, { weekday: 'narrow' })));
    }
    add(w, card(ch));
    // weight
    var ws = T('weights').slice().sort(function (a, b) { return a.time - b.time; });
    var wc = card(h('div', { class: 'row' }, h('span', { class: 'grow' }, '⚖️ ' + t('Weight') + (ws.length ? ': ' + ws[ws.length - 1].kg + ' kg' : '')), btn('＋ ' + t('Log weight'), function () {
      var i = numIn(ws.length ? ws[ws.length - 1].kg : S.weightKg, 0.1);
      sheet(t('Log weight'), h('div', { class: 'row' }, h('span', { class: 'grow' }, 'kg'), i), t('Save'), function () { var v = parseFloat(i.value); if (!(v > 20 && v < 400)) return false; T('weights').push({ time: Date.now(), kg: v }); S.weightKg = Math.round(v); saveSettings(); save(); render(); });
    }, 'small')));
    if (ws.length > 1) {
      var last = ws.slice(-12), mn = Math.min.apply(null, last.map(function (x) { return x.kg; })) - 0.5, mx = Math.max.apply(null, last.map(function (x) { return x.kg; })) + 0.5;
      var pts = last.map(function (x, k) { return (k / (last.length - 1) * 300) + ',' + (60 - (x.kg - mn) / (mx - mn) * 56); }).join(' ');
      add(wc, h('div', { html: '<svg viewBox="0 0 300 64" width="100%" height="64"><polyline points="' + pts + '" fill="none" stroke="currentColor" stroke-width="2.5" style="color:var(--accent)"/></svg>' }));
    }
    add(w, wc);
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
    close = sheet('📷 ' + t('Scan a barcode'), b, null, null, { onClose: stop });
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
    var i = numIn(S[key], step, function (v) { if (isFinite(v)) { S[key] = Math.max(min, Math.min(max, Math.round(v))); saveSettings(); render(); } });
    return h('div', { class: 'row', style: 'margin:6px 0' }, h('span', { class: 'grow' }, t(label)), i);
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
    var c = card(h('b', null, '💼 ' + t('Work lunches')), sub(t('On these days lunch is packed.')));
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
  function renderSettings(w) {
    setTitle(t('Settings'));
    add(w, sec(t('Look & language')));
    var lc = card();
    add(lc, h('div', { class: 'wrapflex' }, [['auto', 'Automatic'], ['en', 'English'], ['it', 'Italiano']].map(function (l) { return chip(t(l[1]), S.lang === l[0], function () { S.lang = l[0]; saveSettings(); render(); }); })));
    add(lc, h('div', { class: 'wrapflex', style: 'margin-top:8px' }, [['system', 'System'], ['light', 'Light'], ['dark', 'Dark']].map(function (l) { return chip(t(l[1]), S.theme === l[0], function () { S.theme = l[0]; saveSettings(); render(); }); })));
    add(lc, h('div', { class: 'wrapflex', style: 'margin-top:8px' }, ACCENTS.map(function (col, k) { return h('button', { class: 'chip' + (S.accent === k ? ' on' : ''), style: 'border-color:' + col + (S.accent === k ? ';background:' + col : ''), onclick: function () { S.accent = k; saveSettings(); render(); } }, t(ACCENT_NAMES[k])); })));
    add(w, lc);
    add(w, sec(t('Diet'))); dietSection(w);
    var mc = card();
    add(mc, numRow('Vegetarian days per week', 'veggieDays', 1, 0, 7));
    add(mc, numRow('Fish meals per week', 'fishPerWeek', 1, 0, 14));
    add(mc, toggleRow('I love spicy food', 'loveSpicy'));
    add(mc, h('div', { class: 'row', style: 'margin-top:6px' }, h('span', { class: 'grow' }, t('Dislikes') + ': ' + (S.dislikes.map(function (id) { return B.ING[id] ? B.name(B.ING[id]) : id; }).join(', ') || '—')),
      btn('＋', function () { pickIngredient(t('Never use'), function (g) { if (!B.has(S.dislikes, g.id)) S.dislikes.push(g.id); saveSettings(); render(); }); }, 'small'),
      S.dislikes.length ? btn(t('Clear'), function () { S.dislikes = []; saveSettings(); render(); }, 'small') : null));
    var cuisines = []; B.RECIPES.forEach(function (r) { if (!r.custom && !r.ready && cuisines.indexOf(r.cuisine) < 0) cuisines.push(r.cuisine); }); cuisines.sort();
    add(mc, h('b', { style: 'display:block;margin-top:10px' }, t('Cuisines')), sub(t('Tap once to love, twice to avoid.')));
    add(mc, h('div', { class: 'wrapflex' }, cuisines.map(function (cu) {
      var love = B.has(S.cuisinesLove, cu), avoid = B.has(S.cuisinesAvoid, cu);
      return h('button', { class: 'chip' + (love ? ' on' : ''), style: avoid ? 'text-decoration:line-through;opacity:.6' : '', onclick: function () {
        if (love) { toggleIn(S.cuisinesLove, cu); S.cuisinesAvoid.push(cu); } else if (avoid) toggleIn(S.cuisinesAvoid, cu); else S.cuisinesLove.push(cu);
        saveSettings(); render();
      } }, (love ? '♥ ' : '') + t(cu));
    })));
    add(w, mc);
    add(w, sec(t('Your week'))); householdSection(w); workSection(w);
    var pc = card();
    add(pc, toggleRow('Budget mode', 'budget', 'Favour cheaper recipes.'));
    add(pc, toggleRow('Seasonal produce', 'seasonal', 'Favour fruit and veg in season in Italy.'));
    add(pc, toggleRow('Balanced suggestions', 'balanced', 'Balance each day\'s calories, protein, carbs, fat, fibre and veg.'));
    add(pc, toggleRow('Plan from what\'s in the kitchen', 'planFromFridge'));
    add(pc, toggleRow('Prefer ingredients that keep', 'keepsWell', 'Tins, grains and frozen food.'));
    add(w, pc);
    add(w, sec('🏋️ ' + t('You & your goals')));
    var fc = card();
    add(fc, h('div', { class: 'wrapflex' }, [['f', 'Female'], ['m', 'Male'], ['x', 'Prefer not to say']].map(function (x) { return chip(t(x[1]), S.sex === x[0], function () { S.sex = x[0]; saveSettings(); render(); }); })));
    add(fc, numRow('Age', 'age', 1, 14, 100), numRow('Height (cm)', 'heightCm', 1, 120, 230), numRow('Weight (kg)', 'weightKg', 1, 30, 300));
    add(fc, h('b', null, t('Activity')));
    add(fc, h('div', { class: 'wrapflex' }, ['Sedentary', 'Lightly active', 'Active', 'Very active'].map(function (x, k) { return chip(t(x), S.activity === k, function () { S.activity = k; saveSettings(); render(); }); })));
    add(fc, h('b', { style: 'display:block;margin-top:8px' }, t('Goal')));
    add(fc, h('div', { class: 'wrapflex' }, [['keep', 'Keep my weight'], ['lose', 'Lose weight'], ['gain', 'Gain weight']].map(function (x) { return chip(t(x[1]), S.weightGoal === x[0], function () { S.weightGoal = x[0]; saveSettings(); render(); }); })));
    add(fc, h('b', { style: 'display:block;margin-top:8px' }, t('Gym')));
    add(fc, h('div', { class: 'wrapflex' }, [['none', 'Off'], ['muscle', 'Build muscle'], ['cut', 'Cut']].map(function (x) { return chip(t(x[1]), S.fitness === x[0], function () { S.fitness = x[0]; saveSettings(); render(); }); })));
    add(fc, numRow('Own calorie target (0 = estimate)', 'kcalCustom', 10, 0, 6000));
    add(fc, toggleRow('Show recurring nutrient gaps', 'gapFlags'));
    add(fc, sub(f('Estimated: %d kcal a day', B.estimateKcal(S))));
    add(w, fc);
    add(w, sec('🛒 ' + t('Shops'))); shopsSection(w);
    var ac = card(h('b', null, t('Aisle order')), sub(t('The shopping list follows this order.')));
    var order = B.categoryOrder(S);
    order.forEach(function (c, k) {
      add(ac, h('div', { class: 'list-item row' }, h('span', { class: 'grow' }, t(c)),
        btn('↑', function () { if (k > 0) { var o = order.slice(); o.splice(k - 1, 0, o.splice(k, 1)[0]); setAisles(o); } }, 'small'),
        btn('↓', function () { if (k < order.length - 1) { var o = order.slice(); o.splice(k + 1, 0, o.splice(k, 1)[0]); setAisles(o); } }, 'small')));
    });
    add(w, ac);
    var stc = card(h('b', null, t('Pantry staples')), sub(t('Always at home, so never on the list.')));
    add(stc, h('div', { class: 'wrapflex', style: 'margin-top:6px' }, S.pantry.map(function (id) { var g = B.ING[id]; return chip((g ? B.name(g) : id) + ' ✕', false, function () { toggleIn(S.pantry, id); saveSettings(); render(); }); }),
      chip('＋', false, function () { pickIngredient(t('Pantry staples'), function (g) { if (!B.has(S.pantry, g.id)) S.pantry.push(g.id); saveSettings(); render(); }); })));
    add(w, stc);
    if (S.hidden.length) add(w, card(h('b', null, t('Hidden recipes')), h('div', { class: 'wrapflex', style: 'margin-top:6px' }, S.hidden.map(function (id) { var r = B.BY_ID[id]; return chip((r ? B.name(r) : id) + ' ✕', false, function () { toggleIn(S.hidden, id); saveSettings(); render(); }); }))));
    // own ingredients & links
    var oc = card(h('b', null, '🧺 ' + t('My ingredients')), sub(t('Things Basil doesn\'t know yet. They work everywhere: recipes, the shopping list, prices, allergens and nutrition.')));
    T('custom_ingredients').forEach(function (row) {
      var g = B.ING[row.id]; if (!g) return;
      add(oc, h('div', { class: 'list-item row tap', onclick: function () { ingredientSheet(g, null, null); } }, h('span', { class: 'grow' }, B.name(g)), h('span', { class: 'sub' }, B.qty(g.pack, g.unit) + ' · ' + B.eur(g.price)),
        h('button', { class: 'icon-btn', onclick: function (e) { e.stopPropagation(); confirmSheet(t('Delete this ingredient?'), t('Recipes that use it will lose that line.'), t('Delete'), function () { state.tables.custom_ingredients = T('custom_ingredients').filter(function (x) { return x.id !== row.id; }); save(); applyIngredients(); loadCustom(); render(); }); } }, '✕')));
    });
    add(oc, btn('＋ ' + t('Add an ingredient'), function () { ingredientSheet(null, '', function () { render(); }); }, 'small'));
    var als = T('ingredient_aliases');
    if (als.length) {
      add(oc, h('b', { style: 'display:block;margin-top:10px' }, t('Your links (tap to remove)')));
      als.forEach(function (a) { var g = B.ING[a.ing]; add(oc, h('div', { class: 'list-item tap sub', onclick: function () { state.tables.ingredient_aliases = als.filter(function (x) { return x !== a; }); save(); applyIngredients(); render(); } }, '“' + a.alias + '” → ' + (g ? B.name(g) : a.ing))); });
    }
    add(w, oc);
    // reminders
    add(w, sec('⏰ ' + t('Reminders')));
    var rc = card(sub(nativeBridge() ? t('Basil sends these as notifications.') : t('iPhone web apps can\'t send notifications, so Basil puts them in your Calendar instead, each with an alert. Add them again after you change the plan.')));
    function timeRow(label, flag, key) {
      var cb = h('input', { type: 'checkbox', checked: !!S[flag] }), tm = h('input', { type: 'time', style: 'width:110px', value: ('0' + Math.floor(S[key] / 60)).slice(-2) + ':' + ('0' + S[key] % 60).slice(-2) });
      cb.addEventListener('change', function () { S[flag] = cb.checked; saveSettings(); scheduleNative(); });
      tm.addEventListener('change', function () { var m = /(\d+):(\d+)/.exec(tm.value); if (m) { S[key] = +m[1] * 60 + +m[2]; saveSettings(); scheduleNative(); } });
      return h('div', { class: 'row', style: 'margin:6px 0' }, h('label', { class: 'check grow' }, cb, t(label)), tm);
    }
    add(rc, timeRow('Evening: what\'s on tomorrow', 'remindPrep', 'prepTime'));
    add(rc, timeRow('What\'s for dinner', 'remindDinner', 'dinnerTime'));
    var lc2 = h('input', { type: 'checkbox', checked: !!S.remindLead });
    lc2.addEventListener('change', function () { S.remindLead = lc2.checked; saveSettings(); scheduleNative(); });
    add(rc, h('label', { class: 'check' }, lc2, h('div', null, t('Advance prep (soaking, marinating, thawing)'), sub(t('8–12 hours ahead for overnight jobs, never between 23:00 and 07:00.')))));
    if (!nativeBridge()) add(rc, btn('📅 ' + t('Add this week to Calendar'), exportCalendar, 'primary small'));
    add(w, rc);

    // sync
    add(w, sec('⇅ ' + t('Sync')));
    var syc = card(sub(t('Keeps Basil on this iPhone and on Android the same, through the Basil server on your computer (serve.py) over the hotspot or Wi-Fi. No cloud account.')));
    var last = +meta('syncAt') || 0;
    if (meta('syncConflict') === '1') add(syc, h('div', { class: 'banner' }, '⚠ ' + t('Both phones changed since the last sync. Tap Sync now to choose what to keep.')));
    add(syc, sub(last ? f('Last synced: %s', new Date(last).toLocaleString(B.it ? 'it-IT' : 'en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })) : t('Not synced yet.')));
    var auto = h('input', { type: 'checkbox', checked: !!(state.prefs.autoSync && state.prefs.autoSync.v) });
    auto.addEventListener('change', function () { state.prefs.autoSync = { t: 'bool', v: auto.checked }; save(); });
    add(syc, h('label', { class: 'check' }, auto, h('div', { class: 'grow' }, t('Sync by itself when the server is reachable'), sub(t('When Basil opens and when you leave it. If both phones changed, it waits for you.')))));
    add(syc, h('div', { class: 'wrapflex' }, btn('⇅ ' + t('Sync now'), function () { syncNow(false); }, 'primary small'), btn(t('How to set it up'), function () {
      sheet(t('Sync'), h('div', null,
        h('p', null, t('1. On the computer, start the Basil server (the same one used to install Basil).')),
        h('p', null, t('2. On Android: Basil → Settings → WebDAV, address http://<computer address>:8000/dav/ (the server prints it), user and password empty. Use Upload and Restore there.')),
        h('p', null, t('3. On this iPhone: open Basil while connected and tap Sync now.')),
        sub(t('The server keeps the last 20 versions in its sync/history folder, so nothing is lost if the wrong copy wins.'))));
    }, 'small')));
    add(w, syc);

    // backup
    add(w, sec('💾 ' + t('Backup')));
    add(w, card(sub(t('One file with everything: plans, food log, kitchen, prices, recipes, your own ingredients and settings. The same file works in Basil on Android.')),
      h('div', { class: 'wrapflex', style: 'margin-top:8px' }, btn('⤴ ' + t('Export backup'), exportBackup, 'small'), btn('📥 ' + t('Import backup'), importBackup, 'small'))));
    var st = card(h('b', null, t('About')), sub('Basil ' + BASIL_VERSION + ' · ' + t('for iPhone')),
      sub(standalone() ? '✓ ' + t('Installed on the Home Screen') : '⚠ ' + t('Not installed yet: in Safari tap Share → Add to Home Screen, or iOS may clear data you haven\'t used for a while.')),
      sub(window.isSecureContext ? '✓ ' + t('Works offline') : '⚠ ' + t('Opened over plain http: offline use, camera and location need https (see the guide).')),
      sub(t('Not available on iPhone: Health and Galaxy Watch sync and the home-screen widget.')));
    add(st, btn(t('Reset Basil'), function () { confirmSheet(t('Erase everything?'), t('This deletes all your data on this iPhone. Export a backup first if you want to keep it.'), t('Erase'), function () { state = { tables: {}, prefs: {} }; saveNow(); location.reload(); }); }, 'warn small'));
    add(w, st);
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
          toast('⇅ ' + t('Merged the changes from both phones'));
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
      if (!quiet) toast('⇅ ' + t('Synced: your changes are on the Basil server'));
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
        toast('⇅ ' + f('Synced: got the newer data from %s', root.device || t('another device')), localStorage.getItem('basil-before-sync') ? function () {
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
      if (same) return changed ? syncUpload(remote, quiet) : (quiet ? null : toast('⇅ ' + t('Already in sync')));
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
      if (!localStorage.getItem('basil-offline-ready')) { localStorage.setItem('basil-offline-ready', '1'); setTimeout(function () { toast('✓ ' + t('Basil is saved on this iPhone and works offline')); }, 2500); }
    });
    // a newer version arrived from the server: offer to switch now
    navigator.serviceWorker.addEventListener('controllerchange', function () {
      if (hadController) toast(t('A new version of Basil is ready'), function () { location.reload(); }, t('Reload'));
      hadController = true;
    });
  }
  if (window.matchMedia) matchMedia('(prefers-color-scheme: dark)').addEventListener('change', function () { if (S) render(false); });
  history.replaceState({ root: 1 }, '');
})();
