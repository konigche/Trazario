// Genera los vectores de prueba de testdata/ corriendo la webapp real con el oráculo.
// Uso: node tools/gen_vectores.mjs            (escribe testdata/)
//      node tools/gen_vectores.mjs --fuzz N --salida archivo.json   (casos aleatorios, no se versionan)
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { crearApp, mulberry32 } from './oraculo.mjs';

const RAIZ = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const TD = path.join(RAIZ, 'testdata');
const args = process.argv.slice(2);
const opt = (k, d) => { const i = args.indexOf(k); return i >= 0 ? args[i + 1] : d; };

const clon = (o) => JSON.parse(JSON.stringify(o));
const escribe = (rel, datos) => {
  const p = path.join(TD, rel);
  fs.mkdirSync(path.dirname(p), { recursive: true });
  fs.writeFileSync(p, JSON.stringify(datos) + '\n');
  return datos.casos ? datos.casos.length : 1;
};

// ---------- formas de ejemplo ----------
const EJEMPLO = [
  { id: 1, closed: true, ths: [.15, .15, .15, .15], seed: 7, pts: [{ x: 0, y: 0 }, { x: 6, y: 0 }, { x: 6, y: 4.2 }, { x: 0, y: 4.2 }], bulge: [0, -.22, 0, 0], fixed: [true, true, true, true], att: [] },
  { id: 2, closed: false, ths: [.10], seed: 23, pts: [{ x: 3.6, y: 0 }, { x: 3.6, y: 2.4 }], bulge: [0], fixed: [true], att: [] },
  { id: 3, closed: false, ths: [0], seed: 41, pts: [{ x: 1.2, y: 4.2 }, { x: 1.2, y: 3.3 }], bulge: [0], fixed: [false], att: [] },
];
const GROSORES = [0, .10, .12, .15, .20, .25, .30];

function formaAleatoria(rnd, id) {
  const tipo = Math.floor(rnd() * 5);
  const th = GROSORES[Math.floor(rnd() * GROSORES.length)];
  const j = (s) => (rnd() - .5) * s;
  let pts, closed = true;
  if (tipo === 0) { const w = 1 + rnd() * 8, h = 1 + rnd() * 6; pts = [[0, 0], [w, 0], [w, h], [0, h]]; }
  else if (tipo === 1) { const w = 2 + rnd() * 6, h = 2 + rnd() * 5, a = w * (.3 + rnd() * .4), b = h * (.3 + rnd() * .4); pts = [[0, 0], [w, 0], [w, b], [a, b], [a, h], [0, h]]; }
  else if (tipo === 2) { const n = 3 + Math.floor(rnd() * 4); pts = []; for (let i = 0; i < n; i++) { const g = 2 * Math.PI * i / n + j(.4), r = 2 + rnd() * 3; pts.push([r * Math.cos(g), r * Math.sin(g)]); } }
  else if (tipo === 3) { closed = false; const n = 2 + Math.floor(rnd() * 3); pts = [[0, 0]]; let g = rnd() * 6.28; for (let i = 1; i < n; i++) { g += (rnd() < .5 ? 1 : -1) * (Math.PI / 2 + j(.6)); const L = .5 + rnd() * 5; const p = pts[i - 1]; pts.push([p[0] + L * Math.cos(g), p[1] + L * Math.sin(g)]); } }
  else { closed = false; pts = [[0, 0], [1 + rnd() * 6, j(.3)]]; }
  const ox = j(10), oy = j(10);
  pts = pts.map(([x, y]) => ({ x: x + ox + j(.05), y: y + oy + j(.05) }));
  const m = closed ? pts.length : pts.length - 1;
  const bulge = Array.from({ length: m }, () => (rnd() < .2 ? j(1.2) : 0));
  return { id, closed, pts, bulge, ths: Array.from({ length: m }, () => (rnd() < .8 ? th : GROSORES[Math.floor(rnd() * 7)])), fixed: Array.from({ length: m }, () => rnd() < .5), seed: rnd() * 100, att: [] };
}

