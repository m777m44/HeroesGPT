import{useEffect,useRef}from"react";import{tr}from"./i18n";
// Folder icon that melts into the word "Workspace" (and back). p=0: folder, p=1: word.
const N=56,WORD="Workspace",MY=19,FS=.83,PAD=13,R0=3.6,CUT=.4;
const FOLDER="M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z";
let TPL=null,UID=0;
function sample(d){const ns="http://www.w3.org/2000/svg",svg=document.createElementNS(ns,"svg"),p=document.createElementNS(ns,"path");p.setAttribute("d",d);svg.appendChild(p);svg.style.cssText="position:absolute;width:0;height:0;visibility:hidden";document.body.appendChild(svg);const L=p.getTotalLength(),out=[];for(let i=0;i<N-1;i++){const q=p.getPointAtLength(L*i/(N-1));out.push([FS*(q.x-12),FS*(q.y-12)])}svg.remove();out.push(out[0]);return out}
const dist=(a,b)=>{let s=0;for(let i=0;i<N;i++){const dx=a[i][0]-b[i][0],dy=a[i][1]-b[i][1];s+=dx*dx+dy*dy}return s};
function circle(ref){const base=Array.from({length:N-1},(_,i)=>[Math.cos(Math.PI*2*i/(N-1)-Math.PI/2),Math.sin(Math.PI*2*i/(N-1)-Math.PI/2)]);let best=null,bd=Infinity;for(const dir of[base,[...base].reverse()])for(let k=0;k<N-1;k++){const r=dir.map((_,i)=>dir[(i+k)%(N-1)]);r.push(r[0]);const d=dist(ref,r.map(([x,y])=>[x*R0,y*R0]));if(d<bd){bd=d;best=r}}return best}
const ease=t=>t<.5?4*t*t*t:1-Math.pow(-2*t+2,3)/2;
const clamp=(v,a=0,b=1)=>Math.min(b,Math.max(a,v));
const dOf=pts=>"M"+pts.map(([x,y])=>x.toFixed(2)+" "+y.toFixed(2)).join("L");
const unitsOf=w=>w===WORD?[...w]:/\s/.test(w.trim())?w.trim().split(/\s+/):[w];
export function МорфПроектов({ctl,className="",w=38,side="end",bare=false}){
  const word=tr(WORD),units=bare?[]:unitsOf(word);
  const r=useRef(null),id=useRef("pjgoo"+ ++UID);
  useEffect(()=>{
    if(!TPL){const f=sample(FOLDER);TPL={f,c:circle(f)}}
    const svg=r.current,pF=svg.querySelector("path"),txt=[...svg.querySelectorAll("text")],goo=svg.querySelector("g.goo"),blur=svg.querySelector("feGaussianBlur");
    const cx=side==="end"?w-19:19,X=[];let cur=0;
    const letters=p=>txt.forEach((t,i)=>{if(X[i]==null)return;const rank=X.map((x,k)=>[Math.abs(x-cx),k]).sort((a,b)=>a[0]-b[0]).findIndex(a=>a[1]===i);const q=ease(clamp((p-(.26+rank*.045))/.42));const gx=cx+(X[i]-cx)*q,sc=.1+.9*q,dy=-3.5*Math.sin(Math.PI*q);t.setAttribute("transform",`translate(${gx.toFixed(2)} ${(MY+dy).toFixed(2)}) scale(${sc.toFixed(3)}) translate(${-X[i]} ${-MY})`);t.setAttribute("opacity",clamp(q*2.4).toFixed(2))});
    const layout=()=>{
      if(!units.length)return;
      const ns="http://www.w3.org/2000/svg",m=document.createElementNS(ns,"text");m.setAttribute("class","mtx");m.setAttribute("y","23.6");m.setAttribute("visibility","hidden");m.textContent=word;svg.appendChild(m);
      try{const ww=m.getComputedTextLength(),left=side==="end"?w-PAD-ww:PAD;let idx=0;
        units.forEach((u,i)=>{const a=word.indexOf(u,idx),b=a+u.length;idx=b;
          const pts=[m.getStartPositionOfChar(a).x,m.getEndPositionOfChar(a).x,m.getStartPositionOfChar(b-1).x,m.getEndPositionOfChar(b-1).x];
          X[i]=left+(Math.min(...pts)+Math.max(...pts))/2;txt[i].setAttribute("x",X[i].toFixed(2));txt[i].setAttribute("visibility","visible")})}catch{}
      m.remove();letters(cur)};
    const set=p=>{cur=p;
      const a=ease(clamp(p/CUT)),rb=1-ease(clamp((p-.42)/.4));
      const pts=TPL.f.map((f,i)=>{const c=TPL.c[i];return[cx+((1-a)*f[0]+a*R0*c[0])*rb,MY+((1-a)*f[1]+a*R0*c[1])*rb]});
      pF.setAttribute("d",dOf(pts));pF.setAttribute("stroke-opacity",clamp(rb*2.2).toFixed(2));
      letters(p);
      const s=1.6*Math.sin(Math.PI*clamp((p-.04)/.92));blur.setAttribute("stdDeviation",s.toFixed(2));
      if(s>.06)goo.setAttribute("filter",`url(#${id.current})`);else goo.removeAttribute("filter")};
    set(0);
    if(document.fonts?.ready)document.fonts.ready.then(layout);else layout();
    if(ctl)ctl.current={set};
  },[w,side]);
  return<svg ref={r}className={`morph ${className}`}width={w}height="38"viewBox={`0 0 ${w} 38`}fill="none"stroke="currentColor"strokeWidth="1.55"strokeLinecap="round"strokeLinejoin="round"aria-hidden="true">
    <defs><filter id={id.current}x="-30%"y="-60%"width="160%"height="220%"colorInterpolationFilters="sRGB">
      <feGaussianBlur in="SourceGraphic"stdDeviation="0"/>
      <feColorMatrix mode="matrix"values="1 0 0 0 0  0 1 0 0 0  0 0 1 0 0  0 0 0 16 -6"/>
    </filter></defs>
    <g className="goo"><path/>
      {units.map((c,i)=><text key={i}className="mtx"y="23.6"textAnchor="middle"visibility="hidden"fill="currentColor"stroke="none">{c}</text>)}</g>
  </svg>}
