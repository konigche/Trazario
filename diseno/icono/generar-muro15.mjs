// 2.11: icono «Un muro de 15» (propuesta A, aprobada por Rafael el 2026-12-10).
// Mismo trazo a mano que la app (réplica de inkPath de generar.mjs). Escribe los SVG en la carpeta dada.
// Uso: npm i perfect-freehand@1.2.2 && node diseno/icono/generar-muro15.mjs diseno/icono
import { getStroke } from 'perfect-freehand';
import fs from 'fs';
const OUT=process.argv[2];
const S=5;
const D=(a,b)=>Math.hypot(b.x-a.x,b.y-a.y);
function noise(s,seed){return Math.sin(s*1.7+seed)*.55+Math.sin(s*4.3+seed*2.1)*.3+Math.sin(s*9.1+seed*.7)*.15;}
function inkPath(P,size,seed,over){
  if(over&&P.length===2){const L=D(P[0],P[1]),o=Math.min(5*S,L*.08),ux=(P[1].x-P[0].x)/L,uy=(P[1].y-P[0].y)/L;
    P=[{x:P[0].x-ux*o,y:P[0].y-uy*o},{x:P[1].x+ux*o,y:P[1].y+uy*o}];}
  const pts=[];let acc=0;
  for(let i=0;i<P.length-1;i++){const a=P[i],b=P[i+1],L=D(a,b),k=Math.max(1,Math.ceil(L/(9*S))),nx=-(b.y-a.y)/(L||1),ny=(b.x-a.x)/(L||1);
    for(let j=(i?1:0);j<=k;j++){const t=j/k,s=(acc+L*t)/(60*S)*3,w=noise(s,seed)*.9*S;pts.push([a.x+(b.x-a.x)*t+nx*w,a.y+(b.y-a.y)*t+ny*w,.5])}acc+=L;}
  const tot=pts.length;pts.forEach((q,i)=>q[2]=.42+.28*Math.sin(Math.PI*i/(tot-1||1))+noise(i*.3,seed)*.05);
  const o=getStroke(pts,{size,thinning:.55,smoothing:.55,streamline:.15,simulatePressure:false,last:true,start:{taper:0,cap:true},end:{taper:Math.min(14*S,acc*.15)}});
  let d=`M${o[0][0].toFixed(1)} ${o[0][1].toFixed(1)}`;
  for(let i=1;i<o.length;i++)d+=`Q${o[i-1][0].toFixed(1)} ${o[i-1][1].toFixed(1)} ${((o[i-1][0]+o[i][0])/2).toFixed(1)} ${((o[i-1][1]+o[i][1])/2).toFixed(1)}`;
  return d+'Z';
}
// --- geometría (px de 1024, zona segura: círculo de radio 313 al centro) ---
const x0=262,x1=762,y0=585,y1=685;           // el muro (15 cm de grosor, dibujado grueso para que se lea chico)
const cy=500;                                 // la cota
let seed=11;const muro=[],cota=[];
const W=(P,over=true,size=26)=>muro.push(inkPath(P,size,seed+=3.7,over));
const C=(P,size=14)=>cota.push(inkPath(P,size,seed+=3.7,false));
W([{x:x0,y:y0},{x:x1,y:y0}]);W([{x:x1,y:y0},{x:x1,y:y1}]);W([{x:x1,y:y1},{x:x0,y:y1}]);W([{x:x0,y:y1},{x:x0,y:y0}]);
C([{x:x0-24,y:cy},{x:x1+24,y:cy}]);
for(const x of[x0,x1]){C([{x,y:y0-18},{x,y:cy-26}],12);C([{x:x-20,y:cy+20},{x:x+20,y:cy-20}],16);}
const hatch=(ink)=>`<pattern id="h" width="30" height="30" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><rect x="0" y="0" width="8" height="30" fill="${ink}"/></pattern>`;
const texto=(ink)=>`<text x="512" y="448" text-anchor="middle" font-family="Trazo" font-size="230" fill="${ink}" stroke="${ink}" stroke-width="7" stroke-linejoin="round">15</text>`;
const fuente=`<style>@font-face{font-family:Trazo;src:url(ArchitectsDaughter.ttf)}</style>`;
const body=(ink,rayado)=>`${rayado?`<rect x="${x0}" y="${y0}" width="${x1-x0}" height="${y1-y0}" fill="url(#h)"/>`:''}
  <g fill="${ink}">${muro.map(d=>`<path d="${d}"/>`).join('')}${cota.map(d=>`<path d="${d}"/>`).join('')}</g>${texto(ink)}`;
const svg=(bg,ink,inner)=>`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024" width="1024" height="1024"><defs>${fuente}${hatch(ink)}</defs>${bg?`<rect width="1024" height="1024" fill="${bg}"/>`:''}${inner}</svg>`;
fs.mkdirSync(OUT,{recursive:true});
fs.writeFileSync(OUT+'/muro15.svg',svg('#ffffff','#111',body('#111',true)));
fs.writeFileSync(OUT+'/muro15-primer-plano.svg',svg(null,'#111',body('#111',true)));
fs.writeFileSync(OUT+'/muro15-fondo.svg',svg('#ffffff','#111',''));
fs.writeFileSync(OUT+'/muro15-monocromo.svg',svg(null,'#000',body('#000',true)));
console.log('ok');