// ---------- trazos a mano (px de pantalla) ----------
function cuartoD(rnd, lento) { // cuarto en D de smoke_test.py, con ruido de mano y gancho final
  const pts = [], L = (a, b, n) => { for (let i = 0; i < n; i++) { const t = i / n; pts.push([a[0] + (b[0] - a[0]) * t + (rnd() * 3 - 1.5), a[1] + (b[1] - a[1]) * t + (rnd() * 3 - 1.5)]); } };
  if (lento) for (let i = 0; i < 25; i++) pts.push([300 + rnd() * 2 - 1, 250 + rnd() * 2 - 1]);
  const n = lento ? 120 : 30;
  L([300, 250], [700, 255], n);
  for (let i = 0; i < n; i++) { const g = -Math.PI / 2 + Math.PI * i / n; pts.push([700 + 80 * Math.cos(g), 375 + 120 * Math.sin(g)]); }
  L([700, 495], [300, 490], n); L([300, 490], [303, 253], n);
  for (let i = 0; i < 6; i++) pts.push([303 + i * 2, 253 + i * 3]);
  return pts;
}
function trazoPoligono(rnd, vs, cerrar, ruido = 1.5, paso = 6) {
  const out = []; const P = cerrar ? [...vs, vs[0]] : vs;
  for (let i = 0; i < P.length - 1; i++) {
    const a = P[i], b = P[i + 1], L = Math.hypot(b[0] - a[0], b[1] - a[1]), n = Math.max(2, Math.round(L / paso));
    for (let k = 0; k < n; k++) { const t = k / n; out.push([a[0] + (b[0] - a[0]) * t + (rnd() - .5) * 2 * ruido, a[1] + (b[1] - a[1]) * t + (rnd() - .5) * 2 * ruido]); }
  }
  out.push([...P[P.length - 1]]);
  return out;
}
function trazoAleatorio(rnd) {
  const t = Math.floor(rnd() * 7), cx = 300 + rnd() * 500, cy = 250 + rnd() * 300, s = 60 + rnd() * 200, ru = rnd() * 3;
  if (t === 0) return trazoPoligono(rnd, [[cx, cy], [cx + s * 1.5, cy], [cx + s * 1.5, cy + s], [cx, cy + s]], true, ru);
  if (t === 1) return trazoPoligono(rnd, [[cx, cy], [cx + s, cy + (rnd() - .5) * 20]], false, ru);
  if (t === 2) return trazoPoligono(rnd, [[cx, cy], [cx + s, cy], [cx + s, cy + s * .8]], false, ru);
  if (t === 3) { const o = []; const n = 40 + Math.floor(rnd() * 60); for (let i = 0; i <= n; i++) { const g = 2 * Math.PI * i / n; o.push([cx + s * Math.cos(g) + (rnd() - .5) * ru * 2, cy + s * .8 * Math.sin(g) + (rnd() - .5) * ru * 2]); } return o; }
  if (t === 4) { const o = []; const n = 30; for (let i = 0; i <= n; i++) { const g = Math.PI * i / n; o.push([cx + s * Math.cos(g), cy - s * .6 * Math.sin(g) + (rnd() - .5) * ru]); } return o; }
  if (t === 5) return cuartoD(rnd, rnd() < .5).map(([x, y]) => [x + (cx - 500) * .3, y + (cy - 370) * .3]);
  const vs = [[cx, cy]]; let g = 0; for (let i = 0; i < 2 + Math.floor(rnd() * 4); i++) { g += (rnd() < .5 ? 1 : -1) * Math.PI / 2 * (0.7 + rnd() * .6); const L = 40 + rnd() * 200; const p = vs[vs.length - 1]; vs.push([p[0] + L * Math.cos(g), p[1] + L * Math.sin(g)]); }
  return trazoPoligono(rnd, vs, false, ru);
}
const aPuntos = (tr, p = .5) => tr.map(([x, y]) => ({ x, y, p }));

