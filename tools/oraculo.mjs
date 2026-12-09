// Oráculo: carga la webapp real (web/index.html + web/src/app.js) dentro de jsdom,
// sin navegador, y expone su estado y sus funciones internas para generar vectores.
// No modifica la web: solo inyecta perfect-freehand local, un Math.random con semilla,
// un contexto 2D que graba las órdenes de dibujo y un "return" con las funciones internas.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { JSDOM } from 'jsdom';
import { getStroke } from 'perfect-freehand';

const RAIZ = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

// Generador con semilla (mulberry32), el mismo que usan las pruebas de Kotlin.
export function mulberry32(a) {
  return function () {
    a |= 0; a = (a + 0x6D2B79F5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

// Métrica de texto determinista (la misma que usa el Lienzo de pruebas en Kotlin):
// ancho = número de caracteres × 0.55 × tamaño de letra.
export function anchoTexto(font, txt) {
  const m = /(\d+(?:\.\d+)?)px/.exec(font || '');
  const px = m ? parseFloat(m[1]) : 10;
  return [...txt].length * 0.55 * px;
}

const r = (v) => (typeof v === 'number' ? +v.toFixed(6) : v);

// Contexto 2D que anota cada llamada con sus argumentos y el estado de estilo relevante.
function contextoGrabador(nombre, cinta) {
  const estado = { fillStyle: '#000', strokeStyle: '#000', lineWidth: 1, font: '10px sans-serif',
    textAlign: 'start', textBaseline: 'alphabetic', lineCap: 'butt', lineJoin: 'miter' };
  const anota = (op, args) => { if (cinta.activa) cinta.ops.push([nombre, op, ...args.map(a => (a && a.__patron) ? 'patron' : r(a))]); };
  const ctx = {
    canvas: null,
    createPattern: () => ({ __patron: true }),
    measureText: (t) => ({ width: anchoTexto(estado.font, t) }),
    getImageData: () => ({ data: [] }),
  };
  for (const op of ['setTransform', 'fillRect', 'beginPath', 'moveTo', 'lineTo', 'quadraticCurveTo', 'closePath',
    'fill', 'stroke', 'arc', 'rect', 'roundRect', 'save', 'restore', 'translate', 'rotate', 'fillText',
    'setLineDash', 'drawImage', 'clearRect', 'scale']) {
    ctx[op] = (...a) => anota(op, op === 'drawImage' ? [] : a);
  }
  for (const k of Object.keys(estado)) {
    Object.defineProperty(ctx, k, {
      get: () => estado[k],
      set: (v) => { estado[k] = v; anota('set', [k, (v && v.__patron) ? 'patron' : v]); },
    });
  }
  return ctx;
}

// Expone lo que vive dentro del bloque de app.js.
const EXPONER = `
return {
  get shapes(){return shapes}, set shapes(v){shapes=v},
  get nextId(){return nextId}, set nextId(v){nextId=v},
  get selId(){return selId}, set selId(v){selId=v},
  get tool(){return tool}, set tool(v){tool=v},
  get curTh(){return curTh}, set curTh(v){curTh=v},
  get view(){return view}, set view(v){view=v},
  get prefs(){return prefs},
  get ed(){return ed},
  get labels(){return labels},
  get undoS(){return undoS}, get redoS(){return redoS},
  get W(){return W}, get H(){return H},
  get mode(){return mode},
  D,tr,rot,segN,segAB,thAt,hasWall,norm,arcInfo,segPts,dense,inPoly,areaOf,interLines,pointAt,nearOnSeg,
  offsetPoly,segLen,reversed,endDir,solveClosed,setLen,setAng,angOf,computeAtt,follow,weld,snapEnds,
  resample,pathLen,atLen,bulgeOf,smooth,splitRuns,recognize,mergeCollinear,orthoSnap,
  toS,toW,fit,zoomAt,noise,inkPath,inkPoly,hostTh,tAtt,fillShape,inkShape,patchT,drawDims,render,
  hitLabel,hitShape,erase,openPad,curVal,applyPad,bake,key,closePad,placePad,ui,buildDXF,sample,commit,changed,
};
`;

/**
 * Crea una instancia nueva de la webapp.
 * @param {object} o  ancho, alto (px CSS), semilla (Math.random), almacen (localStorage inicial)
 */
export function crearApp(o = {}) {
  const ancho = o.ancho ?? 1100, alto = o.alto ?? 820;
  const html = fs.readFileSync(path.join(RAIZ, 'web/index.html'), 'utf8').replace(/<script src="src\/app.js"><\/script>/, '');
  let src = fs.readFileSync(path.join(RAIZ, 'web/src/app.js'), 'utf8').trim();
  const imp = /import\('https:\/\/cdn\.jsdelivr\.net\/npm\/perfect-freehand@1\.2\.2\/\+esm'\)\.then\(m=>\{PF=m\.getStroke;render\(\)\}\)\.catch\(\(\)=>\{\}\);/;
  if (!imp.test(src)) throw new Error('oráculo: no encontré la carga de perfect-freehand en app.js');
  src = src.replace(imp, 'PF=__PF;');
  if (!src.startsWith('{') || !src.endsWith('}')) throw new Error('oráculo: app.js ya no es un bloque { … }');
  src = src.slice(1, -1);

  const dom = new JSDOM(html, { pretendToBeVisual: false, runScripts: 'outside-only', url: 'https://trazario.local/' });
  const w = dom.window;
  const cinta = { ops: [], activa: false };
  let nCanvas = 0;
  w.HTMLCanvasElement.prototype.getContext = function () {
    if (!this.__ctx) { this.__ctx = contextoGrabador(this.id || ('c' + (nCanvas++)), cinta); this.__ctx.canvas = this; }
    return this.__ctx;
  };
  Object.defineProperty(w, 'innerWidth', { value: ancho, configurable: true });
  Object.defineProperty(w, 'innerHeight', { value: alto, configurable: true });
  Object.defineProperty(w, 'devicePixelRatio', { value: 1, configurable: true });
  // Tamaño del teclado flotante medido en Chromium (280 × 422).
  const pad = w.document.getElementById('pad');
  Object.defineProperty(pad, 'offsetWidth', { get: () => 280 });
  Object.defineProperty(pad, 'offsetHeight', { get: () => 422 });
  const rnd = mulberry32(o.semilla ?? 1);
  w.Math.random = rnd;
  if (o.almacen) for (const [k, v] of Object.entries(o.almacen)) w.localStorage.setItem(k, v);
  // Temporizadores manuales: nada corre solo; las pruebas llaman a correrTemporizadores().
  const pendientes = [];
  w.setTimeout = (f) => { pendientes.push(f); return pendientes.length; };
  w.clearTimeout = () => {};
  w.requestAnimationFrame = (f) => { pendientes.push(f); return pendientes.length; };
  w.__PF = getStroke;
  const fabrica = w.eval(`(function(){ ${src}\n${EXPONER} })`);
  const app = fabrica();
  return {
    app, window: w, document: w.document, cinta,
    correrTemporizadores() { while (pendientes.length) pendientes.shift()(); },
    // Graba las órdenes de dibujo de un render() completo del plano.
    grabarRender() { cinta.ops = []; cinta.activa = true; app.render(); cinta.activa = false; return cinta.ops.filter(op => op[0] !== 'cv'); },
  };
}
