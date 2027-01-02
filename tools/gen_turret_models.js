#!/usr/bin/env node
/* Writes the Turret Assembler's fixed frame as a block model (OBJ, drawn by the chunk like any block) and every moving or
 * changing piece, the turrets' own among them, as assets/bsp_weapons/turret_shapes.json, which the game reads once and keeps.
 * The shapes are read out of the approved page, tools/preview/turret_assembler_refined.html, so the game's are the page's.
 * Edit the page or this script, never the output. Needs nothing but node.
 *
 *   node tools/gen_turret_models.js
 *
 * Units are sixteen to a block. A quad is [texture, ax, ay, az, ... dz], its places in fiftieths of a unit, its corners
 * counter-clockwise from outside; a triangle repeats its last corner. */
'use strict';
const fs = require('fs'), path = require('path');
const ROOT = path.join(__dirname, '..'), ASSETS = path.join(ROOT, 'src/main/resources/assets/bsp_weapons');

// ---- the little of three.js the page's shapes use, worked out as three.js r128 does
class Vector3 {
  constructor(x = 0, y = 0, z = 0) { this.x = x; this.y = y; this.z = z; }
  clone() { return new Vector3(this.x, this.y, this.z); } copy(v) { this.x = v.x; this.y = v.y; this.z = v.z; return this; }
  add(v) { this.x += v.x; this.y += v.y; this.z += v.z; return this; } sub(v) { this.x -= v.x; this.y -= v.y; this.z -= v.z; return this; }
  multiplyScalar(s) { this.x *= s; this.y *= s; this.z *= s; return this; } addScaledVector(v, s) { this.x += v.x * s; this.y += v.y * s; this.z += v.z * s; return this; }
  dot(v) { return this.x * v.x + this.y * v.y + this.z * v.z; } length() { return Math.hypot(this.x, this.y, this.z); } normalize() { return this.multiplyScalar(1 / (this.length() || 1)); }
  crossVectors(a, b) { const x = a.y * b.z - a.z * b.y, y = a.z * b.x - a.x * b.z, z = a.x * b.y - a.y * b.x; this.x = x; this.y = y; this.z = z; return this; } cross(b) { return this.crossVectors(this.clone(), b); }
  applyMatrix4(m) { const e = m.e, { x, y, z } = this; this.x = e[0] * x + e[1] * y + e[2] * z + e[3]; this.y = e[4] * x + e[5] * y + e[6] * z + e[7]; this.z = e[8] * x + e[9] * y + e[10] * z + e[11]; return this; }
}
class Matrix4 { // row by row, the last row always 0 0 0 1
  constructor() { this.e = [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0]; }
  set(e) { this.e = e; return this; } clone() { return new Matrix4().copy(this); } copy(m) { this.e = m.e.slice(); return this; }
  makeRotationX(a) { const c = Math.cos(a), s = Math.sin(a); return this.set([1, 0, 0, 0, 0, c, -s, 0, 0, s, c, 0]); }
  makeRotationY(a) { const c = Math.cos(a), s = Math.sin(a); return this.set([c, 0, s, 0, 0, 1, 0, 0, -s, 0, c, 0]); }
  makeRotationZ(a) { const c = Math.cos(a), s = Math.sin(a); return this.set([c, -s, 0, 0, s, c, 0, 0, 0, 0, 1, 0]); }
  makeScale(x, y, z) { return this.set([x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0]); }
  makeBasis(a, b, c) { return this.set([a.x, b.x, c.x, 0, a.y, b.y, c.y, 0, a.z, b.z, c.z, 0]); }
  makeTranslation(x, y, z) { return this.set([1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z]); }
  multiply(m) { const a = this.e, b = m.e, o = []; for (let r = 0; r < 3; r++) for (let c = 0; c < 4; c++) o.push(a[r * 4] * b[c] + a[r * 4 + 1] * b[4 + c] + a[r * 4 + 2] * b[8 + c] + (c === 3 ? a[r * 4 + 3] : 0)); return this.set(o); }
  invert() { const e = this.e, t = [e[3], e[7], e[11]], r = [e[0], e[4], e[8], e[1], e[5], e[9], e[2], e[6], e[10]]; const o = []; for (let i = 0; i < 3; i++) o.push(r[i * 3], r[i * 3 + 1], r[i * 3 + 2], -(r[i * 3] * t[0] + r[i * 3 + 1] * t[1] + r[i * 3 + 2] * t[2])); return this.set(o); } // turns and moves only
}
class CatmullRomCurve3 {
  constructor(points, closed, type, tension) { this.p = points; this.k = tension; }
  getPoint(t) {
    const p = this.p, l = p.length, q = (l - 1) * t; let i = Math.floor(q), w = q - i; if (w === 0 && i === l - 1) { i = l - 2; w = 1; }
    const past = (a, b) => a.clone().multiplyScalar(2).sub(b), a = i > 0 ? p[i - 1] : past(p[0], p[1]), b = p[i], c = p[i + 1], d = i + 2 < l ? p[i + 2] : past(p[l - 1], p[l - 2]);
    const f = n => { const u = this.k * (c[n] - a[n]), v = this.k * (d[n] - b[n]); return b[n] + u * w + (-3 * b[n] + 3 * c[n] - 2 * u - v) * w * w + (2 * b[n] - 2 * c[n] + u + v) * w * w * w; }; return new Vector3(f('x'), f('y'), f('z'));
  }
  lengths() { if (this.ls) return this.ls; const o = [0]; let last = this.getPoint(0), sum = 0; for (let i = 1; i <= 200; i++) { const n = this.getPoint(i / 200); sum += n.clone().sub(last).length(); o.push(sum); last = n; } return this.ls = o; }
  at(u) { const l = this.lengths(), want = u * l[200]; let i = 0; while (i < 199 && l[i + 1] <= want) i++; return (i + (want - l[i]) / (l[i + 1] - l[i])) / 200; }
  getPointAt(u) { return this.getPoint(this.at(u)); }
  getTangentAt(u) { const t = this.at(u), a = Math.max(0, t - 0.0001), b = Math.min(1, t + 0.0001); return this.getPoint(b).sub(this.getPoint(a)).normalize(); }
  computeFrenetFrames(n) {
    const T = [], N = [], B = []; for (let i = 0; i <= n; i++) T.push(this.getTangentAt(i / n));
    const tx = Math.abs(T[0].x), ty = Math.abs(T[0].y), tz = Math.abs(T[0].z), normal = new Vector3(); let min = Number.MAX_VALUE; if (tx <= min) { min = tx; normal.x = 1; normal.y = normal.z = 0; } if (ty <= min) { min = ty; normal.x = normal.z = 0; normal.y = 1; } if (tz <= min) { normal.x = normal.y = 0; normal.z = 1; }
    const v = new Vector3().crossVectors(T[0], normal).normalize(); N.push(new Vector3().crossVectors(T[0], v)); B.push(new Vector3().crossVectors(T[0], N[0]));
    for (let i = 1; i <= n; i++) { const x = N[i - 1].clone(); v.crossVectors(T[i - 1], T[i]); if (v.length() > Number.EPSILON) { v.normalize(); const a = Math.acos(Math.max(-1, Math.min(1, T[i - 1].dot(T[i])))); const c = Math.cos(a), s = Math.sin(a), k = v.dot(x) * (1 - c), w = new Vector3().crossVectors(v, x); x.multiplyScalar(c).addScaledVector(w, s).addScaledVector(v, k); } N.push(x); B.push(new Vector3().crossVectors(T[i], x)); }
    return { tangents: T, normals: N, binormals: B };
  }
}
/** Ears cut off a simple outline until three corners are left. */
function triangulateShape(o) {
  const cross = (a, b, c) => (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x), left = o.map((_, i) => i), out = []; let area = 0; o.forEach((p, i) => { const q = o[(i + 1) % o.length]; area += p.x * q.y - q.x * p.y; }); const w = Math.sign(area);
  while (left.length > 3) { const n = left.length; let cut = -1; for (let i = 0; i < n && cut < 0; i++) { const a = o[left[(i + n - 1) % n]], b = o[left[i]], c = o[left[(i + 1) % n]]; if (cross(a, b, c) * w <= 1e-9) continue; if (left.some(j => { const p = o[j]; return p !== a && p !== b && p !== c && cross(a, b, p) * w >= 0 && cross(b, c, p) * w >= 0 && cross(c, a, p) * w >= 0; })) continue; cut = i; } if (cut < 0) throw new Error('an outline that cannot be cut'); out.push([left[(cut + n - 1) % n], left[cut], left[(cut + 1) % n]]); left.splice(cut, 1); }
  out.push(left.slice()); return out;
}
const blank = new Proxy(function () { }, { get: (t, k) => k === Symbol.toPrimitive ? () => 0 : blank, apply: () => blank, construct: () => blank, set: () => true });
const THREE = new Proxy({ Vector3, Matrix4, CatmullRomCurve3, ShapeUtils: { triangulateShape }, Vector2: class { constructor(x, y) { this.x = x; this.y = y; } } }, { get: (t, k) => k in t ? t[k] : blank });

// ---- the page's own shapes
const page = fs.readFileSync(path.join(ROOT, 'tools/preview/turret_assembler_refined.html'), 'utf8');
const cut = (from, to) => { const a = page.indexOf(from), b = page.indexOf(to, a); if (a < 0 || b < 0) throw new Error('the page has no ' + from); return page.slice(a, b); };
const KIT = new Function('window', 'document', cut('const KIT = (function', '// ---- the approved icons') + ';return KIT;')({ THREE }, blank);
const { Shape, LOOKS, state, V } = KIT, { INK, COAL, SLATE, ASH, STEEL, GOLD, PALE, PIPE, BRASS } = KIT.COL;
const frame = new Function('T', 'INK', 'COAL', 'SLATE', 'ASH', 'STEEL', 'GOLD', 'PIPE', 'VOID', 'RY', cut('function frame(s) {', '  const solve =') + ';return frame;')(THREE, INK, COAL, SLATE, ASH, STEEL, GOLD, PIPE, 0x08090A, a => new Matrix4().makeRotationY(a));
/** The arms' three pieces, out of the page's own calls: the mount on the ring, the upper arm and the forearm with a claw or a welder. */
const ARMS = i => { const got = [], L1 = 8.4, L2 = 8.6; const src = cut('const arms = [0, 1].map(', 'tip.position.y = -L2;'); new Function('T', 'piece', 'i', 'L1', 'L2', 'RAIL', 'HANG', 'INK', 'COAL', 'SLATE', 'ASH', 'STEEL', 'GOLD', 'PIPE', 'g', 'cell', src.replace('const arms = [0, 1].map(i => {', '') )(THREE, f => { got.push(f); return blank; }, i, L1, L2, 12.4, 25.4, INK, COAL, SLATE, ASH, STEEL, GOLD, PIPE, blank, blank); return got; };

// ---- which way a face looks: away from the piece it is a face of
{ // what the page's calls are at the moment a face is put
  let hull = null, prof = null; const P = Shape.prototype, was = { solid: P.solid, put: P.put, turn: P.turn, box: P.box, plate: P.plate, rod: P.rod };
  P.solid = function (t) { hull = t; was.solid.call(this, t); };
  for (const k of ['box', 'plate', 'rod']) P[k] = function (...a) { const h = hull; hull = null; was[k].apply(this, a); hull = h; return this; };
  P.turn = function (p, ...a) { const o = prof; prof = p; was.turn.call(this, p, ...a); prof = o; return this; };
  P.put = function (pts, col) {
    const n = pts[1].clone().sub(pts[0]).cross(pts[pts.length - 1].clone().sub(pts[0])).normalize(), c = pts.reduce((s, p) => s.add(p), V(0, 0, 0)).multiplyScalar(1 / pts.length); let turned = false;
    if (hull) for (const d of [0.045, 0.12, 0.25, 0.4, 0.6, 0.9, 1.3]) { const out = hull(c.clone().addScaledVector(n, d)), into = hull(c.clone().addScaledVector(n, -d)); if (out !== into) { turned = out; break; } } // a bevel's face lies a little off the solid it belongs to
    else if (prof) { const r = pts.map(p => Math.hypot(p.x, p.z)), flat = pts.every(p => Math.abs(p.y - pts[0].y) < 1e-6), whole = pts.length === 4 && flat && r.every(x => Math.abs(x - r[0]) < 1e-6); if (whole) turned = (n.y > 0) === (prof[0][0] < 1e-6 && Math.abs(prof[0][1] - pts[0].y) < 1e-6); }
    was.put.call(this, turned ? pts.slice().reverse() : pts, col);
  };
}