// ---------- generadores por categoría ----------
function genGeometria(rnd, nCasos) {
  const o = crearApp(); const A = o.app; const casos = [];
  for (let c = 0; c < nCasos; c++) {
    const s = A.norm(formaAleatoria(rnd, 1));
    const m = A.segN(s), w = { x: s.pts[0].x + (rnd() - .5) * 8, y: s.pts[0].y + (rnd() - .5) * 8 };
    const segs = [];
    for (let i = 0; i < m; i++) {
      const [a, b, bu] = A.segAB(s, i);
      segs.push({
        arcInfo: bu ? clon(A.arcInfo(a, b, bu)) : null,
        segPts: A.segPts(a, b, bu, .1), nearOnSeg: A.nearOnSeg(s, i, w),
        pointAt: [0, .25, .5, 1].map(t => A.pointAt(s, i, t)), segLen: A.segLen(s, i), angOf: A.angOf(s, i),
      });
    }
    const P = A.dense(s, .05);
    casos.push({
      forma: s, w, segs,
      offsetPoly: [A.offsetPoly(s, 1), A.offsetPoly(s, -1)], dense: A.dense(s, .2), areaOf: A.areaOf(P),
      inPoly: s.closed ? [w, s.pts[0]].map(q => A.inPoly(q, P)) : null,
      reversed: s.closed ? null : A.reversed(s), endDir: s.closed ? null : [A.endDir(s, 0), A.endDir(s, 1)],
    });
  }
  return { descripcion: 'Funciones de geometría sobre formas aleatorias', casos };
}

function genReconocimiento(rnd, nCasos) {
  const o = crearApp(); const A = o.app; const casos = [];
  const vistas = [{ x: 126.89285714285728, y: 139, z: 130.9523809523809 }, { x: 0, y: 0, z: 60 }, { x: 40, y: -20, z: 220 }];
  const trazos = [];
  const r2 = mulberry32(3);
  for (const lento of [false, true]) trazos.push(['cuartoD-' + (lento ? 'lento' : 'rapido'), cuartoD(r2, lento)]);
  trazos.push(['repetidos', [[100, 100], [100, 100], [100.5, 100.2], [100, 100]]]);
  trazos.push(['corto', [[100, 100], [104, 101]]]);
  for (let i = 0; i < nCasos; i++) trazos.push(['aleatorio-' + i, trazoAleatorio(rnd)]);
  for (const [nombre, tr] of trazos) {
    for (const k of [0, 25, 50, 75, 100]) {
      for (const orto of [true, false]) {
        if (!nombre.startsWith('cuarto') && (k === 25 || k === 75) && orto === false) continue;
        const v = vistas[(nombre.length + k) % 3];
        A.view = { ...v }; A.prefs.k = k; A.prefs.orto = orto;
        const sh = A.recognize(aPuntos(tr));
        casos.push({ nombre, k, orto, vista: v, trazo: tr, resultado: sh });
      }
    }
  }
  return { descripcion: 'recognize(trazo en px, vista, k, orto)', casos };
}

function genSolver(rnd, nCasos) {
  const o = crearApp(); const A = o.app; const casos = [];
  const formas = [...EJEMPLO.map(clon)];
  for (let i = 0; i < nCasos; i++) formas.push(formaAleatoria(rnd, 1));
  for (const f0 of formas) {
    const s0 = A.norm(clon(f0)); const m = A.segN(s0);
    for (let n = 0; n < 3; n++) {
      const i = Math.floor(rnd() * m), anc = rnd() < .5 ? 'a' : 'b', op = rnd() < .7 ? 'len' : 'ang';
      const s = clon(s0); const L0 = A.segLen(s, i);
      const valor = op === 'len' ? +(L0 * (.4 + rnd() * 1.4)).toFixed(2) : +((A.angOf(s, i) + (rnd() - .5) * 30 + 360) % 360).toFixed(1);
      let ret = null;
      if (op === 'len') A.setLen(s, i, valor, anc); else A.setAng(s, i, valor, anc);
      casos.push({ forma: s0, op, lado: i, valor, ancla: anc, resultado: { pts: s.pts, fixed: s.fixed } });
    }
  }
  return { descripcion: 'setLen / setAng (incluye solveClosed y el respaldo de estirar)', casos };
}

