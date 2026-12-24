// Generates fabric/src/test/resources/pricing/workbench_fixtures.json: the workbench's pricing run in node on the game's
// pigment files. DustPricingTest checks the Java port against it.
//   node tools/pricing-fixtures.mjs
// Price = scheme C (plMix3 / plPick, Pricing lab v182): 1-2 mixes in full OKLab, lightness weighted. mixCands is the
// chroma-only color rule (the dust's color, unchanged); the fixtures pin only the bill, DustPricingTest the colors.
// The functions are copied from the workbench (only PIG/PIGM/PL_PTS/N come from the game's pigment JSON).
import fs from "node:fs";
import path from "node:path";

const root = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, "$1")), "..");
const dataDir = path.join(root, "fabric/src/main/resources/data");

// ---- the game's pigments, points ordered by material id ("namespace:path" text) then shade
const mats = [];
for (const ns of fs.readdirSync(dataDir)) {
  const dir = path.join(dataDir, ns, "trimsgalore/pigment");
  if (!fs.existsSync(dir)) continue;
  for (const f of fs.readdirSync(dir)) {
    const j = JSON.parse(fs.readFileSync(path.join(dir, f), "utf8"));
    mats.push({ id: j.material, shades: j.shades });
  }
}
mats.sort((x, y) => (x.id < y.id ? -1 : x.id > y.id ? 1 : 0));
const M = mats.map(m => m.id), N = M.length;
const PIG = [], PIGM = [], PL_PTS = [];
mats.forEach((m, mi) => m.shades.forEach(s => { PIG.push([s[1], s[2]]); PIGM.push(mi); PL_PTS.push({ m: mi, L: s[0], a: s[1], b: s[2] }); }));

// ---- color math (workbench)
const toLin = c => { c /= 255; return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4); };
const hex = s => [1, 3, 5].map(i => parseInt(s.slice(i, i + 2), 16));
function linToOk([r, g, b]) { const l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b), m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b), s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b); return [0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s, 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s, 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s]; }
function oklab(rgb) { return linToOk(rgb.map(toLin)); }

// ---- pricing (workbench; MIX_TOL is a parameter here)
let MIX_TOL = 0.01;
function mixCands(p) {
  const n = PIG.length, dist = i => Math.hypot(p[0] - PIG[i][0], p[1] - PIG[i][1]), c = [];
  for (let i = 0; i < n; i++) c.push({ d: dist(i), w: [[i, 1]] });
  for (let i = 0; i < n; i++) for (let j = i + 1; j < n; j++) {
    const A = PIG[i], B = PIG[j], ex = B[0] - A[0], ey = B[1] - A[1], L2 = ex * ex + ey * ey; if (L2 < 1e-12) continue;
    const u = ((p[0] - A[0]) * ex + (p[1] - A[1]) * ey) / L2; if (u <= 0 || u >= 1) continue;
    c.push({ d: Math.hypot(p[0] - A[0] - u * ex, p[1] - A[1] - u * ey), w: [[i, 1 - u], [j, u]] });
  }
  const near = [...Array(n).keys()].sort((x, y) => dist(x) - dist(y)).slice(0, 12);
  for (let x = 0; x < near.length; x++) for (let y = x + 1; y < near.length; y++) for (let z = y + 1; z < near.length; z++) {
    const i = near[x], j = near[y], k = near[z], A = PIG[i], B = PIG[j], C = PIG[k],
      den = (B[1] - C[1]) * (A[0] - C[0]) + (C[0] - B[0]) * (A[1] - C[1]); if (Math.abs(den) < 1e-12) continue;
    const a = ((B[1] - C[1]) * (p[0] - C[0]) + (C[0] - B[0]) * (p[1] - C[1])) / den, b = ((C[1] - A[1]) * (p[0] - C[0]) + (A[0] - C[0]) * (p[1] - C[1])) / den, cc = 1 - a - b;
    if (a >= 0 && b >= 0 && cc >= 0) c.push({ d: 0, w: [[i, a], [j, b], [k, cc]] });
  }
  const best = Math.min(...c.map(o => o.d));
  return c.filter(o => o.d <= best + MIX_TOL).map(o => ({ ...o, m: [...new Set(o.w.map(([i]) => PIGM[i]))].sort((a, b) => a - b) }));
}
let WL = 1; // mix_lightness
const uniqSorted = a => [...new Set(a)].sort((x, y) => x - y);
const plTol = (cs, tol) => { const best = Math.min(...cs.map(o => o.d)); return cs.filter(o => o.d <= best + tol); };
function plMix3(pal) {
  const w = Math.sqrt(WL), V = PL_PTS.map(p => [p.L * w, p.a, p.b]), dist = (x, y) => Math.hypot(x[0] - y[0], x[1] - y[1], x[2] - y[2]);
  return plPick(pal.map(c => {
    const q = oklab(c), T = [q[0] * w, q[1], q[2]], cs = [];
    V.forEach((v, i) => { const p = PL_PTS[i]; cs.push({ d: dist(T, v), m: [p.m], parts: [{ m: p.m, f: 1 }] }); });
    for (let i = 0; i < V.length; i++) for (let j = i + 1; j < V.length; j++) {
      const A = V[i], B = V[j], e = [B[0] - A[0], B[1] - A[1], B[2] - A[2]], L2 = e[0] ** 2 + e[1] ** 2 + e[2] ** 2; if (L2 < 1e-12) continue;
      const u = ((T[0] - A[0]) * e[0] + (T[1] - A[1]) * e[1] + (T[2] - A[2]) * e[2]) / L2; if (u <= 0 || u >= 1) continue; const p = PL_PTS[i], r = PL_PTS[j];
      cs.push({ d: dist(T, [A[0] + u * e[0], A[1] + u * e[1], A[2] + u * e[2]]), m: uniqSorted([p.m, r.m]), parts: [{ m: p.m, f: 1 - u }, { m: r.m, f: u }] });
    }
    return plTol(cs, MIX_TOL);
  }));
}
function plPick(cs) {
  const freq = new Array(N).fill(0); cs.forEach(c => new Set(c.flatMap(o => o.m)).forEach(m => freq[m]++)); const used = new Set();
  return cs.map(c => {
    let pick = null, key = null; for (const o of c) {
      const k = [o.m.filter(m => !used.has(m)).length, o.m.length, -o.m.reduce((s, m) => s + freq[m], 0), o.d];
      const j = key ? k.findIndex((v, i) => Math.abs(v - key[i]) > 1e-9) : -1; if (!key || (j >= 0 && k[j] < key[j])) { pick = o; key = k; }
    }
    pick.m.forEach(m => used.add(m)); return pick;
  });
}

