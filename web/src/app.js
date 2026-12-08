{
const $=id=>document.getElementById(id);
const cv=$('cv');
const ctx=cv.getContext('2d',{desynchronized:true,alpha:false})||cv.getContext('2d');
const buf=document.createElement('canvas'),bctx=buf.getContext('2d',{alpha:false});
let PF=null;
import('https://cdn.jsdelivr.net/npm/perfect-freehand@1.2.2/+esm').then(m=>{PF=m.getStroke;render()}).catch(()=>{});
const KEY='trazo-levantamiento-v1',PKEY='trazo-prefs-v1';

// ---------- estado ----------
let shapes=[],nextId=1,selId=null,tool='pen',curTh=0;
let prefs={k:50,orto:true,finger:false,anc:'a'};
let view={x:0,y:0,z:60},rv=null,W=0,H=0,dpr=1;
let undoS=[],redoS=[],labels=[];
const snap=()=>JSON.stringify(shapes);
function commit(){undoS.push(snap());if(undoS.length>100)undoS.shift();redoS=[];}
function save(){try{localStorage.setItem(KEY,JSON.stringify({shapes,nextId}))}catch(e){}}
function changed(){computeAtt();save();ui();render();}
const byId=id=>shapes.find(s=>s.id===id)||null;
const sel=()=>byId(selId);
const lerp=(a,b,t)=>a+(b-a)*t;

// ---------- geometría ----------
const D=(a,b)=>Math.hypot(b.x-a.x,b.y-a.y);
const tr=(p,dx,dy)=>({x:p.x+dx,y:p.y+dy});
const rot=(x,y,a)=>({x:x*Math.cos(a)-y*Math.sin(a),y:x*Math.sin(a)+y*Math.cos(a)});
const segN=s=>s.closed?s.pts.length:s.pts.length-1;
const segAB=(s,i)=>[s.pts[i],s.pts[(i+1)%s.pts.length],s.bulge[i]||0];
const thAt=(s,i)=>s.ths[i]||0;
const hasWall=s=>s.ths.some(t=>t>0);
function norm(s){const m=segN(s);if(!s.ths)s.ths=Array.from({length:m},()=>s.th||0);delete s.th;
  if(!s.fixed)s.fixed=s.bulge.map(()=>false);if(!s.att)s.att=[];if(s.seed==null)s.seed=Math.random()*100;return s;}
function arcInfo(a,b,bu){
  const dx=b.x-a.x,dy=b.y-a.y,c=Math.hypot(dx,dy)||1e-9,nx=-dy/c,ny=dx/c,h=bu*c/2;
  const M={x:(a.x+b.x)/2+nx*h,y:(a.y+b.y)/2+ny*h};
  const th=Math.abs(4*Math.atan(bu)),R=c/(2*Math.sin(th/2)),sg=Math.sign(bu);
  const C={x:M.x-nx*sg*R,y:M.y-ny*sg*R},a0=Math.atan2(a.y-C.y,a.x-C.x);
  const t=s=>({x:C.x+R*Math.cos(a0+s/2),y:C.y+R*Math.sin(a0+s/2)});
  return{C,R,a0,sw:D(t(-th),M)<D(t(th),M)?-th:th,M};
}
function segPts(a,b,bu,step){
  if(Math.abs(bu)<1e-6)return[a,b];
  const k=arcInfo(a,b,bu),n=Math.min(400,Math.max(6,Math.ceil(Math.abs(k.sw)*k.R/step))),o=[];
  for(let j=0;j<=n;j++){const g=k.a0+k.sw*j/n;o.push({x:k.C.x+k.R*Math.cos(g),y:k.C.y+k.R*Math.sin(g)})}
  return o;
}
function dense(p,step){const o=[];const n=segN(p);for(let i=0;i<n;i++){const[a,b,bu]=segAB(p,i);const s=segPts(a,b,bu,step);o.push(...(i?s.slice(1):s))}return o;}
function inPoly(pt,P){let c=false;for(let i=0,j=P.length-1;i<P.length;j=i++){const a=P[i],b=P[j];if(((a.y>pt.y)!==(b.y>pt.y))&&pt.x<(b.x-a.x)*(pt.y-a.y)/(b.y-a.y)+a.x)c=!c}return c;}
function areaOf(P){let s=0;for(let i=0;i<P.length;i++){const a=P[i],b=P[(i+1)%P.length];s+=a.x*b.y-b.x*a.y}return s/2;}
function interLines(p,r,q,s){const cr=r.x*s.y-r.y*s.x;if(Math.abs(cr)<1e-6)return null;const t=((q.x-p.x)*s.y-(q.y-p.y)*s.x)/cr;return{x:p.x+r.x*t,y:p.y+r.y*t};}
function pointAt(s,i,t){const[a,b,bu]=segAB(s,i);if(!bu)return{x:lerp(a.x,b.x,t),y:lerp(a.y,b.y,t)};const k=arcInfo(a,b,bu),g=k.a0+k.sw*t;return{x:k.C.x+k.R*Math.cos(g),y:k.C.y+k.R*Math.sin(g)};}
function nearOnSeg(s,i,w){ // {t,d,p}
  const[a,b,bu]=segAB(s,i);
  if(!bu){const L2=(b.x-a.x)**2+(b.y-a.y)**2||1e-12;let t=((w.x-a.x)*(b.x-a.x)+(w.y-a.y)*(b.y-a.y))/L2;t=Math.max(0,Math.min(1,t));const p={x:lerp(a.x,b.x,t),y:lerp(a.y,b.y,t)};return{t,d:D(p,w),p};}
  const k=arcInfo(a,b,bu);let g=Math.atan2(w.y-k.C.y,w.x-k.C.x)-k.a0;
  while(g*Math.sign(k.sw)<0)g+=2*Math.PI*Math.sign(k.sw);while(Math.abs(g)>2*Math.PI)g-=2*Math.PI*Math.sign(g);
  let t=g/k.sw;if(t>1){const e1=pointAt(s,i,1),e0=pointAt(s,i,0);t=D(e1,w)<D(e0,w)?1:0}
  const p=pointAt(s,i,t);return{t,d:D(p,w),p};
}
function offsetPoly(sh,side){
  const P=sh.pts,n=P.length,m=segN(sh),S=[];
  for(let i=0;i<m;i++){const[a,b,bu]=segAB(sh,i),d=side*thAt(sh,i)/2;const c=D(a,b)||1e-9,ux=(b.x-a.x)/c,uy=(b.y-a.y)/c,h=2*Math.atan(bu);
    const ts=rot(ux,uy,h),te=rot(ux,uy,-h);
    S.push({a:{x:a.x-ts.y*d,y:a.y+ts.x*d},b:{x:b.x-te.y*d,y:b.y+te.x*d},ts,te,bu,d});}
  const V=[];
  for(let k=0;k<n;k++){
    if(!sh.closed&&k===0){V.push(S[0].a);continue}
    if(!sh.closed&&k===n-1){V.push(S[m-1].b);continue}
    const pr=S[(k-1+m)%m],nx=S[k];let q=interLines(pr.b,pr.te,nx.a,nx.ts);
    if(!q||D(q,P[k])>4*Math.max(Math.abs(pr.d),Math.abs(nx.d))+1e-3)q={x:(pr.b.x+nx.a.x)/2,y:(pr.b.y+nx.a.y)/2};
    V.push(q);}
  return{pts:V,bulge:S.map(s=>s.bu),closed:sh.closed};
}
const segLen=(s,i)=>{const[a,b]=segAB(s,i);return D(a,b)};
function reversed(s){return{...s,pts:[...s.pts].reverse(),bulge:[...s.bulge].reverse().map(b=>-b),ths:[...s.ths].reverse(),fixed:[...s.fixed].reverse(),att:[]};}
function endDir(s,end){ // dirección desde el extremo hacia el cuerpo del trazo
  const n=s.pts.length,i=end?n-2:0,[a,b,bu]=segAB(s,i),P=segPts(a,b,bu,.02),q=end?P[P.length-1]:P[0],r=end?P[P.length-2]:P[1],c=D(q,r)||1e-9;
  return{x:(r.x-q.x)/c,y:(r.y-q.y)/c};
}

// ---------- medidas: solver con ancla ----------
function solveClosed(sh,i,ch,av){
  const m=segN(sh),l0=[],u=[];
  for(let j=0;j<m;j++){const[a,b]=segAB(sh,j),c=D(a,b);l0.push(c);u.push(c>1e-9?{x:(b.x-a.x)/c,y:(b.y-a.y)/c}:{x:1,y:0})}
  const l=l0.slice();if(ch.L!=null)l[i]=ch.L;if(ch.u)u[i]=ch.u;
  const tryFree=free=>{let rx=0,ry=0;for(let j=0;j<m;j++){rx+=l[j]*u[j].x;ry+=l[j]*u[j].y}
    let a11=1e-9,a12=0,a22=1e-9;for(const j of free){a11+=u[j].x*u[j].x;a12+=u[j].x*u[j].y;a22+=u[j].y*u[j].y}
    const det=a11*a22-a12*a12;if(det<1e-15)return null;
    const mx=(a22*rx-a12*ry)/det,my=(-a12*rx+a11*ry)/det,d=l.slice();
    for(const j of free)d[j]=l[j]-(u[j].x*mx+u[j].y*my);
    let ex=0,ey=0;for(let j=0;j<m;j++){ex+=d[j]*u[j].x;ey+=d[j]*u[j].y}
    if(Math.hypot(ex,ey)>1e-5||free.some(j=>d[j]<.005))return null;return d;};
  const others=[...Array(m).keys()].filter(j=>j!==i);
  let d=tryFree(others.filter(j=>!sh.fixed[j]))||tryFree(others);
  if(!d)return false;
  const P=sh.pts.slice();let p=P[av];
  for(let k=0;k<m-1;k++){const j=(av+k)%m,q={x:p.x+d[j]*u[j].x,y:p.y+d[j]*u[j].y};P[(j+1)%m]=q;p=q}
  sh.pts=P;for(const j of others)if(Math.abs(d[j]-l0[j])>1e-3)sh.fixed[j]=false;
  return true;
}
function setLen(sh,i,L,anc){
  const[a,b]=segAB(sh,i),c=D(a,b)||1e-9,ux=(b.x-a.x)/c,uy=(b.y-a.y)/c,n=sh.pts.length;
  if(sh.closed){if(solveClosed(sh,i,{L},anc==='b'?(i+1)%n:i))return;
    // respaldo: estirar en esa dirección
    const dx=ux*(L-c),dy=uy*(L-c),bi=(i+1)%n;sh.pts=sh.pts.map((v,k)=>k!==i&&(k===bi||(v.x-a.x)*ux+(v.y-a.y)*uy>=c-1e-3)?tr(v,dx,dy):v);return}
  if(anc==='b'){for(let k=0;k<=i;k++)sh.pts[k]=tr(sh.pts[k],-ux*(L-c),-uy*(L-c))}
  else for(let k=i+1;k<n;k++)sh.pts[k]=tr(sh.pts[k],ux*(L-c),uy*(L-c));
}
function setAng(sh,i,deg,anc){
  const[a,b]=segAB(sh,i),c=D(a,b),g=deg*Math.PI/180,u={x:Math.cos(g),y:-Math.sin(g)},n=sh.pts.length;
  if(sh.closed){solveClosed(sh,i,{u},anc==='b'?(i+1)%n:i);return}
  if(anc==='b'){const na={x:b.x-u.x*c,y:b.y-u.y*c},dx=na.x-a.x,dy=na.y-a.y;for(let k=0;k<=i;k++)sh.pts[k]=tr(sh.pts[k],dx,dy)}
  else{const nb={x:a.x+u.x*c,y:a.y+u.y*c},dx=nb.x-b.x,dy=nb.y-b.y;for(let k=i+1;k<n;k++)sh.pts[k]=tr(sh.pts[k],dx,dy)}
}
const angOf=(sh,i)=>{const[a,b]=segAB(sh,i);let g=Math.atan2(-(b.y-a.y),b.x-a.x)*180/Math.PI;return g<0?g+360:g;};

// ---------- uniones: soldar y muros en T ----------
function computeAtt(){
  for(const s of shapes){s.att=[];if(s.closed)continue;
    for(const end of[0,1]){const E=end?s.pts[s.pts.length-1]:s.pts[0];let found=null;
      for(const h of shapes){if(h===s)continue;
        const v=h.pts.findIndex(q=>D(q,E)<1e-4);if(v>=0){found={end,host:h.id,v};break}
        for(let j=0;j<segN(h);j++){const r=nearOnSeg(h,j,E);if(r.d<1e-4&&r.t>1e-4&&r.t<1-1e-4){found={end,host:h.id,seg:j,t:r.t};break}}
        if(found)break}
      if(found)s.att.push(found)}}
}
function follow(ids,depth=0){
  if(depth>6)return;const moved=new Set();
  for(const s of shapes){if(ids.has(s.id))continue;
    for(const a of s.att||[]){if(!ids.has(a.host))continue;const h=byId(a.host);if(!h)continue;
      const E=a.end?s.pts[s.pts.length-1]:s.pts[0],T=a.v!=null?h.pts[a.v]:a.seg<segN(h)?nearOnSeg(h,a.seg,E).p:null;if(!T)continue;
      const dx=T.x-E.x,dy=T.y-E.y;
      if(Math.hypot(dx,dy)>1e-9){s.pts=s.pts.map(p=>tr(p,dx,dy));moved.add(s.id)}break}}
  if(moved.size)follow(new Set([...ids,...moved]),depth+1);
}
function weld(sh){
  let cur=sh;const tol=1e-6;
  for(let pass=0;pass<2&&!cur.closed;pass++){
    let hit=false;
    for(const o of shapes){if(o===cur||o.closed)continue;
      const cs=cur.pts[0],ce=cur.pts[cur.pts.length-1],os=o.pts[0],oe=o.pts[o.pts.length-1];let A=null,B=null;
      if(D(ce,os)<tol){A=cur;B=o}else if(D(ce,oe)<tol){A=cur;B=reversed(o)}else if(D(cs,oe)<tol){A=o;B=cur}else if(D(cs,os)<tol){A=reversed(o);B=cur}
      if(!A)continue;
      cur={id:o.id,seed:o.seed,closed:false,pts:[...A.pts,...B.pts.slice(1)],bulge:[...A.bulge,...B.bulge],ths:[...A.ths,...B.ths],fixed:[...A.fixed,...B.fixed],att:[]};
      shapes=shapes.filter(x=>x!==o);hit=true;break}
    if(!hit)break}
  if(!cur.closed&&cur.pts.length>3&&D(cur.pts[0],cur.pts[cur.pts.length-1])<tol){cur.pts.pop();cur.closed=true}
  return cur;
}
function snapEnds(sh){ // a vértices; si no, sobre un lado (unión en T)
  if(sh.closed)return;const tol=22/view.z;
  for(const e of[0,1]){const idx=e?sh.pts.length-1:0,E=sh.pts[idx];let best=null,bd=tol;
    for(const o of shapes)for(const v of o.pts){const d=D(v,E);if(d<bd){bd=d;best=v}}
    if(!best){bd=tol*.8;for(const o of shapes)for(let j=0;j<segN(o);j++){const r=nearOnSeg(o,j,E);if(r.d<bd){bd=r.d;best=r.p}}}
    if(!best)continue;
    if(e===0){const dx=best.x-E.x,dy=best.y-E.y;sh.pts=sh.pts.map(v=>tr(v,dx,dy))}else sh.pts[idx]={...best}}
  if(!sh.closed&&sh.pts.length>3&&D(sh.pts[0],sh.pts[sh.pts.length-1])<1e-6){sh.pts.pop();sh.closed=true}
}

// ---------- reconocimiento del trazo ----------
function resample(p,S){const o=[p[0]];let acc=0;for(let i=1;i<p.length;i++){let a=p[i-1],b=p[i],d=D(a,b);
  while(acc+d>=S&&d>0){const t=(S-acc)/d,q={x:a.x+(b.x-a.x)*t,y:a.y+(b.y-a.y)*t};o.push(q);a=q;d=D(a,b);acc=0}acc+=d}
  if(D(o[o.length-1],p[p.length-1])>S*.3)o.push(p[p.length-1]);return o;}
function pathLen(p){let s=0;for(let i=1;i<p.length;i++)s+=D(p[i-1],p[i]);return s;}
function atLen(p,L){let s=0;for(let i=1;i<p.length;i++){const d=D(p[i-1],p[i]);if(s+d>=L){const t=(L-s)/(d||1);return{x:p[i-1].x+(p[i].x-p[i-1].x)*t,y:p[i-1].y+(p[i].y-p[i-1].y)*t}}s+=d}return p[p.length-1];}
function bulgeOf(sub){const a=sub[0],b=sub[sub.length-1],c=D(a,b)||1e-9,m=atLen(sub,pathLen(sub)/2);
  const h=((m.x-(a.x+b.x)/2)*-(b.y-a.y)+(m.y-(a.y+b.y)/2)*(b.x-a.x))/c;return{h,bu:h/(c/2),c};}
function smooth(p){if(p.length<5)return p;const o=[p[0]];for(let i=1;i<p.length-1;i++){const a=p[i-1],b=p[i],c=p[i+1];o.push({x:(a.x+2*b.x+c.x)/4,y:(a.y+2*b.y+c.y)/4})}o.push(p[p.length-1]);return o;}
function splitRuns(p,i0,i1,tau,minRun){
  if(i1-i0<2*minRun)return[];const w=3,cl=[];
  for(let i=i0;i<=i1;i++){const a=p[Math.max(i0,i-w)],b=p[i],c=p[Math.min(i1,i+w)];if(a===b||b===c){cl.push(null);continue}
    let t=Math.atan2(c.y-b.y,c.x-b.x)-Math.atan2(b.y-a.y,b.x-a.x);while(t>Math.PI)t-=2*Math.PI;while(t<-Math.PI)t+=2*Math.PI;cl.push(Math.abs(t)<tau?0:Math.sign(t))}
  for(let k=0;k<cl.length;k++)if(cl[k]===null)cl[k]=cl[k?k-1:1]??0;
  let R=[];for(let k=0;k<cl.length;k++){const l=R[R.length-1];if(l&&l.c===cl[k])l.e=k;else R.push({c:cl[k],s:k,e:k})}
  let ch=true;while(ch&&R.length>1){ch=false;for(let k=0;k<R.length;k++){if(R[k].e-R[k].s<minRun){const nb=k?k-1:1;R[nb].s=Math.min(R[nb].s,R[k].s);R[nb].e=Math.max(R[nb].e,R[k].e);R.splice(k,1);
      for(let j=1;j<R.length;j++)if(R[j].c===R[j-1].c){R[j-1].e=R[j].e;R.splice(j,1);j--}ch=true;break}}}
  return R.slice(1).map(r=>i0+r.s);
}
function recognize(rawS){
  const k=prefs.k/100;
  const pS=[rawS[0]];for(const q of rawS)if(D(q,pS[pS.length-1])>1.2)pS.push(q);
  if(pS.length<2)return null;
  const raw=pS.map(toW),tl=pathLen(raw),px=1/view.z;if(tl<10*px)return null;
  const S=Math.max(tl/lerp(130,55,k),2.5*px),p=smooth(resample(raw,S)),n=p.length,w=3;
  let cs=[0];
  if(n>2*w+2){const st=[];for(let i=w;i<n-w;i++)st[i]=D(p[i-w],p[i+w]);const thr=lerp(.9,.8,k)*2*w*S;
    for(let i=w;i<n-w;i++){if(st[i]<thr){let mi=i,mv=st[i];while(i<n-w&&st[i]<thr){if(st[i]<mv){mv=st[i];mi=i}i++}if(mi>w&&mi<n-1-w)cs.push(mi)}}}
  cs.push(n-1);
  const tau=lerp(.1,.17,k),minRun=Math.round(lerp(3,6,k)),idx=[0];
  for(let j=0;j<cs.length-1;j++){idx.push(...splitRuns(p,cs[j],cs[j+1],tau,minRun));idx.push(cs[j+1]);}
  const closeD=Math.max(lerp(18,34,k)*px,tl*lerp(.04,.08,k));
  if(D(p[0],p[n-1])<closeD&&tl>60*px&&idx.length<4){const h=n>>1;return{pts:[p[0],p[h]],bulge:[bulgeOf(p.slice(0,h+1)).bu,bulgeOf(p.slice(h)).bu],closed:true};}
  const lineTol=lerp(.025,.07,k),linePx=lerp(3,7,k)*px;
  let V=[],B=[];
  for(let j=0;j<idx.length-1;j++){const sub=p.slice(idx[j],idx[j+1]+1),r=bulgeOf(sub);V.push(p[idx[j]]);B.push(Math.abs(r.h)<Math.max(lineTol*r.c,linePx)?0:r.bu);}
  V.push(p[n-1]);
  const hook=Math.max(14*px,tl*lerp(.02,.045,k));
  if(V.length>3&&D(V[0],V[1])<hook){V.shift();B.shift()}
  if(V.length>3&&D(V[V.length-1],V[V.length-2])<hook){V.pop();B.pop()}
  const closed=D(V[0],V[V.length-1])<closeD&&tl>60*px&&V.length>3;
  if(closed)V.pop();
  const sh={pts:V,bulge:B,closed};
  mergeCollinear(sh,lerp(.05,.2,k));
  if(prefs.orto)orthoSnap(sh,lerp(.07,.2,k));
  return sh;
}
function mergeCollinear(sh,tol){
  let again=true;
  while(again&&sh.pts.length>(sh.closed?3:2)){again=false;const n=sh.pts.length;
    for(let k=sh.closed?0:1;k<(sh.closed?n:n-1);k++){const ip=(k-1+n)%n;
      if((sh.bulge[ip]||0)||(sh.bulge[k]||0))continue;
      const a=sh.pts[ip],b=sh.pts[k],c=sh.pts[(k+1)%n];
      const g1=Math.atan2(b.y-a.y,b.x-a.x),g2=Math.atan2(c.y-b.y,c.x-b.x);let dg=Math.abs(g2-g1);if(dg>Math.PI)dg=2*Math.PI-dg;
      if(dg<tol){sh.pts.splice(k,1);sh.bulge.splice(k,1);again=true;break}}}
}
function orthoSnap(sh,tol){
  const m=segN(sh);
  for(let i=0;i<m;i++){if(sh.closed&&i===m-1)break;if(sh.bulge[i])continue;
    const[a,b]=segAB(sh,i),g=Math.atan2(b.y-a.y,b.x-a.x),q=Math.round(g/(Math.PI/2))*(Math.PI/2);
    if(Math.abs(g-q)<tol){const c=D(a,b),dx=a.x+Math.cos(q)*c-b.x,dy=a.y+Math.sin(q)*c-b.y;for(let k=i+1;k<sh.pts.length;k++)sh.pts[k]=tr(sh.pts[k],dx,dy)}}
}

// ---------- vista ----------
const toS=p=>({x:p.x*view.z+view.x,y:p.y*view.z+view.y});
const toW=p=>({x:(p.x-view.x)/view.z,y:(p.y-view.y)/view.z});
function resize(){dpr=window.devicePixelRatio||1;W=innerWidth;H=innerHeight;
  for(const c of[cv,buf]){c.width=Math.round(W*dpr);c.height=Math.round(H*dpr)}cv.style.width=W+'px';cv.style.height=H+'px';render();}
function fit(){if(!shapes.length){view={x:W/2,y:H/2,z:60};render();return}
  let x0=1e9,y0=1e9,x1=-1e9,y1=-1e9;for(const s of shapes)for(const p of dense(s,.1)){x0=Math.min(x0,p.x);y0=Math.min(y0,p.y);x1=Math.max(x1,p.x);y1=Math.max(y1,p.y)}
  const t=W<=820?130:84,b=76,z=Math.min((W-170)/Math.max(x1-x0,.5),(H-t-b-110)/Math.max(y1-y0,.5),400);
  view={z,x:W/2-(x0+x1)/2*z,y:(t+H-b)/2-(y0+y1)/2*z};render();}
function zoomAt(px,py,f){const z=Math.min(Math.max(view.z*f,3),2000);view.x=px-(px-view.x)*z/view.z;view.y=py-(py-view.y)*z/view.z;view.z=z;}

// ---------- dibujo ----------
const hatch=(()=>{const c=document.createElement('canvas');c.width=c.height=9;const g=c.getContext('2d');g.fillStyle='#fff';g.fillRect(0,0,9,9);g.strokeStyle='#8a8a8a';g.lineWidth=1;g.beginPath();g.moveTo(0,9);g.lineTo(9,0);g.moveTo(-2,2);g.lineTo(2,-2);g.moveTo(7,11);g.lineTo(11,7);g.stroke();return c})();
let hatchPat=null;
function fillOutline(c,o){if(o.length<3)return;c.beginPath();c.moveTo(o[0][0],o[0][1]);
  for(let i=1;i<o.length;i++)c.quadraticCurveTo(o[i-1][0],o[i-1][1],(o[i-1][0]+o[i][0])/2,(o[i-1][1]+o[i][1])/2);c.closePath();c.fill();}
function noise(s,seed){return Math.sin(s*1.7+seed)*.55+Math.sin(s*4.3+seed*2.1)*.3+Math.sin(s*9.1+seed*.7)*.15;}
function inkPath(c,P,size,seed,over){
  if(P.length<2)return;
  if(over&&P.length===2){const L=D(P[0],P[1]),o=Math.min(5,L*.08),ux=(P[1].x-P[0].x)/(L||1),uy=(P[1].y-P[0].y)/(L||1);
    P=[{x:P[0].x-ux*o,y:P[0].y-uy*o},{x:P[1].x+ux*o,y:P[1].y+uy*o}];}
  const pts=[];let acc=0;
  for(let i=0;i<P.length-1;i++){const a=P[i],b=P[i+1],L=D(a,b),k=Math.max(1,Math.ceil(L/9)),nx=-(b.y-a.y)/(L||1),ny=(b.x-a.x)/(L||1);
    for(let j=(i?1:0);j<=k;j++){const t=j/k,s=(acc+L*t)/view.z*3,w=noise(s,seed)*.9;pts.push([a.x+(b.x-a.x)*t+nx*w,a.y+(b.y-a.y)*t+ny*w,.5])}acc+=L;}
  const tot=pts.length;pts.forEach((q,i)=>q[2]=.42+.28*Math.sin(Math.PI*i/(tot-1||1))+noise(i*.3,seed)*.05);
  if(PF)fillOutline(c,PF(pts,{size,thinning:.55,smoothing:.55,streamline:.15,simulatePressure:false,last:true,start:{taper:0,cap:true},end:{taper:Math.min(14,acc*.15)}}));
  else{c.lineWidth=size*.8;c.lineCap='round';c.lineJoin='round';c.beginPath();c.moveTo(pts[0][0],pts[0][1]);for(const q of pts)c.lineTo(q[0],q[1]);c.stroke();}
}
function inkPoly(c,p,size,seed){const m=segN(p);for(let i=0;i<m;i++){const[a,b,bu]=segAB(p,i);inkPath(c,segPts(a,b,bu,4/view.z).map(toS),size,seed+i*3.7,!bu)}}
const hostTh=a=>{const h=byId(a.host);if(!h)return 0;if(a.seg!=null)return thAt(h,a.seg);const m=segN(h);return Math.max(thAt(h,a.v)||0,thAt(h,(a.v-1+m)%m)||0)};
const tAtt=(s,end)=>(s.att||[]).find(a=>a.end===end&&hostTh(a)>0);
function fillShape(c,s){
  if(!hasWall(s))return;
  const L=offsetPoly(s,1),R=offsetPoly(s,-1),dl=dense(L,3/view.z).map(toS),dr=dense(R,3/view.z).map(toS);
  c.fillStyle=hatchPat;c.beginPath();
  if(s.closed){for(const ring of[dl,dr]){ring.forEach((q,i)=>i?c.lineTo(q.x,q.y):c.moveTo(q.x,q.y));c.closePath()}c.fill('evenodd')}
  else{[...dl,...dr.reverse()].forEach((q,i)=>i?c.lineTo(q.x,q.y):c.moveTo(q.x,q.y));c.closePath();c.fill()}
}
function inkShape(c,s){
  c.fillStyle='#111';c.strokeStyle='#111';
  if(!hasWall(s)){inkPoly(c,s,3,s.seed);return}
  const L=offsetPoly(s,1),R=offsetPoly(s,-1);inkPoly(c,L,2.6,s.seed);inkPoly(c,R,2.6,s.seed+11);
  if(!s.closed){const n=s.pts.length-1;
    if(thAt(s,0)&&!tAtt(s,0))inkPath(c,[toS(L.pts[0]),toS(R.pts[0])],2.4,s.seed+5,true);
    if(thAt(s,n-1)&&!tAtt(s,1))inkPath(c,[toS(L.pts[n]),toS(R.pts[n])],2.4,s.seed+7,true)}
}
function patchT(c,s){ // limpia la unión en T: abre la cara del muro anfitrión
  for(const end of[0,1]){const a=tAtt(s,end);if(!a)continue;const hth=hostTh(a),sth=end?thAt(s,segN(s)-1):thAt(s,0);if(!sth)continue;
    const E=end?s.pts[s.pts.length-1]:s.pts[0],u=endDir(s,end),nx=-u.y,ny=u.x,hw=sth/2-.6/view.z,dd=hth/2+1.6/view.z;
    const Q=[{x:E.x+nx*hw,y:E.y+ny*hw},{x:E.x+nx*hw+u.x*dd,y:E.y+ny*hw+u.y*dd},{x:E.x-nx*hw+u.x*dd,y:E.y-ny*hw+u.y*dd},{x:E.x-nx*hw,y:E.y-ny*hw}].map(toS);
    c.fillStyle=hatchPat;c.beginPath();Q.forEach((q,i)=>i?c.lineTo(q.x,q.y):c.moveTo(q.x,q.y));c.closePath();c.fill();}
}
function drawDims(c,s){
  const m=segN(s),P=s.closed?dense(s,.05):null,font='"Architects Daughter",cursive';
  for(let i=0;i<m;i++){
    const[a,b,bu]=segAB(s,i),A=toS(a),B=toS(b),L=D(A,B);if(L<30)continue;
    const ux=(B.x-A.x)/L,uy=(B.y-A.y)/L;let nx=-uy,ny=ux,mid;
    if(bu){const k=arcInfo(a,b,bu);mid=toS(k.M);const r=Math.hypot(mid.x-(A.x+B.x)/2,mid.y-(A.y+B.y)/2)||1;nx=(mid.x-(A.x+B.x)/2)/r;ny=(mid.y-(A.y+B.y)/2)/r}
    else{mid={x:(A.x+B.x)/2,y:(A.y+B.y)/2};if(P&&inPoly(toW({x:mid.x+nx*4,y:mid.y+ny*4}),P)){nx=-nx;ny=-ny}}
    const tw0=thAt(s,i)*view.z/2,off=tw0+(bu?14:20),act=ed&&ed.id===s.id&&ed.i===i;
    c.strokeStyle=act?'#000':'#555';c.lineWidth=act?1.6:1;c.beginPath();
    if(!bu){const g=tw0+4,e=off+5;
      c.moveTo(A.x+nx*g,A.y+ny*g);c.lineTo(A.x+nx*e,A.y+ny*e);c.moveTo(B.x+nx*g,B.y+ny*g);c.lineTo(B.x+nx*e,B.y+ny*e);
      const p1={x:A.x+nx*off,y:A.y+ny*off},p2={x:B.x+nx*off,y:B.y+ny*off};c.moveTo(p1.x-ux*6,p1.y-uy*6);c.lineTo(p2.x+ux*6,p2.y+uy*6);
      for(const q of[p1,p2]){c.moveTo(q.x-4*(ux+nx),q.y-4*(uy+ny));c.lineTo(q.x+4*(ux+nx),q.y+4*(uy+ny))}}
    c.stroke();
    const v=D(a,b),txt=bu?`⌒ ${v.toFixed(2)}  R ${arcInfo(a,b,bu).R.toFixed(2)}`:(s.fixed[i]?'':'~')+v.toFixed(2);
    let ang=Math.atan2(uy,ux);if(ang>Math.PI/2-1e-3)ang-=Math.PI;else if(ang<=-Math.PI/2)ang+=Math.PI;
    const cx=mid.x+nx*(off+11),cy=mid.y+ny*(off+11);
    c.save();c.translate(cx,cy);c.rotate(ang);c.font=`${s.fixed[i]?700:400} 16px ${font}`;const tw=c.measureText(txt).width;
    if(act){c.fillStyle='#000';c.beginPath();c.roundRect?c.roundRect(-tw/2-7,-13,tw+14,26,7):c.rect(-tw/2-7,-13,tw+14,26);c.fill();c.fillStyle='#fff'}
    else{c.fillStyle='rgba(255,255,255,.88)';c.fillRect(-tw/2-4,-11,tw+8,22);c.fillStyle=s.fixed[i]?'#000':'#666'}
    c.textAlign='center';c.textBaseline='middle';c.fillText(txt,0,1);c.restore();
    labels.push({cx,cy,ang,w:Math.max(tw+16,48),h:36,id:s.id,i,nx,ny});
  }
  if(s.closed&&P){const ar=Math.abs(areaOf(P));let gx=0,gy=0;P.forEach(q=>{gx+=q.x;gy+=q.y});const g=toS({x:gx/P.length,y:gy/P.length});
    if(ar*view.z*view.z>6000){c.font=`15px ${font}`;c.fillStyle='#444';c.textAlign='center';c.textBaseline='middle';c.fillText(`${ar.toFixed(2)} m²`,g.x,g.y)}}
}
function render(){
  const c=bctx;c.setTransform(dpr,0,0,dpr,0,0);c.fillStyle='#fff';c.fillRect(0,0,W,H);if(!hatchPat)hatchPat=c.createPattern(hatch,'repeat');
  const step=view.z>=25?1:5,gp=step*view.z;c.fillStyle='#cfcfcf';
  for(let x=((view.x%gp)+gp)%gp;x<W;x+=gp)for(let y=((view.y%gp)+gp)%gp;y<H;y+=gp)c.fillRect(x-1,y-1,2,2);
  labels=[];
  for(const s of shapes)fillShape(c,s);
  for(const s of shapes)inkShape(c,s);
  for(const s of shapes)if(!s.closed)patchT(c,s);
  if(ed){const s=byId(ed.id);if(s){const[a,b,bu]=segAB(s,ed.i);const P=segPts(a,b,bu,3/view.z).map(toS);c.strokeStyle='rgba(0,0,0,.16)';c.lineWidth=12+thAt(s,ed.i)*view.z;c.lineCap='round';c.beginPath();P.forEach((q,i)=>i?c.lineTo(q.x,q.y):c.moveTo(q.x,q.y));c.stroke()}}
  for(const s of shapes)drawDims(c,s);
  const sh=sel();
  if(sh&&!ed){c.strokeStyle='#000';c.lineWidth=1;c.setLineDash([5,5]);c.beginPath();dense(sh,3/view.z).map(toS).forEach((q,i)=>i?c.lineTo(q.x,q.y):c.moveTo(q.x,q.y));if(sh.closed)c.closePath();c.stroke();c.setLineDash([]);
    for(const v of sh.pts){const q=toS(v);c.beginPath();c.arc(q.x,q.y,7,0,7);c.fillStyle='#fff';c.fill();c.lineWidth=2;c.stroke()}}
  if(ed){const s=byId(ed.id);if(s){const[a,b]=segAB(s,ed.i),F=toS(ed.anc==='b'?b:a),M=toS(ed.anc==='b'?a:b);
    c.fillStyle='#000';c.beginPath();c.moveTo(F.x,F.y-9);c.lineTo(F.x+9,F.y);c.lineTo(F.x,F.y+9);c.lineTo(F.x-9,F.y);c.closePath();c.fill();
    c.beginPath();c.arc(M.x,M.y,7,0,7);c.fillStyle='#fff';c.fill();c.lineWidth=2;c.strokeStyle='#000';c.stroke()}}
  c.fillStyle='#111';const bx=16,by=H-22;c.fillRect(bx,by,gp,2.5);c.fillRect(bx,by-6,2,10);c.fillRect(bx+gp-2,by-6,2,10);
  c.font='600 12px system-ui,sans-serif';c.textAlign='left';c.textBaseline='alphabetic';c.fillText(step+' m',bx+gp+6,by+4);
  if(!shapes.length){c.textAlign='center';c.fillStyle='#8a8a8a';c.font='24px "Architects Daughter",cursive';
    c.fillText('Dibuja un muro o un cuarto con el lápiz',W/2,H/2-10);c.font='16px "Architects Daughter",cursive';c.fillText('Al soltar se vuelve polígono · toca una cota para escribir la medida',W/2,H/2+22)}
  rv={...view};blit();
}
function blit(){
  ctx.setTransform(1,0,0,1,0,0);
  if(!rv||(rv.x===view.x&&rv.y===view.y&&rv.z===view.z)){ctx.drawImage(buf,0,0);return}
  const k=view.z/rv.z;ctx.fillStyle='#fff';ctx.fillRect(0,0,cv.width,cv.height);
  ctx.setTransform(k,0,0,k,(view.x-rv.x*k)*dpr,(view.y-rv.y*k)*dpr);ctx.drawImage(buf,0,0);ctx.setTransform(1,0,0,1,0,0);
}
let gRaf=0,gT=0;
function gesture(){if(!gRaf)gRaf=requestAnimationFrame(()=>{gRaf=0;blit()});clearTimeout(gT);gT=setTimeout(()=>{if(!ptrs.size)render()},180)}

// ---------- entrada ----------
const ptrs=new Map();let mode=null,stroke=null,penP=false,last=null,pinch=null,dragI=-1,downAt=null,erased=false;
const hasRaw='onpointerrawupdate' in window;
function hitLabel(x,y){for(let k=labels.length-1;k>=0;k--){const L=labels[k],dx=x-L.cx,dy=y-L.cy,lx=dx*Math.cos(-L.ang)-dy*Math.sin(-L.ang),ly=dx*Math.sin(-L.ang)+dy*Math.cos(-L.ang);if(Math.abs(lx)<L.w/2&&Math.abs(ly)<L.h/2)return L}return null;}
function hitShape(x,y){const w=toW({x,y}),tol=16/view.z;let best=null,bd=tol;
  for(const s of shapes)for(let j=0;j<segN(s);j++){const d=nearOnSeg(s,j,w).d-thAt(s,j)/2;if(d<bd){bd=d;best=s}}
  return best;}
const pos=e=>({x:e.clientX,y:e.clientY});
function inkTo(q){
  const a=stroke[stroke.length-1];stroke.push(q);
  ctx.setTransform(dpr,0,0,dpr,0,0);ctx.strokeStyle='#111';ctx.lineCap='round';ctx.lineWidth=1.3+q.p*2.2;
  ctx.beginPath();ctx.moveTo(a.x,a.y);ctx.lineTo(q.x,q.y);ctx.stroke();
}
function erase(p){const s=hitShape(p.x,p.y);if(s){if(!erased){commit();erased=true}shapes=shapes.filter(q=>q!==s);if(selId===s.id)selId=null;changed()}}
cv.addEventListener('contextmenu',e=>e.preventDefault());
cv.addEventListener('pointerdown',e=>{
  const p=pos(e),touch=e.pointerType==='touch';
  if(touch&&mode==='draw'&&penP)return;
  if(!$('pop').hidden){$('pop').hidden=true;return}
  cv.setPointerCapture(e.pointerId);ptrs.set(e.pointerId,p);
  if(ptrs.size===2&&touch){if(mode==='draw'){stroke=null;blit()}mode='pinch';const[a,b]=[...ptrs.values()];pinch={d:D(a,b),m:{x:(a.x+b.x)/2,y:(a.y+b.y)/2},v:{...view}};return}
  if(tool==='pan'||e.button===1||e.button===2||(touch&&!prefs.finger)){mode='pan';last=p;return}
  if(tool==='erase'){mode='erase';erased=false;erase(p);return}
  const L=hitLabel(p.x,p.y);if(L){mode=null;openPad(L.id,L.i);return}
  if(ed)closePad(true);
  const s=sel();if(s){const w=toW(p);const vi=s.pts.findIndex(v=>D(v,w)<16/view.z);if(vi>=0){commit();mode='drag';dragI=vi;return}}
  mode='draw';penP=e.pointerType==='pen';downAt={p,t:performance.now()};stroke=[{x:p.x,y:p.y,p:penP?e.pressure||.5:.5}];
});
function onDrawMove(e){
  if(mode!=='draw'||!stroke||!ptrs.has(e.pointerId))return;
  const ev=e.getCoalescedEvents?e.getCoalescedEvents():[];
  for(const q of(ev.length?ev:[e]))inkTo({x:q.clientX,y:q.clientY,p:penP?q.pressure||.5:.5});
}
if(hasRaw)cv.addEventListener('pointerrawupdate',onDrawMove);
cv.addEventListener('pointermove',e=>{
  if(!ptrs.has(e.pointerId))return;const p=pos(e);ptrs.set(e.pointerId,p);
  if(mode==='draw'){if(!hasRaw)onDrawMove(e)}
  else if(mode==='pan'){view.x+=p.x-last.x;view.y+=p.y-last.y;last=p;gesture()}
  else if(mode==='pinch'&&ptrs.size>=2){const[a,b]=[...ptrs.values()],d=D(a,b),m={x:(a.x+b.x)/2,y:(a.y+b.y)/2},k=Math.min(Math.max(pinch.v.z*d/pinch.d,3),2000)/pinch.v.z;
    view.z=pinch.v.z*k;view.x=m.x-(pinch.m.x-pinch.v.x)*k;view.y=m.y-(pinch.m.y-pinch.v.y)*k;gesture()}
  else if(mode==='drag'){const s=sel();if(s){s.pts[dragI]=toW(p);follow(new Set([s.id]));render()}}
  else if(mode==='erase')erase(p);
});
function endPtr(e){
  if(!ptrs.has(e.pointerId))return;ptrs.delete(e.pointerId);
  if(mode==='draw'&&stroke){
    const moved=stroke.reduce((m,q)=>Math.max(m,D(q,downAt.p)),0);
    if(moved<7){const s=hitShape(downAt.p.x,downAt.p.y);selId=s&&s.id!==selId?s.id:null;stroke=null;ui();render();mode=null;return}
    const sh=recognize(stroke);stroke=null;
    if(sh){commit();sh.ths=sh.bulge.map(()=>curTh);sh.fixed=sh.bulge.map(()=>false);sh.seed=Math.random()*100;sh.att=[];
      snapEnds(sh);sh.id=nextId++;const w=weld(sh);shapes.push(w);selId=null;changed()}
    else render();
  }else if(mode==='drag')changed();
  else if(mode==='pan'||mode==='pinch'){if(!ptrs.size)render()}
  if(ptrs.size===0)mode=null;else if(mode==='pinch'&&ptrs.size===1){mode='pan';last=[...ptrs.values()][0]}
}
cv.addEventListener('pointerup',endPtr);cv.addEventListener('pointercancel',endPtr);
cv.addEventListener('wheel',e=>{e.preventDefault();zoomAt(e.clientX,e.clientY,Math.exp(-e.deltaY*.0015));gesture()},{passive:false});

// ---------- teclado flotante ----------
let ed=null;
function openPad(id,i){
  if(ed)closePad(true);if(!byId(id))return;
  commit();selId=null;
  ed={id,i,start:snap(),base:snap(),f:'len',vals:{},str:'',fresh:true,anc:prefs.anc};
  setupPad();$('pad').hidden=false;render();placePad();ui();
}
const edS=()=>byId(ed.id);
function curVal(f){const s=edS(),c=segLen(s,ed.i),bu=s.bulge[ed.i]||0;return f==='len'?c:f==='ang'?angOf(s,ed.i):bu*c/2;}
function setupPad(){
  const s=edS(),i=ed.i,arc=!!s.bulge[i];
  $('padT').textContent=`Lado ${i+1} de ${segN(s)}`+(thAt(s,i)?` · muro ${Math.round(thAt(s,i)*100)} cm`:'');
  const F=arc?[['len','Cuerda'],['sag','Flecha']]:[['len','Longitud'],['ang','Ángulo']];
  if(!F.some(x=>x[0]===ed.f))ed.f='len';
  $('seg').innerHTML=F.map(([k,t])=>`<button data-f="${k}" class="${k===ed.f?'on':''}">${t}</button>`).join('');
  $('kCurve').innerHTML=`<svg class="i"><use href="#i-${arc?'line':'arc'}"/></svg>`;$('kCurve').setAttribute('aria-label',arc?'Convertir en recta':'Convertir en curva');
  [...$('ancSeg').children].forEach(b=>b.classList.toggle('on',b.dataset.a===ed.anc));
  ed.str=curVal(ed.f).toFixed(ed.f==='ang'?1:2);ed.fresh=true;showVal();
}
function showVal(){const b=$('vNum');b.textContent=ed.str||'0';b.classList.toggle('fresh',ed.fresh);$('vUnit').textContent=ed.f==='ang'?'°':'m';}
function applyPad(){
  shapes=JSON.parse(ed.base);const s=edS(),i=ed.i,V=ed.vals;
  if(V.len>0){setLen(s,i,V.len,ed.anc);s.fixed[i]=true}
  if(V.ang!==undefined&&isFinite(V.ang))setAng(s,i,V.ang,ed.anc);
  if(V.sag!==undefined&&isFinite(V.sag)){const c=segLen(s,i);if(c>0)s.bulge[i]=2*V.sag/c}
  follow(new Set([s.id]));render();
}
function bake(){applyPad();ed.base=snap();ed.vals={};}
function key(k){
  if(!ed)return;
  if(k==='ok')return closePad(true);
  if(k==='curve'){bake();const s=edS();s.bulge[ed.i]=s.bulge[ed.i]?0:.3;ed.base=snap();setupPad();render();return}
  if(ed.fresh&&k!=='back'&&k!=='neg'){ed.str='';ed.fresh=false}
  if(k==='back'){ed.str=ed.fresh?'':ed.str.slice(0,-1);ed.fresh=false}
  else if(k==='neg'){ed.str=ed.str.startsWith('-')?ed.str.slice(1):'-'+ed.str;ed.fresh=false}
  else if(k==='.'){if(!ed.str.includes('.'))ed.str=(ed.str===''||ed.str==='-'?ed.str+'0':ed.str)+'.'}
  else if(ed.str.replace(/[-.]/g,'').length<7)ed.str+=k;
  showVal();
  const v=parseFloat(ed.str);if(isFinite(v)){ed.vals[ed.f]=v;applyPad()}
}
function closePad(ok){
  if(!ed)return;
  if(!ok){shapes=JSON.parse(ed.start);undoS.pop()}
  else if(snap()===undoS[undoS.length-1])undoS.pop();
  ed=null;$('pad').hidden=true;changed();
}
$('keys').addEventListener('pointerdown',e=>{const b=e.target.closest('[data-k]');if(b){e.preventDefault();key(b.dataset.k)}});
$('seg').addEventListener('pointerdown',e=>{const b=e.target.closest('[data-f]');if(!b||!ed)return;e.preventDefault();ed.f=b.dataset.f;[...$('seg').children].forEach(x=>x.classList.toggle('on',x===b));ed.str=curVal(ed.f).toFixed(ed.f==='ang'?1:2);ed.fresh=true;showVal()});
$('ancSeg').addEventListener('pointerdown',e=>{const b=e.target.closest('[data-a]');if(!b||!ed)return;e.preventDefault();ed.anc=prefs.anc=b.dataset.a;savePrefs();[...$('ancSeg').children].forEach(x=>x.classList.toggle('on',x===b));applyPad()});
$('kCancel').addEventListener('click',()=>closePad(false));
addEventListener('keydown',e=>{
  if(ed){if(/^[0-9]$/.test(e.key))key(e.key);else if(e.key==='.'||e.key===',')key('.');else if(e.key==='Backspace')key('back');else if(e.key==='-')key('neg');
    else if(e.key==='Enter')key('ok');else if(e.key==='Escape')closePad(false);else return;e.preventDefault();return}
  if((e.ctrlKey||e.metaKey)&&e.key==='z'){e.preventDefault();$(e.shiftKey?'redo':'undo').click()}
  if((e.key==='Delete'||e.key==='Backspace')&&sel())$('del').click();
});
// junto a la cota, sin tapar el lado que editas
function placePad(){
  const pad=$('pad'),pw=pad.offsetWidth,ph=pad.offsetHeight,m=12,topM=W<=820?124:72,botM=70;
  const s=edS(),[a,b,bu]=segAB(s,ed.i),lab=labels.find(l=>l.id===s.id&&l.i===ed.i);
  const box=()=>{const P=segPts(a,b,bu,.05).map(toS);const l=labels.find(l=>l.id===s.id&&l.i===ed.i);if(l)P.push({x:l.cx,y:l.cy});
    const g=14+thAt(s,ed.i)*view.z/2;return{x0:Math.min(...P.map(q=>q.x))-g,y0:Math.min(...P.map(q=>q.y))-g,x1:Math.max(...P.map(q=>q.x))+g,y1:Math.max(...P.map(q=>q.y))+g,l}};
  const ov=(r,q)=>Math.max(0,Math.min(r.x1,q.x1)-Math.max(r.x0,q.x0))*Math.max(0,Math.min(r.y1,q.y1)-Math.max(r.y0,q.y0));
  const pick=()=>{const B=box(),L=B.l||{cx:(B.x0+B.x1)/2,cy:(B.y0+B.y1)/2,nx:0,ny:-1},gap=18,C=[];
    const cx=L.cx,cy=L.cy;
    // fuera del lado, siguiendo la normal de la cota, y a los lados de la etiqueta
    C.push([cx+L.nx*(gap+pw/2)-pw/2,cy+L.ny*(gap+ph/2)-ph/2]);
    C.push([B.x1+gap,cy-ph/2],[B.x0-gap-pw,cy-ph/2],[cx-pw/2,B.y1+gap],[cx-pw/2,B.y0-gap-ph]);
    C.push([B.x1+gap,B.y0-ph/3],[B.x0-gap-pw,B.y0-ph/3],[B.x1+gap,B.y1-ph*2/3],[B.x0-gap-pw,B.y1-ph*2/3]);
    let best=null,bs=1e18;
    for(let[x,y]of C){x=Math.min(Math.max(x,m),W-m-pw);y=Math.min(Math.max(y,topM),H-botM-ph);const r={x0:x,y0:y,x1:x+pw,y1:y+ph};
      const sc=ov(r,B)*1e6+Math.hypot(x+pw/2-cx,y+ph/2-cy);if(sc<bs){bs=sc;best={x,y,r}}}
    return{best,B};};
  let{best,B}=pick();
  if(ov(best.r,B)>0){ // no cabe junto: desplazar el plano lo justo
    const Bc={x:(B.x0+B.x1)/2,y:(B.y0+B.y1)/2},left=Bc.x>W/2,tx=left?(W-pw-m-gap2())/2:pw+m+gap2()+(W-pw-m-gap2())/2;
    view.x+=tx-Bc.x;view.y+=(topM+H-botM)/2-Bc.y;render();({best}=pick());}
  pad.style.left=best.x+'px';pad.style.top=best.y+'px';
  function gap2(){return 24}
}
{let dg=null;const h=$('padh');
  h.addEventListener('pointerdown',e=>{if(e.target.closest('button'))return;const r=$('pad').getBoundingClientRect();dg={dx:e.clientX-r.left,dy:e.clientY-r.top};h.setPointerCapture(e.pointerId)});
  h.addEventListener('pointermove',e=>{if(!dg)return;const p=$('pad');p.style.left=Math.min(Math.max(e.clientX-dg.dx,0),W-p.offsetWidth)+'px';p.style.top=Math.min(Math.max(e.clientY-dg.dy,0),H-p.offsetHeight)+'px'});
  h.addEventListener('pointerup',()=>dg=null);}

// ---------- barra ----------
function ui(){
  document.querySelectorAll('[data-tool]').forEach(b=>b.classList.toggle('on',b.dataset.tool===tool));
  const s=sel(),es=ed&&edS(),th=es?thAt(es,ed.i):s?(s.ths.every(t=>t===s.ths[0])?s.ths[0]:-1):curTh;
  document.querySelectorAll('[data-th]').forEach(b=>b.classList.toggle('on',Math.abs(+b.dataset.th-th)<1e-6));
  $('undo').disabled=!undoS.length;$('redo').disabled=!redoS.length;
  $('pSel').hidden=!s||!!ed;
  if(s){const u=s.ths.every(t=>t===s.ths[0]);$('selTxt').textContent=(u?(s.ths[0]?`Muro ${Math.round(s.ths[0]*100)} cm`:'Línea'):'Muros mixtos')+(s.closed?' · cerrado':'')+` · ${segN(s)} lados`}
}
document.querySelectorAll('[data-tool]').forEach(b=>b.onclick=()=>{tool=b.dataset.tool;if(tool!=='pen'){selId=null;render()}ui()});
document.querySelectorAll('[data-th]').forEach(b=>b.onclick=()=>{const v=+b.dataset.th;curTh=v;
  if(ed){bake();edS().ths[ed.i]=v;ed.base=snap();setupPad();render();ui();return} // grosor del lado que editas
  const s=sel();if(s&&s.ths.some(t=>t!==v)){commit();s.ths=s.ths.map(()=>v);changed()}else ui()});
$('undo').onclick=()=>{if(ed)closePad(false);if(!undoS.length)return;redoS.push(snap());shapes=JSON.parse(undoS.pop());selId=null;changed()};
$('redo').onclick=()=>{if(!redoS.length)return;undoS.push(snap());shapes=JSON.parse(redoS.pop());selId=null;changed()};
$('del').onclick=()=>{const s=sel();if(!s)return;commit();shapes=shapes.filter(q=>q!==s);selId=null;changed()};
$('desel').onclick=()=>{selId=null;ui();render()};
$('fit').onclick=fit;$('zIn').onclick=()=>{zoomAt(W/2,H/2,1.4);render()};$('zOut').onclick=()=>{zoomAt(W/2,H/2,1/1.4);render()};
$('setBtn').onclick=()=>{$('pop').hidden=!$('pop').hidden};
function savePrefs(){try{localStorage.setItem(PKEY,JSON.stringify(prefs))}catch(e){}}
$('kRng').oninput=e=>{prefs.k=+e.target.value;$('kOut').textContent=prefs.k+'%';savePrefs()};
$('orto').onchange=e=>{prefs.orto=e.target.checked;savePrefs()};
$('finger').onchange=e=>{prefs.finger=e.target.checked;savePrefs()};
$('new').onclick=()=>{$('pop').hidden=true;if(!shapes.length)return;commit();shapes=[];selId=null;changed();toast('Hoja nueva · con deshacer la recuperas')};
let tt=0;function toast(m){const t=$('toast');t.textContent=m;t.hidden=false;clearTimeout(tt);tt=setTimeout(()=>t.hidden=true,2600)}

// ---------- DXF (R12, con cotas DIMENSION) ----------
function buildDXF(){
  const E=[],BL=[],f=v=>(+v).toFixed(4),Y=v=>f(-v);
  const g=(o,...kv)=>{for(let k=0;k<kv.length;k+=2)o.push(String(kv[k]),String(kv[k+1]))};
  const polyTo=(o,p,layer,col)=>{g(o,0,'POLYLINE',8,layer,62,col,66,1,70,p.closed?1:0,10,0,20,0,30,0);
    p.pts.forEach((v,i)=>{g(o,0,'VERTEX',8,layer,10,f(v.x),20,Y(v.y),30,0);const b=p.bulge[i]||0;if(b&&(p.closed||i<p.pts.length-1))g(o,42,f(b))});g(o,0,'SEQEND',8,layer)};
  const lineTo=(o,a,b,layer,col)=>g(o,0,'LINE',8,layer,62,col,10,f(a.x),20,Y(a.y),30,0,11,f(b.x),21,Y(b.y),31,0);
  const textTo=(o,x,y,h,s,ang,layer)=>g(o,0,'TEXT',8,layer,62,3,10,f(x),20,Y(y),30,0,40,f(h),1,s,50,f(ang),72,1,11,f(x),21,Y(y),31,0);
  // huecos en las caras de los muros donde llega un muro en T
  const gaps=new Map();
  for(const s of shapes){if(s.closed)continue;for(const end of[0,1]){const a=tAtt(s,end);if(!a||a.seg==null)continue;const h=byId(a.host),sth=end?thAt(s,segN(s)-1):thAt(s,0);if(!sth)continue;
    const u=endDir(s,end),[ha,hb]=segAB(h,a.seg),c=D(ha,hb)||1e-9,nl={x:-(hb.y-ha.y)/c,y:(hb.x-ha.x)/c},side=u.x*nl.x+u.y*nl.y>0?1:-1;
    const F=offsetPoly(h,side);if(F.bulge[a.seg])continue;const fa=F.pts[a.seg],fb=F.pts[(a.seg+1)%F.pts.length],fl=D(fa,fb)||1e-9;
    const P=pointAt(h,a.seg,a.t),tc=((P.x-fa.x)*(fb.x-fa.x)+(P.y-fa.y)*(fb.y-fa.y))/(fl*fl),hw=sth/2/fl;
    const k=h.id+':'+side;if(!gaps.has(k))gaps.set(k,[]);gaps.get(k).push({seg:a.seg,t0:Math.max(0,tc-hw),t1:Math.min(1,tc+hw)})}}
  const polyGaps=(p,G,layer,col)=>{
    if(!G||!G.length){polyTo(E,p,layer,col);return}
    const m=segN(p),at=(a,b,t)=>({x:lerp(a.x,b.x,t),y:lerp(a.y,b.y,t)});let el=[],carry=false;
    for(let j=0;j<m;j++){const[a,b,bu]=segAB(p,j),gs=G.filter(q=>q.seg===j).sort((q,r)=>q.t0-r.t0);
      if(bu||!gs.length){el.push({a,b,bu,brk:carry});carry=false;continue}
      let cur=0,brk=carry;carry=false;
      for(const q of gs){if(q.t0>cur+1e-6)el.push({a:at(a,b,cur),b:at(a,b,q.t0),bu:0,brk});brk=true;cur=Math.max(cur,q.t1)}
      if(cur<1-1e-6)el.push({a:at(a,b,cur),b,bu:0,brk});else carry=true}
    if(!el.length)return;
    if(p.closed){if(carry)el[0].brk=true;const k=el.findIndex(e=>e.brk);if(k<0){polyTo(E,p,layer,col);return}if(k>0)el=[...el.slice(k),...el.slice(0,k)]}
    const runs=[];for(const e of el){if(!runs.length||e.brk)runs.push({pts:[e.a],bulge:[],closed:false});const r=runs[runs.length-1];r.pts.push(e.b);r.bulge.push(e.bu)}
    for(const r of runs)if(r.pts.length>1)polyTo(E,r,layer,col);};
  let dn=0;
  const dim=(a,b,nx,ny,off)=>{ // cota alineada real de AutoCAD + su bloque
    const name='*D'+(++dn),c=D(a,b),ux=(b.x-a.x)/c,uy=(b.y-a.y)/c,p1={x:a.x+nx*off,y:a.y+ny*off},p2={x:b.x+nx*off,y:b.y+ny*off},tm={x:(p1.x+p2.x)/2+nx*.1,y:(p1.y+p2.y)/2+ny*.1};
    let ang=Math.atan2(-uy,ux)*180/Math.PI;if(ang>90.01)ang-=180;if(ang<-89.99)ang+=180;
    g(BL,0,'BLOCK',8,'0',2,name,70,1,10,0,20,0,30,0,3,name);
    lineTo(BL,p1,p2,'COTAS',3);lineTo(BL,{x:a.x+nx*.05,y:a.y+ny*.05},{x:p1.x+nx*.05,y:p1.y+ny*.05},'COTAS',3);lineTo(BL,{x:b.x+nx*.05,y:b.y+ny*.05},{x:p2.x+nx*.05,y:p2.y+ny*.05},'COTAS',3);
    for(const q of[p1,p2])lineTo(BL,{x:q.x-.04*(ux+nx),y:q.y-.04*(uy+ny)},{x:q.x+.04*(ux+nx),y:q.y+.04*(uy+ny)},'COTAS',3);
    textTo(BL,tm.x,tm.y,.1,c.toFixed(2),ang,'COTAS');
    g(BL,0,'ENDBLK',8,'0');
    g(E,0,'DIMENSION',8,'COTAS',62,3,2,name,10,f(p2.x),20,Y(p2.y),30,0,11,f(tm.x),21,Y(tm.y),31,0,70,1,1,'',13,f(a.x),23,Y(a.y),33,0,14,f(b.x),24,Y(b.y),34,0);
  };
  for(const s of shapes){
    if(hasWall(s)){
      const L=offsetPoly(s,1),R=offsetPoly(s,-1),n=s.pts.length-1;
      if(!s.closed)for(const end of[0,1]){const a=tAtt(s,end);if(!a)continue;const d=hostTh(a)/2,u=endDir(s,end),k=end?n:0;
        L.pts[k]=tr(L.pts[k],u.x*d,u.y*d);R.pts[k]=tr(R.pts[k],u.x*d,u.y*d)}
      polyGaps(L,gaps.get(s.id+':1'),'MUROS',7);polyGaps(R,gaps.get(s.id+':-1'),'MUROS',7);polyTo(E,s,'EJES',8);
      if(!s.closed){if(thAt(s,0)&&!tAtt(s,0))lineTo(E,L.pts[0],R.pts[0],'MUROS',7);if(thAt(s,n-1)&&!tAtt(s,1))lineTo(E,L.pts[n],R.pts[n],'MUROS',7)}}
    else polyTo(E,s,'LINEAS',7);
    const P=s.closed?dense(s,.05):null;
    for(let i=0;i<segN(s);i++){const[a,b,bu]=segAB(s,i),c=D(a,b);if(c<.01)continue;const ux=(b.x-a.x)/c,uy=(b.y-a.y)/c;
      let nx=-uy,ny=ux,mid={x:(a.x+b.x)/2,y:(a.y+b.y)/2};
      if(bu){const k=arcInfo(a,b,bu);nx=k.M.x-mid.x;ny=k.M.y-mid.y;const r=Math.hypot(nx,ny)||1;nx/=r;ny/=r;mid=k.M;
        let ang=Math.atan2(-uy,ux)*180/Math.PI;if(ang>90.01)ang-=180;if(ang<-89.99)ang+=180;const o=thAt(s,i)/2+.4;
        textTo(E,mid.x+nx*o,mid.y+ny*o,.1,`R${arcInfo(a,b,bu).R.toFixed(2)} C${c.toFixed(2)}`,ang,'COTAS');continue}
      if(P&&inPoly({x:mid.x+nx*.01,y:mid.y+ny*.01},P)){nx=-nx;ny=-ny}
      dim(a,b,nx,ny,thAt(s,i)/2+.3)}}
  const H=[];
  g(H,0,'SECTION',2,'HEADER',9,'$ACADVER',1,'AC1009',9,'$DIMSCALE',40,1,9,'$DIMTXT',40,.1,9,'$DIMTSZ',40,.04,9,'$DIMRND',40,.01,9,'$DIMZIN',70,8,9,'$DIMTAD',70,1,0,'ENDSEC');
  const T=[];const layers=[['0',7],['MUROS',7],['EJES',8],['LINEAS',7],['COTAS',3]];
  g(T,0,'SECTION',2,'TABLES',0,'TABLE',2,'LTYPE',70,1,0,'LTYPE',2,'CONTINUOUS',70,0,3,'Solid line',72,65,73,0,40,0,0,'ENDTAB');
  g(T,0,'TABLE',2,'LAYER',70,layers.length);for(const[n,c]of layers)g(T,0,'LAYER',2,n,70,0,62,c,6,'CONTINUOUS');g(T,0,'ENDTAB');
  g(T,0,'TABLE',2,'STYLE',70,1,0,'STYLE',2,'STANDARD',70,0,40,0,41,1,50,0,71,0,42,.1,3,'txt',4,'',0,'ENDTAB');
  g(T,0,'TABLE',2,'DIMSTYLE',70,1,0,'DIMSTYLE',2,'STANDARD',70,0,40,1,41,.05,42,.05,44,.05,45,.01,140,.1,142,.04,147,.03,77,1,78,8,0,'ENDTAB',0,'ENDSEC');
  const out=[...H,...T];g(out,0,'SECTION',2,'BLOCKS');out.push(...BL);g(out,0,'ENDSEC',0,'SECTION',2,'ENTITIES');out.push(...E);g(out,0,'ENDSEC',0,'EOF');
  return out.join('\r\n')+'\r\n';
}
let dl=null;
if(window.claude&&window.claude.use)window.claude.use('downloads').then(d=>{dl=d}).catch(()=>{});
$('dxf').onclick=async()=>{
  if(!shapes.length){toast('Aún no hay trazos');return}
  const txt=buildDXF(),name=`levantamiento-${new Date().toLocaleDateString('es-MX').replace(/\//g,'-')}.dxf`;
  if(dl){try{await dl.save({filename:name,data:new Blob([txt],{type:'application/dxf'})});toast('DXF listo · 1 unidad = 1 m');return}catch(e){}}
  try{const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([txt],{type:'application/dxf'}));a.download=name;document.body.appendChild(a);a.click();a.remove()}catch(e){}
  try{await navigator.clipboard.writeText(txt);toast('DXF copiado: pégalo en un archivo .dxf')}catch(e){toast('No se pudo descargar en esta vista')}
};

