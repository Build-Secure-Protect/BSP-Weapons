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

const TEX = ['part_turret_ink', 'part_turret_coal', 'part_turret_slate', 'part_turret_ash', 'part_turret_steel', 'part_turret_gold', 'part_turret_pale', 'part_turret_pipe', 'part_turret_brass', 'part_turret_void', 'part_metal', 'part_glow', 'part_ember', 'part_turret_ash'];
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
const shapes = {}, put = (name, f) => { shapes[name] = quads(f); };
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

const held = {}; for (const f of fs.readdirSync(path.join(ASSETS, 'models/item'))) if (/turret/.test(f) && !/assembler|engram|round|_base|_body|wrench|turret_ai|cable|turret_plate|^anti/.test(f)) { const e = JSON.parse(fs.readFileSync(path.join(ASSETS, 'models/item', f))).elements, size = i => Math.max(...e.map(x => x.to[i])) - Math.min(...e.map(x => x.from[i])); held[f.slice(0, -5)] = [size(1), Math.max(size(0), size(1), size(2))]; }
fs.writeFileSync(path.join(ASSETS, 'turret_shapes.json'), JSON.stringify({ textures: TEX, scale: 50, heat: HEAT, held, shapes: Object.fromEntries(Object.entries(shapes).map(([k, q]) => [k, [].concat(...q)])) }) + '\n');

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
  const { mtl = 'turret_assembler', ahead = 0, lit = LIT } = own || {};
  const seen = new Map(), v = [], vt = new Map(), uv = [], by = new Map(), num = x => String(Math.round(x * 100000) / 100000), idx = (map, arr, k, text) => { if (!map.has(k)) { map.set(k, map.size + 1); arr.push(text); } return map.get(k); };
  list.forEach(q => { const p = [0, 1, 2, 3].map(i => V(q[1 + i * 3] / 50, q[2 + i * 3] / 50, q[3 + i * 3] / 50)), n = p[1].clone().sub(p[0]).cross(p[2].clone().sub(p[0])), ax = Math.abs(n.x), ay = Math.abs(n.y), az = Math.abs(n.z), st = p.map(o => ax >= ay && ax >= az ? [o.z, o.y] : ay >= az ? [o.x, o.z] : [o.x, o.y]);
    for (const k of [0, 1]) { const lo = Math.min(...st.map(s => s[k])), hi = Math.max(...st.map(s => s[k])), from = Math.max(0, Math.min(((Math.floor(lo) % 16) + 16) % 16 + lo - Math.floor(lo), 16 - (hi - lo))); st.forEach(s => { s[k] = Math.min(1, (from + s[k] - lo) / 16); }); }
    const f = p.map((o, i) => { const a = num((o.x + 16) / 16) + ' ' + num(o.y / 16) + ' ' + num((o.z + ahead) / 16), b = num(st[i][0]) + ' ' + num(st[i][1]); return idx(seen, v, a, 'v ' + a) + '/' + idx(vt, uv, b, 'vt ' + b); }), t = q[0] === CELL ? lit : TEX[q[0]];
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
module.exports = { shapes, FRAME };
