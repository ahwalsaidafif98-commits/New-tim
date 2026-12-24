// Prints the workbench's Pulsing color-stop timeline (advPal) for a few settings, as pinned by
// PulseTimelineTest. The functions are taken verbatim from the workbench file given as the argument:
//   node tools/pulse-fixtures.mjs <path to workbench-vNNN.html>
// Only P (palettes), M (material order) and the color/timeline functions are evaluated; nothing touches a DOM.
import fs from "node:fs";

const html = fs.readFileSync(process.argv[2], "utf8");

function grabLine(prefix) {
  const i = html.indexOf(prefix);
  if (i < 0) throw new Error("missing " + prefix);
  return html.slice(i, html.indexOf("\n", i));
}
function grabFunction(name) {
  const i = html.indexOf("function " + name + "(");
  if (i < 0) throw new Error("missing function " + name);
  let depth = 0, j = html.indexOf("{", i);
  for (; j < html.length; j++) {
    if (html[j] === "{") depth++;
    else if (html[j] === "}" && --depth === 0) break;
  }
  return html.slice(i, j + 1);
}
function grabConst(name) {
  const i = html.indexOf("const " + name + "=");
  if (i < 0) throw new Error("missing const " + name);
  let depth = 0, j = i;
  for (; j < html.length; j++) {
    const ch = html[j];
    if (ch === "(" || ch === "[" || ch === "{") depth++;
    else if (ch === ")" || ch === "]" || ch === "}") depth--;
    else if (ch === ";" && depth === 0) break;
  }
  return html.slice(i, j + 1);
}

const src = [
  grabLine("const P={"),
  grabLine("const M=["),
  grabConst("toLin"), grabConst("toS"), grabConst("hex"), grabConst("clamp01"),
  grabFunction("linToOk"), grabFunction("okToLin"), grabFunction("oklab"), grabConst("okRgb"),
  grabFunction("shadeAt"), grabConst("mixOk"), grabFunction("advSeg"), grabConst("advCurve"), grabConst("advU"),
  grabFunction("slidePal"), grabConst("VR"), "const GRAY_C=0.035,rampCache=new Map();", grabFunction("rampFor"),
  grabFunction("rampAdj"), grabConst("stopRamp"), grabFunction("advColorPal"), grabConst("advFloor"), grabFunction("wrapPal"), grabFunction("advSlide"),
  "function advPal(pal,t,A){const u=advU(t,A);return advSlide(advColorPal(pal,u,A),advCurve(A,u),A);}",
  "return {P, hex, advPal};",
].join("\n");
const { P, hex, advPal } = new Function(src)();

const base = { wrap: "hold", depth: 7, floor: 0.25, binterp: "smooth", pts: [[0, 0], [0.5, -1]] };
const cases = [
  { name: "gold_three_stops_linear", pal: P.gold.map(hex), A: { ...base, mode: "colors", loop: 40, cinterp: "linear",
      stops: [[0.1, 0], [0.45, 3], [0.8, 6]] }, t: [0, 5, 13, 22, 31] },
  { name: "amethyst_one_stop_loop", pal: P.amethyst.map(hex), A: { ...base, mode: "colors", loop: 60, cinterp: "smooth", wrap: "wrap",
      binterp: "linear", pts: [[0, 0], [0.3, -0.4], [0.7, -1]], stops: [[0.2, 2]] }, t: [0, 10, 33, 50] },
  { name: "custom_gray_and_blue_step", pal: [[128, 128, 128], [40, 80, 200], [200, 40, 60], [20, 20, 20], [240, 240, 240], [90, 160, 60], [10, 10, 60], [250, 200, 30]],
    A: { ...base, mode: "colors", loop: 100, cinterp: "step", stops: [[0.05, 0], [0.4, 1], [0.6, 3], [0.9, 4]] }, t: [0, 20, 45, 70, 95] },
  { name: "slide_own_curve", pal: P.redstone.map(hex), A: { ...base, mode: "slide", loop: 80, cinterp: "step", stops: [],
      pts: [[0.1, -0.2], [0.6, -0.9]] }, t: [0, 12, 40, 75] },
  // The user's special Pulsing (SPECIAL_PULSE, workbench v218): per-stop contrast 6, loop 320.
  { name: "special_pulsing", pal: ["#ff4f40", "#f07e00", "#96aa00", "#00c436", "#00bfe5", "#2184ff", "#a250ff", "#fa50c1"].map(hex),
    A: { ...base, mode: "colors", loop: 320, cinterp: "smooth",
      pts: [0, 1, 2, 3, 4, 5, 6, 7].flatMap(k => [[k / 8, -1], [(k + 0.5) / 8, 0]]),
      stops: [0, 1, 2, 3, 4, 5, 6, 7].map(k => [(k + 0.5) / 8, k, 6, 0]) }, t: [0, 7, 20, 40, 100, 160, 250, 319] },
];
const out = {};
for (const c of cases) out[c.name] = c.t.map(t => ({ t, palette: advPal(c.pal, t, c.A).map(rgb => rgb.map(Math.round)) }));
console.log(JSON.stringify(out));