const TEX = ['part_turret_ink', 'part_turret_coal', 'part_turret_slate', 'part_turret_ash', 'part_turret_steel', 'part_turret_gold', 'part_turret_pale', 'part_turret_pipe', 'part_turret_brass', 'part_turret_void', 'part_metal', 'part_glow', 'part_ember', 'part_turret_ash', 'part_turret_skin'];
const CELL = 11, EYE = 12, OF = new Map([[INK, 0], [COAL, 1], [SLATE, 2], [ASH, 3], [STEEL, 4], [GOLD, 5], [PALE, 6], [PIPE, 7], [BRASS, 8], [0x050506, 9], [0x08090A, 9], [0xB4B9BE, 10], ['E', CELL], ['S', EYE], ['H', 13]]), HEAT = 13; // the muzzles that glow as a gun heats, ash when cold
/** Runs a shape and gives its seen faces, each no longer than a texture along any side. */
function quads(f) {
  const s = new Shape(), out = []; f(s);
  s.emit = (pts, col) => { if (!OF.has(col)) throw new Error('no texture for ' + col); const t = OF.get(col), q = pts.length === 3 ? pts.concat(pts[2]) : pts; split(q, t, out); }; s.finish(); return out;
}
function split(q, t, out) {
  const len = (a, b) => a.clone().sub(b).length(), u = Math.max(len(q[0], q[1]), len(q[3], q[2])), v = Math.max(len(q[1], q[2]), len(q[0], q[3])), mid = (a, b) => a.clone().add(b).multiplyScalar(0.5);
  if (u > 16.01) { const a = mid(q[0], q[1]), b = mid(q[3], q[2]); split([q[0], a, b, q[3]], t, out); split([a, q[1], q[2], b], t, out); }
  else if (v > 16.01) { const a = mid(q[1], q[2]), b = mid(q[0], q[3]); split([q[0], q[1], a, b], t, out); split([b, a, q[2], q[3]], t, out); }
  else { const n = [t].concat(...q.map(p => [p.x, p.y, p.z].map(x => Math.round(x * 50)))); if (area(n) > 0.5) out.push(n); }
}
function area(n) { const p = i => V(n[1 + i * 3], n[2 + i * 3], n[3 + i * 3]), a = p(0); return p(1).sub(a).cross(p(2).sub(a)).length() + p(2).sub(a).cross(p(3).sub(a)).length(); }

// ---- the pieces
const shapes = {}, places = {}, put = (name, f) => { shapes[name] = quads(f); };
const bar = new Function('KIT', 'T', 'state', 'V', 'clamp', 'INK', 'COAL', 'SLATE', 'ASH', 'STEEL', 'GOLD', 'PALE', cut('  function barrel(s, x, z0', '  // the barrel shield:') + cut('  function muzzle(s, x', '  const farBarrel') + ';return { barrel, heavyBarrel };')(KIT, THREE, state, V, KIT.clamp, INK, COAL, SLATE, ASH, STEEL, GOLD, PALE);
LOOKS.forEach(L => {
  const M = L.name === 'Mantis', at = M ? 'mantis.' : 'yoke.';
  put(at + 'base', L.base); put(at + 'yaw', L.yaw); put(at + 'pitch', L.pitch); put(at + 'feed', L.feedBox); if (L.drum) put(at + 'drum', L.drum);
  Object.keys(L.parts).forEach(k => ['yaw', 'pitch'].forEach(g => { if (L.parts[k][g]) put(at + k + '.' + g, L.parts[k][g]); }));
  put(at + 'far.base', L.far.base); put(at + 'far.yaw', L.far.yaw); put(at + 'far.pitch', L.far.pitch); put(at + 'far.barrel', s => s.rod('z', 0, 0, L.bar[0] - 1, L.bar[2] * 0.85, L.bar[1] - L.bar[0] + 1, 5, SLATE));
  for (const round of [0, 1]) for (const sort of [0, 1, 2]) {
    state.round = round; state.sort = state.mz = sort; const n = (round ? 'cannon' : 'laser') + sort;
    put(at + 'one.' + n, s => bar.barrel(s, 0, L.bar[0], L.bar[1], L.bar[2] * 1.3, M ? 'cage' : '', 9)); put(at + 'two.' + n, s => bar.barrel(s, 0, L.bar[0], L.bar[1], L.bar[2], M ? 'cage' : '', L.xs - 0.12)); put(at + 'bore.' + n, s => bar.heavyBarrel(s, L.bar[0], L.bar[1], L.bar[2] * 1.3));
  }
});
put('ram.a', s => s.rod('z', 0, 0, 0, 0.9, 3.6, 8, SLATE, GOLD, 0.2)); put('ram.b', s => s.rod('z', 0, 0, 0, 0.45, 4, 6, 0xB4B9BE));
put('link.laser', s => s.rod('z', 0, 0, -0.6, 1.15, 1, 6, INK).rod('z', 0, 0, 0.3, 0.85, 0.5, 6, 'E'));
put('link.cannon', s => s.box(-1.5, -0.35, -0.55, 1.5, 0.35, 0.55, 0, INK).box(-2, 0, -0.4, 1.3, 0.75, 0.4, 0, BRASS).box(1.3, 0.12, -0.26, 1.9, 0.62, 0.26, 0, STEEL));
[0, 1].forEach(i => ARMS(i).forEach((f, n) => { if (i === 0 || n === 2) put(['arm.mount', 'arm.upper', i ? 'arm.welder' : 'arm.claw'][n], f); }));
put('door', s => s.box(0, 3.36, -15.2, 3.9, 3.75, -11.3, 0, SLATE).box(0.1, 3.7, -15.2, 0.6, 3.85, -11.3, 0, GOLD));

/** The barrel shield's tiles and the full shield's shell: panes and the thin lines round them, both seen from either side. */
function field() {
  const panes = [], lines = [], face = (list, q) => split(q, CELL, list), add = (tile, c) => { const n = tile.length; for (let i = 0; i < n; i++) { const a = tile[i], b = tile[(i + 1) % n], k = p => p.clone().add(c.clone().sub(p).multiplyScalar(0.09)); face(lines, [a, b, k(b), k(a)]); } };
  const R = 3.5;
  for (let q = -3; q <= 3; q++) for (let k = -3; k <= 3; k++) { const x = R * 1.5 * q, y = R * 1.732 * (k + q / 2); if (Math.hypot(x, y) > 12.5 || (q === 0 && k === 0)) continue;
    const d = V(x, y, 17).normalize(), c = d.clone().multiplyScalar(18.5), u = d.z > 0.99999 ? V(1, 0, 0) : null, r = V(0, 0, 1).cross(d), s = r.length(), ax = s < 1e-9 ? V(1, 0, 0) : r.multiplyScalar(1 / s), co = d.z, turn = p => { const w = ax.clone().cross(p), e = ax.dot(p) * (1 - co); return p.clone().multiplyScalar(co).addScaledVector(w, s).addScaledVector(ax, e); };
    const tile = Array.from({ length: 6 }, (_, i) => { const a = i * Math.PI / 3; return c.clone().add(turn(V(Math.cos(a) * R * 0.93, Math.sin(a) * R * 0.93, 0))); }); face(panes, [tile[0], tile[1], tile[2], tile[3]]); face(panes, [tile[0], tile[3], tile[4], tile[5]]); add(tile, c); }
  shapes['front.pane'] = panes; shapes['front.line'] = lines;
  const t = (1 + Math.sqrt(5)) / 2, v = [[-1, t, 0], [1, t, 0], [-1, -t, 0], [1, -t, 0], [0, -1, t], [0, 1, t], [0, -1, -t], [0, 1, -t], [t, 0, -1], [t, 0, 1], [-t, 0, -1], [-t, 0, 1]].map(p => V(...p)), f = [[0, 11, 5], [0, 5, 1], [0, 1, 7], [0, 7, 10], [0, 10, 11], [1, 5, 9], [5, 11, 4], [11, 10, 2], [10, 7, 6], [7, 1, 8], [3, 9, 4], [3, 4, 2], [3, 2, 6], [3, 6, 8], [3, 8, 9], [4, 9, 5], [2, 4, 11], [6, 2, 10], [8, 6, 7], [9, 8, 1]], shell = [], net = [];
  f.forEach(([a, b, c]) => { const at = (i, j) => v[a].clone().multiplyScalar(3 - i - j).addScaledVector(v[b], i).addScaledVector(v[c], j).normalize().multiplyScalar(17.5).add(V(0, 11.5, 0)), tri = (p, q, r) => { face(shell, [p, q, r, r]); const m = p.clone().add(q).add(r).multiplyScalar(1 / 3); [[p, q], [q, r], [r, p]].forEach(([x, y]) => { const k = z => z.clone().add(m.clone().sub(z).multiplyScalar(0.03)); face(net, [x, y, k(y), k(x)]); }); };
    for (let i = 0; i < 3; i++) for (let j = 0; j < 3 - i; j++) { tri(at(i, j), at(i + 1, j), at(i, j + 1)); if (i + j < 2) tri(at(i + 1, j), at(i + 1, j + 1), at(i, j + 1)); } });
  shapes['shell.pane'] = shell; shapes['shell.line'] = net;
}
field();
put('cube', s => s.box(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5, 0, 'E')); // a lamp, a bar or a spark, sized and coloured where it is drawn
// how tall and how wide each part's own item is, in its model's units, so the claw takes it by its top

const LIT = 'part_turret_cell', at = (x, y, z) => new Matrix4().makeTranslation(x, y, z), box = (x0, y0, z0, x1, y1, z1) => quads(s => s.box(x0, y0, z0, x1, y1, z1, 0, 'E'));
// ---- the Component Factory (D826): the Twin Chambers of tools/preview/component_factory_refined.html, its numbers as they stand there:
// 32 wide, 32 high and 16 deep about the middle of its floor, its glass to +z. What stays still is block models, what moves is shapes
const F = {}, bx = (s, w, h, d, c, x, y, z) => s.box(x - w / 2, y - h / 2, z - d / 2, x + w / 2, y + h / 2, z + d / 2, 0, c), tub = (s, r, h, c, x, y, z, ax) => ax === 'z' ? s.rod('z', x, y, z - h / 2, r, h, 8, c) : s.rod('y', x, y - h / 2, z, r, h, 8, c), VOID = 0x08090A;
const hoopAt = (s, r, w, c, x, y, z, n) => s.ring('y', x, y - w, z, r - w, r + w, w * 2, n || 8, c);
const room = (s, x) => { bx(s, 10, 21, 0.4, INK, x, 17, -5); for (let i = 0; i < 4; i++) bx(s, 8, 0.4, 0.4, ASH, x, 10 + i * 4.6, -4.7); for (const k of [-1, 1]) { bx(s, 0.4, 19, 0.4, PIPE, x + k * 4.4, 17, -4.6); bx(s, 1.6, 2, 1.6, ASH, x + k * 3.6, 27, 1); } tub(s, 4.4, 1.6, SLATE, x, 7.4, 1); tub(s, 4.6, 0.5, GOLD, x, 8.2, 1); };
const roomLight = (s, x) => { bx(s, 8.6, 0.5, 1, 'E', x, 26.9, 5); tub(s, 3, 0.3, 'E', x, 8.6, 1); };
const backPort = (s, x, y, n) => { bx(s, 11, 11, 1.2, INK, x, y, -7.6); for (const k of [-1, 1]) { bx(s, 11, 1, 1.2, n ? GOLD : STEEL, x, y + k * 5, -7.7); bx(s, 1, 11, 1.2, n ? GOLD : STEEL, x + k * 5, y, -7.7); } bx(s, 6.4, 6.4, 0.6, VOID, x, y, -7.95); if (n) tub(s, 2.6, 1, SLATE, x, y, -7.7, 'z'); else for (let i = 0; i < 4; i++) s.at(at(x + (i % 2 ? 1.7 : -1.7), y + (i > 1 ? 1.7 : -1.7), -7.9).multiply(new Matrix4().makeRotationZ(Math.PI / 4)), q => bx(q, 2.6, 2.6, 0.8, ASH, 0, 0, 0)); };
F.body = quads(s => {
  bx(s, 32, 32, 2, COAL, 0, 16, -6.2); bx(s, 32, 6, 15.6, INK, 0, 3, -0.2); bx(s, 32, 4, 15.6, INK, 0, 30, -0.2); for (const y of [6.1, 27.9]) bx(s, 31.98, 0.6, 15.8, GOLD, 0, y, -0.2);
  for (const k of [-1, 1]) { bx(s, 2.4, 22, 14.6, SLATE, k * 14.8, 17, -0.4); bx(s, 0.5, 22, 0.6, GOLD, k * 13.6, 17, 7); bx(s, 0.5, 22, 0.6, GOLD, k * 3.1, 17, 7); for (const y of [30.6, 29.2]) bx(s, 8, 0.7, 0.5, ASH, k * 8.4, y, 7.7); }
  bx(s, 6, 22, 13.4, SLATE, 0, 17, -1); bx(s, 5, 1, 0.8, GOLD, 0, 16.9, 6); for (const y of [22, 11.6]) bx(s, 4.4, 8.6, 0.5, INK, 0, y, 5.8);
  room(s, -8.4); backPort(s, 8, 24, 0); backPort(s, 8, 8, 1); backPort(s, -8, 8, 2); for (const y of [20, 22.6, 25.2, 27.8]) bx(s, 10, 1, 0.6, INK, -8, y, -7.9); for (const x of [1.2, -1.2]) tub(s, 0.7, 8, PIPE, x, 16, -7.3); });