// ---- cases
const toHex = c => "#" + c.map(v => Math.round(v).toString(16).padStart(2, "0")).join("");
const argbOf = c => (0xFF000000 | (c[0] << 16) | (c[1] << 8) | c[2]) | 0;
const mix = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * t));
function run(name, pal, tol) {
  MIX_TOL = tol;
  const picks = plMix3(pal);
  const used = new Set(picks.flatMap(p => p.m));
  return {
    name, tolerance: tol, shades: pal.map(argbOf),
    materials: [...used].map(i => M[i]).sort(),
    picks: picks.map(p => { const t = {}; p.parts.forEach(({ m, f }) => t[M[m]] = (t[M[m]] || 0) + f); return t; }),
  };
}
// seeded PRNG so the searched cases are stable
let seed = 12345; const rnd = () => (seed = (seed * 1664525 + 1013904223) % 4294967296) / 4294967296;
const randColor = () => [0, 1, 2].map(() => Math.floor(rnd() * 256));
const ramp = (a, b) => Array.from({ length: 8 }, (_, i) => mix(a, b, i / 7));

const cases = [];
// 1. every material's own palette costs only that material
for (const m of mats) cases.push(run("palette " + m.id, m.shades.map(s => { const q = s; return okToRgb(q); }), 0.01));
// (a palette decoded from the 5-decimal OKLab is within rounding of the shipped one; checked with the real colors below)

function okToRgb(q) {
  const [L, a, b] = q, l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3, m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3, s = (L - 0.0894841775 * a - 1.2914855480 * b) ** 3;
  const lin = [4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s, -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s];
  return lin.map(v => { v = Math.max(0, Math.min(1, v)); const c = v <= 0.0031308 ? v * 12.92 : 1.055 * Math.pow(v, 1 / 2.4) - 0.055; return Math.round(c * 255); });
}

// 2. a ramp where the tolerance saves a material (search: fewer materials at 0.01 than at 0)
let saved = null;
for (let t = 0; t < 400 && !saved; t++) {
  const pal = ramp(randColor(), randColor());
  const a = run("tolerance", pal, 0.01), b = run("tolerance", pal, 0);
  if (a.materials.length < b.materials.length) saved = [a, b];
}
if (!saved) throw new Error("no tolerance case found");
cases.push({ ...saved[0], name: "tolerance saves a material", without: saved[1].materials });

// 3. reuse order: the same eight colors reversed pick a different set (an earlier pick decides a later tie)
let order = null;
for (let t = 0; t < 2000 && !order; t++) {
  const pal = Array.from({ length: 8 }, randColor);
  const f = run("order", pal, 0.01), r = run("order", [...pal].reverse(), 0.01);
  if (JSON.stringify(f.materials) !== JSON.stringify(r.materials)) order = [f, r];
}
if (!order) throw new Error("no order case found");
cases.push({ ...order[0], name: "reuse order forward" }, { ...order[1], name: "reuse order reversed" });

// 4. a few random designs
for (let t = 0; t < 6; t++) cases.push(run("random " + t, Array.from({ length: 8 }, randColor), 0.01));

const out = { materials: M, cases };
const file = path.join(root, "fabric/src/test/resources/pricing/workbench_fixtures.json");
fs.writeFileSync(file, JSON.stringify(out, null, "\t") + "\n");
console.log("wrote", file, cases.length, "cases");
