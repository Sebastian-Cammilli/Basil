// Node tests for web/src/core.js against the Android data and the frozen backup fixtures.
const fs = require('fs'), path = require('path');
const ROOT = path.join(__dirname, '..', '..');
if (process.env.SYN) require(process.env.SYN);
const B = require('../src/core.js');
let pass = 0, fail = 0;
function check(ok, what) { if (ok) pass++; else { fail++; console.log('FAIL', what); } }
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
B.parseIngredients(rd('assets/ingredients.txt'));
B.parseRecipes(rd('assets/recipes.txt'));
B.parseItalian(rd('assets/recipes_it.txt'));
check(B.RECIPES.length >= 226, 'recipes ' + B.RECIPES.length);
check(Object.keys(B.ING).length >= 150, 'ingredients');
check(B.RECIPES.every(r => r.nameIt && r.stepsIt.length === r.steps.length), 'italian complete');
const s = B.settings(JSON.stringify({ diet: 'vegetarian', workDays: [0, 1, 2, 3, 4], breakfast: true, snackMorning: true }));
const start = B.weekStart(Date.now());
for (let k = 0; k < 20; k++) {
  const p = B.generate(s, null, start);
  let ok = true;
  p.days.forEach((d, i) => d.forEach(sl => { const r = B.BY_ID[sl.rid]; if (!r || !B.fitsCore(r, s)) ok = false; }));
  check(ok, 'vegetarian plan fits ' + k);
  check(p.days.every(d => d.length === 4), 'four meals a day');
}
const p = B.generate(s, null, start);
const p2 = B.plan(B.planJson(p));
check(B.planJson(p2) === B.planJson(p), 'plan json round trip');
const lines = B.buildList(s, p);
check(lines.length > 5 && lines.every(l => l.packs >= 0), 'shopping list ' + lines.length);
check(B.total(s, lines, B.store('lidl')) < B.total(s, lines, B.store('esselunga')), 'lidl cheaper');
// leftovers: work lunch on Tuesday from Monday dinner
const s2 = B.settings(JSON.stringify({ workDays: [1], leftovers: true }));
let linked = 0;
for (let k = 0; k < 10; k++) { const q = B.generate(s2, null, start); if (B.find(q, 1, 'L') && B.find(q, 1, 'L').leftover) linked++; }
check(linked >= 5, 'leftover lunches linked ' + linked);
// targets same as Java test expectations
const t = B.settings(JSON.stringify({ weightKg: 70, heightCm: 170, age: 30, sex: 'f', activity: 2 }));
const bd = B.breakdown(t);
check(bd.total === B.targets(t).kcal && bd.base + bd.goal === bd.total, 'breakdown adds up');
// importer
let m = B.match('un barattolo di ceci'); check(m.id === 'chickpeas' && m.qty === B.ING.chickpeas.pack, 'jar of chickpeas ' + JSON.stringify(m));
m = B.match("uno spicchio d'aglio"); check(m.id === 'garlic' && m.qty === 1, 'garlic ' + JSON.stringify(m));
m = B.match('una noce di burro'); check(m.id === 'butter' && m.qty === 10, 'butter ' + JSON.stringify(m));
m = B.match('Sale q.b.'); check(m.id === 'salt' && m.guessed, 'salt qb');
m = B.match('2 cucchiai di salsa di soia'); check(m.id === 'soy_sauce' && m.qty === 30, 'soy ' + JSON.stringify(m));
m = B.match('1 can (400 g) chopped tomatoes'); check(m.id === 'chopped_tom', 'can tomatoes');
m = B.match('320 g di spaghetti'); check(m.id === 'spaghetti' && m.qty === 320, 'spaghetti');
// barcode
const code = '8001234567893';
check(B.checksum('4006381333931') && !B.checksum('4006381333932'), 'checksum');
const mods = B.modules13('4006381333931'), w = 3, quiet = 12;
const px = [];
for (let i = 0; i < quiet * w; i++) px.push(230);
mods.forEach(b => { for (let i = 0; i < w; i++) px.push(b ? 20 : 230); });
for (let i = 0; i < quiet * w; i++) px.push(230);
const W = px.length, H = 40, img = new Array(W * H);
for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) img[y * W + x] = px[x];
check(B.decodeImage(img, W, H) === '4006381333931', 'decode synthetic EAN-13');
check(B.normaliseCode('036000291452') === '0036000291452', 'UPC-A → EAN-13');
// backups: frozen Android fixtures
const now = 1765900000000;
const v19 = B.upgradeBackup(JSON.parse(rd('tests/fixtures/v19-backup.json')), now);
const want = { plan: 1, past_plans: 1, checked: 3, extras: 2, notes: 2, custom_recipes: 2, fridge: 2, freezer: 1, history: 2, food_log: 3, water: 2, weights: 2, own_prices: 2, aisle_order: 3, meta: 1 };
Object.keys(want).forEach(k => check(v19.tables[k].length === want[k], 'v1.9 ' + k + ' ' + v19.tables[k].length));
check(v19.tables.food_log[0].time !== v19.tables.food_log[1].time, 'unique log times');
check(JSON.parse(v19.tables.meta[0].value).diet === 'vegetarian' && v19.prefs.lang.v === 'it', 'settings + lang');
const v20 = B.upgradeBackup(JSON.parse(rd('tests/fixtures/v20-backup.json')), now);
['plan', 'checked', 'custom_recipes', 'food_log', 'fridge', 'notes', 'own_prices', 'meta'].forEach(k =>
  check(JSON.stringify(v20.tables[k].map(r => JSON.stringify(r)).sort()) === JSON.stringify(v19.tables[k].map(r => JSON.stringify(r)).sort()), 'v2.0 = v1.9 on ' + k));
