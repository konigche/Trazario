// Genera el icono con el mismo trazo de app.js (réplica escalada de inkPath).
// Uso: npm i perfect-freehand@1.2.2 && node diseno/icono/generar.mjs diseno/icono
import { getStroke } from 'perfect-freehand';
import fs from 'fs';
const OUT=process.argv[2];
const S=5;                 // escala respecto al trazo de la app
const D=(a,b)=>Math.hypot(b.x-a.x,b.y-a.y);
function noise(s,seed){return Math.sin(s*1.7+seed)*.55+Math.sin(s*4.3+seed*2.1)*.3+Math.sin(s*9.1+seed*.7)*.15;}
// réplica de inkPath de app.js, escalada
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
// --- geometría del cuarto (px del icono, Y abajo) ---
const x0=336,x1=656,y0=412,y1=660,h=54,t=46;   // eje: rectángulo con lado derecho curvo
const c=y1-y0,R=(c*c/4+h*h)/(2*h),C={x:x1+h-R,y:(y0+y1)/2};
const arcPts=(r,ya,yb)=>{const a0=Math.asin((ya-C.y)/r),a1=Math.asin((yb-C.y)/r),o=[];for(let i=0;i<=40;i++){const g=a0+(a1-a0)*i/40;o.push({x:C.x+r*Math.cos(g),y:C.y+r*Math.sin(g)})}return o};
const xa=(r,y)=>C.x+Math.sqrt(r*r-(y-C.y)**2);
const ro=R+t/2,ri=R-t/2,Yo0=y0-t/2,Yo1=y1+t/2,Yi0=y0+t/2,Yi1=y1-t/2,Xo0=x0-t/2,Xi0=x0+t/2;
// muro en T desde arriba
const tx=518,tw=32,ty=558;
const outer=[{x:Xo0,y:Yo0},{x:xa(ro,Yo0),y:Yo0},...arcPts(ro,Yo0,Yo1).slice(1,-1),{x:xa(ro,Yo1),y:Yo1},{x:Xo0,y:Yo1}];
const inner=[{x:Xi0,y:Yi0},{x:xa(ri,Yi0),y:Yi0},...arcPts(ri,Yi0,Yi1).slice(1,-1),{x:xa(ri,Yi1),y:Yi1},{x:Xi0,y:Yi1}];
const ring=p=>'M'+p.map(q=>`${q.x.toFixed(1)} ${q.y.toFixed(1)}`).join('L')+'Z';
const tBand=`M${tx-tw/2} ${Yi0-2}L${tx+tw/2} ${Yi0-2}L${tx+tw/2} ${ty}L${tx-tw/2} ${ty}Z`;
const strokes=[];let seed=7;
const W=(P,over=true,size=19)=>strokes.push(inkPath(P,size,seed+=3.7,over));
// caras exteriores
W([{x:Xo0,y:Yo0},{x:xa(ro,Yo0),y:Yo0}]);W(arcPts(ro,Yo0,Yo1),false);W([{x:xa(ro,Yo1),y:Yo1},{x:Xo0,y:Yo1}]);W([{x:Xo0,y:Yo1},{x:Xo0,y:Yo0}]);
// caras interiores (cara de arriba abierta donde llega la T)
W([{x:Xi0,y:Yi0},{x:tx-tw/2,y:Yi0}],false);W([{x:tx+tw/2,y:Yi0},{x:xa(ri,Yi0),y:Yi0}],false);
W(arcPts(ri,Yi0,Yi1),false);W([{x:xa(ri,Yi1),y:Yi1},{x:Xi0,y:Yi1}]);W([{x:Xi0,y:Yi1},{x:Xi0,y:Yi0}]);
// muro en T
W([{x:tx-tw/2,y:Yi0},{x:tx-tw/2,y:ty}],false,16);W([{x:tx+tw/2,y:Yi0},{x:tx+tw/2,y:ty}],false,16);W([{x:tx-tw/2,y:ty},{x:tx+tw/2,y:ty}],true,16);
// cota superior
const dy=336,dims=[];const DW=(P,sz)=>dims.push(inkPath(P,sz,seed+=3.7,false));
DW([{x:x0-26,y:dy},{x:x1+26,y:dy}],10);
for(const x of[x0,x1]){DW([{x,y:Yo0-14},{x,y:dy-14}],9);DW([{x:x-15,y:dy+15},{x:x+15,y:dy-15}],12);}
// rejilla de puntos de la hoja
let dots='';for(let gx=128;gx<1024;gx+=128)for(let gy=128;gy<1024;gy+=128)dots+=`<rect x="${gx-5}" y="${gy-5}" width="10" height="10" rx="5"/>`;
const hatch=`<pattern id="h" width="22" height="22" patternUnits="userSpaceOnUse" patternTransform="rotate(45)"><rect width="22" height="22" fill="#fff"/><rect x="0" y="0" width="5" height="22" fill="#8a8a8a"/></pattern>`;
const body=(ink,paper,withDots,withHatch)=>`
  ${withDots?`<g fill="#d4d4d4">${dots}</g>`:''}
  ${withHatch?`<path d="${ring(outer)} ${ring(inner)}" fill="url(#h)" fill-rule="evenodd"/><path d="${tBand}" fill="url(#h)"/>`:''}
  <g fill="${ink}">${strokes.map(d=>`<path d="${d}"/>`).join('')}</g>
  <g fill="${ink==='#111'?'#4a4a4a':ink}">${dims.map(d=>`<path d="${d}"/>`).join('')}</g>`;
const svg=(bg,inner)=>`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024" width="1024" height="1024"><defs>${hatch}</defs>${bg?`<rect width="1024" height="1024" fill="${bg}"/>`:''}${inner}</svg>`;
fs.mkdirSync(OUT,{recursive:true});
fs.writeFileSync(OUT+'/icono.svg',svg('#ffffff',body('#111','#fff',true,true)));
fs.writeFileSync(OUT+'/icono-primer-plano.svg',svg(null,body('#111','#fff',false,true)));
fs.writeFileSync(OUT+'/icono-fondo.svg',svg('#ffffff',`<g fill="#d4d4d4">${dots}</g>`));
fs.writeFileSync(OUT+'/icono-monocromo.svg',svg(null,body('#000','#fff',false,false)));
console.log('ok',strokes.length,dims.length);