// Reproduce endPtr para un trazo terminado (sin la parte de interfaz).
function soltarTrazo(A, tr, curTh) {
  const sh = A.recognize(aPuntos(tr));
  if (!sh) return null;
  sh.ths = sh.bulge.map(() => curTh); sh.fixed = sh.bulge.map(() => false); sh.seed = 50; sh.att = [];
  A.snapEnds(sh); sh.id = A.nextId++; const w = A.weld(sh); A.shapes.push(w); A.computeAtt();
  return w;
}

function genUniones(rnd, nCasos) {
  const o = crearApp(); const A = o.app; const casos = [];
  const fijos = [
    [[[250, 250], [600, 252], [602, 500]], [[604, 503], [260, 505]], [[258, 500], [252, 256]], [[420, 252], [420, 400]], [[600, 252], [800, 252]]],
  ];
  const secuencias = fijos.map(s => s.map(vs => trazoPoligono(mulberry32(5), vs, false, 1)));
  for (let i = 0; i < nCasos; i++) {
    const vs = [[300 + rnd() * 50, 250 + rnd() * 50]]; const seq = [];
    for (let k = 0; k < 2 + Math.floor(rnd() * 4); k++) {
      const p = vs[vs.length - 1], g = Math.floor(rnd() * 4) * Math.PI / 2, L = 80 + rnd() * 250;
      const q = [p[0] + L * Math.cos(g) + (rnd() - .5) * 20, p[1] + L * Math.sin(g) + (rnd() - .5) * 20];
      vs.push(q); seq.push(trazoPoligono(rnd, [[p[0] + (rnd() - .5) * 20, p[1] + (rnd() - .5) * 20], q], false, 1));
    }
    if (rnd() < .5) seq.push(trazoPoligono(rnd, [vs[vs.length - 1], vs[0]], false, 1));
    secuencias.push(seq);
  }
  for (const seq of secuencias) {
    A.shapes = []; A.nextId = 1; A.view = { x: 0, y: 0, z: 60 }; A.prefs.k = 50; A.prefs.orto = true;
    const pasos = [];
    for (const tr of seq) { soltarTrazo(A, tr, [0, .15, .1][pasos.length % 3]); pasos.push({ trazo: tr, curTh: [0, .15, .1][pasos.length % 3], shapes: clon(A.shapes), nextId: A.nextId }); }
    // editar el primer trazo y seguir a los pegados
    if (A.shapes.length) { const s = A.shapes[0]; A.setLen(s, 0, A.segLen(s, 0) * 1.2, 'a'); A.follow(new Set([s.id])); A.computeAtt(); }
    casos.push({ vista: { x: 0, y: 0, z: 60 }, k: 50, orto: true, pasos, trasEditar: clon(A.shapes) });
  }
  return { descripcion: 'snapEnds + weld + computeAtt al soltar cada trazo; luego setLen del primero y follow', casos };
}

function genDxf(rnd, nCasos) {
  const o = crearApp(); const A = o.app; const casos = [];
  const docs = [EJEMPLO.map(clon)];
  for (let i = 0; i < nCasos; i++) { const n = 1 + Math.floor(rnd() * 3); docs.push(Array.from({ length: n }, (_, k) => A.norm(formaAleatoria(rnd, k + 1)))); }
  for (const d of docs) { A.shapes = d.map(s => A.norm(clon(s))); A.computeAtt(); casos.push({ shapes: clon(A.shapes), dxf: A.buildDXF() }); }
  return { descripcion: 'buildDXF() byte a byte', casos };
}