// ---------- inicio ----------
function sample(){
  shapes=[{id:1,closed:true,ths:[.15,.15,.15,.15],seed:7,pts:[{x:0,y:0},{x:6,y:0},{x:6,y:4.2},{x:0,y:4.2}],bulge:[0,-.22,0,0],fixed:[true,true,true,true]},
    {id:2,closed:false,ths:[.10],seed:23,pts:[{x:3.6,y:0},{x:3.6,y:2.4}],bulge:[0],fixed:[true]},
    {id:3,closed:false,ths:[0],seed:41,pts:[{x:1.2,y:4.2},{x:1.2,y:3.3}],bulge:[0],fixed:[false]}].map(norm);nextId=4;
}
window.__trazo={recognize,view:()=>view,prefs,labels:()=>labels,shapes:()=>shapes,buildDXF,openPad,key,closePad};
try{const p=JSON.parse(localStorage.getItem(PKEY)||'null');if(p)Object.assign(prefs,p)}catch(e){}
$('kRng').value=prefs.k;$('kOut').textContent=prefs.k+'%';$('orto').checked=prefs.orto;$('finger').checked=prefs.finger;
let loaded=false;try{const d=JSON.parse(localStorage.getItem(KEY)||'null');if(d&&Array.isArray(d.shapes)){shapes=d.shapes.map(norm);nextId=d.nextId||shapes.length+1;loaded=true}}catch(e){}
if(!loaded){sample();setTimeout(()=>toast('Plano de ejemplo · toca una cota para corregirla'),400)}
computeAtt();
addEventListener('resize',()=>{resize();if(ed)placePad()});resize();fit();ui();
if(document.fonts)document.fonts.ready.then(render);
}
