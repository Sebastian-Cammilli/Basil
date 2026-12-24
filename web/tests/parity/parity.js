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
    const coop = Math.round(B.total(s, lines, B.store('coop')) * 100);
    const j = java.find(x => x.name === o.name && x.seed === seed);
    const ok = JSON.stringify(plan) === JSON.stringify(j.plan) && JSON.stringify(list) === JSON.stringify(j.list) && coop === j.coop && text === j.text;
    if (ok) same++; else {
      diff++;
      console.log('DIFF', o.name, 'seed', seed);
      plan.forEach((d, i) => { if (JSON.stringify(d) !== JSON.stringify(j.plan[i])) console.log('  day', i, 'web', d.join(' '), '| android', j.plan[i].join(' ')); });
      if (JSON.stringify(list) !== JSON.stringify(j.list)) console.log('  list web', list.length, 'android', j.list.length, list.filter(x => j.list.indexOf(x) < 0).slice(0, 5), j.list.filter(x => list.indexOf(x) < 0).slice(0, 5));
      if (coop !== j.coop) console.log('  coop', coop, j.coop);
      if (text !== j.text) console.log('  text web:\n' + text + '\n  android:\n' + j.text);
    }
  }
});
console.log('parity: ' + same + '/' + (same + diff) + ' identical to Android');
process.exit(diff ? 1 : 0);