function estadoApp(o) {
  const A = o.app, ed = A.ed;
  return {
    shapes: clon(A.shapes), nextId: A.nextId, selId: A.selId, tool: A.tool, curTh: A.curTh, view: clon(A.view),
    undo: A.undoS.length, redo: A.redoS.length, prefs: clon(A.prefs),
    ed: ed ? { id: ed.id, i: ed.i, f: ed.f, str: ed.str, fresh: ed.fresh, anc: ed.anc, vals: clon(ed.vals) } : null,
    padTexto: o.document.getElementById('vNum').textContent, padTitulo: o.document.getElementById('padT').textContent,
    padPos: ed ? [o.document.getElementById('pad').style.left, o.document.getElementById('pad').style.top] : null,
  };
}

function genTeclado(rnd, nCasos) {
  const casos = [];
  const TECLAS = ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '.', 'back', 'neg'];
  const fijos = [
    { abrir: [1, 0], acciones: ['7', '.', '5', 'ok'] },
    { abrir: [1, 3], acciones: ['anc:b', '3', 'ok'] },
    { abrir: [1, 1], acciones: ['f:sag', '0', '.', '3', 'ok'] },
    { abrir: [1, 0], acciones: ['f:ang', '1', '0', 'ok'] },
    { abrir: [2, 0], acciones: ['1', '.', 'back', 'back', '2', 'cancel'] },
    { abrir: [1, 2], acciones: ['curve', '4', 'ok'] },
    { abrir: [3, 0], acciones: ['neg', '1', 'ok'] },
    { abrir: [1, 0], acciones: ['th:0.25', '8', 'ok'] },
  ];
  for (let i = 0; i < nCasos; i++) {
    const id = 1 + Math.floor(rnd() * 3), lado = id === 1 ? Math.floor(rnd() * 4) : 0, acc = [];
    for (let k = 0; k < 2 + Math.floor(rnd() * 6); k++) {
      const u = rnd();
      acc.push(u < .08 ? 'anc:' + (rnd() < .5 ? 'a' : 'b') : u < .14 ? 'f:' + (id === 1 && lado === 1 ? 'sag' : 'ang') : u < .17 ? 'curve' : TECLAS[Math.floor(rnd() * TECLAS.length)]);
    }
    acc.push(rnd() < .8 ? 'ok' : 'cancel');
    fijos.push({ abrir: [id, lado], acciones: acc });
  }
  for (const c of fijos) {
    const o = crearApp({ semilla: 9 }); const A = o.app, d = o.document;
    A.openPad(c.abrir[0], c.abrir[1]);
    const pasos = [estadoApp(o)];
    for (const a of c.acciones) {
      if (a.startsWith('anc:')) d.querySelector(`[data-a="${a.slice(4)}"]`).dispatchEvent(new o.window.Event('pointerdown', { bubbles: true }));
      else if (a.startsWith('f:')) { const b = d.querySelector(`#seg [data-f="${a.slice(2)}"]`); if (b) b.dispatchEvent(new o.window.Event('pointerdown', { bubbles: true })); }
      else if (a.startsWith('th:')) d.querySelector(`[data-th="${a.slice(3).replace(/^0\.(\d)$/, '0.$10')}"]`).click();
      else if (a === 'cancel') d.getElementById('kCancel').click();
      else A.key(a);
      pasos.push(estadoApp(o));
    }
    casos.push({ abrir: c.abrir, acciones: c.acciones, pasos });
  }
  return { descripcion: 'Teclado flotante: estado después de cada acción, partiendo del plano de ejemplo', casos };
}

