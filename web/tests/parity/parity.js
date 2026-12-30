// Runs the same scenarios through the web planner with Java's Random, compares with the Android output.
const fs = require('fs'), path = require('path');
const ROOT = path.join(__dirname, '..', '..', '..');
if (process.env.SYN) require(process.env.SYN);
const B = require('../../src/core.js');
// java.util.Random, exactly
function JavaRandom(seed) {
  const M = (1n << 48n) - 1n, MUL = 0x5DEECE66Dn;
  let s = (BigInt(seed) ^ MUL) & M;
  function next(bits) { s = (s * MUL + 0xBn) & M; let r = Number(s >> BigInt(48 - bits)); if (r >= 2 ** (bits - 1)) r -= 2 ** bits; return r; }
  return function () {
    const a = next(26), b = next(27);
    return (((a < 0 ? a + 2 ** 26 : a) * 2 ** 27) + (b < 0 ? b + 2 ** 27 : b)) * 2 ** -53;
  };
}
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
B.parseIngredients(rd('assets/ingredients.txt')); B.parseRecipes(rd('assets/recipes.txt'));
const java = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
const sc = JSON.parse(fs.readFileSync(path.join(__dirname, 'scenarios.json'), 'utf8'));
const start = 1766314800000;
let same = 0, diff = 0;
sc.forEach(o => {
  for (let seed = 1; seed <= 3; seed++) {
    const js = Object.assign({}, o.s); const fr = js._fridge || {}, ur = js._urgent || []; delete js._fridge; delete js._urgent;
    const s = B.settings(JSON.stringify(js)); s._fridge = fr; ur.forEach(u => s._urgent[u] = 1);
    const p = B.generate(s, null, start, JavaRandom(seed));
    const plan = p.days.map(d => d.map(sl => sl.meal + ':' + sl.rid + (sl.leftover ? ':L' : '') + (sl.batch ? ':B' : '')));
    if (seed === 2) { p.days[0][0].serv = 5; s.shopFrom = 3; s.shopTo = 6; s.shopStart = start; }
    const text = B.weekText(p, s);
    const lines = B.buildList(s, p);
    const list = lines.map(l => l.ing.id + ':' + l.packs + ':' + Math.round(l.qty));
    const opts = B.options(s, p, 3, 'D', p.days[3].length ? p.days[3][p.days[3].length - 1].rid : null, 4, JavaRandom(seed));
    const kit = {}; ['carrot', 'spinach', 'eggs', 'ricotta', 'chicken_breast', 'courgette', 'tofu', 'mushrooms', 'yogurt', 'zucchini', 'cherry_tomatoes'].forEach((id, k) => { if (B.ING[id]) kit[id] = { id: id, qty: 600, added: start, expires: start + (k % 4 - 1) * 864e5 + 1000 }; });
    const ideas = B.ideas(s, kit, start, 3).map(x => x.r.id + ':' + x.st.have + '/' + x.st.total);
    const portions = []; p.days.forEach((d, i) => d.forEach(sl => portions.push(B.cookPortions(s, p, i, sl) + (B.fromEarlier(p, i, sl) ? 'e' : ''))));
    const coop = Math.round(B.total(s, lines, B.store('coop')) * 100);
    let calibrated;
    if (seed === 3 && lines.length) {
      ['coop', 'lidl'].forEach(id => { if (s.stores.indexOf(id) < 0) s.stores.push(id); });
      s.catStore = s.catStore || {}; s.catStore[lines[0].ing.cat] = 'lidl';
      s._own['lidl:' + lines[0].ing.id] = 2.5;
      const rec = [[4, 30, 33, 5, 'lidl'], [3, 20, 21, 0, 'lidl'], [2, 40, 38, 0, 'coop'], [1, 50, 49, 10, 'coop']].map(x => ({ time: x[0], estimate: x[1], actual: x[2], known_est: x[3], store: x[4] }));
      calibrated = ['coop', 'lidl'].reduce((t, id) => { const b = B.basket(s, lines, B.store('coop'), B.store(id)); return t + Math.round(B.calibratedTotal(b.known, b.model, B.storeReceiptFactor(rec, id)) * 100); }, 0);
    }
    const j = java.find(x => x.name === o.name && x.seed === seed);
    const ok = JSON.stringify(plan) === JSON.stringify(j.plan) && JSON.stringify(list) === JSON.stringify(j.list) && coop === j.coop && text === j.text && calibrated === j.calibrated
      && JSON.stringify([opts, ideas, portions]) === JSON.stringify([j.options, j.ideas, j.portions]);
    if (ok) same++; else {
      diff++;
      console.log('DIFF', o.name, 'seed', seed);
      plan.forEach((d, i) => { if (JSON.stringify(d) !== JSON.stringify(j.plan[i])) console.log('  day', i, 'web', d.join(' '), '| android', j.plan[i].join(' ')); });
      if (JSON.stringify(list) !== JSON.stringify(j.list)) console.log('  list web', list.length, 'android', j.list.length, list.filter(x => j.list.indexOf(x) < 0).slice(0, 5), j.list.filter(x => list.indexOf(x) < 0).slice(0, 5));
      if (JSON.stringify([opts, ideas, portions]) !== JSON.stringify([j.options, j.ideas, j.portions])) console.log('  3.0 web', JSON.stringify([opts, ideas, portions]), '\n  android', JSON.stringify([j.options, j.ideas, j.portions]));
      if (coop !== j.coop) console.log('  coop', coop, j.coop);
      if (calibrated !== j.calibrated) console.log('  calibrated', calibrated, j.calibrated);
      if (text !== j.text) console.log('  text web:\n' + text + '\n  android:\n' + j.text);
    }
  }
});
console.log('parity: ' + same + '/' + (same + diff) + ' identical to Android');
process.exit(diff ? 1 : 0);