check(B.upgradeBackup(v20, now) === v20, 'format 3 untouched');
let refused = false; try { B.upgradeBackup({ app: 'Basil', format: 9 }, now); } catch (e) { refused = true; }
check(refused, 'newer format refused');
// own recipe json round trip
const cj = JSON.parse(v19.tables.custom_recipes[0].json), cr = B.recipeFromJson(cj);
check(cr && cr.items.length === 2 && JSON.stringify(B.recipeJson(cr).items) === JSON.stringify([['pasta', 160], ['borlotti', 400]].filter(x => B.ING[x[0]])) || cr.items.length >= 1, 'custom recipe parsed');
const st = B.settings(v19.tables.meta[0].value);
check(B.settingsJson(st).indexOf('"diet":"vegetarian"') >= 0 && JSON.parse(B.settingsJson(st)).stores.indexOf('coop') >= 0, 'settings json keeps fields');
// json-ld
const page = '<html><script type="application/ld+json">{"@context":"https://schema.org","@graph":[{"@type":"Recipe","name":"Pasta","recipeIngredient":["320 g spaghetti","2 spicchi di aglio"],"recipeInstructions":[{"@type":"HowToStep","text":"Boil."},{"@type":"HowToStep","text":"Toss."}],"totalTime":"PT25M","recipeYield":"4"}]}</script></html>';
const pr = B.parseRecipePage(page);
check(pr && pr.ingredients.length === 2 && pr.steps.length === 2 && pr.minutes === 25 && pr.servings === 4, 'json-ld page');
// reminders + calendar
{
  const s = B.settings(JSON.stringify({ remindPrep: true, remindDinner: true, remindLead: true, workDays: [1, 2] }));
  const st = B.weekStart(Date.now() + 7 * 864e5);
  const p = B.generate(s, null, st);
  // force one long-lead recipe into Wednesday dinner
  const lead = B.RECIPES.find(r => B.leadHours(r).hours >= 8 && r.meals.indexOf('D') >= 0);
  if (lead) { B.find(p, 2, 'D').rid = lead.id; B.find(p, 3, 'L') && (B.find(p, 3, 'L').leftover = false); }
  const ev = B.reminders(s, p, st - 864e5);
  check(ev.filter(e => e.id.indexOf('dinner-') === 0).length === 7, 'a dinner reminder each day');
  check(ev.filter(e => e.id.indexOf('prep-') === 0).length === 6, 'evening prep for the next 6 days');
  if (lead) {
    const le = ev.find(e => e.id === 'lead-2-D');
    const h = new Date(le.at).getHours();
    check(le && !(h >= 23 || h < 7), 'lead reminder not at night (' + h + 'h)');
    check(le && le.at < new Date(st).setHours(20, 0, 0, 0) + 2 * 864e5, 'lead reminder before the meal');
  }
  check(B.reminders(s, p, st + 30 * 864e5).length === 0, 'nothing in the past');
  const ics = B.ics(ev, Date.now());
  check(ics.indexOf('BEGIN:VCALENDAR') === 0 && (ics.match(/BEGIN:VEVENT/g) || []).length === ev.length && (ics.match(/BEGIN:VALARM/g) || []).length === ev.length, 'ics with an alarm per event');
  check(ics.split('\r\n').every(l => l.length <= 75 || /[^\x00-\x7f]/.test(l)), 'ics lines folded');
}
check(B.beforeUpload('', 'x') === 0 && B.beforeUpload('"a"', '"a"') === 0 && B.beforeUpload('W/"a"', '"a"') === 0 && B.beforeUpload('"b"', '"a"') === 1 && B.beforeUpload('"b"', '') === 1, 'sync decisions as on Android');
{ // 2.3 three-way merge: same fixture as TestsV23.java
  const fx = JSON.parse(require('fs').readFileSync(require('path').join(__dirname, '../../tests/fixtures/merge-case.json'), 'utf8'));
  const m = B.mergeTables(fx.base, fx.local, fx.remote), tb = m.tables;
  const rid = s => (tb.plan.find(x => x.slot === s) || {}).rid, mt = k => (tb.meta.find(x => x.key === k) || {}).value;
  check(rid(0) === 'r7' && rid(1) === 'r5', 'merge: plan slots from each phone');
  check(tb.checked.length === 1 && tb.checked[0].key === 'rice', 'merge: ticks');
  check(tb.extras.map(x => x.text).join() === 'Bin bags,Foil,Candles' && tb.extras[2].pos === 2, 'merge: extras');
  check(tb.food_log.length === 3, 'merge: food log');
  check(tb.fridge.length === 0, 'merge: deletion wins');
  check(m.clashes.join() === 'notes:r1' && tb.notes[0].text === 'less salt, more lemon', 'merge: only the real clash');
  const st = JSON.parse(mt('settings'));
  check(st.theme === 'dark' && st.people === 3, 'merge: settings by field');
  check(mt('syncEtag') === 'local-etag', 'merge: device bookkeeping');
  check(m.changedLocal && m.changedRemote, 'merge: both change');
  check(B.mergeTables(fx.base, fx.remote, fx.local).tables.notes[0].text === 'no salt', 'merge: other wins when preferred');
  const n = B.mergeTables(fx.base, fx.local, fx.local);
  check(!n.changedLocal && !n.changedRemote && !n.clashes.length, 'merge: same data');
  const ff = B.mergeTables(fx.base, fx.base, fx.remote);
  check(!ff.clashes.length && ff.changedLocal && !ff.changedRemote, 'merge: fast-forward');
  const nb = B.mergeTables(null, fx.local, fx.remote);
  check(nb.clashes.length && nb.clashes.indexOf('food_log:1000') < 0, 'merge: no base');
}
{ // 2.3 planning & nutrition: same cases as TestsV23.v23
  const fx = JSON.parse(fs.readFileSync(path.join(ROOT, 'tests/fixtures/v23-cases.json'), 'utf8'));
  const ws = fx.weights.map(w => ({ time: w[0], kg: w[1] }));
  const ad = B.adaptiveTdee(fx.dayKcal, ws);
  check(ad && ad[0] === 2380 && ad[1] === 20 && ad[2] === 21, 'adaptive TDEE ' + ad);
  check(B.adaptiveTdee(fx.dayKcal, ws.slice(0, 2)) === null, 'needs 3 weigh-ins');
  const s0 = B.defaults ? B.defaults() : null;
  const rc = fx.receipts.map(r => ({ time: r[0], estimate: r[1], actual: r[2] }));
  check(Math.abs(B.receiptFactor(rc) - 1.07) < 1e-9 && B.receiptFactor(rc.slice(0, 1)) === 1, 'receipt factor');
  const milk = B.ING.milk, sp = B.ING.spinach;
  check(Math.abs(B.wasteValue(fx.waste.map(x => ({ ing: x[0], qty: x[1] }))) - (500 / milk.pack * milk.price + 250 / sp.pack * sp.price)) < 1e-9, 'waste value');
  B.parseSwaps(fs.readFileSync(path.join(ROOT, 'assets/substitutions.txt'), 'utf8'));
  const st = B.settings ? B.settings() : JSON.parse(JSON.stringify(B.DEFAULTS || {}));
  st.excl = ['D']; st.dislikes = st.dislikes || []; st.religion = st.religion || [];
  const sw = B.swaps('butter', st);
  check(sw.length > 0 && sw.every(w => B.ING[w.to].flags.indexOf('D') < 0), 'swaps for butter, none with dairy');
  const lost = B.recipeFromJson({ id: 'c_l', name: 'Nutty', items: [['onion', 100], ['c_nut_mix', 50]], steps: ['Cook'] });
  check(lost.items.length === 1 && lost.unverified.join() === '50 × nut mix', 'an unknown ingredient is kept as unchecked');
  const ir = B.recipeFromJson({ id: 'c_x', name: 'Imported', meals: 'LD', time: 20, items: [['rice', 150]], steps: [], unverified: ['2 tbsp mystery sauce'] });
  check(ir.unverified.length === 1 && B.recipeJson(ir).unverified.length === 1, 'unverified lines kept');
  check(B.unverifiedBlocked(ir, st), 'with an allergy: not auto-planned');
  st.excl = []; st.diet = 'omnivore'; st.religion = [];
  check(!B.unverifiedBlocked(ir, st), 'no rules: still planned');
}
{ // 2.4: same cases as TestsV23.v24
  const rc = [[6, 40, 48, 'coop'], [5, 50, 60, 'coop'], [4, 30, 30, 'lidl'], [3, 20, 20, 'lidl'], [2, 10, 10, 'lidl']].map(r => ({ time: r[0], estimate: r[1], actual: r[2], store: r[3] }));
  check(Math.abs(B.storeReceiptFactor(rc, 'coop') - 1.2) < 1e-9 && Math.abs(B.storeReceiptFactor(rc, 'lidl') - 1) < 1e-9, 'receipt factor per shop');
  check(B.storeReceiptFactor(rc, 'conad') === B.receiptFactor(rc), 'shop without receipts uses all');
  const w = ['milk', 'spinach', 'milk', 'bread', 'spinach', 'milk'].map(i => ({ ing: i }));
  check(B.oftenWasted(w, 2).join() === 'milk,spinach' && !B.oftenWasted(w, 4).length, 'often wasted');
}
{ // 2.5: same cases as TestsV25
  const R = (t, store, e, a, k) => ({ time: t, store, estimate: e, actual: a, known_est: k });
  const rs = [R(4000, 'coop', 30, 27, 0), R(3000, 'coop', 30, 27, 0), R(2000, 'lidl', 30, 32, 20), R(1000, 'lidl', 30, 32, 20)];
  const lidl = B.storeReceiptFactor(rs, 'lidl'), coop = B.storeReceiptFactor(rs, 'coop');
  check(Math.abs(lidl - 1.2) < 1e-9 && Math.abs(coop - 0.9) < 1e-9, 'receipt factor leaves own prices out');
  check(Math.abs(B.calibratedTotal(15, 10, lidl) + B.calibratedTotal(10, 20, coop) - 55) < 1e-9, 'split calibrated total');
  check(Math.abs(B.receiptRatio({ estimate: 20.5, actual: 21, known_est: 20 }) - 21 / 20.5) < 1e-9, 'tiny model part compares whole');
  const cases = JSON.parse(fs.readFileSync(path.join(ROOT, 'tests/fixtures/merge-deltas.json'), 'utf8'));
  cases.forEach(c => {
    const r = B.mergeTables(c.base, c.local, c.remote), sw = B.mergeTables(c.base, c.remote, c.local), ex = c.expect;
    check(r.clashes.join() === ex.clashes.join(), c.name + ': clashes ' + r.clashes);
    if (ex.water) check(r.tables.water.length === Object.keys(ex.water).length && r.tables.water.every(w => ex.water[w.day] === w.glasses), c.name);
    if (ex.fridge) check(r.tables.fridge.length === Object.keys(ex.fridge).length && r.tables.fridge.every(x => Math.abs(ex.fridge[x.id] - x.qty) < 1e-6) && (!ex.expires || r.tables.fridge[0].expires === ex.expires), c.name);
    if (ex.receiptTimes) {
      const tt = t => t.receipts.map(x => String(x.time)).sort().join();
      check(tt(r.tables) === ex.receiptTimes.map(String).sort().join() && JSON.stringify(r.tables.receipts.map(x => x.time + x.store).sort()) === JSON.stringify(sw.tables.receipts.map(x => x.time + x.store).sort()), c.name + ': same on both phones');
    }
    if (ex.keepsTime) check((r.tables.receipts.find(x => x.time === 1735550000000) || {}).store === ex.keepsTime, c.name + ': the same row keeps the time as on Android');
    if (ex.unchanged) check(!r.changedRemote, c.name + ': nothing to upload');
  });
  check(B.mergeGlasses(2, 3, 4, false) === 5 && B.mergeGlasses(null, 6, 7, true) === 7 && B.mergeGlasses(2, null, 3, false) === undefined, 'glasses rules');
  check(B.mergeQty(500, 300, 750) === 550 && B.mergeQty(200, 50, null) === 0 && B.mergeQty(200, null, 450) === undefined, 'kitchen rules');
}
// 3.0: swap suggestions, replacing a meal, extra and frozen portions, cooking what is linked, ideas that use food up
{
  const S = B.settings(null); S.people = 2; S.leftovers = false; S.workDays = []; S.lunch = true; S._fridge = {}; S._urgent = {}; S._ratings = {}; S._recent = {}; S._own = {};
  const start = B.weekStart(Date.now()), p = B.generate(S, null, start), at = (d, m) => p.days[d].find(x => x.meal === m);
  const a = at(1, 'D'), was = a.rid, opts = B.options(S, p, 1, 'D', was, 4);
  check(opts.length === 4 && new Set(opts).size === 4 && opts.indexOf(was) < 0, 'four different suggestions, never the meal already there');
  check(opts.every(id => B.fits(B.BY_ID[id], S) && /D/.test(B.BY_ID[id].meals)), 'suggestions fit the diet and the meal');
  const b = at(3, 'D'); b.rid = was; b.srcDay = 1; b.locked = true; a.extra = 2;
  check(B.cookPortions(S, p, 1, a) === 4 && B.frozen(S, p, 1, a) === 0, 'extra portions eaten later are cooked once');
  a.extra = 5;
  check(B.frozen(S, p, 1, a) === 3 && B.cookPortions(S, p, 1, a) === 7, 'the rest goes to the freezer and is cooked too');
  const it = B.BY_ID[was].items.find(x => !B.has(S.pantry, x.id)), with3 = B.needs(S, p).need[it.id];
  a.extra = 2;
  check(Math.abs(with3 - B.needs(S, p).need[it.id] - it.qty * 1.5) < 1e-6, 'and is on the shopping list');
  B.markCooked(p, 1, a); check(a.cooked && b.cooked, 'cooking marks the linked meal too'); a.cooked = b.cooked = false;
  B.replace(S, p, 3, b, opts[0]); check(a.extra === 0 && b.srcDay === -1 && !b.locked, 'swapping a linked meal: no extra cooked for it');
  b.rid = was; b.srcDay = 1; a.extra = 2;
  B.replace(S, p, 1, a, opts[0]); check(b.srcDay === -1 && b.rid === was && a.extra === 0 && a.rid === opts[0], 'swapping the cooked meal: the later one is cooked by itself');
  const now = Date.now(), fr = {}, row = (id, days) => { fr[id] = { id, qty: 1000, added: now, expires: now + days * B.DAY + 3600000 }; };
  row('spinach', 1); check(B.ideas(S, fr, now, 3).length > 0 && B.ideas(S, fr, now, 3).every(x => x.r.items.some(i => i.id === 'spinach')), 'ideas use what goes off soon');
  row('spinach', -3); check(B.ideas(S, fr, now, 3).length === 0, 'nothing past its use-by is suggested');
  const left = B.deduct([{ id: 'spinach', qty: 200 }, { id: 'carrot', qty: 300 }], { spinach: 198, carrot: 100 });
  check(left.length === 1 && left[0].id === 'carrot' && left[0].qty === 200, 'used-up food leaves the kitchen');
}
// 2.3 passphrase backups: the Android-made fixture must open here; wrong passphrase refused; round trip
const encDone = (async () => {
  const enc = fs.readFileSync(path.join(ROOT, 'tests/fixtures/encrypted-v20-backup.json'), 'utf8');
  const plain = fs.readFileSync(path.join(ROOT, 'tests/fixtures/v20-backup.json'), 'utf8');
  check(B.isEncrypted(enc) && !B.isEncrypted(plain), 'encrypted backup detected');
  check(await B.decryptBackup(enc, 'basil test passphrase') === plain, 'Android-encrypted backup opens on iPhone');
  let wrong = '';
  try { await B.decryptBackup(enc, 'nope'); } catch (e) { wrong = e.message; }
  check(wrong === 'wrongpass', 'wrong passphrase refused');
  const salt = new Uint8Array(16).map((_, i) => i * 7 + 1), iv = new Uint8Array(12).map((_, i) => 200 - i);
  check(await B.encryptBackup(plain, 'basil test passphrase', salt, iv, 200000) === enc, 'same bytes as Android for the same salt and IV');
  const rt = await B.encryptBackup('{"x":"è😀"}', 'p');
  check(await B.decryptBackup(rt, 'p') === '{"x":"è😀"}', 'round trip');
})();
encDone.then(() => {
console.log('web core tests: ' + pass + '/' + (pass + fail) + ' passed');
process.exit(fail ? 1 : 0);
}).catch(e => { console.log('FAIL', e); process.exit(1); });
