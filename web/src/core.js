/* Basil for iPhone: core logic, ported from the Android app (Core, Kitchen, Nutrition, Importer, Aliases, Barcode,
 * Shops, Migration). No DOM here, so it also runs under Node for the tests. */
(function (root) {
  'use strict';
  var B = {};

  /* ---------------- i18n ---------------- */
  B.it = false;
  B.IT = (typeof BASIL_IT !== 'undefined') ? BASIL_IT : {};      // English text → Italian (generated from the Android strings)
  B.PL = (typeof BASIL_PL !== 'undefined') ? BASIL_PL : {};      // plural name → [en one, en other, it one, it other]
  B.t = function (s) { return B.it && B.IT[s] != null ? B.IT[s] : s; };
  /** printf-style %s / %d / %1$s. */
  B.f = function (s) {
    var args = Array.prototype.slice.call(arguments, 1), i = 0;
    return B.t(s).replace(/%(\d+\$)?([-+ 0#,(]*\d*(?:\.\d+)?)([sdf%])/g, function (m, pos, flags, c) {
      if (c === '%') return '%';
      var v = pos ? args[parseInt(pos, 10) - 1] : args[i++];
      if (c === 'd') return String(Math.round(Number(v)));
      if (c === 'f') { var mm = /\.(\d+)/.exec(flags); return Number(v).toFixed(mm ? +mm[1] : 6); }
      return String(v);
    });
  };
  B.pl = function (name, n, one, other) {
    var p = B.PL[name];
    var s = p ? (B.it ? (n === 1 ? p[2] : p[3]) : (n === 1 ? p[0] : p[1])) : (n === 1 ? one : other);
    return s.replace(/%(\d+\$)?d/g, String(n)).replace(/%(\d+\$)?s/g, String(n));
  };

  /* ---------------- data ---------------- */
  B.CATS = ['Produce', 'Meat & Fish', 'Dairy, Eggs & Chilled', 'Bakery', 'Pasta, Rice & Grains', 'Tins & Jars', 'Oils, Spices & Condiments', 'Frozen', 'Other'];
  B.DAYS_EN = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
  B.DAYS_IT = ['Lunedì', 'Martedì', 'Mercoledì', 'Giovedì', 'Venerdì', 'Sabato', 'Domenica'];
  B.day = function (d) { return B.it ? B.DAYS_IT[d] : B.DAYS_EN[d]; };
  B.STORES = [
    ['esselunga', 'Esselunga', 1.06], ['coop', 'Coop', 1.00], ['conad', 'Conad', 1.00], ['carrefour', 'Carrefour', 1.02],
    ['pam', 'Pam', 1.03], ['despar', 'Despar / Interspar', 1.04], ['lidl', 'Lidl', 0.86], ['eurospin', 'Eurospin', 0.84],
    ['aldi', 'Aldi', 0.87], ['penny', 'Penny', 0.88], ['md', 'MD', 0.85], ['naturasi', 'NaturaSì (organic)', 1.35]
  ].map(function (a) { return { id: a[0], name: a[1], index: a[2] }; });
  B.store = function (id) { for (var i = 0; i < B.STORES.length; i++) if (B.STORES[i].id === id) return B.STORES[i]; return null; };

  B.ING = {}; B.ING_ORDER = []; B.RECIPES = []; B.BY_ID = {};

  B.parseIngredients = function (txt) {
    B.ING = {}; B.ING_ORDER = [];
    txt.split(/\r?\n/).forEach(function (line, n) {
      line = line.trim();
      if (!line || line[0] === '#') return;
      var p = line.split('|');
      if (p.length < 9) throw new Error('ingredients line ' + (n + 1));
      var g = { id: p[0], name: p[1], cat: p[2], unit: p[3], pack: +p[4], price: +p[5], kcal: +p[6], prot: +p[7], flags: p[8],
        nameIt: p.length > 9 && p[9] ? p[9] : p[1], carb: 0, fat: 0, fibre: 0, sugar: 0, salt: 0, fv: 0 };
      if (p.length > 15) { g.carb = +p[10]; g.fat = +p[11]; g.fibre = +p[12]; g.sugar = +p[13]; g.salt = +p[14]; g.fv = +p[15]; }
      B.ING[g.id] = g; B.ING_ORDER.push(g.id);
    });
  };

  B.parseRecipes = function (txt) {
    B.RECIPES = []; B.BY_ID = {};
    var cur = null;
    txt.split(/\r?\n/).forEach(function (line, n) {
      line = line.trim();
      if (!line || line[0] === '#') return;
      var p = line.split('|');
      if (p[0] === 'R') {
        cur = { id: p[1], name: p[2], meals: p[3], time: parseInt(p[4], 10), cuisine: p[5], pack: p.length > 6 ? p[6] : '',
          items: [], steps: [], stepsIt: [], nameIt: null, custom: false, source: null, forkOf: null };
        cur.ready = cur.cuisine === 'Ready meal';
        B.RECIPES.push(cur); B.BY_ID[cur.id] = cur;
      } else if (p[0] === 'I' && cur) {
        for (var i = 1; i < p.length; i++) {
          var q = p[i].trim().split(' ');
          if (!B.ING[q[0]]) throw new Error('recipe ' + cur.id + ': unknown ingredient ' + q[0]);
          cur.items.push({ id: q[0], qty: +q[1] });
        }
      } else if (p[0] === 'S' && cur) cur.steps.push(p[1]);
      else if (p[0] === 'C' && cur) cur.source = p[1];
      else throw new Error('recipes line ' + (n + 1));
    });
    B.RECIPES.forEach(B.finish);
  };

  /* swaps that work in most recipes (assets/substitutions.txt, Data.parseSwaps) */
  B.SWAPS = {};
  B.parseSwaps = function (txt) {
    B.SWAPS = {};
    String(txt || '').split('\n').forEach(function (line) {
      if (!line.trim() || line[0] === '#') return;
      var f = line.replace(/\r$/, '').split('|');
      if (f.length < 5 || !(+f[2] > 0)) return;
      (B.SWAPS[f[0]] = B.SWAPS[f[0]] || []).push({ from: f[0], to: f[1], ratio: +f[2], note: f[3], noteIt: f[4] });
    });
  };
  B.swaps = function (id, s) {
    var b = B.blocked(s);
    return (B.SWAPS[id] || []).filter(function (w) {
      var g = B.ING[w.to];
      if (!g || has(s.dislikes, w.to)) return false;
      for (var i = 0; i < (g.flags || '').length; i++) if (b.indexOf(g.flags[i]) >= 0) return false;
      return true;
    });
  };
  B.parseItalian = function (txt) {
    var cur = null;
    txt.split(/\r?\n/).forEach(function (line) {
      line = line.trim();
      if (!line || line[0] === '#') return;
      var p = line.split('|');
      if (p[0] === 'R') { cur = B.BY_ID[p[1]]; if (cur) { cur.nameIt = p[2]; cur.stepsIt = []; } }
      else if (p[0] === 'S' && cur) cur.stepsIt.push(p[1]);
    });
  };

  B.finish = function (r) {
    var f = '', k = 0, pr = 0, cost = 0, ca = 0, fa = 0, fi = 0, su = 0, sa = 0, fv = 0;
    r.items.forEach(function (it) {
      var g = B.ING[it.id];
      if (!g) return;
      for (var i = 0; i < g.flags.length; i++) if (f.indexOf(g.flags[i]) < 0) f += g.flags[i];
      var mult = g.unit === 'pc' ? it.qty : it.qty / 100;
      k += mult * g.kcal; pr += mult * g.prot; ca += mult * g.carb; fa += mult * g.fat; fi += mult * g.fibre; su += mult * g.sugar;
      sa += (it.id === 'salt' && it.qty >= 8 ? 0.02 : mult) * g.salt; fv += mult * g.fv;
      cost += it.qty / g.pack * g.price;
    });
    r.flags = f; r.kcal = k / 2; r.prot = pr / 2; r.cost = cost / 2; r.carb = ca / 2; r.fat = fa / 2; r.fibre = fi / 2; r.sugar = su / 2; r.salt = sa / 2; r.fv = fv / 2;
  };

  /** A line whose ingredient Basil no longer knows: shown as "not checked", never dropped silently (Legacy.lostLine). */
  B.lostLine = function (id, qty) { return B.trim(qty) + ' × ' + id.replace(/^c_/, '').replace(/_/g, ' '); };
  /** Own recipes in the Android JSON shape (Legacy.recipeJson). Unknown ingredients are kept in the JSON and shown as unchecked. */
  B.recipeFromJson = function (o) {
    if (!o || !o.id || !o.name) return null;
    var r = { id: o.id, name: o.name, nameIt: o.name, meals: o.meals || 'LD', time: o.time || 30, pack: o.pack || '', cuisine: o.cuisine || 'My recipe',
      items: [], steps: (o.steps || []).slice(), stepsIt: [], custom: true, source: o.source || null, forkOf: o.forkOf || null,
      unverified: (o.unverified || []).slice() };
    r.ready = r.cuisine === 'Ready meal';
    (o.items || []).forEach(function (e) {
      if (B.ING[e[0]]) { r.items.push({ id: e[0], qty: +e[1] }); return; }
      var l = B.lostLine(e[0], +e[1]); if (r.unverified.indexOf(l) < 0) r.unverified.push(l);
    });
    if (!r.items.length && !r.unverified.length && !r.steps.length) return null;
    r.stepsIt = r.steps.slice();
    return r;
  };
  B.recipeJson = function (r) {
    var o = { id: r.id, name: r.name, meals: r.meals, time: r.time, pack: r.pack || '' };
    if (r.source) o.source = r.source;
    if (r.forkOf) o.forkOf = r.forkOf;
    if (r.cuisine && r.cuisine !== 'My recipe') o.cuisine = r.cuisine;
    o.items = r.items.map(function (x) { return [x.id, x.qty]; });
    o.steps = r.steps.slice();
    if (r.unverified && r.unverified.length) o.unverified = r.unverified.slice();
    return o;
  };
  B.setCustom = function (list) {
    B.RECIPES = B.RECIPES.filter(function (r) { if (r.custom) { delete B.BY_ID[r.id]; return false; } return true; });
    list.forEach(function (r) { r.custom = true; B.finish(r); B.RECIPES.push(r); B.BY_ID[r.id] = r; });
  };

  B.name = function (x) { return B.it && x.nameIt ? x.nameIt : x.name; };
  B.steps = function (r) { return B.it && r.stepsIt && r.stepsIt.length === r.steps.length ? r.stepsIt : r.steps; };

  /* seasonality (Italy) */
  B.SEASON = { tomato: [6, 9], cherry_tomato: [6, 9], zucchini: [5, 9], aubergine: [6, 9], pepper_red: [6, 9], cucumber: [6, 9], green_beans: [6, 9],
    berries: [6, 9], asparagus: [4, 6], pumpkin: [9, 1], kale: [11, 3], broccoli: [10, 4], cauliflower: [10, 4], leek: [10, 3], fennel: [10, 4],
    radicchio: [11, 3], chard: [10, 5], spinach: [10, 5], orange: [11, 4], pear: [9, 2], apple: [8, 3], sweet_potato: [10, 2], cabbage: [10, 4] };
  B.inSeason = function (id, m) { var r = B.SEASON[id]; if (!r) return true; return r[0] <= r[1] ? m >= r[0] && m <= r[1] : m >= r[0] || m <= r[1]; };
  B.outOfSeason = function (r, m) { return r.items.filter(function (it) { return B.SEASON[it.id] && !B.inSeason(it.id, m); }).map(function (it) { return it.id; }); };
  B.inSeasonCount = function (r, m) { return r.items.filter(function (it) { return B.SEASON[it.id] && B.inSeason(it.id, m); }).length; };
  B.month = function (ms) { return new Date(ms).getMonth() + 1; };

  /* ---------------- settings ---------------- */
  B.DEFAULTS = { diet: 'omnivore', excl: [], dislikes: [], stores: [], pantry: ['salt', 'pepper', 'olive_oil'], favs: [], people: 2,
    breakfast: false, lunch: true, dinner: true, weekdayMax: 45, shopFrom: 0, shopTo: 6, shopStart: 0, activeStore: '', onboarded: false, budget: false, theme: 'system', accent: 0,
    lang: 'auto', workDays: [], workCold: false, workLunches: 1, leftovers: true, hidden: [], useUp: [], seasonal: true, snackMorning: false,
    snackEvening: false, religion: [], style: [], veggieDays: 0, fishPerWeek: 0, loveSpicy: false, batch: false, keepsWell: false,
    bulkStaples: false, fitness: 'none', weightKg: 70, sex: 'x', age: 30, heightCm: 170, activity: 1, weightGoal: 'keep', kcalCustom: 0,
    balanced: true, hcMeals: true, remindLead: true, trainingDays: false, gapFlags: true, hcActivity: false, planFromFridge: true,
    remindPrep: false, remindDinner: false, prepTime: 1200, dinnerTime: 1050, cuisinesLove: [], cuisinesAvoid: [], catStore: {}, ver: 2 };

  /** Settings object from the Android JSON; unknown keys are kept so nothing is lost on the way back. */
  B.settings = function (json) {
    var o = {};
    try { o = json ? JSON.parse(json) : {}; } catch (e) { o = {}; }
    var s = {};
    Object.keys(B.DEFAULTS).forEach(function (k) { s[k] = JSON.parse(JSON.stringify(B.DEFAULTS[k])); });
    Object.keys(o).forEach(function (k) { s[k] = o[k]; });
    if ((o.ver || 1) < 2 && s.excl.indexOf('N') >= 0 && s.excl.indexOf('K') < 0) s.excl.push('K');
    s.ver = 2;
    s._fridge = {}; s._urgent = {}; s._ratings = {}; s._recent = {}; s._own = {}; s._aisles = [];
    return s;
  };
  B.settingsJson = function (s) {
    var o = {};
    Object.keys(s).forEach(function (k) { if (k[0] !== '_') o[k] = s[k]; });
    return JSON.stringify(o);
  };
  function has(a, x) { return a && a.indexOf(x) >= 0; }
  B.has = has;
  B.isMain = function (m) { return m === 'L' || m === 'D'; };
  B.isSnack = function (m) { return m === 'A' || m === 'E'; };
  B.workLunch = function (s, d, m) { return (m === 'L' || m === 'A') && has(s.workDays, d); };
  B.packable = function (s, r) { return s.workCold ? r.pack.indexOf('C') >= 0 : (r.pack.indexOf('C') >= 0 || r.pack.indexOf('W') >= 0); };
  B.servings = function (s, d, sl) { return sl.serv > 0 ? sl.serv : B.workLunch(s, d, sl.meal) ? s.workLunches : s.people; };
  B.shopDay = function (s, d, p) { if (!p || p.start !== s.shopStart) return true; var a = Math.max(0, s.shopFrom || 0), b = s.shopTo == null ? 6 : s.shopTo; return d >= a && d <= Math.min(6, Math.max(a, b)); };
  B.blocked = function (s) {
    var b = '';
    if (s.diet === 'pescatarian') b += 'MP'; else if (s.diet === 'vegetarian') b += 'MPFS'; else if (s.diet === 'vegan') b += 'MPFSDEH';
    s.excl.forEach(function (e) { b += e === 'F' ? 'FS' : e; });
    if (has(s.religion, 'halal')) b += 'P';
    if (has(s.religion, 'kosher')) b += 'PS';
    return b;
  };
  B.meals = function (s) {
    var m = [];
    if (s.breakfast) m.push('B'); if (s.snackMorning) m.push('A'); if (s.lunch) m.push('L'); if (s.snackEvening) m.push('E'); if (s.dinner) m.push('D');
    return m;
  };
  B.VEGGIE_ORDER = [0, 2, 4, 6, 1, 3, 5];
  B.veggieDay = function (s, d) { for (var i = 0; i < Math.min(7, s.veggieDays); i++) if (B.VEGGIE_ORDER[i] === d) return true; return false; };
  B.proteinTarget = function (s) { return s.fitness === 'muscle' ? s.weightKg * 1.8 : s.fitness === 'cut' ? s.weightKg * 2.0 : 0; };
  B.hasAny = function (f, chars) { for (var i = 0; i < chars.length; i++) if (f.indexOf(chars[i]) >= 0) return true; return false; };

  B.fitsCore = function (r, s) {
    if (has(s.hidden, r.id) || has(s.cuisinesAvoid, r.cuisine)) return false;
    var b = B.blocked(s);
    for (var i = 0; i < r.flags.length; i++) if (b.indexOf(r.flags[i]) >= 0) return false;
    for (var j = 0; j < r.items.length; j++) if (has(s.dislikes, r.items[j].id)) return false;
    if (has(s.religion, 'kosher') && r.flags.indexOf('M') >= 0 && r.flags.indexOf('D') >= 0) return false;
    return true;
  };
  B.STARCH = ['spaghetti', 'penne', 'lasagne_sheets', 'gnocchi', 'noodles', 'rice', 'basmati', 'couscous', 'farro', 'polenta', 'oats', 'quinoa', 'flour',
    'breadcrumbs', 'bread', 'wraps', 'potato', 'sweet_potato', 'orzo', 'tagliatelle', 'orecchiette', 'fette', 'rice_cakes', 'pizza_dough', 'puff_pastry'];
  B.PIECE_G = { wraps: 60, fette: 10, rice_cakes: 8, puff_pastry: 230 };
  B.starch = function (r) { var g = 0; r.items.forEach(function (it) { if (has(B.STARCH, it.id)) g += B.PIECE_G[it.id] ? it.qty * B.PIECE_G[it.id] : it.qty; }); return g / 2; };
  function snackRecipe(r) { return r.meals.indexOf('A') >= 0 || r.meals.indexOf('E') >= 0; }
  B.fitsStyle = function (r, s) {
    if (!s.style.length) return true;
    var sn = snackRecipe(r);
    if (has(s.style, 'lowcarb') && B.starch(r) > (sn ? 20 : 40)) return false;
    if (has(s.style, 'light') && r.kcal > (sn ? 250 : 550)) return false;
    if (has(s.style, 'protein') && !sn && r.prot < 25) return false;
    return true;
  };
  /** Imported lines Basil couldn't read may hide an allergen: never auto-planned while allergies/diet/religion are set (Data.unverifiedBlocked). */
  B.unverifiedBlocked = function (r, s) { return !!(r.unverified && r.unverified.length) && B.blocked(s).length > 0; };
  B.fits = function (r, s) { return B.fitsCore(r, s) && B.fitsStyle(r, s); };
  B.whyNot = function (r, s) {
    var l = [], b = B.blocked(s);
    r.items.forEach(function (it) {
      var g = B.ING[it.id], bad = has(s.dislikes, it.id);
      for (var i = 0; i < g.flags.length; i++) if (b.indexOf(g.flags[i]) >= 0) bad = true;
      if (bad) l.push(B.name(g));
    });
    if (has(s.religion, 'kosher') && r.flags.indexOf('M') >= 0 && r.flags.indexOf('D') >= 0) l.push(B.t('meat with dairy (kosher)'));
    if (has(s.cuisinesAvoid, r.cuisine)) l.push(B.t('a cuisine you avoid'));
    if (has(s.hidden, r.id)) l.push(B.t('hidden by you'));
    var sn = snackRecipe(r);
    if (has(s.style, 'lowcarb') && B.starch(r) > (sn ? 20 : 40)) l.push(B.t('too starchy for low-carb'));
    if (has(s.style, 'light') && r.kcal > (sn ? 250 : 550)) l.push(B.t('too many calories for lighter meals'));
    if (has(s.style, 'protein') && !sn && r.prot < 25) l.push(B.t('under 25 g protein'));
    return l.join(', ');
  };
  B.labels = function (r) {
    var l = [], f = r.flags, veg = !B.hasAny(f, 'MPFS');
    if (veg && !B.hasAny(f, 'DEH')) l.push('Vegan'); else if (veg) l.push('Vegetarian'); else if (!B.hasAny(f, 'MP')) l.push('Pescatarian');
    if (f.indexOf('G') < 0) l.push('Gluten-free');
    if (f.indexOf('D') < 0) l.push('Dairy-free');
    if (f.indexOf('N') < 0 && f.indexOf('K') < 0) l.push('Nut-free');
    if (B.starch(r) <= 40 && !snackRecipe(r)) l.push('Low-carb');
    if (r.prot >= 25) l.push('High-protein');
    if (B.balancedPlate(r)) l.push('Balanced plate');
    if (r.fv >= 160) l.push(r.fv >= 240 ? '3+ veg portions' : '2 veg portions');
    if (f.indexOf('X') >= 0) l.push('Spicy');
    return l;
  };
  B.mealName = function (m) { return B.t(m === 'B' ? 'Breakfast' : m === 'A' ? 'Morning snack' : m === 'E' ? 'Evening snack' : m === 'L' ? 'Lunch' : m === 'D' ? 'Dinner' : 'Other'); };

  B.trim = function (d) { var s = (Math.round(d * 10) / 10).toFixed(1); return s.slice(-2) === '.0' ? s.slice(0, -2) : s; };
  B.qty = function (q, unit) {
    if (unit === 'pc') return Math.abs(q - Math.round(q)) < 0.01 ? String(Math.round(q)) : B.trim(q);
    if (q >= 1000) return B.trim(q / 1000) + (unit === 'ml' ? ' l' : ' kg');
    return Math.round(q) + ' ' + unit;
  };
  B.eur = function (d) { return '€' + d.toFixed(2).replace('.', ','); };
  B.step = function (raw, servings) {
    return raw.replace(/\{(\d+) (ml|g)\}/g, function (m, n, u) {
      var v = +n * servings / 2, r = v >= 100 ? Math.round(v / 10) * 10 : Math.round(v / 5) * 5;
      if (r < 5) r = 5;
      return B.qty(r, u);
    });
  };
  var TIME = /(\d+)(?:\s*[–-]\s*\d+)?\s*(minutes?|minuti?|min|hours?|or[ae])\b/gi;
  var WORD_TIME = /\b(half an hour|mezz'?ora|an hour|un'? ?ora|a quarter of an hour|un quarto d'ora)\b/gi;
  B.stepTimes = function (text) {
    var at = [], m;
    TIME.lastIndex = 0;
    while ((m = TIME.exec(text))) {
      var n = +m[1], u = m[2].toLowerCase();
      if (u[0] === 'h' || u.indexOf('or') === 0) n *= 60;
      if (n > 0 && n <= 1440) at.push([m.index, n]);
    }
    WORD_TIME.lastIndex = 0;
    while ((m = WORD_TIME.exec(text))) {
      var x = m[1].toLowerCase();
      at.push([m.index, x.indexOf('half') === 0 || x.indexOf('mezz') === 0 ? 30 : x.indexOf('quart') >= 0 ? 15 : 60]);
    }
    at.sort(function (a, b) { return a[0] - b[0]; });
    var out = [];
    at.forEach(function (a) { if (out.indexOf(a[1]) < 0) out.push(a[1]); });
    return out;
  };
  var LEAD = /overnight|the night before|the day before|per tutta la notte|la sera prima|il giorno prima|(?:thaw|defrost)[^.]{0,30}(?:in the fridge)|scongela[^.]{0,30}(?:in frigo)/i;
  var LONG_REST = /(?:rest|chill|rise|prove|soak|marinat|refrigerat|riposare|lievitare|ammoll|marin|frigo)[^.]{0,40}?(\d+)\s*(?:hours?|ore)/i;
  B.leadHours = function (r) {
    var best = 0, at = -1;
    r.steps.forEach(function (st, i) {
      var h = 0, m = LEAD.exec(st);
      if (m) { var g = m[0].toLowerCase(); h = g.indexOf('thaw') === 0 || g.indexOf('defrost') === 0 || g.indexOf('scongel') === 0 ? 12 : 10; }
      var l = LONG_REST.exec(st);
      if (l && +l[1] >= 2) h = Math.max(h, Math.min(12, +l[1]));
      if (h > best) { best = h; at = i; }
    });
    return { hours: best, step: at };
  };

  /* ---------------- nutrition ---------------- */
  B.NUT_KEYS = ['kcal', 'prot', 'carb', 'fat', 'fibre', 'sugar', 'salt', 'fv'];
  B.nut = function () { return { kcal: 0, prot: 0, carb: 0, fat: 0, fibre: 0, sugar: 0, salt: 0, fv: 0 }; };
  B.nadd = function (n, o, m) { B.NUT_KEYS.forEach(function (k) { n[k] += (o[k] || 0) * m; }); return n; };
  B.ofRecipe = function (r) { var n = B.nut(); B.NUT_KEYS.forEach(function (k) { n[k] = r[k]; }); return n; };
  B.ofIng = function (g, q) { var m = g.unit === 'pc' ? q : q / 100, n = B.nut(); B.NUT_KEYS.forEach(function (k) { n[k] = g[k] * m; }); return n; };
  B.ACTIVITY = [1.2, 1.375, 1.55, 1.725];
  B.goal = function (s) { return s.fitness === 'cut' ? 'lose' : s.fitness === 'muscle' ? 'gain' : s.weightGoal; };
  function bmr(s) { return 10 * s.weightKg + 6.25 * s.heightCm - 5 * s.age + (s.sex === 'm' ? 5 : s.sex === 'f' ? -161 : -78); }
  B.estimateKcal = function (s, activity) {
    var a = activity == null ? s.activity : activity;
    var tdee = bmr(s) * B.ACTIVITY[Math.max(0, Math.min(3, a))], g = B.goal(s);
    if (g === 'lose') tdee *= 0.85; else if (g === 'gain') tdee *= 1.10;
    return Math.round(tdee / 10) * 10;
  };
  /** Adaptive energy estimate (Nutrition.adaptiveTdee): dayKcal {yyyyMMdd: kcal}, weights [{time, kg}] inside the window. */
  B.adaptiveTdee = function (dayKcal, weights) {
    var days = 0, sum = 0;
    Object.keys(dayKcal).forEach(function (d) { var k = dayKcal[d]; if (k >= 500) { days++; sum += k; } });
    if (days < 14 || !weights || weights.length < 3) return null;
    var t0 = weights[0].time, mx = 0, my = 0, tMin = Infinity, tMax = -Infinity;
    weights.forEach(function (w) { mx += (w.time - t0) / 86400000; my += w.kg; tMin = Math.min(tMin, w.time); tMax = Math.max(tMax, w.time); });
    var n = weights.length; mx /= n; my /= n;
    var span = (tMax - tMin) / 86400000;
    if (span < 14) return null;
    var sxy = 0, sxx = 0;
    weights.forEach(function (w) { var x = (w.time - t0) / 86400000 - mx; sxy += x * (w.kg - my); sxx += x * x; });
    var slope = sxx === 0 ? 0 : sxy / sxx, tdee = sum / days - slope * 7700;
    if (tdee < 1000 || tdee > 6000) return null;
    return [Math.round(tdee / 10) * 10, days, Math.round(span)];
  };
  /** Median paid ÷ estimated of the last 6 receipts (newest first), clamped 0.5–2; 1 without 2 receipts (Kitchen.receiptFactor). */
  /** Kitchen.receiptRatio: own-priced part (known_est) taken out of both sides; 0 = unusable. */
  B.receiptRatio = function (x) {
    var est = +x.estimate || 0, paid = +x.actual || 0, known = +x.known_est || 0;
    if (est <= 1 || paid <= 0) return 0;
    var model = est - known;
    if (known > 0 && model >= 1 && paid > known) return (paid - known) / model;
    return paid / est;
  };
  B.calibratedTotal = function (known, model, f) { return known + model * f; };
  B.receiptFactor = function (rows) {
    var r = [];
    rows.forEach(function (x) { var q = B.receiptRatio(x); if (r.length < 6 && q > 0) r.push(q); });
    if (r.length < 2) return 1;
    r.sort(function (a, b) { return a - b; });
    var n = r.length, m = n % 2 ? r[(n - 1) / 2] : (r[n / 2 - 1] + r[n / 2]) / 2;
    return Math.max(0.5, Math.min(2, m));
  };
  /** Per shop when it has 2+ usable receipts, else all (Kitchen.receiptFactor(receipts, stores, store)). */
  B.storeReceiptFactor = function (rows, store) {
    var mine = rows.filter(function (x) { return store && x.store === store; });
    var usable = mine.filter(function (x) { return B.receiptRatio(x) > 0; }).length;
    return usable >= 2 ? B.receiptFactor(mine) : B.receiptFactor(rows);
  };
  /** Ingredients thrown away at least min times, most often first (Kitchen.oftenWasted). */
  B.oftenWasted = function (rows, min) {
    var n = {};
    rows.forEach(function (x) { n[x.ing] = (n[x.ing] || 0) + 1; });
    return Object.keys(n).filter(function (g) { return n[g] >= min; }).sort(function (a, b) { return n[b] - n[a] || (a < b ? -1 : a > b ? 1 : 0); });
  };
  /** The week as shareable text (Data.weekText). */
  B.weekText = function (p, s) {
    var out = '🌿 Basil · ' + B.t('Week plan') + '\n';
    for (var d = 0; d < 7 && d < p.days.length; d++) {
      var day = '';
      p.days[d].forEach(function (sl) {
        var what;
        if (sl.skip) what = B.t('eating out');
        else {
          var r = sl.rid ? B.BY_ID[sl.rid] : null;
          if (!r) return;
          what = B.name(r);
          if (sl.freezer) what += ' (' + B.t('from the freezer') + ')';
          else if (sl.leftover || sl.srcDay >= 0) what += ' (' + B.t('leftovers') + ')';
        }
        var tags = '';
        if (!sl.skip && B.workLunch(s, d, sl.meal)) tags += ' 🍱';
        if (sl.serv > 0) tags += ' · ' + sl.serv + ' 👤';
        day += '· ' + B.mealName(sl.meal) + ': ' + what + tags + '\n';
      });
      if (day) out += '\n' + B.day(d) + '\n' + day;
    }
    return out.trim();
  };
  B.wasteValue = function (rows) { return rows.reduce(function (v, x) { var g = B.ING[x.ing]; return g && g.pack > 0 ? v + x.qty / g.pack * g.price : v; }, 0); };
  B.adaptiveTarget = function (s, tdee) { var g = B.goal(s), k = g === 'lose' ? tdee * 0.85 : g === 'gain' ? tdee * 1.10 : tdee; return Math.round(k / 10) * 10; };
  B.targets = function (s) {
    var t = { custom: s.kcalCustom > 0 };
    t.kcal = t.custom ? s.kcalCustom : B.estimateKcal(s);
    t.protMin = Math.max(0.9 * s.weightKg, B.proteinTarget(s));
    t.carbLo = t.kcal * 0.45 / 4; t.carbHi = t.kcal * 0.60 / 4; t.fatLo = t.kcal * 0.20 / 9; t.fatHi = t.kcal * 0.35 / 9;
    if (has(s.style, 'lowcarb')) { t.carbLo = t.kcal * 0.10 / 4; t.carbHi = t.kcal * 0.30 / 4; t.fatHi = t.kcal * 0.55 / 9; }
    t.fibreMin = Math.max(25, t.kcal / 1000 * 12.6); t.sugarMax = t.kcal * 0.15 / 4; t.saltMax = 5; t.fvMin = 400;
    t.water = s.sex === 'm' ? 10 : 8;
    return t;
  };
  B.breakdown = function (s) {
    if (s.kcalCustom > 0) return { custom: true, base: s.kcalCustom, total: s.kcalCustom, goal: 0 };
    var est = B.estimateKcal(s), base = Math.round(bmr(s) * B.ACTIVITY[Math.max(0, Math.min(3, s.activity))] / 10) * 10;
    return { custom: false, base: base, goal: est - base, total: est };
  };
  B.share = function (m) { return m === 'B' ? 0.20 : (m === 'A' || m === 'E') ? 0.075 : 0.325; };
  B.recipeOf = function (sl) { return !sl || sl.skip || !sl.rid ? null : B.BY_ID[sl.rid] || null; };
  B.dayNut = function (p, d) {
    var n = B.nut(), sh = 0;
    p.days[d].forEach(function (sl) { var r = B.recipeOf(sl); if (r) { B.nadd(n, B.ofRecipe(r), 1); sh += B.share(sl.meal); } });
    return { n: n, share: Math.min(1, sh) };
  };
  B.penalty = function (n, t, share) {
    if (share <= 0) return 0;
    var pen = 0, k = t.kcal * share, dk = Math.abs(n.kcal - k) / k;
    pen += 2 * Math.max(0, dk - 0.10);
    if (n.prot < t.protMin * share) pen += 1.5 * (t.protMin * share - n.prot) / (t.protMin * share);
    var kc = Math.max(1, n.kcal), cp = n.carb * 4 / kc, fp = n.fat * 9 / kc;
    var cLo = t.carbLo * 4 / t.kcal, cHi = t.carbHi * 4 / t.kcal, fLo = t.fatLo * 9 / t.kcal, fHi = t.fatHi * 9 / t.kcal;
    if (cp < cLo) pen += 2 * (cLo - cp); else if (cp > cHi) pen += 2 * (cp - cHi);
    if (fp < fLo) pen += 2 * (fLo - fp); else if (fp > fHi) pen += 3 * (fp - fHi);
    if (n.fibre < t.fibreMin * share) pen += (t.fibreMin * share - n.fibre) / (t.fibreMin * share);
    if (n.fv < t.fvMin * share) pen += 1.5 * (t.fvMin * share - n.fv) / (t.fvMin * share);
    if (n.sugar > t.sugarMax * share) pen += (n.sugar - t.sugarMax * share) / (t.sugarMax * share);
    if (n.salt > t.saltMax * share) pen += (n.salt - t.saltMax * share) / (t.saltMax * share);
    return pen;
  };
  B.score = function (pen) { return Math.round(100 * Math.exp(-0.9 * pen)); };
  B.balancedPlate = function (r) {
    if (r.meals.indexOf('L') < 0 && r.meals.indexOf('D') < 0) return false;
    var kc = Math.max(1, r.kcal);
    return r.prot >= 15 && r.fv >= 80 && r.fat * 9 / kc <= 0.45 && r.kcal >= 300 && r.kcal <= 900;
  };
  B.fit = function (s, p, d, meal, r, t) {
    t = t || B.targets(s);
    var n = B.nut(), sh = 0;
    p.days[d].forEach(function (sl) { if (sl.meal === meal) return; var o = B.recipeOf(sl); if (o) { B.nadd(n, B.ofRecipe(o), 1); sh += B.share(sl.meal); } });
    B.nadd(n, B.ofRecipe(r), 1); sh += B.share(meal);
    var pen = B.penalty(n, t, Math.min(1, sh)), bonus = Math.min(0.5, r.fv / 400);
    if (B.isMain(meal) && B.balancedPlate(r)) bonus += 0.3;
    return -1.2 * pen + bonus;
  };
  B.portions = function (fv) { var p = fv / 80; return p >= 9.95 ? String(Math.round(p)) : B.trim(p); };

  B.dayKey = function (ms) { var d = new Date(ms); return d.getFullYear() + String(d.getMonth() + 1).padStart(2, '0') + String(d.getDate()).padStart(2, '0'); };

  /** Recurring gaps over the last 7 days (needs 4 logged days). */
  B.gaps = function (log, water, t, day) {
    var out = [], logged = 0, prot = 0, fib = 0, fv = 0, wat = 0, low = 0, wd = 0;
    for (var i = 0; i < 7; i++) {
      var k = B.dayKey(day - i * 864e5), n = B.nut(), any = false;
      log.forEach(function (e) { if (e.day === k) { B.nadd(n, e, 1); any = true; } });
      var w = water[k];
      if (w > 0) { wd++; if (w < t.water * 0.6) wat++; }
      if (!any || n.kcal < 600) continue;
      logged++;
      if (n.prot < t.protMin * 0.85) prot++; if (n.fibre < t.fibreMin * 0.7) fib++; if (n.fv < t.fvMin * 0.6) fv++; if (n.kcal < t.kcal * 0.7) low++;
    }
    if (logged >= 4) {
      var need = Math.max(4, Math.ceil(logged * 0.6));
      if (prot >= need) out.push({ what: 'protein', days: prot, of: logged });
      if (fib >= need) out.push({ what: 'fibre', days: fib, of: logged });
      if (fv >= need) out.push({ what: 'fv', days: fv, of: logged });
      if (low >= need) out.push({ what: 'kcal_low', days: low, of: logged });
    }
    if (wd >= 4 && wat >= Math.max(4, Math.ceil(wd * 0.6))) out.push({ what: 'water', days: wat, of: wd });
    return out;
  };
  B.frequent = function (log, sinceKey, max) {
    var count = {}, latest = {};
    log.forEach(function (e) {
      if (e.day < sinceKey || (e.ref && e.ref.indexOf('plan:') === 0) || !e.name) return;
      var k = e.name.trim().toLowerCase();
      count[k] = (count[k] || 0) + 1;
      if (!latest[k] || e.time > latest[k].time) latest[k] = e;
    });
    var out = Object.keys(count).filter(function (k) { return count[k] >= 2; }).map(function (k) { return latest[k]; });
    out.sort(function (a, b) { var d = count[b.name.trim().toLowerCase()] - count[a.name.trim().toLowerCase()]; return d || b.time - a.time; });
    return out.slice(0, max);
  };

  /* ---------------- kitchen ---------------- */
  B.DAY = 864e5;
  B.shelfDays = function (g) {
    var id = g.id;
    if (id === 'parmesan' || id === 'pecorino' || id === 'butter') return 30;
    if (id === 'egg') return 21;
    if (['potato', 'sweet_potato', 'onion', 'red_onion', 'garlic'].indexOf(id) >= 0) return 30;
    if (['carrot', 'cabbage', 'celery', 'lemon', 'lime', 'orange', 'apple', 'pear'].indexOf(id) >= 0) return 14;
    if (id === 'pumpkin') return 7;
    var c = g.cat;
    return c === 'Produce' ? 5 : c === 'Meat & Fish' ? 2 : c === 'Dairy, Eggs & Chilled' ? 4 : c === 'Bakery' ? 3 : c === 'Tins & Jars' ? 3 :
      c === 'Frozen' ? 90 : c === 'Pasta, Rice & Grains' ? 180 : c === 'Other' ? 60 : 30;
  };
  B.useBy = function (f) { if (f.expires > 0) return f.expires; var g = B.ING[f.id]; return f.added + (g ? B.shelfDays(g) : 7) * B.DAY; };
  B.daysLeft = function (f, now) { return Math.floor((B.useBy(f) - now) / B.DAY); };
  B.round = function (q, unit) { return unit === 'pc' ? Math.round(q * 4) / 4 : Math.round(q / 5) * 5; };
  B.coarse = function (g) { return !!g && g.cat === 'Oils, Spices & Condiments'; };
  B.level = function (f, g) { var fr = f.qty / Math.max(1e-9, g.pack); return fr >= 0.75 ? 3 : fr >= 0.35 ? 2 : fr > 0 ? 1 : 0; };
  B.LEVEL_FRACTION = [0, 0.2, 0.5, 1];

  /* ---------------- planner ---------------- */
  B.PERISHABLE = ['Produce', 'Meat & Fish', 'Dairy, Eggs & Chilled', 'Bakery'];
  B.candidates = function (s, meal, weekday, strictTime, work, useStyle, veggie) {
    return B.RECIPES.filter(function (r) {
      if (r.ready) return false;
      if (B.unverifiedBlocked(r, s)) return false;
      if (work) {
        if (meal === 'A') { if (r.meals.indexOf('A') < 0) return false; }
        else if (r.meals.indexOf('L') < 0 && r.meals.indexOf('D') < 0) return false;
        if (!B.packable(s, r)) return false;
        if (s.batch && meal === 'L' && r.pack.indexOf('W') < 0) return false;
      } else if (r.meals.indexOf(meal) < 0) return false;
      if (!B.fitsCore(r, s)) return false;
      if (useStyle && !B.fitsStyle(r, s)) return false;
      if (veggie && meal !== 'B' && B.hasAny(r.flags, 'MFS')) return false;
      if (strictTime && weekday && s.weekdayMax > 0 && B.isMain(meal) && r.time > s.weekdayMax) return false;
      return true;
    });
  };
  B.leftoverPacks = function (s, p) {
    var need = {};
    p.days.forEach(function (day, d) {
      day.forEach(function (sl) {
        var r = !sl.rid || sl.skip || sl.leftover || sl.freezer ? null : B.BY_ID[sl.rid];
        if (!r) return;
        var sc = (B.servings(s, d, sl) + B.frozen(s, p, d, sl)) / 2;
        r.items.forEach(function (it) {
          var g = B.ING[it.id];
          if (!g || B.PERISHABLE.indexOf(g.cat) < 0 || has(s.pantry, it.id)) return;
          need[it.id] = (need[it.id] || 0) + it.qty * sc;
        });
      });
    });
    var left = {};
    Object.keys(need).forEach(function (id) {
      var g = B.ING[id], packs = Math.ceil(need[id] / g.pack - 1e-9), rest = packs * g.pack - need[id];
      if (rest > g.pack * 0.1) left[id] = rest;
    });
    return left;
  };
  B.packReuse = function (r, left, scale) {
    var b = 0;
    r.items.forEach(function (it) { var rest = left[it.id]; if (rest == null) return; b += 1.2 * Math.min(it.qty * scale, rest) / B.ING[it.id].pack; });
    return Math.min(1.5, b);
  };
  B.protein = function (r) { for (var i = 0; i < r.items.length; i++) if (B.ING[r.items[i].id].cat === 'Meat & Fish') return r.items[i].id; return null; };
  B.base = function (r) {
    for (var i = 0; i < r.items.length; i++) {
      var id = r.items[i].id;
      if (['spaghetti', 'penne', 'lasagne_sheets', 'gnocchi'].indexOf(id) >= 0) return 'pasta';
      if (id === 'rice' || id === 'basmati') return 'rice';
      if (id === 'wraps') return 'wraps';
    }
    return null;
  };
  /** Monday (12:00 local) of this week, or of next week from Saturday. */
  B.weekStart = function (now) {
    var c = new Date(now); c.setHours(12, 0, 0, 0);
    var fromMon = (c.getDay() + 6) % 7;
    c.setDate(c.getDate() + (fromMon >= 5 ? 7 - fromMon : -fromMon));
    return c.getTime();
  };
  B.mondayOf = function (now) { var c = new Date(now); c.setHours(12, 0, 0, 0); c.setDate(c.getDate() - (c.getDay() + 6) % 7); return c.getTime(); };
  B.slot = function (meal, rid, locked) { return { meal: meal, rid: rid || null, locked: !!locked, skip: false, leftover: false, batch: false, freezer: false, cooked: false, srcDay: -1, extra: 0, serv: 0 }; };
  B.find = function (p, d, meal) { if (d < 0 || d > 6) return null; for (var i = 0; i < p.days[d].length; i++) if (p.days[d][i].meal === meal) return p.days[d][i]; return null; };

  B.generate = function (s, old, start, rnd) {
    rnd = rnd || Math.random;
    var p = { created: Date.now(), start: start, days: [[], [], [], [], [], [], []] };
    p.month = B.month(start + 3 * B.DAY);
    var meals = B.meals(s);
    for (var d = 0; d < 7; d++) meals.forEach(function (m) {
      if (B.workLunch(s, d, m) && s.workLunches === 0) return;
      var keep = null;
      if (old) old.days[d].forEach(function (o) { if (o.meal === m && o.locked && B.BY_ID[o.rid]) keep = o; });
      var ns = keep ? B.slot(m, keep.rid, true) : B.slot(m, null, false);
      if (keep) { ns.skip = keep.skip; ns.leftover = keep.leftover; }
      p.days[d].push(ns);
    });
    var batchRid = null, batchCount = 0, lastBatchDay = -9;
    for (d = 0; d < 7; d++) p.days[d].forEach(function (sl) {
      if (sl.rid) return;
      var workL = sl.meal === 'L' && B.workLunch(s, d, sl.meal);
      if (workL && s.batch) {
        if (batchRid && batchCount < 3 && d === lastBatchDay + 1) { sl.rid = batchRid; batchCount++; }
        else { sl.rid = B.pick(s, p, d, sl.meal, null, rnd); batchRid = sl.rid; batchCount = 1; }
        sl.batch = !!sl.rid; lastBatchDay = d;
        return;
      }
      if (workL && B.linkLeftover(s, p, d, sl)) return;
      sl.rid = B.pick(s, p, d, sl.meal, null, rnd);
    });
    return p;
  };
  B.linkLeftover = function (s, p, d, lunch) {
    if (!s.leftovers || s.batch || lunch.meal !== 'L') return false;
    var dinner = B.find(p, d - 1, 'D');
    if (!dinner || dinner.skip || !dinner.rid) return false;
    var r = B.BY_ID[dinner.rid];
    if (!r || !B.packable(s, r) || !B.fits(r, s)) return false;
    if (B.veggieDay(s, d) && B.hasAny(r.flags, 'MFS')) return false;
    lunch.rid = r.id; lunch.leftover = true;
    return true;
  };
  B.relink = function (s, p, d) {
    var lunch = B.find(p, d + 1, 'L');
    if (!lunch || !lunch.leftover || lunch.locked) return;
    lunch.rid = null; lunch.leftover = false;
    if (!B.linkLeftover(s, p, d + 1, lunch)) lunch.rid = B.pick(s, p, d + 1, 'L', null);
  };
  B.leftoverFrom = function (p, d, dinner) {
    if (dinner.meal !== 'D' || dinner.skip) return null;
    var lunch = B.find(p, d + 1, 'L');
    return lunch && lunch.leftover && !lunch.skip && dinner.rid && dinner.rid === lunch.rid ? lunch : null;
  };
  B.pick = function (s, p, d, meal, avoid, rnd) { var r = rank(s, p, d, meal, avoid, rnd); return r.length ? r[0].id : null; };
  /** The best few different recipes for a slot (what "Swap" offers); never the one already there (Planner.options). */
  B.options = function (s, p, d, meal, avoid, n, rnd) {
    var out = [];
    rank(s, p, d, meal, avoid, rnd).forEach(function (r) { if (out.length < n && r.id !== avoid) out.push(r.id); });
    return out;
  };
  /** Every candidate for a slot, best first (a stable sort, so ties keep recipe order as on Android). */
  function rank(s, p, d, meal, avoid, rnd) {
    rnd = rnd || Math.random;
    var weekday = d < 5, work = B.workLunch(s, d, meal), veg = B.veggieDay(s, d);
    var c = B.candidates(s, meal, weekday, true, work, true, veg);
    if (!c.length) c = B.candidates(s, meal, weekday, false, work, true, veg);
    if (!c.length && work) c = B.candidates(s, meal, weekday, false, false, true, veg);
    if (!c.length) c = B.candidates(s, meal, weekday, false, work, false, veg);
    if (!c.length) c = B.candidates(s, meal, weekday, false, false, false, veg);
    if (!c.length && veg) c = B.candidates(s, meal, weekday, false, false, false, false);
    if (!c.length) return [];
    var fishSoFar = 0, used = {}, chosen = {};
    p.days.forEach(function (day) {
      day.forEach(function (sl) {
        if (!sl.rid || sl.skip || sl.leftover) return;
        var r = B.BY_ID[sl.rid];
        if (B.isMain(sl.meal) && r && B.hasAny(r.flags, 'FS')) fishSoFar++;
        used[sl.rid] = (used[sl.rid] || 0) + 1;
        if (r) r.items.forEach(function (it) { chosen[it.id] = 1; });
      });
    });
    var feedsLunch = meal === 'D' && s.leftovers && !s.batch && d < 6 && has(s.workDays, d + 1) && s.workLunches > 0 && s.lunch;
    var left = B.leftoverPacks(s, p), t = B.targets(s), m = p.month || B.month(p.start || Date.now());
    var scored = [];
    c.forEach(function (r) {
      var sc = rnd();
      if (has(s.favs, r.id)) sc += 0.6;
      if (s.budget) sc -= (r.cost - 2) * 0.45;
      if (feedsLunch && B.packable(s, r)) sc += 1.2;
      if (s.seasonal) { sc -= 0.6 * B.outOfSeason(r, m).length; sc += 0.15 * Math.min(2, B.inSeasonCount(r, m)); }
      if (s.useUp.length) {
        var hits = 0, fresh = 0;
        r.items.forEach(function (it) { if (has(s.useUp, it.id)) { hits++; if (!chosen[it.id]) fresh++; } });
        if (hits) sc += 1.5 * fresh + 0.3 * (hits - fresh);
      }
      if (used[r.id]) sc -= (B.isMain(meal) ? 3 : 0.8) * used[r.id];
      if (B.isMain(meal) && fishSoFar < s.fishPerWeek && B.hasAny(r.flags, 'FS')) sc += 1.2;
      if (s.loveSpicy && r.flags.indexOf('X') >= 0) sc += 0.5;
      if (has(s.cuisinesLove, r.cuisine)) sc += 0.6;
      var rating = s._ratings[r.id];
      if (rating != null) sc += rating <= 1.5 ? -3 : (rating - 3) * 0.4;
      if (s._recent[r.id] && B.isMain(meal)) sc -= 1.8;
      if (s.planFromFridge && Object.keys(s._fridge).length) {
        var fb = 0;
        r.items.forEach(function (it) {
          if (!s._fridge[it.id] || chosen[it.id] || has(s.pantry, it.id) || B.ING[it.id].cat === 'Oils, Spices & Condiments') return;
          fb += s._urgent[it.id] ? 1.0 : 0.4;
        });
        sc += Math.min(1.5, fb);
      }
      if (s.keepsWell && B.isMain(meal)) {
        var fr = r.items.filter(function (it) { return B.PERISHABLE.indexOf(B.ING[it.id].cat) >= 0; }).length;
        sc += 0.8 * (1 - fr / Math.max(1, r.items.length));
      }
      if (s.fitness !== 'none') {
        sc += Math.max(-0.6, Math.min(1.2, (r.prot - (B.isMain(meal) ? 22 : 8)) * 0.05));
        if (s.fitness === 'cut' && B.isMain(meal)) sc -= Math.max(0, r.kcal - 550) * 0.004;
        if (s.fitness === 'muscle' && B.isMain(meal)) sc += Math.min(0.4, Math.max(0, r.kcal - 550) * 0.002);
      }
      if (s.balanced) sc += Math.max(-2, Math.min(0.8, 0.5 * B.fit(s, p, d, meal, r, t)));
      if (r.id === avoid) sc -= 10;
      sc += B.packReuse(r, left, s.people / 2);
      if (B.isMain(meal)) {
        var pr = B.protein(r), b = B.base(r);
        for (var dd = Math.max(0, d - 1); dd <= Math.min(6, d + 1); dd++) p.days[dd].forEach(function (sl) {
          if (!sl.rid || sl.skip || !B.isMain(sl.meal) || (dd === d && sl.meal === meal)) return;
          var o = B.BY_ID[sl.rid];
          if (!o) return;
          if (pr && pr === B.protein(o)) sc -= 0.8;
          if (dd === d && b && b === B.base(o)) sc -= 0.5;
        });
      }
      scored.push([sc, r]);
    });
    return scored.sort(function (a, b) { return b[0] - a[0]; }).map(function (x) { return x[1]; });
  }

  /* plan JSON exactly as Android writes it (Legacy.planJson) */
  B.planJson = function (p) {
    return JSON.stringify({ created: p.created, start: p.start, days: p.days.map(function (day) {
      return day.map(function (s) {
        var o = { meal: s.meal, rid: s.rid || null, locked: !!s.locked, skip: !!s.skip, leftover: !!s.leftover, batch: !!s.batch, freezer: !!s.freezer };
        if (s.cooked) o.cooked = true; if (s.srcDay >= 0) o.srcDay = s.srcDay; if (s.extra > 0) o.extra = s.extra; if (s.serv > 0) o.serv = s.serv;
        return o;
      });
    }) });
  };
  B.plan = function (j) {
    if (!j) return null;
    try {
      var o = typeof j === 'string' ? JSON.parse(j) : j;
      var p = { created: o.created || 0, start: o.start || B.weekStart(o.created || Date.now()), days: [[], [], [], [], [], [], []] };
      for (var d = 0; d < 7 && d < o.days.length; d++) o.days[d].forEach(function (s) {
        var sl = B.slot(s.meal, s.rid == null ? null : s.rid, !!s.locked);
        sl.skip = !!s.skip; sl.leftover = !!s.leftover; sl.batch = !!s.batch; sl.freezer = !!s.freezer; sl.cooked = !!s.cooked;
        sl.srcDay = s.srcDay == null ? -1 : s.srcDay; sl.extra = s.extra || 0; sl.serv = s.serv || 0;
        p.days[d].push(sl);
      });
      return p;
    } catch (e) { return null; }
  };

  /* ---------------- shopping ---------------- */
  B.needs = function (s, p, usedIn) {
    var need = {}, order = [];
    if (!p) return { need: need, order: order };
    p.days.forEach(function (day, d) {
      if (!B.shopDay(s, d, p)) return;
      day.forEach(function (sl) {
        var r = !sl.rid || sl.skip || sl.freezer || sl.cooked ? null : B.BY_ID[sl.rid];
        if (!r) return;
        var sc = (B.servings(s, d, sl) + B.frozen(s, p, d, sl)) / 2;
        r.items.forEach(function (it) {
          if (has(s.pantry, it.id) || has(s.useUp, it.id)) return;
          if (need[it.id] == null) { need[it.id] = 0; order.push(it.id); }
          need[it.id] += it.qty * sc;
          if (usedIn) { var u = usedIn[it.id] = usedIn[it.id] || []; if (u.indexOf(B.name(r)) < 0) u.push(B.name(r)); }
        });
      });
    });
    return { need: need, order: order };
  };
  B.categoryOrder = function (s) {
    var o = [];
    (s._aisles || []).forEach(function (c) { if (B.CATS.indexOf(c) >= 0 && o.indexOf(c) < 0) o.push(c); });
    B.CATS.forEach(function (c) { if (o.indexOf(c) < 0) o.push(c); });
    return o;
  };
  B.buildList = function (s, p) {
    var used = {}, nd = B.needs(s, p, used), all = [];
    nd.order.forEach(function (id) {
      var g = B.ING[id], have = s._fridge[id] || 0, l = { ing: g, usedIn: used[id] || [] };
      l.fromFridge = Math.min(have, nd.need[id]); l.qty = nd.need[id] - l.fromFridge; l.covered = l.qty <= g.pack * 0.02;
      all.push(l);
    });
    var out = [];
    B.categoryOrder(s).forEach(function (cat) { all.forEach(function (l) { if (l.ing.cat === cat) out.push(l); }); });
    out.forEach(function (l) {
      l.packs = l.covered ? 0 : Math.max(1, Math.ceil(l.qty / l.ing.pack - 1e-9));
      l.cost = l.packs * l.ing.price;
    });
    return out;
  };
  B.cost = function (s, l, st) {
    if (st) { var own = s._own[st.id + ':' + l.ing.id]; if (own != null) return l.packs * own; }
    return l.cost * (st ? st.index : 1);
  };
  B.storeFor = function (s, l, main) {
    var id = (s.catStore || {})[l.ing.cat];
    if (!id || !has(s.stores, id)) return main;
    return B.store(id) || main;
  };
  B.split = function (s, main) {
    var cs = s.catStore || {};
    return Object.keys(cs).some(function (k) { return cs[k] && has(s.stores, cs[k]) && (!main || cs[k] !== main.id); });
  };
  B.spare = function (l) {
    if (l.covered || l.packs <= 0) return 0;
    var sp = l.packs * l.ing.pack - l.qty;
    if (l.ing.unit === 'pc') return sp >= 1 ? Math.floor(sp) : 0;
    return sp >= Math.max(5, l.ing.pack * 0.1) ? B.round(sp, l.ing.unit) : 0;
  };
  /** Shopping.basket: {known, model} for the lines bought at st (all lines when the list isn't split). */
  B.basket = function (s, lines, main, st) {
    var known = 0, model = 0, sp = B.split(s, main);
    lines.forEach(function (l) {
      var at = sp ? B.storeFor(s, l, main) : main;
      if ((at && at.id) !== (st && st.id)) return;
      if (st && s._own[st.id + ':' + l.ing.id] != null) known += B.cost(s, l, st); else model += B.cost(s, l, st);
    });
    return { known: known, model: model };
  };
  B.total = function (s, lines, st) { return lines.reduce(function (t, l) { return t + B.cost(s, l, st); }, 0); };
  B.STAPLE_CATS = ['Pasta, Rice & Grains', 'Tins & Jars', 'Oils, Spices & Condiments', 'Frozen'];
  B.weeks = function (l, w) {
    var n = { ing: l.ing, qty: l.qty * w, usedIn: l.usedIn, fromFridge: l.fromFridge, covered: l.covered, packs: 0, cost: 0 };
    if (l.covered) return n;
    n.packs = Math.max(1, Math.ceil(n.qty / n.ing.pack - 1e-9)); n.cost = n.packs * n.ing.price;
    return n;
  };
  B.packText = function (l) {
    var g = l.ing, buy = B.buyText(l);
    var s = B.qty(l.qty, g.unit) + ' ' + B.t('needed') + '  ·  ' + B.t('buy') + ' ' + buy, sp = B.spare(l);
    if (sp > 0) s += '  ·  ' + B.f('%s spare', B.qty(sp, g.unit));
    if (l.fromFridge > 0.5) s += '  ·  ' + B.f('%s from your fridge', B.qty(l.fromFridge, g.unit));
    return s;
  };

  /** What's left after a planned week: at home + bought − used (Kitchen.rollover). fridge: id → {id,qty,added,expires}. */
  B.rollover = function (s, old, fridge, checked, now) {
    var out = {};
    Object.keys(fridge).forEach(function (id) { var f = fridge[id]; out[id] = { id: id, qty: f.qty, added: f.added, expires: f.expires || 0 }; });
    if (!old) return out;
    var tmp = Object.assign({}, s, { _fridge: {} });
    Object.keys(fridge).forEach(function (id) { tmp._fridge[id] = fridge[id].qty; });
    var lines = B.buildList(tmp, old), assumeAll = !lines.some(function (l) { return has(checked, l.ing.id); });
    var need = B.needs(tmp, old).need, bought = {};
    lines.forEach(function (l) {
      if (l.covered || has(checked, 'moved:' + l.ing.id)) return;
      var packs = s.bulkStaples && B.STAPLE_CATS.indexOf(l.ing.cat) >= 0 ? B.weeks(l, 4).packs : l.packs;
      if (assumeAll || has(checked, l.ing.id)) bought[l.ing.id] = packs * l.ing.pack;
    });
    var ids = Object.keys(need).concat(Object.keys(bought).filter(function (k) { return need[k] == null; }));
    ids.forEach(function (id) {
      var g = B.ING[id];
      if (!g || g.cat === 'Oils, Spices & Condiments') return;
      var have = out[id] ? out[id].qty : 0, b = bought[id] || 0, n = need[id] || 0, left = have + b - n;
      if (left <= Math.max(g.pack * 0.08, g.unit === 'pc' ? 0.25 : 15)) { delete out[id]; return; }
      var added = b > 0 ? now : (out[id] ? out[id].added : now);
      var nf = { id: id, qty: B.round(left, g.unit), added: added, expires: b <= 0 && out[id] ? out[id].expires : 0 };
      out[id] = nf;
    });
    return out;
  };

  /* ---------------- importer (text lines → catalogue) ---------------- */
  /* ---------------- cooking a planned meal (Kitchen.linked, cookPortions, deduct, markCooked) ---------------- */
  B.batchInfo = function (p, d, sl) {
    if (!sl.batch || !sl.rid) return null;
    var a = d, b = d, x;
    while (a > 0 && (x = B.find(p, a - 1, 'L')) && x.batch && x.rid === sl.rid) a--;
    while (b < 6 && (x = B.find(p, b + 1, 'L')) && x.batch && x.rid === sl.rid) b++;
    return [a, b];
  };
  /** Portions cooked with this meal for the freezer: the extra ones no later meal of the week uses (Planner.frozen). */
  B.frozen = function (s, p, d, sl) {
    var n = sl.extra || 0;
    if (n <= 0 || !sl.rid) return 0;
    for (var k = d + 1; k < 7; k++) p.days[k].forEach(function (x) { if (x.srcDay === d && x.rid === sl.rid) n -= B.servings(s, k, x); });
    return Math.max(0, n);
  };
  /** Another recipe in a slot, with its links undone (Planner.replace). Call relink afterwards for a dinner. */
  B.replace = function (s, p, d, sl, rid) {
    if (sl.srcDay >= 0 && sl.srcDay < 7) p.days[sl.srcDay].some(function (o) {
      if (!(o.extra > 0 && o.rid && o.rid === sl.rid)) return false;
      o.extra = Math.max(0, o.extra - B.servings(s, d, sl)); return true;
    });
    if (sl.extra > 0 && sl.rid) for (var k = d + 1; k < 7; k++) p.days[k].forEach(function (x) { if (x.srcDay === d && x.rid === sl.rid) { x.srcDay = -1; x.locked = false; } });
    sl.rid = rid; sl.srcDay = -1; sl.extra = 0;
    sl.leftover = sl.batch = sl.freezer = sl.cooked = sl.skip = sl.locked = false;
  };
  /** Slots eaten from what is cooked in slot sl: tomorrow's leftover lunch, the rest of a batch, extra portions. */
  B.linked = function (p, d, sl) {
    var out = [];
    if (!sl.rid) return out;
    var lo = B.leftoverFrom(p, d, sl), b = B.batchInfo(p, d, sl), k, x;
    if (lo) out.push([d + 1, lo]);
    if (b && b[0] === d) for (k = d + 1; k <= b[1]; k++) { x = B.find(p, k, 'L'); if (x) out.push([k, x]); }
    for (k = d + 1; k < 7; k++) p.days[k].forEach(function (y) { if (y.srcDay === d && y.rid === sl.rid) out.push([k, y]); });
    return out;
  };
  B.cookPortions = function (s, p, d, sl) {
    return B.linked(p, d, sl).reduce(function (n, l) { return n + B.servings(s, l[0], l[1]); }, B.servings(s, d, sl) + B.frozen(s, p, d, sl));
  };
  B.markCooked = function (p, d, sl) { sl.cooked = true; B.linked(p, d, sl).forEach(function (l) { l[1].cooked = true; }); };
  /** Takes {id: amount} out of the kitchen rows; returns the rows that are left. */
  B.deduct = function (rows, used) {
    return rows.filter(function (f) {
      if (!(used[f.id] > 0)) return true;
      f.qty -= Math.min(f.qty, used[f.id]);
      var g = B.ING[f.id];
      return f.qty > (g ? (g.unit === 'pc' ? 0.2 : 5) : 0);
    });
  };
  /** How much of a recipe the kitchen already covers (Kitchen.stock). fridge: id → {id,qty,added,expires}. */
  B.stock = function (r, s, fridge, now) {
    var st = { have: 0, total: 0, score: 0, urgent: false, missing: [] }, boost = 0;
    r.items.forEach(function (it) {
      var g = B.ING[it.id];
      if (!g || g.cat === 'Oils, Spices & Condiments' || has(s.pantry, it.id)) return;
      st.total++;
      var f = fridge[it.id];
      if (f && f.qty >= it.qty * s.people / 2 * 0.5) {
        st.have++;
        var left = B.daysLeft(f, now);
        if (left <= 2) { boost += 0.25; st.urgent = true; } else if (left <= 4) boost += 0.1;
      } else st.missing.push(it.id);
    });
    st.score = (st.total ? st.have / st.total : 0) + boost;
    return st;
  };
  /** Lunches and dinners that use up what goes off soonest (Kitchen.ideas): best first, ties by id. Food past its use-by is never suggested. */
  B.ideas = function (s, all, now, n) {
    var out = [], fridge = {};
    Object.keys(all).forEach(function (k) { if (B.daysLeft(all[k], now) >= 0) fridge[k] = all[k]; });
    B.RECIPES.forEach(function (r) {
      if (r.ready || !/[LD]/.test(r.meals) || !B.fits(r, s) || B.unverifiedBlocked(r, s) || has(s.hidden, r.id)) return;
      var st = B.stock(r, s, fridge, now);
      if (st.urgent) out.push({ r: r, st: st });
    });
    out.sort(function (a, b) { return b.st.score - a.st.score || (a.r.id < b.r.id ? -1 : 1); });
    return out.slice(0, n);
  };
  /** What to pick up, in a few words: "2 × 500 g", "3", "1 × pack of 6" (Shopping.buyText). */
  B.buyText = function (l) {
    var g = l.ing;
    if (g.unit === 'pc') return g.pack > 1 ? l.packs + ' × ' + B.t('pack of') + ' ' + B.qty(g.pack, 'pc') : String(l.packs);
    return l.packs + ' × ' + B.qty(g.pack, g.unit);
  };

  B.norm = function (s) { return s.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/’/g, "'"); };
  B.SYN = (typeof BASIL_SYN !== 'undefined') ? BASIL_SYN : {};
  B.PIECE = (typeof BASIL_PIECE !== 'undefined') ? BASIL_PIECE : {};
  B.USER_ALIASES = {}; // phrase → [ingredient id, grams per piece]
  var UNITS = { kg: 1000, g: 1, gr: 1, grammi: 1, grams: 1, ml: 1, cl: 10, dl: 100, l: 1000, litri: 1000, litro: 1000, cucchiai: 15, cucchiaio: 15,
    tbsp: 15, tablespoons: 15, tablespoon: 15, cucchiaini: 5, cucchiaino: 5, tsp: 5, teaspoons: 5, teaspoon: 5, cups: 240, cup: 240, tazze: 240,
    tazza: 240, oz: 28, lb: 454, pizzico: 0.5, pinch: 0.5, spicchi: 'pc', spicchio: 'pc', cloves: 'pc', clove: 'pc', mazzetto: 'pc', bunch: 'pc',
    ciuffo: 'pc', scatola: 'tin', scatole: 'tin', lattina: 'tin', can: 'tin', cans: 'tin', tin: 'tin', tins: 'tin' };
  B.number = function (s) {
    s = s.trim().replace(',', '.');
    var fr = { '½': 0.5, '¼': 0.25, '¾': 0.75, '⅓': 0.33, '⅔': 0.67 };
    if (fr[s] != null) return fr[s];
    if (s.indexOf('/') >= 0) { var p = s.split('/'); var v = parseFloat(p[0]) / parseFloat(p[1]); return isFinite(v) ? v : 1; }
    var x = parseFloat(s); return isFinite(x) ? x : 1;
  };
  var WORDS = [['mezzo', '0.5'], ['mezza', '0.5'], ['half a', '0.5'], ['half', '0.5'], ['uno', '1'], ['una', '1'], ["un'", '1 '], ['un', '1'], ['an', '1'],
    ['a', '1'], ['one', '1'], ['due', '2'], ['two', '2'], ['tre', '3'], ['three', '3'], ['quattro', '4'], ['four', '4'], ['cinque', '5'], ['five', '5'], ['sei', '6'], ['six', '6']];
  var CONTAINERS = 'barattoli|barattolo|vasetti|vasetto|confezioni|confezione|buste|busta|bustine|bustina|pacchi|pacco|pacchetti|pacchetto|jars|jar|packets|packet|packs|pack|bottiglia|bottle|brick|tetrapak';
  var PIECES = 'foglie|foglia|leaves|leaf|rametti|rametto|sprigs|sprig|fette|fetta|slices|slice|filetti|filetto|fillets|fillet';
  var AMOUNTS = [['noce', '10 g'], ['noci', '10 g'], ['knob', '10 g'], ['manciata', '30 g'], ['manciate', '30 g'], ['handful', '30 g'], ['handfuls', '30 g'],
    ['bicchiere', '200 ml'], ['bicchieri', '200 ml'], ['glass', '200 ml'], ['tazzina', '50 ml'], ['filo', '5 ml'], ['drizzle', '5 ml'], ['goccio', '5 ml'], ['spruzzo', '5 ml'], ['splash', '15 ml']];
  B.prepare = function (n) {
    var s = ' ' + n.replace(/’/g, "'") + ' ';
    s = s.replace(/\b(q\.?\s?b\.?|quanto basta|to taste|as needed|a piacere)(?=\s|$)/g, ' ');
    var t = s.trim();
    for (var i = 0; i < WORDS.length; i++) {
      var h = WORDS[i][0];
      if (t.indexOf(h + ' ') === 0 || (h.slice(-1) === "'" && t.indexOf(h) === 0)) {
        s = ' ' + WORDS[i][1] + (h.slice(-1) === "'" ? '' : ' ') + t.slice(h.length).trim() + ' ';
        break;
      }
    }
    var m = new RegExp('^\\s*(\\d+(?:[.,]\\d+)?)\\s+(' + CONTAINERS + ')\\b\\s*(?:di|d\'|of)?\\s*').exec(s);
    if (m) s = ' ' + m[1] + ' tin ' + s.slice(m[0].length) + ' ';
    m = new RegExp('^\\s*(\\d+(?:[.,]\\d+)?)\\s+(' + PIECES + ')\\b\\s*(?:di|d\'|of)?\\s*').exec(s);
    if (m) s = ' ' + m[1] + ' ' + s.slice(m[0].length) + ' ';
    for (var k = 0; k < AMOUNTS.length; k++) {
      m = new RegExp('^\\s*(\\d+(?:[.,]\\d+)?)\\s+' + AMOUNTS[k][0] + '\\b\\s*(?:di|d\'|of)?\\s*').exec(s);
      if (m) {
        var q = AMOUNTS[k][1].split(' '), v = B.number(m[1]) * +q[0];
        s = ' ' + (v === Math.floor(v) ? String(v) : String(v)) + ' ' + q[1] + ' ' + s.slice(m[0].length) + ' ';
        break;
      }
    }
    return s.replace(/\s+/g, ' ').trim();
  };
  B.aliasKey = function (phrase) {
    var n = B.prepare(B.norm(phrase)).trim();
    n = n.replace(/^[\d.,/\s]+/, '').replace(/^(g|kg|ml|l|tin|pc)\b\s*/, '').replace(/^(di|d'|of)\s*/, '');
    return n.replace(/\s+/g, ' ').trim();
  };
  function containsWord(text, key) {
    var i = text.indexOf(key);
    while (i >= 0) { if (i === 0 || !/[a-z\u00c0-\u024f]/i.test(text[i - 1])) return true; i = text.indexOf(key, i + 1); }
    return false;
  }
  B.match = function (line) {
    var m = { line: line, id: null, qty: 0, guessed: false }, n = B.prepare(B.norm(line)), q = -1, unitTok = null;
    var mx = /(\d+(?:[.,]\d+)?)\s*x\s*(\d+(?:[.,]\d+)?)\s*(kg|g|ml|l)\b/.exec(n);
    if (mx) { q = B.number(mx[1]) * B.number(mx[2]); unitTok = mx[3]; }
    else {
      var mm = /(\d+(?:[.,]\d+)?(?:\s*\/\s*\d+)?|[½¼¾⅓⅔])(?:\s*[-–]\s*\d+(?:[.,]\d+)?)?\s*([a-z]+\.?)?/.exec(n);
      if (mm) { q = B.number(mm[1]); unitTok = mm[2] || null; }
    }
    var unit = null, factor = 1;
    if (unitTok) { var ut = unitTok.replace('.', ''); if (UNITS[ut] != null) { unit = UNITS[ut]; if (unit !== 'pc' && unit !== 'tin') { factor = unit; unit = 'g'; } } }
    if (mx) { unit = 'g'; factor = mx[3] === 'kg' || mx[3] === 'l' ? 1000 : 1; }
    var best = null, bestLen = 0, blocked = false, userPiece = null;
    Object.keys(B.USER_ALIASES).forEach(function (k) {
      var a = B.USER_ALIASES[k];
      if (k.length > bestLen && (' ' + n + ' ').indexOf(' ' + k + ' ') >= 0 && B.ING[a[0]]) { best = a[0]; bestLen = 1000 + k.length; userPiece = a[1] > 0 ? a[1] : null; }
    });
    Object.keys(B.SYN).forEach(function (k) {
      if (k.length > bestLen && containsWord(n, k)) { bestLen = k.length; best = B.SYN[k]; blocked = B.SYN[k] == null; }
    });
    if (!blocked && !best) B.ING_ORDER.forEach(function (id) {
      var g = B.ING[id];
      [B.norm(g.name), B.norm(g.nameIt)].forEach(function (nk) {
        var key = nk.replace(/\s*\(.*?\)/g, '').trim();
        if (key.length > bestLen && key.length >= 4 && n.indexOf(key) >= 0) { bestLen = key.length; best = id; }
      });
    });
    if (blocked || !best || !B.ING[best]) return m;
    m.id = best;
    var g = B.ING[best];
    if (q < 0) { m.guessed = true; m.qty = g.unit === 'pc' ? 1 : g.cat === 'Oils, Spices & Condiments' ? 10 : 100; }
    else if (unit === 'tin') m.qty = g.unit === 'pc' ? q : q * g.pack;
    else if (g.unit === 'pc') {
      if (!unit || unit === 'pc') m.qty = q;
      else { var pw = userPiece || B.PIECE[best]; m.qty = Math.max(0.25, q * factor / (pw || 100)); m.guessed = !pw; }
    } else {
      if (!unit || unit === 'pc') { var pw2 = userPiece || B.PIECE[best]; if (pw2) m.qty = q * pw2; else { m.qty = q * 100; m.guessed = true; } }
      else m.qty = q * factor;
    }
    m.qty = B.round(m.qty, g.unit);
    if (m.qty <= 0) m.qty = g.unit === 'pc' ? 0.25 : 5;
    return m;
  };
  /** schema.org Recipe from pasted page source (JSON-LD), or null. */
  B.parseRecipePage = function (html) {
    var re = /<script[^>]*type\s*=\s*["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi, m;
    function find(o) {
      if (!o || typeof o !== 'object') return null;
      if (Array.isArray(o)) { for (var i = 0; i < o.length; i++) { var r = find(o[i]); if (r) return r; } return null; }
      var t = o['@type'];
      if (t === 'Recipe' || (Array.isArray(t) && t.indexOf('Recipe') >= 0)) return o;
      if (o['@graph']) return find(o['@graph']);
      return null;
    }
    while ((m = re.exec(html))) {
      try {
        var r = find(JSON.parse(m[1].trim()));
        if (r) {
          var steps = [];
          (function walk(x) {
            if (!x) return;
            if (typeof x === 'string') { x.split(/\n+/).forEach(function (s) { if (s.trim()) steps.push(s.trim()); }); return; }
            if (Array.isArray(x)) { x.forEach(walk); return; }
            if (x.itemListElement) walk(x.itemListElement); else if (x.text) walk(x.text);
          })(r.recipeInstructions);
          var mins = 30, dur = r.totalTime || r.cookTime || '';
          var dm = /PT(?:(\d+)H)?(?:(\d+)M)?/.exec(dur);
          if (dm) mins = (+dm[1] || 0) * 60 + (+dm[2] || 0) || 30;
          var serv = parseInt(String(Array.isArray(r.recipeYield) ? r.recipeYield[0] : r.recipeYield || '2'), 10) || 2;
          return { name: String(r.name || '').trim(), ingredients: (r.recipeIngredient || []).map(String), steps: steps, minutes: mins, servings: serv };
        }
      } catch (e) { /* next */ }
    }
    return null;
  };

  /* ---------------- barcode (EAN-13 / EAN-8 / UPC-A) ---------------- */
  var L = [[3, 2, 1, 1], [2, 2, 2, 1], [2, 1, 2, 2], [1, 4, 1, 1], [1, 1, 3, 2], [1, 2, 3, 1], [1, 1, 1, 4], [1, 3, 1, 2], [1, 2, 1, 3], [3, 1, 1, 2]];
  var FIRST = ['000000', '001011', '001101', '001110', '010011', '011001', '011100', '010101', '010110', '011010'];
  B.checksum = function (code) {
    if (!code || [8, 12, 13].indexOf(code.length) < 0 || !/^\d+$/.test(code)) return false;
    var sum = 0, n = code.length - 1;
    for (var k = 0; k < n; k++) sum += (+code[n - 1 - k]) * (k % 2 === 0 ? 3 : 1);
    return (10 - sum % 10) % 10 === +code[n];
  };
  B.normaliseCode = function (typed) {
    var d = String(typed || '').replace(/\D/g, '');
    if (d.length === 12 && B.checksum(d)) return '0' + d;
    return B.checksum(d) ? d : null;
  };
  function runs(v, n) {
    if (n < 60) return null;
    var s = new Array(n), lo = 255, hi = 0, i;
    for (i = 0; i < n; i++) s[i] = (v[Math.max(0, i - 1)] + 2 * v[i] + v[Math.min(n - 1, i + 1)]) >> 2;
    for (i = Math.floor(n / 10); i < n - Math.floor(n / 10); i++) { lo = Math.min(lo, s[i]); hi = Math.max(hi, s[i]); }
    if (hi - lo < 40) return null;
    var th = (lo + hi) >> 1, out = [], dark = false, len = 0;
    for (i = 0; i < n; i++) { var d = s[i] < th; if (d === dark) len++; else { out.push(len); dark = d; len = 1; } }
    out.push(len);
    return out;
  }
  function even(r, at, count, m) { for (var k = 0; k < count; k++) { var x = r[at + k] / m; if (!(x >= 0.5 && x <= 1.6)) return false; } return true; }
  function digit(r, at, right) {
    var sum = r[at] + r[at + 1] + r[at + 2] + r[at + 3];
    if (!(sum > 0)) return -1;
    var x = [0, 1, 2, 3].map(function (k) { return r[at + k] * 7 / sum; }), best = 99, bd = -1;
    for (var d = 0; d < 10; d++) {
      var eL = 0, eG = 0;
      for (var k = 0; k < 4; k++) { eL += Math.abs(x[k] - L[d][k]); eG += Math.abs(x[k] - L[d][3 - k]); }
      if (eL < best) { best = eL; bd = d * 2; }
      if (!right && eG < best) { best = eG; bd = d * 2 + 1; }
    }
    return best <= 1.5 ? bd : -1;
  }
  function ean13(r, i) {
    if (i + 59 > r.length) return null;
    var left = '', par = '', p = i + 3, sum = 0, d, g;
    for (d = 0; d < 6; d++, p += 4) { g = digit(r, p, false); if (g < 0) return null; left += (g >> 1); par += (g & 1); sum += r[p] + r[p + 1] + r[p + 2] + r[p + 3]; }
    var mm = sum / 42;
    if (!even(r, p, 5, mm)) return null;
    p += 5;
    var right = '';
    for (d = 0; d < 6; d++, p += 4) { g = digit(r, p, true); if (g < 0) return null; right += (g >> 1); }
    if (!even(r, p, 3, mm)) return null;
    var first = FIRST.indexOf(par);
    if (first < 0) return null;
    var code = first + left + right;
    return B.checksum(code) ? code : null;
  }
  function ean8(r, i) {
    if (i + 43 > r.length) return null;
    var code = '', p = i + 3, sum = 0, d, g;
    for (d = 0; d < 4; d++, p += 4) { g = digit(r, p, true); if (g < 0) return null; code += (g >> 1); sum += r[p] + r[p + 1] + r[p + 2] + r[p + 3]; }
    var mm = sum / 28;
    if (!even(r, p, 5, mm)) return null;
    p += 5;
    for (d = 0; d < 4; d++, p += 4) { g = digit(r, p, true); if (g < 0) return null; code += (g >> 1); }
    if (!even(r, p, 3, mm)) return null;
    return B.checksum(code) ? code : null;
  }
  function decodeRuns(r) {
    for (var i = 1; i + 2 < r.length; i += 2) {
      var m = (r[i] + r[i + 1] + r[i + 2]) / 3;
      if (m < 1 || !even(r, i, 3, m)) continue;
      if (r[i - 1] < 2.5 * m && i - 1 !== 0) continue;
      var c = ean13(r, i) || ean8(r, i);
      if (c) return c;
    }
    return null;
  }
  B.decodeLine = function (v, n) {
    var r = runs(v, n);
    if (!r) return null;
    var c = decodeRuns(r);
    if (c) return c;
    var rev = r.slice().reverse();
    if (r.length % 2 === 0) rev.unshift(0);
    return decodeRuns(rev);
  };
  /** Luminance array (width × height) → code or null; scans rows and columns through the middle. */
  B.decodeImage = function (y, w, h) {
    var line = new Array(Math.max(w, h)), votes = {}, k, x, c;
    for (k = 0; k < 11; k++) {
      var r = Math.floor(h / 2 + (k % 2 === 0 ? 1 : -1) * Math.floor((k + 1) / 2) * h / 28);
      if (r < 0 || r >= h) continue;
      for (x = 0; x < w; x++) line[x] = y[r * w + x];
      c = B.decodeLine(line, w);
      if (c) { votes[c] = (votes[c] || 0) + 1; if (votes[c] >= 2) return c; }
    }
    for (k = 0; k < 11; k++) {
      var col = Math.floor(w / 2 + (k % 2 === 0 ? 1 : -1) * Math.floor((k + 1) / 2) * w / 28);
      if (col < 0 || col >= w) continue;
      for (x = 0; x < h; x++) line[x] = y[x * w + col];
      c = B.decodeLine(line, h);
      if (c) { votes[c] = (votes[c] || 0) + 1; if (votes[c] >= 2) return c; }
    }
    var ks = Object.keys(votes);
    return ks.length ? ks[0] : null;
  };
  B.modules13 = function (code) {
    var b = [];
    function add(w, dark) { w.forEach(function (n) { for (var k = 0; k < n; k++) b.push(dark); dark = !dark; }); }
    add([1, 1, 1], true);
    var par = FIRST[+code[0]];
    for (var k = 1; k <= 6; k++) { var d = +code[k]; add(par[k - 1] === '0' ? L[d] : L[d].slice().reverse(), false); }
    add([1, 1, 1, 1, 1], false);
    for (k = 7; k <= 12; k++) add(L[+code[k]], true);
    add([1, 1, 1], true);
    return b;
  };

  /** Open Food Facts v2 response → product, or null. */
  B.offUrl = function (code) {
    return 'https://world.openfoodfacts.org/api/v2/product/' + code + '.json?fields=code,product_name,product_name_it,product_name_en,generic_name,brands,quantity,serving_quantity,nutriments';
  };
  B.parseOff = function (json, code) {
    try {
      var root = typeof json === 'string' ? JSON.parse(json) : json;
      if (root.status !== 1 || !root.product) return null;
      var o = root.product, p = { code: o.code || code, per100: B.nut(), hasNutrition: false };
      function first() { for (var i = 0; i < arguments.length; i++) if (arguments[i] && String(arguments[i]).trim()) return String(arguments[i]).trim(); return ''; }
      p.name = B.it ? first(o.product_name_it, o.product_name, o.product_name_en) : first(o.product_name_en, o.product_name, o.product_name_it);
      if (!p.name) p.name = first(o.generic_name) || code;
      p.brand = String(o.brands || '').split(',')[0].trim();
      p.quantity = String(o.quantity || '').trim();
      p.servingG = +o.serving_quantity || 0;
      var n = o.nutriments || {}, kcal = n['energy-kcal_100g'];
      if (kcal == null && n.energy_100g != null) kcal = n.energy_100g / 4.184;
      if (kcal != null && isFinite(kcal)) {
        p.hasNutrition = true;
        p.per100 = { kcal: +kcal, prot: +n.proteins_100g || 0, carb: +n.carbohydrates_100g || 0, fat: +n.fat_100g || 0, fibre: +n.fiber_100g || 0,
          sugar: +n.sugars_100g || 0, salt: n.salt_100g != null ? +n.salt_100g : (n.sodium_100g != null ? n.sodium_100g * 2.5 : 0), fv: 0 };
      }
      p.ing = B.match(p.name).id;
      return p;
    } catch (e) { return null; }
  };

  /* ---------------- nearest shops (OpenStreetMap / Overpass) ---------------- */
  B.overpassQuery = function (lat, lon, radius) {
    var a = '(around:' + radius + ',' + lat + ',' + lon + ')';
    return '[out:json][timeout:20];(node["shop"="supermarket"]' + a + ';way["shop"="supermarket"]' + a + ';node["shop"="convenience"]["brand"]' + a + ';);out center 80;';
  };
  B.chainOf = function (name, brand) {
    var n = B.norm((brand || '') + ' ' + (name || ''));
    var pairs = [['esselunga', 'esselunga'], ['eurospin', 'eurospin'], ['naturasi', 'naturasi'], ['coop', 'coop'], ['conad', 'conad'], ['carrefour', 'carrefour'],
      ['lidl', 'lidl'], ['aldi', 'aldi'], ['penny', 'penny']];
    for (var i = 0; i < pairs.length; i++) if (n.indexOf(pairs[i][0]) >= 0) return B.store(pairs[i][1]);
    if (/despar|interspar|eurospar|\bspar\b/.test(n)) return B.store('despar');
    if (/\bpam\b|pam local|panorama/.test(n)) return B.store('pam');
    if (/\bmd\b|md discount/.test(n)) return B.store('md');
    return null;
  };
  B.km = function (a1, o1, a2, o2) {
    var r = 6371, dA = (a2 - a1) * Math.PI / 180, dO = (o2 - o1) * Math.PI / 180;
    var a = Math.sin(dA / 2) * Math.sin(dA / 2) + Math.cos(a1 * Math.PI / 180) * Math.cos(a2 * Math.PI / 180) * Math.sin(dO / 2) * Math.sin(dO / 2);
    return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  };
  B.rankShops = function (json, lat, lon, s, lines) {
    var els = (json && json.elements) || [], nearest = {};
    els.forEach(function (e) {
      var t = e.tags; if (!t) return;
      var st = B.chainOf(t.name, t.brand); if (!st) return;
      var la = e.lat != null ? e.lat : e.center && e.center.lat, lo = e.lon != null ? e.lon : e.center && e.center.lon;
      if (la == null || lo == null) return;
      var b = { store: st, name: t.name || st.name, address: ((t['addr:street'] || '') + ' ' + (t['addr:housenumber'] || '')).trim(), lat: la, lon: lo, km: B.km(lat, lon, la, lo) };
      if (!nearest[st.id] || b.km < nearest[st.id].km) nearest[st.id] = b;
    });
    var out = Object.keys(nearest).map(function (k) { var b = nearest[k]; b.total = B.total(s, lines, b.store); b.score = b.total + b.km; return b; });
    out.sort(function (a, b) { return a.score - b.score; });
    return out;
  };

  /* ---------------- backups (same files as Android) ---------------- */
  B.TABLES = ['plan', 'past_plans', 'checked', 'extras', 'notes', 'custom_recipes', 'fridge', 'freezer', 'history', 'food_log', 'water', 'weights',
    'own_prices', 'aisle_order', 'products', 'cache', 'meta', 'custom_ingredients', 'ingredient_aliases', 'receipts', 'waste'];
  B.LEGACY_KEYS = ['plan', 'pastPlans', 'checked', 'extras', 'notes', 'custom', 'fridge', 'freezer', 'history', 'foodlog', 'water', 'weights', 'ownPrices',
    'aisleOrder', 'shopsJson', 'shopsTime', 'shopsLat', 'shopsLon', 'hc_days'];
  function J(s, d) { try { return s == null ? d : JSON.parse(s); } catch (e) { return d; } }
  function unwrap(w) { return w.t === 'set' ? (w.v || []).slice() : w.v; }
  /** v1.9 prefs map → tables (Migration.tables). */
  B.tablesFromLegacy = function (m, now) {
    var t = {};
    B.TABLES.forEach(function (n) { t[n] = []; });
    if (m.plan && B.plan(m.plan)) t.plan.push({ slot: 'current', json: m.plan });
    J(m.pastPlans, []).forEach(function (j) { var p = B.plan(j); if (p) t.past_plans.push({ start: p.start, json: j, saved: now }); });
    (Array.isArray(m.checked) ? m.checked.slice().sort() : []).forEach(function (k) { t.checked.push({ key: k }); });
    J(m.extras, []).forEach(function (x, i) { t.extras.push({ pos: i, text: x }); });
    var notes = J(m.notes, {}); Object.keys(notes).forEach(function (k) { if (notes[k] != null) t.notes.push({ rid: k, text: notes[k] }); });
    J(m.custom, []).forEach(function (o, i) { if (o && o.id) t.custom_recipes.push({ id: o.id, pos: i, json: JSON.stringify(o) }); });
    var fr = J(m.fridge, {}); Object.keys(fr).forEach(function (id) { var a = fr[id]; t.fridge.push({ id: id, qty: a[0], added: a[1], expires: a.length > 2 ? a[2] || 0 : 0 }); });
    J(m.freezer, []).forEach(function (e) { t.freezer.push({ rid: e[0], portions: e[1], added: e[2] }); });
    J(m.history, []).forEach(function (e) { t.history.push({ rid: e[0], time: e[1], stars: e[2] || 0 }); });
    var log = J(m.foodlog, []).map(function (e) {
      return { day: e[0], meal: e[1], name: e[2], ref: e[3] || '', time: e[4], kcal: e[5], prot: e[6], carb: e[7], fat: e[8], fibre: e[9], sugar: e[10], salt: e[11], fv: e[12] };
    });
    log.sort(function (a, b) { return a.time - b.time; });
    var last = -Infinity; log.forEach(function (e) { if (e.time <= last) e.time = last + 1; last = e.time; t.food_log.push(e); });
    var w = J(m.water, {}); Object.keys(w).forEach(function (d) { t.water.push({ day: d, glasses: w[d] }); });
    var seen = {}; J(m.weights, []).forEach(function (e) { if (!seen[e[0]]) { seen[e[0]] = 1; t.weights.push({ time: e[0], kg: e[1] }); } });
    var op = J(m.ownPrices, {}); Object.keys(op).forEach(function (k) { var i = k.indexOf(':'); if (i > 0) t.own_prices.push({ store: k.slice(0, i), ing: k.slice(i + 1), price: op[k] }); });
    J(m.aisleOrder, []).forEach(function (c, i) { t.aisle_order.push({ store: '', pos: i, cat: c }); });
    return t;
  };
  /** Any Basil backup (format 1, 2 or 3) as format 3 (Migration.upgradeBackup). */
  B.upgradeBackup = function (root, now) {
    if (!root || root.app !== 'Basil') throw new Error('not a Basil backup');
    var format = root.format || 1;
    if (format > 3) throw new Error('backup is from a newer Basil (format ' + format + ')');
    if (format === 3) return root;
    var out = { app: 'Basil', format: 3, schema: 2, upgradedFrom: format, created: root.created || now }, prefs = {}, tables, settings = null;
    if (format === 1) {
      var m = {};
      Object.keys(root.data || {}).forEach(function (k) { m[k] = unwrap(root.data[k]); });
      tables = B.tablesFromLegacy(m, now);
      Object.keys(root.data || {}).forEach(function (k) {
        if (k === 'settings') settings = m[k]; else if (B.LEGACY_KEYS.indexOf(k) < 0) prefs[k] = root.data[k];
      });
    } else {
      tables = root.tables || {};
      Object.keys(root.prefs || {}).forEach(function (k) { if (k === 'settings') settings = unwrap(root.prefs[k]); else prefs[k] = root.prefs[k]; });
    }
    B.TABLES.forEach(function (n) { if (!tables[n]) tables[n] = []; });
    if (settings != null) {
      tables.meta = [{ key: 'settings', value: settings }];
      var lang = 'auto'; try { lang = JSON.parse(settings).lang || 'auto'; } catch (e) { /* keep */ }
      prefs.lang = { t: 'str', v: lang };
    }
    delete prefs.storage;
    out.prefs = prefs; out.tables = tables;
    return out;
  };

  /* ---------------- reminders (as Reminders.java): evening prep, dinner, advance prep ---------------- */
  B.mealMinutes = function (m) { return m === 'B' ? 480 : m === 'A' ? 630 : m === 'L' ? 780 : m === 'E' ? 1020 : 1200; };
  function at(start, d, minutes) { var c = new Date(start); c.setDate(c.getDate() + d); c.setHours(Math.floor(minutes / 60), minutes % 60, 0, 0); return c.getTime(); }
  /** Earlier slot this one is eaten from (leftovers, batch, cooked extra): no separate cooking. */
  B.fromEarlier = function (p, d, sl) { return sl.leftover || sl.srcDay >= 0 || sl.freezer || (sl.batch && d > 0 && p.days[d - 1].some(function (o) { return o.batch && o.rid === sl.rid && o.meal === sl.meal; })); };
  /** Reminder events for a plan from now on: [{id, at, title, body}]. remindPrep / remindDinner / remindLead as on Android. */
  B.reminders = function (s, p, now) {
    var out = [];
    if (!p) return out;
    for (var d = 0; d < 7; d++) {
      var day = p.days[d];
      if (s.remindDinner) {
        var dn = day.filter(function (x) { return x.meal === 'D' && x.rid && !x.skip; })[0], r = dn && B.BY_ID[dn.rid];
        if (r) out.push({ id: 'dinner-' + d, at: at(p.start, d, s.dinnerTime), title: B.t('Tonight') + ': ' + B.name(r),
          body: B.fromEarlier(p, d, dn) ? B.t('Leftovers: just heat and eat.') : r.time + ' min' });
      }
      if (s.remindPrep && d < 6) {
        var next = p.days[d + 1].filter(function (x) { return x.rid && !x.skip; }), work = next.filter(function (x) { return B.workLunch(s, d + 1, x.meal); });
        if (next.length) out.push({ id: 'prep-' + d, at: at(p.start, d, s.prepTime), title: B.t('Tomorrow'),
          body: next.map(function (x) { return B.mealName(x.meal) + ': ' + B.name(B.BY_ID[x.rid]); }).join(' · ') + (work.length ? ' · ' + B.t('Pack your lunch tonight') : '') });
      }
      if (s.remindLead) day.forEach(function (sl) {
        if (!sl.rid || sl.skip || sl.cooked) return;
        var r = B.BY_ID[sl.rid]; if (!r) return;
        var lead, what;
        if (sl.freezer) { lead = 12; what = B.f('Move %s from the freezer to the fridge to thaw.', B.name(r)); }
        else {
          if (B.fromEarlier(p, d, sl)) return;
          var L = B.leadHours(r); lead = L.hours;
          if (lead <= 0) return;
          what = L.step >= 0 ? B.step(B.steps(r)[L.step], B.servings(s, d, sl)) : '';
          if (what.length > 160) what = what.slice(0, 157) + '…';
        }
        var meal = at(p.start, d, B.mealMinutes(sl.meal));
        var ahead = lead >= 8 ? Math.min(12, Math.max(8, lead)) * 36e5 : lead * 36e5 + 18e5, t0 = meal - ahead, a = new Date(t0), hr = a.getHours();
        if (hr >= 23 || hr < 7) { if (hr < 7) a.setDate(a.getDate() - 1); a.setHours(22, 0, 0, 0); t0 = a.getTime(); }
        out.push({ id: 'lead-' + d + '-' + sl.meal, at: t0, title: '⏰ ' + B.f('Start ahead: %s', B.name(r)), body: what });
      });
    }
    return out.filter(function (e) { return e.at > now; }).sort(function (x, y) { return x.at - y.at; });
  };
  /** The reminders as an .ics calendar file with an alert at each time. */
  B.ics = function (events, stamp) {
    function dt(ms) { var d = new Date(ms); return d.getFullYear() + ('0' + (d.getMonth() + 1)).slice(-2) + ('0' + d.getDate()).slice(-2) + 'T' + ('0' + d.getHours()).slice(-2) + ('0' + d.getMinutes()).slice(-2) + '00'; }
    function tx(s) { return String(s).replace(/\\/g, '\\\\').replace(/;/g, '\\;').replace(/,/g, '\\,').replace(/\n/g, '\\n'); }
    function fold(l) { var o = '', b = 0; for (var i = 0; i < l.length; i++) { if (b >= 72) { o += '\r\n '; b = 0; } o += l[i]; b++; } return o; }
    var L = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Basil//Meal planner//EN', 'CALSCALE:GREGORIAN', 'METHOD:PUBLISH', 'X-WR-CALNAME:Basil'];
    events.forEach(function (e) {
      L.push('BEGIN:VEVENT', 'UID:basil-' + e.id + '-' + e.at + '@basil.local', 'DTSTAMP:' + dt(stamp) + '', 'DTSTART:' + dt(e.at), 'DTEND:' + dt(e.at + 15 * 60000),
        'SUMMARY:' + tx(e.title), 'DESCRIPTION:' + tx(e.body || ''), 'BEGIN:VALARM', 'ACTION:DISPLAY', 'DESCRIPTION:' + tx(e.title), 'TRIGGER:PT0M', 'END:VALARM', 'END:VEVENT');
    });
    L.push('END:VCALENDAR');
    return L.map(fold).join('\r\n') + '\r\n';
  };

  /* ---------------- passphrase-protected backups (BackupCrypto.java) ---------------- */
  B.BACKUP_ITER = 200000;
  function subtle() { var c = typeof crypto !== 'undefined' ? crypto : (typeof globalThis !== 'undefined' && globalThis.crypto); return c && c.subtle ? c : null; }
  B.canEncrypt = function () { return !!subtle(); };
  B.isEncrypted = function (text) { try { var o = JSON.parse(String(text).trim()); return o && o.encrypted === 1 && !!o.data; } catch (e) { return false; } };
  function b64(u8) { var s = ''; for (var i = 0; i < u8.length; i++) s += String.fromCharCode(u8[i]); return btoa(s); }
  function unb64(s) { var b = atob(s), u = new Uint8Array(b.length); for (var i = 0; i < b.length; i++) u[i] = b.charCodeAt(i); return u; }
  function deriveKey(c, pass, salt, iter) {
    return c.subtle.importKey('raw', new TextEncoder().encode(pass), 'PBKDF2', false, ['deriveKey']).then(function (k) {
      return c.subtle.deriveKey({ name: 'PBKDF2', hash: 'SHA-256', salt: salt, iterations: iter }, k, { name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']);
    });
  }
  B.encryptBackup = function (plain, pass, saltIn, ivIn, iterIn) {
    var c = subtle(); if (!c) return Promise.reject(new Error('nocrypto'));
    var salt = saltIn || c.getRandomValues(new Uint8Array(16)), iv = ivIn || c.getRandomValues(new Uint8Array(12)), iter = iterIn || B.BACKUP_ITER;
    return deriveKey(c, pass, salt, iter).then(function (key) { return c.subtle.encrypt({ name: 'AES-GCM', iv: iv, tagLength: 128 }, key, new TextEncoder().encode(plain)); })
      .then(function (ct) { return JSON.stringify({ app: 'Basil', encrypted: 1, kdf: 'PBKDF2-SHA256', iter: iter, salt: b64(salt), iv: b64(iv), data: b64(new Uint8Array(ct)) }); });
  };
  /** Rejects with Error('wrongpass') when the passphrase doesn't open it. */
  B.decryptBackup = function (text, pass) {
    var c = subtle(); if (!c) return Promise.reject(new Error('nocrypto'));
    var o = JSON.parse(String(text).trim());
    if (o.kdf !== 'PBKDF2-SHA256' || !(o.iter >= 10000 && o.iter <= 5000000)) return Promise.reject(new Error('unknown backup encryption'));
    return deriveKey(c, pass, unb64(o.salt), o.iter).then(function (key) { return c.subtle.decrypt({ name: 'AES-GCM', iv: unb64(o.iv), tagLength: 128 }, key, unb64(o.data)); })
      .then(function (pt) { return new TextDecoder().decode(pt); }, function (e) { if (e && e.message === 'nocrypto') throw e; throw new Error('wrongpass'); });
  };

  /* ---------------- three-way sync merge (SyncMerge.java) ---------------- */
  B.MERGE_KEY = { plan: ['slot'], past_plans: ['start'], checked: ['key'], extras: ['text'], notes: ['rid'], custom_recipes: ['id'], fridge: ['id'],
    custom_ingredients: ['id'], freezer: ['rid', 'added'], history: ['rid', 'time'], food_log: ['time'], weights: ['time'], receipts: ['time'],
    waste: ['ing', 'time'], water: ['day'], own_prices: ['store', 'ing'], products: ['code'], meta: ['key'], ingredient_aliases: ['alias'], aisle_order: ['store'] };
  B.deviceMeta = function (k) { k = String(k || ''); return k.indexOf('sync') === 0 || ['auditAt', 'backupAt', 'nudgeAt', 'firstUse'].indexOf(k) >= 0; };
  function canonRow(row, k, skipPos) {
    return Object.keys(row).filter(function (n) { return !(n === 'id' && k[0] !== 'id') && !(skipPos && n === 'pos') && !(n === 'known_est' && !+row[n]); }).sort().map(function (n) {
      var v = row[n]; return n + '=' + (typeof v === 'number' ? String(v) : v === null ? 'null' : String(v)) + ';';
    }).join('');
  }
  function mergeIndex(rows, t, k) {
    var m = {}, order = [];
    (rows || []).forEach(function (r) {
      if (t === 'meta' && B.deviceMeta(r.key)) return;
      var key = k.map(function (f) { var v = r[f]; return typeof v === 'number' ? String(Math.trunc(v)) : String(v); }).join('|');
      if (!m[key]) { m[key] = { c: '', rows: [] }; order.push(key); }
      m[key].rows.push(r);
    });
    order.forEach(function (key) { m[key].c = m[key].rows.map(function (r) { return canonRow(r, k, t === 'extras' || t === 'custom_recipes'); }).sort().join('\n'); });
    return { m: m, order: order };
  }
  function sameIndex(a, b) {
    var ka = Object.keys(a.m), kb = Object.keys(b.m);
    if (ka.length !== kb.length) return false;
    return ka.every(function (k) { return b.m[k] && b.m[k].c === a.m[k].c; });
  }
  // a meta value holding a JSON object (the settings) merges field by field (SyncMerge.mergeSettingsRow)
  function mergeSettingsRow(bb, ll, rr, key) {
    try {
      var b = bb ? JSON.parse(bb.rows[0].value) : {}, l = JSON.parse(ll.rows[0].value), r = JSON.parse(rr.rows[0].value), out = {}, names = [];
      if (!l || !r || typeof l !== 'object' || typeof r !== 'object' || Array.isArray(l)) return null;
      [l, r, b].forEach(function (o) { Object.keys(o || {}).forEach(function (n) { if (names.indexOf(n) < 0) names.push(n); }); });
      var str = function (o, n) { return o && Object.prototype.hasOwnProperty.call(o, n) ? JSON.stringify(o[n]) : null; };
      for (var i = 0; i < names.length; i++) {
        var n = names[i], bs = str(b, n), ls = str(l, n), rs = str(r, n), src;
        if (ls === rs || rs === bs) src = l; else if (ls === bs) src = r; else return null;
        if (Object.prototype.hasOwnProperty.call(src, n)) out[n] = src[n];
      }
      var row = { key: key, value: JSON.stringify(out) };
      return { c: canonRow(row, ['key'], false), rows: [row] };
    } catch (e) { return null; }
  }
  var APPEND = ['food_log', 'weights', 'receipts', 'waste'], DELETE = {};
  function one(e) { return e && e.rows.length ? e.rows[0] : null; }
  // water: SyncMerge.mergeGlasses
  B.mergeGlasses = function (b, l, r, noBase) {
    if (l === r) return l;
    if (l == null || r == null) {
      if (b != null && b === l) return r;
      if (b != null && b === r) return l;
      return undefined;                       // clash
    }
    if (noBase) return Math.max(l, r);
    if (b != null && b === l) return r;
    if (b != null && b === r) return l;
    var base = b == null ? 0 : b;
    return Math.max(0, base + (l - base) + (r - base));
  };
  function mergeWaterRow(b, l, r, noBase) {
    if (!l || !r) return null;
    var m = B.mergeGlasses(b ? +b.glasses : null, +l.glasses, +r.glasses, noBase);
    if (m === undefined || m === null) return null;
    var o = Object.assign({}, l); o.glasses = m; return o;
  }
  // kitchen: SyncMerge.mergeQty (undefined = clash)
  B.mergeQty = function (b, l, r) {
    if (l == null && r == null) return 0;
    if (b == null) { if (l == null || r == null) return l == null ? r : l; return Math.max(l, r); }
    if (l == null) return r > b ? undefined : 0;
    if (r == null) return l > b ? undefined : 0;
    var m = b + (l - b) + (r - b);
    return m <= 0.0001 ? 0 : m;
  };
  function mergeFridgeRow(b, l, r, noBase) {
    if (noBase) return null;
    var q = B.mergeQty(b ? +b.qty : null, l ? +l.qty : null, r ? +r.qty : null);
    if (q === undefined) return null;
    if (q <= 0.0001) return DELETE;
    var o = Object.assign({}, l || r); o.qty = Math.round(q * 1000) / 1000;
    if (l && r) {
      var el = +l.expires || 0, er = +r.expires || 0;
      o.expires = el === 0 ? er : er === 0 ? el : Math.min(el, er);
      o.added = Math.min(+l.added || 0, +r.added || 0);
    }
    return o;
  }
  /** base/local/remote: backup "tables" objects. Disjoint edits merge; same record changed on both sides = clash (local kept). */
  B.mergeTables = function (base, local, remote) {
    var res = { tables: {}, clashes: [], changedLocal: false, changedRemote: false }, names = B.TABLES.slice();
    [local, remote].forEach(function (o) { Object.keys(o).forEach(function (n) { if (names.indexOf(n) < 0) names.push(n); }); });
    names.forEach(function (t) {
      if (t === 'cache') return;
      var k = B.MERGE_KEY[t] || ['__all'];
      var b = mergeIndex(base && base[t], t, k), l = mergeIndex(local[t], t, k), r = mergeIndex(remote[t], t, k);
      var keys = l.order.slice();
      r.order.concat(b.order).forEach(function (x) { if (keys.indexOf(x) < 0) keys.push(x); });
      var out = [], shifted = [], noBase = !base;
      keys.forEach(function (key) {
        var bb = b.m[key], ll = l.m[key], rr = r.m[key], bs = bb ? bb.c : null, ls = ll ? ll.c : null, rs = rr ? rr.c : null, take, merged = false;
        if (ls === rs) take = ll; else if (ls === bs) take = rr; else if (rs === bs) take = ll;
        else {
          take = null;
          if (t === 'meta' && ll && rr) take = mergeSettingsRow(bb, ll, rr, key);
          else if (t === 'water' || t === 'fridge') {
            var row = t === 'water' ? mergeWaterRow(one(bb), one(ll), one(rr), noBase) : mergeFridgeRow(one(bb), one(ll), one(rr), noBase);
            if (row === DELETE) merged = true;
            else if (row) { take = { c: canonRow(row, k, false), rows: [row] }; merged = true; }
          } else if (APPEND.indexOf(t) >= 0 && !bb && ll && rr) {
            // same-millisecond additions on both phones: the row whose text sorts first keeps the time (SyncMerge)
            var localFirst = ls <= rs;
            take = localFirst ? ll : rr;
            (localFirst ? rr : ll).rows.forEach(function (x) { shifted.push(JSON.parse(JSON.stringify(x))); });
            merged = true;
          }
          if (!take && !merged) { take = ll || rr; res.clashes.push(t + ':' + key); }
        }
        if (take) take.rows.forEach(function (x) { out.push(x); });
      });
      if (shifted.length) {
        var keyOf = function (x) { return k.map(function (f) { var v = x[f]; return typeof v === 'number' ? String(Math.trunc(v)) : String(v); }).join('|'); };
        var used = {}; out.forEach(function (x) { used[keyOf(x)] = 1; });
        shifted.forEach(function (x) { do { x.time = +x.time + 1; } while (used[keyOf(x)]); used[keyOf(x)] = 1; out.push(x); });
      }
      var mi = mergeIndex(out, t, k);
      if (!sameIndex(mi, l)) res.changedLocal = true;
      if (!sameIndex(mi, r)) res.changedRemote = true;
      if (t === 'meta') (local.meta || []).forEach(function (x) { if (B.deviceMeta(x.key)) out.push(x); });
      if (t === 'extras') out = out.map(function (x, i) { var y = Object.assign({}, x); y.pos = i; return y; });
      res.tables[t] = out;
    });
    return res;
  };

  /* sync decisions (SyncLogic.java): 0 = safe to upload, 1 = the server copy changed since this phone last saw it */
  B.stripEtag = function (e) { e = String(e || '').trim(); return e.indexOf('W/') === 0 ? e.slice(2) : e; };
  B.beforeUpload = function (remote, last) {
    if (!remote) return 0;
    if (last && B.stripEtag(remote) === B.stripEtag(last)) return 0;
    return 1;
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = B; else root.B = B;
})(this);