F.second = quads(s => room(s, 8.4));
const shut = s => { for (let i = 0; i < 6; i++) { bx(s, 10.2, 3.3, 1, i % 2 ? SLATE : ASH, 8.4, 8.1 + i * 3.56, 5.8); bx(s, 10.2, 0.4, 1.1, INK, 8.4, 9.9 + i * 3.56, 5.8); } bx(s, 4, 1.2, 0.8, GOLD, 8.4, 17, 6.6); }; F.shut = quads(shut);
[22, 11.6].forEach((y, i) => { F['cell_' + (i + 1)] = quads(s => { for (const k of [-1, 1]) tub(s, 1.9, 1.2, GOLD, 0, y + k * 3.4, 6); for (const k of [-1, 0, 1]) hoopAt(s, 1.6, 0.25, ASH, 0, y + k * 1.6, 6); });
  F['cell_' + (i + 1) + '_light'] = quads(s => tub(s, 1.4, 6, 'E', 0, y, 6)); F['cell_' + (i + 1) + '_none'] = quads(s => { bx(s, 3.4, 7.6, 0.3, VOID, 0, y, 6); for (const k of [-1, 1]) bx(s, 2, 0.7, 0.8, PALE, 0, y + k * 3.2, 6.1); }); });
F.line_1 = quads(s => { for (let i = 0; i < 4; i++) bx(s, 1.6, 1.6, 0.6, 'E', -12 + i * 2.6, 3, 7.7); roomLight(s, -8.4); bx(s, 1, 1, 0.5, 'E', 8, 12, -8); });
F.line_2 = quads(s => { for (let i = 0; i < 4; i++) bx(s, 1.6, 1.6, 0.6, 'E', 12 - i * 2.6, 3, 7.7); for (const x of [-9, -7]) bx(s, 1, 1, 0.5, 'E', x, 12, -8); }); F.room_2 = quads(s => roomLight(s, 8.4));
const pane = x => [CELL, x - 5.1, 6.3, 6.7, x + 5.1, 6.3, 6.7, x + 5.1, 27.7, 6.7, x - 5.1, 27.7, 6.7].map((n, i) => i ? Math.round(n * 50) : n), panes = x => { const o = []; split([0, 1, 2, 3].map(i => { const p = pane(x); return V(p[1 + i * 3] / 50, p[2 + i * 3] / 50, p[3 + i * 3] / 50); }), CELL, o); return o; };
F.glass_1 = panes(-8.4); F.glass_2 = panes(8.4);
put('factory.ring', s => hoopAt(s, 4.9, 0.3, 'E', 0, 0, 0, 12)); put('factory.arm', s => { s.rod('y', 0, -7, 0, 0.5, 7, 6, STEEL); tub(s, 0.9, 1, GOLD, 0, -6.6, 0); }); put('factory.tip', s => bx(s, 0.7, 0.9, 0.7, 'E', 0, -7.5, 0));
for (let i = 0; i < 6; i++) put('factory.slat.' + i, s => { bx(s, 10.2, 3.3, 1, i % 2 ? SLATE : ASH, 8.4, 8.1 + i * 3.56, 5.8); bx(s, 10.2, 0.4, 1.1, INK, 8.4, 9.9 + i * 3.56, 5.8); if (i === 2) bx(s, 4, 1.2, 0.8, GOLD, 8.4, 17, 6.6); });

const held = {}; for (const f of fs.readdirSync(path.join(ASSETS, 'models/item'))) if (/turret/.test(f) && !/assembler|engram|round|_base|_body|wrench|turret_ai|cable|turret_plate|turret_hub|^anti|^siege_/.test(f)) { const e = JSON.parse(fs.readFileSync(path.join(ASSETS, 'models/item', f))).elements, size = i => Math.max(...e.map(x => x.to[i])) - Math.min(...e.map(x => x.from[i])); held[f.slice(0, -5)] = [size(1), Math.max(size(0), size(1), size(2))]; }

// ---- the fixed frame, and the whole machine at rest for its item
const FRAME = quads(frame), parked = FRAME.slice(), move = (list, m, to) => list.forEach(q => { const p = [q[0]]; for (let i = 0; i < 4; i++) { const v = V(q[1 + i * 3] / 50, q[2 + i * 3] / 50, q[3 + i * 3] / 50).applyMatrix4(m); p.push(v.x * 50, v.y * 50, v.z * 50); } to.push(p); });
for (const a of [-1, 1]) for (const b of [-1, 1]) for (let i = 0; i < 4; i++) parked.push(...box(a * 13.4 - 0.9, 7.2 + i * 3.6, b * 15.45 - 0.25, a * 13.4 + 0.9, 10.2 + i * 3.6, b * 15.45 + 0.25));
[0, 1, 2, 3].forEach(i => move(box(-[3.4, 2.1, 2.8, 1.5][i], -0.1, -0.225, [3.4, 2.1, 2.8, 1.5][i], 0.1, 0.225), at(-3.7 + [3.4, 2.1, 2.8, 1.5][i], 8.95 - i * 0.62, 13.3 + i * 0.5).multiply(new Matrix4().makeRotationX(0.89)), parked));
parked.push(...shapes.door); move(shapes.door, new Matrix4().set([-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, -1, -26.5]), parked);
[[Math.PI, 'arm.claw'], [Math.PI * 0.42, 'arm.welder']].forEach(([a, tip]) => { // at rest: the hand 13.4 out and 20 up, as the page's arms fold
  const x = 12.4 - 13.4, h = 25.4 - 20, D = Math.hypot(x, h), up = Math.atan2(x, h) + Math.acos((8.4 * 8.4 + D * D - 8.6 * 8.6) / (2 * 8.4 * D)), fore = Math.PI - Math.acos((8.4 * 8.4 + 8.6 * 8.6 - D * D) / (2 * 8.4 * 8.6)), c = new Matrix4().makeRotationY(a), u = c.clone().multiply(at(0, 25.4, 12.4)).multiply(new Matrix4().makeRotationX(up)), f = u.clone().multiply(at(0, -8.4, 0)).multiply(new Matrix4().makeRotationX(-fore));
  move(shapes['arm.mount'], c, parked); move(shapes['arm.upper'], u, parked); move(shapes[tip], f, parked); });