function genDibujo(rnd, nCasos) {
  const casos = [];
  const escenas = [{ nombre: 'ejemplo', prep: () => {} },
    { nombre: 'ejemplo-seleccion', prep: (A) => { A.selId = 1; } },
    { nombre: 'ejemplo-teclado', prep: (A) => { A.openPad(1, 1); } },
    { nombre: 'vacio', prep: (A) => { A.shapes = []; } },
    { nombre: 'ejemplo-zoom', prep: (A) => { A.zoomAt(500, 400, 3.1); } },
    { nombre: 'ejemplo-lejos', prep: (A) => { A.zoomAt(500, 400, .15); } }];
  for (let i = 0; i < nCasos; i++) { const r = mulberry32(100 + i); escenas.push({ nombre: 'aleatorio-' + i, prep: (A) => { A.shapes = Array.from({ length: 1 + Math.floor(r() * 3) }, (_, k) => A.norm(formaAleatoria(r, k + 1))); A.computeAtt(); A.fit(); } }); }
  for (const e of escenas) {
    const o = crearApp({ semilla: 4 }); const A = o.app;
    e.prep(A);
    const ops = o.grabarRender();
    casos.push({ nombre: e.nombre, estado: { shapes: clon(A.shapes), view: clon(A.view), selId: A.selId, ed: A.ed ? { id: A.ed.id, i: A.ed.i, anc: A.ed.anc } : null, W: A.W, H: A.H }, ops, labels: clon(A.labels) });
  }
  return { descripcion: 'render() completo como lista de órdenes de dibujo (métrica de texto: 0.55 × tamaño por carácter)', casos };
}

// Eventos de puntero sintéticos sobre el lienzo (escenarios de uso).
function puntero(o, tipo, { x, y, id = 1, ptype = 'pen', pressure = .5, button = 0 }) {
  const w = o.window, cv = o.document.getElementById('cv');
  const ev = new w.MouseEvent(tipo, { clientX: x, clientY: y, button, bubbles: true, cancelable: true });
  Object.defineProperty(ev, 'pointerId', { value: id }); Object.defineProperty(ev, 'pointerType', { value: ptype }); Object.defineProperty(ev, 'pressure', { value: pressure });
  cv.setPointerCapture = () => {};
  cv.dispatchEvent(ev);
}
function trazoEventos(o, tr, opc = {}) {
  puntero(o, 'pointerdown', { x: tr[0][0], y: tr[0][1], ...opc });
  for (const [x, y] of tr.slice(1)) puntero(o, 'pointermove', { x, y, ...opc });
  puntero(o, 'pointerup', { x: tr[tr.length - 1][0], y: tr[tr.length - 1][1], ...opc });
}
function genEscenarios() {
  const casos = [];
  const def = [
    ['soldar-y-T', (o) => { o.document.getElementById('new').click(); o.document.querySelector('[data-th="0.15"]').click();
      for (const vs of [[[250, 250], [600, 252], [602, 500]], [[604, 503], [260, 505]], [[258, 500], [252, 256]], [[420, 252], [420, 400]], [[600, 252], [800, 252]]]) trazoEventos(o, trazoPoligono(mulberry32(5), vs, false, 1)); }],
    ['tocar-selecciona-y-deselecciona', (o) => { puntero(o, 'pointerdown', { x: 500, y: 139 }); puntero(o, 'pointerup', { x: 501, y: 139 }); puntero(o, 'pointerdown', { x: 500, y: 139 }); puntero(o, 'pointerup', { x: 500, y: 140 }); }],
    ['tocar-cota-abre-teclado', (o) => { const L = o.app.labels[0]; puntero(o, 'pointerdown', { x: L.cx, y: L.cy }); puntero(o, 'pointerup', { x: L.cx, y: L.cy }); o.app.key('5'); o.app.key('ok'); }],
    ['deshacer-rehacer', (o) => { const d = o.document; d.getElementById('new').click(); d.getElementById('undo').click(); d.getElementById('redo').click(); d.getElementById('undo').click(); }],
    ['borrador-arrastre', (o) => { o.document.querySelector('[data-tool="erase"]').click(); trazoEventos(o, [[300, 139], [500, 139], [700, 139], [880, 300], [880, 500]]); }],
    ['pan-con-dedo', (o) => { trazoEventos(o, [[400, 400], [450, 420], [500, 440]], { ptype: 'touch', id: 2 }); }],
    ['pellizco', (o) => { puntero(o, 'pointerdown', { x: 400, y: 400, id: 3, ptype: 'touch' }); puntero(o, 'pointerdown', { x: 600, y: 400, id: 4, ptype: 'touch' }); puntero(o, 'pointermove', { x: 700, y: 400, id: 4, ptype: 'touch' }); puntero(o, 'pointerup', { x: 700, y: 400, id: 4, ptype: 'touch' }); puntero(o, 'pointerup', { x: 400, y: 400, id: 3, ptype: 'touch' }); }],
    ['palma-mientras-dibuja', (o) => { puntero(o, 'pointerdown', { x: 300, y: 600 }); puntero(o, 'pointermove', { x: 400, y: 600 }); puntero(o, 'pointerdown', { x: 500, y: 500, id: 7, ptype: 'touch' }); puntero(o, 'pointermove', { x: 600, y: 602 }); puntero(o, 'pointerup', { x: 600, y: 602 }); }],
    ['dibujar-con-dedo', (o) => { const f = o.document.getElementById('finger'); f.checked = true; f.dispatchEvent(new o.window.Event('change')); trazoEventos(o, trazoPoligono(mulberry32(8), [[250, 775], [650, 775]], false, 1), { ptype: 'touch', id: 9 }); }],
    ['arrastrar-vertice', (o) => { puntero(o, 'pointerdown', { x: 500, y: 139 }); puntero(o, 'pointerup', { x: 500, y: 139 }); const v = o.app.toS(o.app.shapes[0].pts[1]); trazoEventos(o, [[v.x, v.y], [v.x + 40, v.y + 10], [v.x + 80, v.y + 20]]); }],
    ['hoja-nueva-y-deshacer', (o) => { o.document.getElementById('new').click(); o.document.getElementById('undo').click(); }],
    ['grosor-a-seleccion', (o) => { puntero(o, 'pointerdown', { x: 500, y: 139 }); puntero(o, 'pointerup', { x: 500, y: 139 }); o.document.querySelector('[data-th="0.30"]').click(); }],
    ['teclado-fisico', (o) => { o.app.openPad(1, 0); for (const k of ['8', ',', '2', 'Backspace', '5', 'Enter']) o.window.dispatchEvent(new o.window.KeyboardEvent('keydown', { key: k })); }],
    ['ctrl-z', (o) => { o.document.getElementById('new').click(); o.window.dispatchEvent(new o.window.KeyboardEvent('keydown', { key: 'z', ctrlKey: true })); }],
  ];
  for (const [nombre, f] of def) {
    const o = crearApp({ semilla: 11 }); o.correrTemporizadores();
    f(o); o.correrTemporizadores();
    casos.push({ nombre, final: estadoApp(o) });
  }
  return { descripcion: 'Escenarios con eventos reales de puntero, botones y teclado sobre la app completa (1100×820, semilla 11)', casos };
}