/** An OBJ in blocks, the machine's low front left space being the block itself: x 0 to 2, z -1 to 1, its front to +z. */
function obj(file, list, own) {
  const { mtl = 'turret_assembler', ahead = 0, side = 16, lit = LIT, screen } = own || {};
  const seen = new Map(), v = [], vt = new Map(), uv = [], by = new Map(), num = x => String(Math.round(x * 100000) / 100000), idx = (map, arr, k, text) => { if (!map.has(k)) { map.set(k, map.size + 1); arr.push(text); } return map.get(k); };
  list.forEach(q => { const p = [0, 1, 2, 3].map(i => V(q[1 + i * 3] / 50, q[2 + i * 3] / 50, q[3 + i * 3] / 50)), n = p[1].clone().sub(p[0]).cross(p[2].clone().sub(p[0])), ax = Math.abs(n.x), ay = Math.abs(n.y), az = Math.abs(n.z), st = p.map(o => ax >= ay && ax >= az ? [o.z, o.y] : ay >= az ? [o.x, o.z] : [o.x, o.y]);
    for (const k of [0, 1]) { const lo = Math.min(...st.map(s => s[k])), hi = Math.max(...st.map(s => s[k])), from = Math.max(0, Math.min(((Math.floor(lo) % 16) + 16) % 16 + lo - Math.floor(lo), 16 - (hi - lo))); st.forEach(s => { s[k] = Math.min(1, (from + s[k] - lo) / 16); }); }
    if (screen) [[0, 1], [1, 1], [1, 0], [0, 0]].forEach((c, i) => { st[i] = c; }); // a screen shows its whole picture
    const f = p.map((o, i) => { const a = num((o.x + side) / 16) + ' ' + num(o.y / 16) + ' ' + num((o.z + ahead) / 16), b = num(st[i][0]) + ' ' + num(st[i][1]); return idx(seen, v, a, 'v ' + a) + '/' + idx(vt, uv, b, 'vt ' + b); }), t = q[0] === CELL ? lit : TEX[q[0]];
    if (!by.has(t)) by.set(t, []); by.get(t).push('f ' + (f[2] === f[3] ? f.slice(0, 3) : f).join(' ')); });
  const dir = path.join(ASSETS, 'models/block'); let o = '# BSP-Weapons, tools/gen_turret_models.js\nmtllib ' + mtl + '.mtl\n' + v.join('\n') + '\n' + uv.join('\n') + '\no machine\n'; by.forEach((fs_, t) => { o += 'usemtl ' + t + '\n' + fs_.join('\n') + '\n'; }); fs.writeFileSync(path.join(dir, file + '.obj'), o);
  if (!own) fs.writeFileSync(path.join(dir, file + '.json'), JSON.stringify({ loader: 'forge:obj', model: 'bsp_weapons:models/block/' + file + '.obj', render_type: 'minecraft:solid', automatic_culling: false, shade_quads: true, ambientocclusion: false, textures: { particle: 'bsp_weapons:item/part_turret_coal' } }, null, 2) + '\n');
  return list.length;
}
// ---- the base a turret stands on, an ordinary block model like the frame: the Yoke's and the Mantis's, each turned to its four fronts
const BASES = {}; for (const look of ['yoke', 'mantis']) for (let t = 0; t < 4; t++) move(shapes[look + '.base'], at(-8, 0, 8).multiply(new Matrix4().makeRotationY(t * Math.PI / 2)), BASES['turret_base_' + look + '_' + t] = []);
const names = [...new Set(parked.concat(FRAME, ...Object.values(BASES)).map(q => q[0] === CELL ? LIT : TEX[q[0]]))]; fs.writeFileSync(path.join(ASSETS, 'models/block/turret_assembler.mtl'), '# BSP-Weapons, tools/gen_turret_models.js\n' + names.map(t => 'newmtl ' + t + '\nmap_Kd bsp_weapons:item/' + t + '\n').join('\n'));
console.log('turret_assembler: ' + obj('turret_assembler', FRAME) + ' faces placed, ' + obj('turret_assembler_parked', parked) + ' in its item; ' + Object.keys(shapes).length + ' shapes, ' + Object.values(shapes).reduce((n, q) => n + q.length, 0) + ' faces, ' + Math.round(fs.statSync(path.join(ASSETS, 'turret_shapes.json')).size / 1024) + ' KB');
console.log('turret_base: ' + Object.entries(BASES).map(([k, q]) => obj(k, q)).join(' ') + ' faces');
const CF = { mtl: 'component_factory', ahead: 8, lit: 'lamp' }, whole = [].concat(F.body, F.shut, F.cell_1_none, F.cell_2_none, F.line_1); // its item: as it is placed, its first line lit
for (const k of [-1, 1]) move(shapes['factory.arm'], at(-8.4 + k * 3.6, 26, 1).multiply(new Matrix4().makeRotationZ(-k * 0.28)), whole);
const parts = Object.entries({ ...F, parked: whole }).map(([k, q]) => k + ' ' + obj('component_factory' + (k === 'body' ? '' : '_' + k), q, CF));
fs.writeFileSync(path.join(ASSETS, 'models/block/component_factory.mtl'), '# BSP-Weapons, tools/gen_turret_models.js\n' + [...new Set(Object.values(F).concat([whole]).flat().map(q => q[0]).filter(t => t !== CELL))].map(t => 'newmtl ' + TEX[t] + '\nmap_Kd bsp_weapons:item/' + TEX[t] + '\n').join('\n') + '\n# a light, whose picture each model names itself\nnewmtl lamp\nKa 1 1 1\nmap_Kd #lamp\n');
console.log('component_factory faces: ' + parts.join(', '));
// ---- the Turret Controller Hub (D807, D811): the Command Arc of tools/preview/turret_hub_refined.html, its numbers as they stand there:
// 48 wide, 24 high at its sides and 28 in the middle, about the middle of its floor, who works it at +z. All of it is block models
{
  const H = {}, on = (s, x, y, z, rx, ry, f) => s.at(at(x, y, z).multiply(new Matrix4().makeRotationY(ry || 0)).multiply(new Matrix4().makeRotationX(rx || 0)), f), hoopZ = (s, r, w, c, x, y, z) => s.ring('z', x, y, z - w, r - w, r + w, w * 2, 8, c);
  /** Where a piece that moves has its middle, and how it is turned there: twelve numbers, row by row. */
  const placed = f => { let m = whole.clone(), out; f({ at(by, g) { const was = m; m = was.clone().multiply(by); g(this); m = was; }, mark() { out = m.e.map(n => Math.round(n * 1e5) / 1e5); } }); return out; };
  const piece = (k, f) => { (H[k] = H[k] || []).push(f); }, whole = new Matrix4().set([0.965, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0.95, 0.4]);
  // the keys that go down by themselves are pieces of their own, in five sets with some on each desk
  let dipped = 0; const DIPS = 5;
  const keys = (s, x, y, z, w, d, rx, lit) => on(s, x, y, z, rx, 0, p => { if (lit === false) { bx(p, w, 1, d, COAL, 0, 0, 0); bx(p, w + 0.4, 0.5, 0.6, GOLD, 0, 0.2, d / 2); } for (let i = 0; i < Math.floor((w - 1) / 1.6); i++) for (let j = 0; j < Math.floor((d - 1) / 1.6); j++) if (((i * 5 + j * 3) % 7 === 0) === lit && ((i * 5 + j * 3) % 7 !== 3) || (i * 5 + j * 3) % 7 === 3 && typeof lit === 'number' && dipped++ % DIPS === lit) bx(p, 1.1, 0.6, 1.1, lit === true ? 'E' : (i + j) % 3 ? ASH : STEEL, -w / 2 + 1.2 + i * 1.6, 0.7, -d / 2 + 1.2 + j * 1.6); });
  const pipeY = (s, x, z, y0, y1) => { bx(s, 1.6, y1 - y0, 1.6, PIPE, x, (y0 + y1) / 2, z); for (const y of [y0 + 0.6, y1 - 0.6]) bx(s, 2.4, 1, 2.4, GOLD, x, y, z); };
  const part = (w, top, mid, k, put) => { const bay = k ? 5.8 : 0, mw = w - bay, mx = -k * bay / 2, h = top - 14.6, into = f => s => put(s, f);
    piece('body', into(s => { bx(s, w, 2, 9, INK, 0, 1, 0); bx(s, w + 0.3, 0.6, 9.3, GOLD, 0, 2.2, 0);
      if (k) { bx(s, w - 1.6, 9, 7, COAL, 0, 6, -0.4); for (let i = 0; i < 4; i++) bx(s, w - 6, 0.6, 0.5, INK, 0, 4 + i * 1.4, 3.2); }
      for (const q of [-1, 1]) { bx(s, 1.2, top - 3, 1.6, ASH, q * (w / 2 - 0.7), (top + 1) / 2, -3.6); pipeY(s, q * (w / 2 - (k ? 2.4 : 1.4)), 3.3, 2.6, 9.6); }
      keys(s, 0, 11.4, 2.4, w - 0.6, 6.4, 0.32, false);
      on(s, mx, 12.6, -1.6, -0.16, 0, p => { bx(p, mw, h + 1.6, 1.6, SLATE, 0, h / 2 + 0.4, -0.8); bx(p, mw + 0.3, 0.7, 2, GOLD, 0, h + 1.4, -0.8); bx(p, mw - 1, h, 0.8, INK, 0, h / 2 + 0.3, 0.2); for (const q of [-1, 1]) bx(p, mw - 0.6, 0.5, 1, GOLD, 0, h / 2 + 0.3 + q * ((h - 1.4) / 2 + 0.8), 0.3); });
      if (k) on(s, k * (w / 2 - bay / 2), 0, -2.6, 0, 0, b => { bx(b, bay, 12.4, 1, INK, 0, 17.6, -2.6); for (const q of [-1, 1]) { bx(b, 0.9, 12.4, 6, SLATE, q * (bay / 2 - 0.45), 17.6, 0); bx(b, 0.5, 12.4, 0.5, GOLD, q * (bay / 2 - 0.4), 17.6, 3.1); } bx(b, bay, 1.2, 6, SLATE, 0, 23.4, 0); bx(b, bay + 0.3, 0.6, 6.3, GOLD, 0, 23.9, 0); bx(b, bay, 1, 6, COAL, 0, 12, 0); bx(b, bay, 0.5, 0.5, GOLD, 0, 12.6, 3.1); if (k > 0) bx(b, bay - 1.6, 0.7, 5.6, GOLD, 0, 18, 0); });
      else { bx(s, w - 1.6, 9, 3.6, COAL, 0, 6, -2.1); bx(s, w - 1.6, 1.4, 7, COAL, 0, 9.8, -0.4); bx(s, w - 1.6, 1.2, 7, COAL, 0, 3, -0.4); for (const q of [-1, 1]) bx(s, 1.6, 9, 7, COAL, q * 6, 6, -0.4); for (const y of [9.2, 3.7]) bx(s, 10.6, 0.5, 0.5, GOLD, 0, y, 3.2); for (const q of [-1, 1]) bx(s, 0.5, 5.6, 0.5, GOLD, q * 5.1, 6.4, 3.2); }
    }));
    piece('lamps', into(s => { if (k) for (let i = 0; i < 4; i++) bx(s, 1, 3.4, 0.5, 'E', -3 + i * 2, 7, 3.3); keys(s, 0, 11.4, 2.4, w - 0.6, 6.4, 0.32, true); }));
    for (let n = 0; n < DIPS; n++) piece('keys_' + n, s => { dipped = k + 1; into(q => keys(q, 0, 11.4, 2.4, w - 0.6, 6.4, 0.32, n))(s); });
    piece('screen_' + mid, into(s => on(s, mx, 12.6, -1.6, -0.16, 0, p => { const a = (mw - 2.4) / 2, y0 = h / 2 + 0.3 - (h - 1.4) / 2, y1 = y0 + h - 1.4; p.put([V(-a, y0, 0.66), V(a, y0, 0.66), V(a, y1, 0.66), V(-a, y1, 0.66)], 'E'); })));
    const hollow = f => into(s => on(s, k * (w / 2 - bay / 2), 0, -2.6, 0, 0, f)), own = (n, f) => piece(n, hollow(f)), stands = (n, x, y) => { places['hub.' + n] = placed(hollow(q => q.at(at(x, y, 0), t => t.mark()))); };
    if (k < 0) { // the cage on the left: a mast between two rails
      own('wireless_none', q => { bx(q, 2, 0.6, 2, ASH, 0, 12.8, 0); bx(q, 2, 0.6, 2, ASH, 0, 22.6, 0); for (const y of [15, 17.6, 20.2]) bx(q, 2.6, 0.5, 0.4, COAL, 0, y, -1.9); });
      own('wireless', q => { bx(q, 3.4, 1.6, 3.4, INK, 0, 13.4, 0); bx(q, 3.7, 0.5, 3.7, GOLD, 0, 14.3, 0); tub(q, 0.55, 7, STEEL, 0, 18, 0); bx(q, 2.4, 0.5, 2.4, STEEL, 0, 22.5, 0); for (const x of [-1.6, 1.6]) bx(q, 0.35, 8, 0.35, ASH, x, 18.4, -1.6); });
      [[15.8, 1.7], [17.6, 1.55], [19.4, 1.4]].forEach(([y, r], i) => { shapes['hub.ring.' + i] = quads(q => hoopAt(q, r, 0.32, PALE, 0, 0, 0)); stands('ring.' + i, 0, y); }); // they slide on the mast
      own('wireless_light', q => { bx(q, 1.8, 0.7, 0.4, 'E', 0, 13.4, 1.8); bx(q, 1.5, 1.7, 1.5, 'E', 0, 21.4, 0); });
    } else if (k > 0) [[20.6, 1], [15.3, 2]].forEach(([y, i]) => { // two round sockets on the right, one above the other
      own('radius_' + i + '_none', q => { tub(q, 2.05, 0.8, VOID, 0, y, -1.6, 'z'); hoopZ(q, 2, 0.28, ASH, 0, y, 0.6); for (let a = 0; a < 4; a++) bx(q, 0.5, 0.5, 0.5, PALE, Math.cos(a * Math.PI / 2) * 1.1, y + Math.sin(a * Math.PI / 2) * 1.1, -1.1); });
      own('radius_' + i, q => { tub(q, 2.05, 0.8, VOID, 0, y, -1.6, 'z'); hoopZ(q, 2, 0.28, ASH, 0, y, 0.6); }); // its dish swings
      stands('dish.' + (i - 1), 0, y);
    }); else { // the bay in the front of the desk
      own('volley_none', q => { on(q, 0, 0, 2.6, 0, 0, g => { bx(g, 10, 5, 0.3, VOID, 0, 6.4, -0.2); for (const x of [-3.1, 0, 3.1]) { hoopZ(g, 1.15, 0.25, ASH, x, 6.4, 0.1); bx(g, 0.7, 0.7, 0.3, PALE, x, 6.4, 0.1); } }); });
      own('volley', q => on(q, 0, 0, 2.6, 0, 0, g => { bx(g, 9.8, 5, 1.6, SLATE, 0, 6.4, 0.5); for (const x of [-3.1, 0, 3.1]) { tub(g, 1.3, 1.6, STEEL, x, 6.4, 2, 'z'); hoopZ(g, 1.35, 0.3, GOLD, x, 6.4, 2.8); } for (const x of [-1.55, 1.55]) for (const y of [8.2, 4.6]) bx(g, 0.8, 1, 1.6, PIPE, x, y, 1.6); }));
      own('volley_light', q => on(q, 0, 0, 2.6, 0, 0, g => { for (const x of [-3.1, 0, 3.1]) tub(g, 0.75, 0.3, 'E', x, 6.4, 2.95, 'z'); }));
    } };
  part(15.6, 28, 'mid', 0, (s, f) => on(s, 0, 0, -3, 0, 0, f));
  for (const k of [-1, 1]) part(16, 24, k < 0 ? 'left' : 'right', k, (s, f) => on(s, k * 7.8, 0, -3, 0, -k * 0.3, h => on(h, k * 8.1, 0, 0.6, 0, 0, f)));
  // two levers on the middle desk, and between them the volley's own
  piece('body', s => { for (const x of [-5, 5]) bx(s, 2.2, 1, 3, INK, x, 12.6, 1.6); bx(s, 4.4, 0.9, 2.8, INK, 0, 12.3, -0.2); bx(s, 4.7, 0.4, 3.1, GOLD, 0, 12, -0.2); });
  piece('volley_none', s => bx(s, 2.6, 0.4, 1.2, COAL, 0, 12.9, -0.2)); put('hub.lever', p => { bx(p, 0.7, 4, 0.7, STEEL, 0, 2, 0); bx(p, 1.8, 1.4, 1.4, PALE, 0, 4.3, 0); });
  for (const [n, x, z] of [['lever.0', -5, 1.6], ['lever.1', 5, 1.6], ['grip', 0, -0.2]]) places['hub.' + n] = placed(s => s.at(at(x, 12.6, z), t => t.mark()));
  put('hub.grip', q => { bx(q, 0.9, 3.4, 0.9, STEEL, 0, 1.8, 0); bx(q, 4.6, 1.2, 1.3, GOLD, 0, 3.7, 0); for (const x of [-1.6, 0, 1.6]) bx(q, 0.7, 0.5, 0.7, 'E', x, 4.5, 0); });
  put('hub.dish', q => { q.at(new Matrix4().makeRotationX(Math.PI / 2), c => c.turn([[0, 0], [0.9, 0, SLATE], [2.1, 1.8, SLATE], [0, 1.8, SLATE]], 8)); hoopZ(q, 2.05, 0.3, GOLD, 0, 0, 1.9); tub(q, 0.3, 1, STEEL, 0, 0, 2.2, 'z'); hoopZ(q, 1.2, 0.22, 'E', 0, 0, 2); bx(q, 0.8, 0.8, 0.6, 'E', 0, 0, 2.8); });
  const made = {}; for (const [k, fs_] of Object.entries(H)) made[k] = quads(s => s.at(whole, q => fs_.forEach(f => f(q))));
  for (let n = 0; n < DIPS; n++) { shapes['hub.keys.' + n] = made['keys_' + n]; delete made['keys_' + n]; }
  for (const k of ['left', 'mid', 'right']) shapes['hub.screen.' + k] = made['screen_' + k];
  const span = [0, 1, 2].map(i => { const all = Object.values(made).flat().flatMap(q => [0, 1, 2, 3].map(n => q[1 + n * 3 + i] / 50)); return [Math.min(...all), Math.max(...all)].map(x => Math.round(x * 100) / 100); });
  const HB = { mtl: 'turret_hub', ahead: 8, side: 8, lit: 'lamp' }, item = [].concat(made.body, made.wireless_none, made.radius_1_none, made.radius_2_none, made.volley_none);
  for (let n = 0; n < DIPS; n++) item.push(...shapes['hub.keys.' + n]); // its item: at rest, as it is placed
  [0.3, -0.3].forEach((a, i) => move(shapes['hub.lever'], new Matrix4().set(places['hub.lever.' + i]).multiply(new Matrix4().makeRotationX(a)), item));
  const said = Object.entries({ ...made, item }).map(([k, q]) => k + ' ' + obj('turret_hub' + (k === 'body' ? '' : '_' + k), q, { ...HB, screen: k.startsWith('screen') }));
  fs.writeFileSync(path.join(ASSETS, 'models/block/turret_hub.mtl'), '# BSP-Weapons, tools/gen_turret_models.js\n' + [...new Set(Object.values(made).flat().map(q => q[0]).filter(t => t !== CELL))].map(t => 'newmtl ' + TEX[t] + '\nmap_Kd bsp_weapons:item/' + TEX[t] + '\n').join('\n') + '\n# a light or a screen, whose picture each model names itself\nnewmtl lamp\nKa 1 1 1\nmap_Kd #lamp\n');
  console.log('turret_hub faces: ' + said.join(', ') + '; from ' + span.map(p => p.join(' to ')).join(', '));
}
// ---- the hidden turret bases' items (D874): the housing of tools/preview/hidden_base_refined.html, its doors a little open, nothing in it
{
  const own = fs.readFileSync(path.join(ROOT, 'tools/preview/hidden_base_refined.html'), 'utf8'), take = (from, to) => { const a = own.indexOf(from), b = own.indexOf(to, a); if (a < 0 || b < 0) throw new Error('the hidden base page has no ' + from); return own.slice(a, b); };
  const SKIN = TEX.indexOf('part_turret_skin'), three = () => ({ x: 0, y: 0, z: 0, set(x, y, z) { Object.assign(this, { x, y, z }); } });
  /** As much of a scene as the page's housing builds: things in things, each with a place, a turn and a size. */
  class Node { constructor(list) { this.list = list || []; this.kids = []; this.position = three(); this.rotation = three(); this.scale = three(); this.scale.set(1, 1, 1); this.material = {}; this.visible = true; }
    add(...k) { this.kids.push(...k); return this; }
    all(m, out) { const p = this.position, r = this.rotation, k = this.scale, here = m.clone().multiply(at(p.x, p.y, p.z)).multiply(new Matrix4().makeRotationX(r.x)).multiply(new Matrix4().makeRotationY(r.y)).multiply(new Matrix4().makeRotationZ(r.z)).multiply(new Matrix4().set([k.x, 0, 0, 0, 0, k.y, 0, 0, 0, 0, k.z, 0])); if (this.visible) { move(this.list, here, out); this.kids.forEach(c => c.all(here, out)); } return out; } }
  class Flat { setAttribute(k, v) { this[k] = v; } computeVertexNormals() { } } // the top of a slab: triangles, their corners as numbers in a row
  const T = new Proxy({ Vector3, Matrix4, Vector2: THREE.Vector2, ShapeUtils: THREE.ShapeUtils, Group: Node, BufferGeometry: Flat, Float32BufferAttribute: class { constructor(a) { this.a = a; } },
    PlaneGeometry: class { constructor(w, h) { this.plane = [w / 2, h / 2]; this.attributes = { uv: { count: 0 } }; } },
    Mesh: class extends Node { constructor(g) { super(); const o = this.list; if (g.plane) { const [w, h] = g.plane; split([V(-w, -h, 0), V(w, -h, 0), V(w, h, 0), V(-w, h, 0)], SKIN, o); } else if (g.position) for (let i = 0, a = g.position.a; i < a.length; i += 9) { const p = [0, 3, 6].map(n => V(a[i + n], a[i + n + 1], a[i + n + 2])), up = p[1].clone().sub(p[0]).cross(p[2].clone().sub(p[0])).y > 0; if (!up) p.reverse(); split([p[0], p[1], p[2], p[2]], SKIN, o); } } } }, { get: (t, k) => k in t ? t[k] : blank });
  const drawn = s => new Node(quads(q => { q.q = s.q; q.hulls = s.hulls; }));
  const bare = { clone: () => ({}) }, make = new Function('T', 'V', 'Shape', 'meshOf', 'solid', 'bare', 'ui', 'game', 'GROUND', 'CELLS', 'LOOKS', 'turret', 'deployFit', 'detectFit', 'clamp', 'INK', 'COAL', 'SLATE', 'ASH', 'STEEL', 'GOLD', 'PALE', 'PIPE',
    take('  function slabOf(', '  const bare =') + take('  const TWIN =', '\n') + take('  function housing() {', '  const ease =') + take('  const ease =', '  function figure() {') + ';const h = housing(); open(h, 0.27); return h;');
  // what the game draws of an open one: the rim's inner edge, the well, its lamps, a section of a door, the lift's plate and an arm. The
  // outer faces are the blocks' own and are left out; so are the upper faces of rim and doors, which wear the disguise
  ['small', 'large'].forEach((name, size) => {
    const h = make(T, V, class extends Shape { put(pts, col) { return super.put(pts, col === 'L' ? 'S' : col); } finish() { } }, drawn, {}, bare, { size, look: 'STONE', inside: 0, place: 0 }, { hollows: [] }, { STONE: bare }, [0, [0, 0]], LOOKS, () => ({ root: new Node() }), null, null, KIT.clamp, INK, COAL, SLATE, ASH, STEEL, GOLD, PALE, PIPE);
    const kids = h.root.kids, id = 'hidden.' + name + '.'; if (kids.length !== 15 + h.arms.length || kids[14] !== h.plate) throw new Error('the housing is built otherwise than it was: ' + kids.length);
    const list = (...nodes) => nodes.reduce((out, k) => k.all(new Matrix4(), out), []), side = (q, f) => [0, 1, 2, 3].every(i => f(q[1 + i * 3], q[2 + i * 3], q[3 + i * 3])), R = h.R * 50 - 1;
    // the page draws a slab's edges from both sides and winds them inwards; the game draws only the side they are wound for
    const outward = q => side(q, (x, y) => y === q[2]) ? q : [q[0], ...[3, 2, 1, 0].flatMap(i => q.slice(1 + i * 3, 4 + i * 3))];
    const faces = q => { const v = i => V(q[1 + i * 3], q[2 + i * 3], q[3 + i * 3]), n = v(1).sub(v(0)).cross(v(2).sub(v(0))); return [n.x, n.y, n.z]; };
    const inner = q => q[0] !== SKIN && ![x => x >= R, x => x <= -R].some(f => side(q, x => f(x)) || side(q, (x, y, z) => f(z))) && !side(q, (x, y) => y <= 1);
    const rim = list(...kids.slice(0, 4)).filter(inner).map(outward).filter(q => side(q, x => Math.abs(x) === h.o * 50) && faces(q)[0] * q[1] < 0 || side(q, (x, y, z) => Math.abs(z) === h.o * 50) && faces(q)[2] * q[3] < 0), well = list(kids[4], kids[9]).filter(inner), tint = (q, from, to) => q.map((n, i) => i || n !== from ? n : to);
    shapes[id + 'rim'] = rim; shapes[id + 'rim.bare'] = rim.map(q => tint(q, OF.get(SLATE), OF.get(GOLD)));
    // the same with its near wall left out, for the base's own screen (D875): the walls' cut faces are drawn too
    { const c = make(T, V, class extends Shape { put(pts, col) { return super.put(pts, col === 'L' ? 'S' : col); } finish() { } }, drawn, {}, bare, { size, look: 'STONE', inside: 1, place: 0 }, { hollows: [] }, { STONE: bare }, [0, [0, 0]], LOOKS, () => ({ root: new Node() }), null, null, KIT.clamp, INK, COAL, SLATE, ASH, STEEL, GOLD, PALE, PIPE), k = c.root.kids;
      if (k.length !== 14 + c.arms.length || k[13] !== c.plate) throw new Error('the cut housing is built otherwise than it was: ' + k.length);
      const r = list(...k.slice(0, 4)).filter(q => q[0] !== SKIN).map(outward), w = list(k[4], k[8]);
      shapes[id + 'cut.rim'] = r; shapes[id + 'cut.rim.bare'] = r.map(q => tint(q, OF.get(SLATE), OF.get(GOLD)));
      shapes[id + 'cut.well'] = w.filter(q => q[0] !== EYE); shapes[id + 'cut.lamp'] = w.filter(q => q[0] === EYE).map(q => tint(q, EYE, CELL)); }
    // from further off: the well's four walls and floor with their ribs, and nothing else in it
    shapes[id + 'far'] = quads(s => {
      const n = size + 2, top = h.H - h.rim, wall = (x0, x1, y0, y1, d, c) => [[1, 0], [-1, 0], [0, 1], [0, -1]].forEach(([x, z]) => {
        const e = h.R - 1.2 - d; if (x) s.box(x * e - 0.05, y0, x0, x * e + 0.05, y1, x1, 0, c); else s.box(x0, y0, z * e - 0.05, x1, y1, z * e + 0.05, 0, c); });
      wall(-h.R, h.R, 1, top, 0, INK); s.box(-h.R, 1, -h.R, h.R, 1.1, h.R, 0, INK);
      for (let i = 1; i < n; i++) { const x = i * 16 - h.R; wall(x - 0.9, x + 0.9, 1.1, top, 0.2, SLATE); }
    }).filter(q => { const c = [1, 2, 3].map(i => (q[i] + q[i + 3] + q[i + 6] + q[i + 9]) / 4), v = i => V(q[1 + i * 3], q[2 + i * 3], q[3 + i * 3]), n = v(1).sub(v(0)).cross(v(2).sub(v(0))); // only what looks into it
      return n.length() > 2e4 && (Math.abs(n.y) > Math.abs(n.x) + Math.abs(n.z) ? n.y > 0 && c[1] < 100 : n.x * c[0] + n.z * c[2] < 0); });
    shapes[id + 'well'] = well.filter(q => q[0] !== EYE); shapes[id + 'lamp'] = well.filter(q => q[0] === EYE).map(q => tint(q, EYE, CELL));
    const half = h.doors[0].half, door = c => quads(s => s.box(-h.o, -h.th, -half, h.o, -0.02, half, 0, c)).filter(q => !side(q, (x, y) => y > -2)).map(q => side(q, (x, y) => y < -h.th * 50 + 1) ? tint(q, OF.get(c), OF.get(COAL)) : q);
    shapes[id + 'door'] = door(ASH); shapes[id + 'door.bare'] = door(GOLD);
    h.plate.position.set(0, 0, 0); shapes[id + 'plate'] = list(h.plate);
    // from further off: what of it is seen from above, and its edge
    shapes[id + 'far.plate'] = shapes[id + 'plate'].filter(q => faces(q)[1] > 0 || side(q, (x, y) => y <= 0 && y >= -15));
    [GOLD, STEEL].forEach((c, i) => put(id + 'arm.' + i, s => s.box(-h.arm / 2, -0.65, -0.4, h.arm / 2, 0.65, 0.4, 0, c)));
    console.log(name + ' hidden base, open: ' + Object.keys(shapes).filter(k => k.startsWith(id)).map(k => k.slice(id.length) + ' ' + shapes[k].length).join(', ') + '; ' + ['H', 'R', 'o', 'w', 'r', 'th', 'rim', 'low', 'arm', 'travel'].map(k => k + ' ' + h[k]).join(' ') + ' half ' + half + ' arms ' + h.arms.length);
  });
  // the upgrades as they sit in the hollows, their fronts alone, lit in the colour the game gives a cell
  { const from = "  function gear(", to = "  function deployItem(", fits = new Function('T', 'INK', 'STEEL', 'GOLD', take(from, to).replaceAll("'B'", "'E'") + ';return [deployFit, detectFit];')(T, INK, STEEL, GOLD);
    ['deploy', 'detect'].forEach((n, i) => { shapes['hidden.fit.' + n] = quads(s => fits[i](s)); }); console.log('upgrades in their hollows: ' + ['deploy', 'detect'].map(n => n + ' ' + shapes['hidden.fit.' + n].length).join(', ')); }
  /** The faces that show from outside, or only from {@code above}: each is drawn from many sides, nearest in front, and those that are nowhere in front are left out. */
  const inSight = (quads, above) => {
    const N = 420, SPAN = 62, seen = new Set(), depth = new Float32Array(N * N), who = new Int32Array(N * N), C = quads.map(q => [0, 1, 2, 3].map(i => V(q[1 + i * 3] / 50, q[2 + i * 3] / 50 - 24, q[3 + i * 3] / 50)));
    const sides = above ? [[0, 1]] : [[0, 1], [0, -1]]; for (const up of above ? [0.1, 0.25, 0.4, 0.55, 0.75, 0.93] : [-0.6, -0.2, 0.2, 0.5, 0.75, 0.93]) for (let i = 0; i < 12; i++) sides.push([(i + 0.3) * Math.PI / 6, up]);
    for (const [turn, up] of sides) {
      const r = Math.sqrt(1 - up * up), to = V(Math.sin(turn) * r, up, Math.cos(turn) * r), right = V(Math.cos(turn), 0, -Math.sin(turn)), top = to.clone().cross(right);
      depth.fill(-1e9); who.fill(-1);
      C.forEach((c, n) => { const p = c.map(v => [(v.dot(right) / SPAN + 1) * N / 2, (v.dot(top) / SPAN + 1) * N / 2, v.dot(to)]);
        for (const [a, b, d] of [[p[0], p[1], p[2]], [p[0], p[2], p[3]]]) { const area = (b[0] - a[0]) * (d[1] - a[1]) - (b[1] - a[1]) * (d[0] - a[0]); if (area <= 1e-6) continue; // it looks away, or is a line
          const x1 = Math.min(N - 1, Math.floor(Math.max(a[0], b[0], d[0]))), y1 = Math.min(N - 1, Math.floor(Math.max(a[1], b[1], d[1])));
          for (let y = Math.max(0, Math.floor(Math.min(a[1], b[1], d[1]))); y <= y1; y++) for (let x = Math.max(0, Math.floor(Math.min(a[0], b[0], d[0]))); x <= x1; x++) {
            const u = ((b[0] - x - 0.5) * (d[1] - y - 0.5) - (b[1] - y - 0.5) * (d[0] - x - 0.5)) / area, v = ((d[0] - x - 0.5) * (a[1] - y - 0.5) - (d[1] - y - 0.5) * (a[0] - x - 0.5)) / area, w = 1 - u - v; if (u < -1e-9 || v < -1e-9 || w < -1e-9) continue;
            const z = u * a[2] + v * b[2] + w * d[2], i = y * N + x; if (z > depth[i] + 1e-4) { depth[i] = z; who[i] = n; } } } });
      who.forEach(n => { if (n >= 0) seen.add(n); });
    }
    return quads.filter((_, n) => seen.has(n));
  };
  // the one for Siege turrets (D933), as tools/preview/siege_base_refined.html has it: its four leaves a little open, nothing in it
  const siegePit = (skin, end) => {
    const page = fs.readFileSync(path.join(ROOT, 'tools/preview/siege_base_refined.html'), 'utf8'), part = (from, to) => { const a = page.indexOf(from), b = page.indexOf(to, a); if (a < 0 || b < 0) throw new Error('the large hidden base page has no ' + from); return page.slice(a, b); };
    return new Function('T', 'V', 'Shape', 'meshOf', 'solid', 'bare', 'game', 'pick', 'clamp', 'TAU', 'INK', 'COAL', 'SLATE', 'ASH', 'STEEL', 'GOLD', 'PALE', 'PIPE',
      part('  const ry = a =>', '\n') + part('  const around = (', '\n') + part('  const ease = x =>', '\n') + part('  const H = 48, R = 40', '\n') + 'const skinOf = () => bare;' + part('  const WAYS = [', '  function fight(') + ';const h = pit(1); ' + end + ' return h;')(
      T, V, class extends Shape { put(pts, col) { return super.put(pts, col === 'L' ? 'E' : col); } finish() { } }, drawn, {}, bare, { holes: [] }, { skin, cut: 0, up: 0, turn: 0, secs: 8 }, KIT.clamp, Math.PI * 2, INK, COAL, SLATE, ASH, STEEL, GOLD, PALE, PIPE);
  };
  const siegeItem = () => {
    const h = siegePit('BARE', 'open(h, 0.24);');
    // the page draws both sides of a face and the game only the front, so each gets a back, and what does not show is left out
    return inSight(h.root.all(new Matrix4(), []).flatMap(q => [q, [q[0], ...[3, 2, 1, 0].flatMap(i => q.slice(1 + i * 3, 4 + i * 3))]]));
  };
  // what the game draws of it open (WP-23b): as of the two smaller ones, but four leaves of three sections each, and a ram of four stages
  { const h = siegePit('STONE', ''), id = 'hidden.siege.', moving = new Set([h.lid, h.plate, ...h.stages, ...h.collars]), R = 40 * 50 - 1, O = 30 * 50, v = (q, i) => V(q[1 + i * 3], q[2 + i * 3], q[3 + i * 3]);
    const list = (...nodes) => nodes.reduce((out, k) => k.all(new Matrix4(), out), []), side = (q, f) => [0, 1, 2, 3].every(i => f(q[1 + i * 3], q[2 + i * 3], q[3 + i * 3])), tint = (q, from, to) => q.map((n, i) => i || n !== from ? n : to);
    const normal = q => v(q, 2).sub(v(q, 0)).cross(v(q, 3).sub(v(q, 1))), middle = q => [0, 1, 2, 3].reduce((s, i) => s.add(v(q, i)), V(0, 0, 0)).multiplyScalar(0.25), back = q => [q[0], ...[3, 2, 1, 0].flatMap(i => q.slice(1 + i * 3, 4 + i * 3))];
    const from = (q, c) => normal(q).dot(middle(q).sub(c)) < 0 ? back(q) : q; // turned to look away from c
    const leaves = h.root.kids.filter(k => h.doors.some(d => k.kids.includes(d.frame))); if (h.doors.length !== 12 || leaves.length !== 12 || h.stages.length !== 4) throw new Error('the large pit is built otherwise than it was');
    leaves.forEach(k => moving.add(k));
    const rim = list(h.lid).filter(q => q[0] !== SKIN && (side(q, x => Math.abs(x) === O) || side(q, (x, y, z) => Math.abs(z) === O))).map(q => back(from(q, V(0, middle(q).y, 0))));
    shapes[id + 'rim'] = rim; shapes[id + 'rim.bare'] = rim.map(q => tint(q, OF.get(SLATE), OF.get(GOLD)));
    const outer = q => [x => x >= R, x => x <= -R].some(f => side(q, x => f(x)) || side(q, (x, y, z) => f(z))) || side(q, (x, y) => y <= 1), well = inSight(list(...h.root.kids.filter(k => !moving.has(k))).filter(q => !outer(q)), true);
    const lamp = q => q[0] === CELL && side(q, (x, y, z) => y >= 1925 && y <= 2025 && z < -1700); // the two in its back wall
    shapes[id + 'well'] = well.filter(q => !lamp(q)); shapes[id + 'lamp'] = well.filter(lamp);
    shapes[id + 'far'] = quads(s => { const wall = (x0, x1, y0, y1, d, c) => [[1, 0], [-1, 0], [0, 1], [0, -1]].forEach(([x, z]) => { const e = 38.8 - d; if (x) s.box(x * e - 0.05, y0, x0, x * e + 0.05, y1, x1, 0, c); else s.box(x0, y0, z * e - 0.05, x1, y1, z * e + 0.05, 0, c); });
      wall(-40, 40, 1, 45.6, 0, INK); s.box(-40, 1, -40, 40, 1.1, 40, 0, INK); for (let i = 1; i < 5; i++) wall(i * 16 - 40.9, i * 16 - 39.1, 1.1, 45.6, 0.2, SLATE); })
      .filter(q => { const c = middle(q), n = normal(q); return n.length() > 4e4 && (Math.abs(n.y) > Math.abs(n.x) + Math.abs(n.z) ? n.y > 0 && c.y < 100 : n.x * c.x + n.z * c.z < 0); });
    // a section in its own frame, its upper face, which wears the disguise, at y 0 and its middle at z 0
    for (let i = 0; i < 3; i++) { const d = h.doors[i], all = list(d.frame.kids[0]).filter(q => q[0] !== SKIN).map(q => side(q, (x, y) => y >= -101) ? from(q, V(0, -50, 0)) : q); shapes[id + 'door' + i] = all; shapes[id + 'door' + i + '.bare'] = all.map(q => tint(q, OF.get(ASH), OF.get(GOLD))); }
    h.plate.position.set(0, 0, 0); shapes[id + 'plate'] = list(h.plate); shapes[id + 'far.plate'] = shapes[id + 'plate'].filter(q => normal(q).y > 0 && normal(q).length() > 4e3 || side(q, (x, y) => y <= 0 && y >= -15));
    h.stages.forEach((m, i) => { m.position.set(0, 0, 0); m.scale.set(1, 1, 1); shapes[id + 'stage' + i] = list(m); }); h.collars.forEach((m, i) => { m.position.set(0, 0, 0); shapes[id + 'collar' + i] = list(m); });
    console.log('the siege hidden base: ' + Object.keys(shapes).filter(k => k.startsWith(id)).map(k => k.slice(id.length) + ' ' + shapes[k].length).join(', ')); }
  const mtl = new Set(), said = ['small', 'large', 'siege'].map((name, size) => {
    const root = size === 2 ? { root: { all: (m, out) => { move(siegeItem(), m, out); return out; } } } : make(T, V, class extends Shape { put(pts, col) { return super.put(pts, col === 'L' ? 'E' : col); } finish() { } }, drawn, {}, bare, { size, look: 'BARE', inside: 0, place: 0 }, { hollows: [] }, {}, [0, [0, 0]], LOOKS, () => ({ root: new Node() }), null, null, KIT.clamp, INK, COAL, SLATE, ASH, STEEL, GOLD, PALE, PIPE);
    const list = root.root.all(at(0, size ? -16 : -8, 0), []); // about the middle of a block
    list.forEach(q => mtl.add(q[0] === CELL ? LIT : TEX[q[0]]));
    return name + ' ' + obj(name + '_hidden_base_item', list, { mtl: 'hidden_base_item', ahead: 8, side: 8 }); });
  fs.writeFileSync(path.join(ASSETS, 'models/block/hidden_base_item.mtl'), '# BSP-Weapons, tools/gen_turret_models.js\n' + [...mtl].map(t => 'newmtl ' + t + '\nmap_Kd bsp_weapons:item/' + t + '\n').join('\n'));
  console.log('hidden bases, the faces of their items: ' + said.join(', '));
}
// ---- the two alarms (D891, D895), as tools/preview/alarm_block_refined.html has them. The Beacon's body and the Fold-out Alarm's shut front
// are the chunk's own; the lamp, the plates and the well are drawn moving. y 0 is the surface each is set on or in
{
  const page = fs.readFileSync(path.join(ROOT, 'tools/preview/alarm_block_refined.html'), 'utf8'), take = (from, to) => { const a = page.indexOf(from), b = page.indexOf(to, a); if (a < 0 || b < 0) throw new Error('the alarm page has no ' + from); return page.slice(a, b); };
  const vec = () => ({ x: 0, y: 0, z: 0, set(x, y, z) { Object.assign(this, { x, y, z }); } });
  class Node { constructor(list) { this.list = list || []; this.kids = []; this.position = vec(); this.rotation = vec(); this.scale = vec(); this.material = {}; } add(...k) { this.kids.push(...k); return this; } }
  const T = new Proxy({ Vector3, Matrix4, Group: Node, Mesh: Node }, { get: (t, k) => k in t ? t[k] : blank });
  const ALARMS = new Function('T', 'V', 'AX', 'clamp', 'own', 'lit', 'dead', 'loud', 'TAU', 'EMBER', 'ICE', 'INK', 'COAL', 'SLATE', 'ASH', 'STEEL', 'GOLD', 'PALE', 'PIPE', 'BRASS',
    take('  const spun = ', '  // an open flared horn') + take('  function foot(', '  const ALARMS = [') + take('  const ALARMS = [', '  function alarm(i) {').replaceAll('0xA9ADB0', 'PALE') + ';return ALARMS;')(T, V, KIT.AX, KIT.clamp, { state: 'QUIET' }, () => false, () => false, () => false, Math.PI * 2, 0, 0, INK, COAL, SLATE, ASH, STEEL, GOLD, PALE, PIPE, BRASS);
  const [beacon, fold] = ALARMS.map(A => { const a = { root: new Node(), beams: [], make: (f, to) => to.add(new Node(quads(f))) }; A.build(a); return a; });
  const all = (n, out = []) => { out.push(...n.list); n.kids.forEach(k => all(k, out)); return out; }, side = (q, f) => [0, 1, 2, 3].every(i => f(q[1 + i * 3] / 50, q[2 + i * 3] / 50, q[3 + i * 3] / 50));
  const way = q => { const v = i => V(q[1 + i * 3], q[2 + i * 3], q[3 + i * 3]); return v(1).sub(v(0)).cross(v(2).sub(v(0))).normalize(); };
  const shift = (list, m) => list.map(q => [q[0], ...[0, 1, 2, 3].flatMap(i => { const v = V(q[1 + i * 3], q[2 + i * 3], q[3 + i * 3]).applyMatrix4(m); return [v.x, v.y, v.z].map(Math.round); })]), rise = (list, y) => shift(list, new Matrix4().makeTranslation(0, y * 50, 0));
  const dull = q => q[0] === OF.get(GOLD) ? [OF.get(COAL), ...q.slice(1)] : q, upward = q => way(q).y > 0.99;
  const lies = q => !side(q, (x, y) => y <= 0.03); // what lies on the surface is never seen
  shapes['alarm.beacon.turner'] = all(beacon.turner);
  const body = beacon.root.kids[0].list.filter(lies);
  if (fold.root.kids.length !== 7 || fold.petals.length !== 4) throw new Error('the Fold-out Alarm is built otherwise than it was');
  const frame = fold.root.kids[0].list, petal = fold.petals[0].kids[0].list, outer = q => [x => x >= 7.85, x => x <= -7.85].some(f => side(q, f) || side(q, (x, y, z) => f(z))) || side(q, (x, y) => y <= -14.7);
  const rim = frame.filter(q => side(q, (x, y) => y > -0.6)), top = q => q[0] === OF.get(SLATE) && upward(q);
  const inward = q => { const n = way(q), c = [1, 3].map(k => [0, 1, 2, 3].reduce((t, i) => t + q[k + i * 3], 0) / 200); return Math.abs(n.y) > 0.5 || Math.max(Math.abs(c[0]), Math.abs(c[1])) < 6.39 || n.x * c[0] + n.z * c[1] < 0; };
  shapes['alarm.fold.rim'] = rim; shapes['alarm.fold.rim.worn'] = rim.filter(q => !top(q)).map(dull);
  shapes['alarm.fold.well'] = frame.filter(q => !side(q, (x, y) => y > -0.6) && !outer(q) && inward(q));
  shapes['alarm.fold.petal'] = petal; shapes['alarm.fold.petal.worn'] = petal.filter(q => !(q[0] === OF.get(SLATE) && upward(q) && side(q, (x, y) => y > 0.3))).map(dull);
  // the glass round each lamp, in one colour and only its outside
  [['alarm.beacon.glass', 4.3, 4.1, 5.75, 12.65], ['alarm.fold.glass', 3.4, 3.2, 3.35, 8.45]].forEach(([n, r0, r1, y0, y1]) => { shapes[n] = quads(s => s.turn([[r0, y0, 'E'], [r1, y1, 'E']], 14)).filter(q => Math.abs(way(q).y) < 0.5); });
  shapes['alarm.fold.head'] = fold.head.kids[0].list; shapes['alarm.fold.turner'] = all(fold.turner); shapes['alarm.fold.ram'] = all(fold.ram);
  // what stands for each from further off under a shader pack, where every corner is sent anew each frame: its largest faces, and the well as a bare pit
  const area = q => { const v = i => V(q[1 + i * 3], q[2 + i * 3], q[3 + i * 3]); return (v(1).sub(v(0)).cross(v(2).sub(v(0))).length() + v(2).sub(v(0)).cross(v(3).sub(v(0))).length()) / 2 / 2500; };
  Object.entries({ 'beacon.turner': 2.2, 'fold.rim': 5, 'fold.rim.worn': 5, 'fold.well': 100, 'fold.petal': 2.5, 'fold.petal.worn': 2.5, 'fold.turner': 2 }).forEach(([k, least]) => { shapes['alarm.' + k + '.plain'] = shapes['alarm.' + k].filter(q => area(q) >= least); });
  shapes['alarm.fold.head.plain'] = shapes['alarm.fold.head'].filter(q => area(q) >= 3 || side(q, (x, y) => y > 8.9)); // the cap over the lamp is all small faces
  if (shapes['alarm.fold.well.plain'].length !== 5) throw new Error('the bare pit has not its four walls and its floor');
  // shut: the rim, the four plates as they lie, and dark under the gaps between them
  const lying = [0, 1, 2, 3].flatMap(i => shift(petal.filter(q => way(q).y > 0.2 && side(q, (x, y) => y > 0)), new Matrix4().makeRotationY(i * Math.PI / 2).multiply(new Matrix4().makeTranslation(0, -0.35 * 50, 6.2 * 50))));
  const front = rise([...rim.filter(q => way(q).y > 0.2), ...lying, ...quads(s => s.box(-6.4, -1, -6.4, 6.4, -0.8, 6.4, 0, INK)).filter(upward)], 16);
  // in hand the Fold-out Alarm is out, as the page's picture has it
  const th = 1.75, open = fold.petals.flatMap((p, i) => shift(petal, new Matrix4().makeRotationY(i * Math.PI / 2).multiply(new Matrix4().makeTranslation(0, -0.35 * 50, 6.2 * 50)).multiply(new Matrix4().makeRotationX(th))));
  const inHand = rise([...frame, ...open, ...rise(all(fold.head), 0.2)], 16 - 5), names = new Set(), own = { mtl: 'alarm', ahead: 8, side: 8 }, said = [['alarm_beacon_body', body], ['alarm_beacon_item', [...all(beacon.root).filter(lies)]], ['fold_out_alarm_front', front], ['fold_out_alarm_item', inHand]].map(([n, l]) => { l.forEach(q => names.add(q[0] === CELL ? LIT : TEX[q[0]])); return n + ' ' + obj(n, l, own); });
  fs.writeFileSync(path.join(ASSETS, 'models/block/alarm.mtl'), '# BSP-Weapons, tools/gen_turret_models.js\n' + [...names].map(t => 'newmtl ' + t + '\nmap_Kd bsp_weapons:item/' + t + '\n').join('\n'));
  console.log('alarms: ' + said.join(', ') + '; moving: ' + Object.keys(shapes).filter(k => k.startsWith('alarm.')).map(k => k.slice(6) + ' ' + shapes[k].length).join(', '));
}
// ---- the Siege turret (D901 to D918), as tools/preview/siege_turret_refined.html has it: three machines, each with one, two or three barrels.
// Its foot is the chunk's own; its legs, its gun and every part are drawn moving. Its parts' own items are written here too
{
  const page = fs.readFileSync(path.join(ROOT, 'tools/preview/siege_turret_refined.html'), 'utf8'), take = (from, to) => { const a = page.indexOf(from), b = page.indexOf(to, a); if (a < 0 || b < 0) throw new Error('the siege page has no ' + from); return page.slice(a, b); };
  // what glows as it heats (D919): the front of a shell barrel's muzzle brake, and the last ring of a beam barrel
  const heats = code => { for (const [from, to] of [["z1 - 6.4, r * 1.3, 5.6, 8, SLATE, ASH)", "z1 - 6.4, r * 1.3, 2.9, 8, SLATE, ASH).rod('z', 0, 0, z1 - 3.5, r * 1.3, 2.7, 8, 'H')"], ["r * 0.45, r * 1.42, 1.6, 8, SLATE)", "r * 0.45, r * 1.42, 1.6, 8, 'H')"]]) { if (code.split(from).length !== 2) throw new Error('the siege page has no ' + from); code = code.replace(from, to); } return code; };
  const own = {}, turned = Shape.prototype.turn, AX = { x: new Matrix4().makeRotationZ(-Math.PI / 2), y: new Matrix4(), z: new Matrix4().makeRotationX(Math.PI / 2) };
  const { SIEGE, PARTS, ITEMS, shellBarrel, beamBarrel } = new Function('T', 'Shape', 'V', 'AX', 'clamp', 'set', 'INK', 'COAL', 'SLATE', 'ASH', 'STEEL', 'GOLD', 'PALE', 'PIPE', 'BRASS',
    heats(take('  const ICE = 0x6FD0F2', '  const PUFF = ')) + take('  const bare = L => s => {', '  const byName = ') + ';set.own = own; return { SIEGE, PARTS, ITEMS, shellBarrel, beamBarrel };')(THREE, Shape, V, AX, KIT.clamp, { set own(o) { own.it = o; } }, INK, COAL, SLATE, ASH, STEEL, GOLD, PALE, PIPE, BRASS);
  const o = own.it, face = q => { const v = i => V(q[1 + i * 3], q[2 + i * 3], q[3 + i * 3]); return (v(1).sub(v(0)).cross(v(2).sub(v(0))).length() + v(2).sub(v(0)).cross(v(3).sub(v(0))).length()) / 2 / 2500; };
  const names = ['dreadnought', 'breech', 'trident'], said = [], feet = new Set(), keep = (n, f) => { const q = quads(f); if (q.length) shapes[n] = q; return q; }, far = (n, least) => { if (shapes[n]) shapes[n.replace('.', '.far.')] = shapes[n].filter(q => face(q) >= least); };
  SIEGE.forEach((L, l) => {
    const at = names[l] + '.'; if (L.name.toLowerCase().indexOf(['dread', 'open', 'trid'][l]) !== 0) throw new Error('the machines stand in another order');
    keep(at + 'base', s => L.base(s)); keep(at + 'leg', s => L.leg(s)); far(at + 'leg', 7);
    for (const n of [1, 2, 3]) {
      keep(at + 'yaw.' + n, s => L.yaw(s, n)); keep(at + 'pitch.' + n, s => L.pitch(s, n)); if (L.tie) keep(at + 'tie.' + n, s => L.tie(s, n)); for (const k of ['yaw', 'pitch', 'tie']) far(at + k + '.' + n, 7);
      for (const beam of [0, 1]) { if (L.only !== undefined && L.only !== beam) continue; o.cur = beam; const r = L.bores(n)[0][2], name = at + (beam ? 'beam.' : 'shell.') + n;
        keep(name, s => { (beam ? beamBarrel : shellBarrel)(s, L.len[0], L.len[1], r); if (L.breech) L.breech(s, r); });
        shapes[name.replace('.', '.far.')] = quads(s => { s.rod('z', 0, 0, L.len[0], r * 1.3, (L.len[1] - L.len[0]) * 0.4, 6, SLATE).rod('z', 0, 0, L.len[0] + (L.len[1] - L.len[0]) * 0.4, r * 0.95, (L.len[1] - L.len[0]) * 0.6, 6, COAL)
          .rod('z', 0, 0, L.len[1] - 7, r * 1.2, 1.2, 6, GOLD).rod('z', 0, 0, L.len[1] - 5, r * 1.35, 4.9, 6, beam ? PALE : 'H').rod('z', 0, 0, L.len[1] - 0.2, r * 0.8, 0.2, 6, beam ? GOLD : INK); if (beam) s.rod('z', 0, 0, L.len[1] - 9.4, r * 1.3, 1.6, 6, 'H'); }); // its mouth, light enough to be told from the house behind it
        if (beam) for (const g of [1, 2, 3]) keep(at + 'lens' + g + '.' + n, s => { for (let i = 0; i < g; i++) s.ring('z', 0, 0, L.len[1] - 1.2 + i * 1.7, r * 0.62, r * (1.28 - i * 0.14), 1, 8, GOLD).ring('z', 0, 0, L.len[1] - 0.2 + i * 1.7, r * 0.6, r * (1.14 - i * 0.14), 0.7, 8, 'E'); }); }
      // the barrel shield's tiles on a dome, none where a barrel's shot goes through
      const panes = [], lines = [], R = 4.2, D = 38, put4 = (list, q) => split(q, CELL, list), bores = L.bores(n), ahead = L.pivot[1] > 7 ? 8 : 12;
      for (let q = -6; q <= 6; q++) for (let k = -7; k <= 7; k++) { const x = R * 1.5 * q, y = R * 1.732 * (k + q / 2); if (Math.hypot(x, y) > 26) continue; const d = V(x, y, 35).normalize(); if (bores.some(b => Math.hypot(d.x * D - b[0], d.y * D - b[1]) < R * 0.93 + b[2] * 0.7)) continue;
        const c = d.clone().multiplyScalar(D), u = V(0, 0, 1).cross(d), s = u.length(), ax = s < 1e-9 ? V(1, 0, 0) : u.multiplyScalar(1 / s), co = d.z, turn = p => { const w = ax.clone().cross(p), e = ax.dot(p) * (1 - co); return p.clone().multiplyScalar(co).addScaledVector(w, s).addScaledVector(ax, e); };
        const tile = Array.from({ length: 6 }, (_, i) => { const a = i * Math.PI / 3; return c.clone().add(turn(V(Math.cos(a) * R * 0.93, Math.sin(a) * R * 0.93, 0))).add(V(0, 0, ahead)); }), m = c.clone().add(V(0, 0, ahead)), inner = p => p.clone().add(m.clone().sub(p).multiplyScalar(0.07));
        put4(panes, [tile[0], tile[1], tile[2], tile[3]]); put4(panes, [tile[0], tile[3], tile[4], tile[5]]); for (let i = 0; i < 6; i++) { const a = tile[i], b = tile[(i + 1) % 6]; put4(lines, [a, b, inner(b), inner(a)]); } }
      shapes['front.' + at + n + '.pane'] = panes; shapes['front.' + at + n + '.line'] = lines;
    }
    for (const beam of L.only === undefined ? [0, 1] : [L.only]) { o.cur = beam; if (L.wheel) keep(at + 'wheel', s => L.wheel.make(s)); }
    const part = (name, set, beam) => { Object.assign(o, { armour: 0, shield: 0, loader: 0, lens: 0, drive: 0, range: 0, cur: beam }, set); return PARTS(L, beam); };
    const parts = { armour1: part('', { armour: 1 }, 0), drive: part('', { drive: 1 }, 0), range: part('', { range: 1 }, 0), full: part('', { shield: 1 }, 0), front: part('', { shield: 2 }, 0) };
    if (l === 0) parts.armour2 = part('', { armour: 2 }, 0).slice(1); if (L.only !== 1) parts.loader = part('', { loader: 1 }, 0); if (L.only !== 0) parts.coolant = part('', { loader: 1 }, 1);
    Object.entries(parts).forEach(([k, list]) => { const on = list.filter(p => p.yaw || p.pitch); if (on.length !== 1) throw new Error(names[l] + ': ' + k + ' is ' + on.length + ' pieces'); for (const g of ['yaw', 'pitch']) if (on[0][g]) keep(at + k + '.' + g, on[0][g]); });
    for (let t = 0; t < 4; t++) { const list = []; move(shapes[at + 'base'], new Matrix4().makeRotationY(t * Math.PI / 2), list); list.forEach(q => feet.add(q[0] === CELL ? LIT : TEX[q[0]])); obj('siege_' + names[l] + '_' + t, list, { mtl: 'siege_turret', ahead: 8, side: 8 }); }
    said.push(names[l] + ' ' + Object.keys(shapes).filter(k => k.startsWith(at)).map(k => k.slice(at.length) + ' ' + shapes[k].length).join(', '));
    console.log('   sizes for TurretLook: ' + JSON.stringify({ n: names[l], pivot: L.pivot, len: L.len, sink: L.sink, tuck: L.tuck, back: L.back || 8, hinge: L.hinge, wheel: L.wheel && [L.wheel.at, L.wheel.in], bores: [1, 2, 3].map(L.bores) }));
  });
  fs.writeFileSync(path.join(ASSETS, 'models/block/siege_turret.mtl'), '# BSP-Weapons, tools/gen_turret_models.js\n' + [...feet].map(t => 'newmtl ' + t + '\nmap_Kd bsp_weapons:item/' + t + '\n').join('\n'));
  // the parts' items and the shell's, each as large as its slot lets it be, seen as the page sees it; cells take the metal's glow and bare steel its colour
  const IDS = ['dreadnought_chassis', 'artillery_chassis', 'beam_chassis', 'siege_barrel', 'beam_barrel', 'cutting_lens_1', 'cutting_lens_2', 'cutting_lens_3', 'auto_loader', 'coolant_jacket', 'siege_drive', 'rangefinder', 'light_siege_armour', 'heavy_siege_armour', 'full_siege_shield', 'siege_barrel_shield', 'siege_shell'];
  if (ITEMS.length !== IDS.length) throw new Error('the page has ' + ITEMS.length + ' items'); const mats = new Set(), deg = Math.PI / 180, look = new Matrix4().makeRotationX(26.8 * deg).multiply(new Matrix4().makeRotationY(-35.5 * deg));
  // where the page has no bare steel on a part, a small piece of it shows its metal
  const INLAY = { siege_barrel: COAL, beam_barrel: ASH, cutting_lens_1: SLATE, cutting_lens_2: SLATE, cutting_lens_3: SLATE, coolant_jacket: PIPE, light_siege_armour: ASH, heavy_siege_armour: COAL, full_siege_shield: ASH, siege_barrel_shield: SLATE };
  const count = IDS.map((id, i) => { o.cur = id === 'beam_barrel' || id === 'beam_chassis' ? 1 : 0;
    const list = quads(s => ITEMS[i][4](s)), v = list.flatMap(q => [0, 1, 2, 3].map(k => V(q[1 + k * 3] / 50, q[2 + k * 3] / 50, q[3 + k * 3] / 50))), box = (pts, n) => [Math.min(...pts.map(p => p[n])), Math.max(...pts.map(p => p[n]))], seen = v.map(p => p.clone().applyMatrix4(look));
    const [x, y] = ['x', 'y'].map(n => box(seen, n)), size = Math.max(x[1] - x[0], y[1] - y[0]), k = 15.2 / size, mid = V((x[0] + x[1]) / 2, (y[0] + y[1]) / 2, (box(seen, 'z')[0] + box(seen, 'z')[1]) / 2).applyMatrix4(look.clone().invert());
    const scaled = list.map(q => [q[0], ...[0, 1, 2, 3].flatMap(j => [(q[1 + j * 3] / 50 - mid.x) * k * 50, (q[2 + j * 3] / 50 - mid.y) * k * 50 + 400, (q[3 + j * 3] / 50 - mid.z) * k * 50])]);
    const shell = id === 'siege_shell', own = OF.get(INLAY[id] ?? STEEL), name = q => q[0] === CELL ? 'cell' : q[0] === own && !shell ? 'metal' : TEX[q[0]];
    const renamed = scaled.map(q => q); const real = TEX.slice(); TEX[own] = shell ? real[own] : 'metal'; obj(id, renamed, { mtl: 'siege_items', ahead: 8, side: 8, lit: 'cell' }); TEX[own] = real[own]; list.forEach(q => mats.add(name(q)));
    const s3 = s => [s, s, s], third = { rotation: [75, 45, 0], translation: [0, 2.5, 0], scale: s3(0.375) }, hand = { rotation: [8, 335, 0], translation: [0, 2, 0], scale: s3(0.5) };
    fs.writeFileSync(path.join(ASSETS, 'models/item', id + '.json'), JSON.stringify({ loader: 'forge:obj', model: 'bsp_weapons:models/block/' + id + '.obj', render_type: 'minecraft:solid', automatic_culling: false, shade_quads: true, ambientocclusion: false, gui_light: 'side', textures: { particle: 'bsp_weapons:item/part_turret_coal' },
      display: { gui: { rotation: [26.8, 324.5, 0], translation: [0, 0, 0], scale: s3(1) }, ground: { translation: [0, 3, 0], scale: s3(0.35) }, fixed: { rotation: [0, 180, 0], scale: s3(0.6) }, thirdperson_righthand: third, thirdperson_lefthand: third, firstperson_righthand: hand, firstperson_lefthand: hand } }, null, 2) + '\n');
    held[id] = [0, 1, 2].map(n => box(scaled.flatMap(q => [0, 1, 2, 3].map(j => ({ v: q[1 + n + j * 3] / 50 }))), 'v')).map(b => b[1] - b[0]).reduce((a, w, n) => { if (n === 1) a[0] = Math.round(w * 100) / 100; else a[1] = Math.round(Math.max(a[1] || 0, w) * 100) / 100; return a; }, [0, 0]);
    return id + ' ' + list.length; });
  fs.writeFileSync(path.join(ASSETS, 'models/block/siege_items.mtl'), '# BSP-Weapons, tools/gen_turret_models.js\n' + [...mats].map(t => 'newmtl ' + t + '\nmap_Kd bsp_weapons:item/' + (t === 'cell' ? 'part_glow' : t === 'metal' ? 'part_metal' : t) + '\n' + (t === 'cell' ? 'forge_TintIndex 1\n' : t === 'metal' ? 'forge_TintIndex 0\n' : '')).join('\n'));
  Shape.prototype.turn = turned;
  console.log('siege turrets: ' + said.join('\n  ') + '\n  items: ' + count.join(', '));
}
fs.writeFileSync(path.join(ASSETS, 'turret_shapes.json'), JSON.stringify({ textures: TEX, scale: 50, heat: HEAT, held, places, shapes: Object.fromEntries(Object.entries(shapes).map(([k, q]) => [k, [].concat(...q)])) }) + '\n');
module.exports = { shapes, FRAME };