// ---------- principal ----------
if (args.includes('--fuzz')) {
  const n = +opt('--fuzz', 1000), semilla = +opt('--semilla', 12345), salida = opt('--salida', 'fuzz.json');
  const rnd = mulberry32(semilla);
  const datos = { geometria: genGeometria(rnd, n).casos, reconocimiento: genReconocimiento(rnd, Math.ceil(n / 8)).casos, solver: genSolver(rnd, Math.ceil(n / 3)).casos, dxf: genDxf(rnd, Math.ceil(n / 20)).casos };
  fs.writeFileSync(salida, JSON.stringify(datos));
  console.log('fuzz', salida, Object.fromEntries(Object.entries(datos).map(([k, v]) => [k, v.length])));
} else {
  const rnd = mulberry32(20261208);
  const t = {};
  t.geometria = escribe('geometria/geometria.json', genGeometria(rnd, 300));
  t.reconocimiento = escribe('reconocimiento/reconocimiento.json', genReconocimiento(rnd, 60));
  t.solver = escribe('solver/solver.json', genSolver(rnd, 80));
  t.uniones = escribe('uniones/uniones.json', genUniones(rnd, 40));
  t.teclado = escribe('teclado/teclado.json', genTeclado(rnd, 120));
  t.dxf = escribe('dxf/dxf.json', genDxf(rnd, 40));
  t.dibujo = escribe('dibujo/dibujo.json', genDibujo(rnd, 4));
  t.escenarios = escribe('escenarios/escenarios.json', genEscenarios());
  console.log(t);
}
