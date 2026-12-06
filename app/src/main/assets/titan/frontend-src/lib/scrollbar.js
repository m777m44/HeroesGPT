// One overlay scrollbar for every vertical scroller: fades in only while the user scrolls.
// The chat thread already has its own thumb, so it is skipped here.
export function startScrollbar(){
  if(window.__tsb||matchMedia("(hover:none),(pointer:coarse)").matches)return;window.__tsb=1;
  let bar,el=null,hide=0,drag=null,lastInput=0,hover=false;
  const input=()=>{lastInput=performance.now()};
  for(const t of["wheel","touchmove"])addEventListener(t,input,{capture:true,passive:true}); // a plain tap must not count
  addEventListener("keydown",e=>{if(/^(Page|Arrow|Home|End| )/.test(e.key))input()},true);
  addEventListener("pointermove",e=>{if(e.buttons)input()},{capture:true,passive:true});
  const off=()=>{clearTimeout(hide);bar?.classList.remove("on")};
  const later=()=>{clearTimeout(hide);hide=setTimeout(()=>{if(!drag&&!hover)off()},900)};
  const place=()=>{
    if(!el?.isConnected)return false;
    const max=el.scrollHeight-el.clientHeight,r=el.getBoundingClientRect(),cs=getComputedStyle(el);
    const pad=parseFloat(cs.paddingTop)||0,top=Math.max(r.top+(pad>30?pad:0),0)+3,bottom=Math.min(r.bottom,innerHeight)-3,H=bottom-top;
    if(max<=4||H<60)return false;
    const h=Math.max(32,H*el.clientHeight/el.scrollHeight),y=top+(H-h)*Math.min(1,Math.max(0,el.scrollTop/max));
    bar.style.height=h+"px";
    bar.style.left=(cs.direction==="rtl"?Math.max(r.left,0):Math.min(r.right,innerWidth)-12)+"px";
    bar.style.transform=`translateY(${y}px)`;
    bar.k=max/Math.max(1,H-h);return true};
  const make=()=>{
    bar=document.createElement("div");bar.className="tsb";bar.setAttribute("aria-hidden","true");document.body.appendChild(bar);
    bar.addEventListener("pointerdown",e=>{e.preventDefault();e.stopPropagation();bar.setPointerCapture(e.pointerId);drag={y:e.clientY,top:el.scrollTop};bar.classList.add("drag")});
    bar.addEventListener("pointermove",e=>{if(drag)el.scrollTop=drag.top+(e.clientY-drag.y)*bar.k});
    const up=()=>{drag=null;bar.classList.remove("drag");later()};
    bar.addEventListener("pointerup",up);bar.addEventListener("pointercancel",up);
    bar.addEventListener("pointerenter",()=>{hover=true});bar.addEventListener("pointerleave",()=>{hover=false;later()})};
  document.addEventListener("scroll",e=>{
    const t=e.target===document?document.scrollingElement:e.target;
    if(!t||t.nodeType!==1||t.matches(".thread"))return;
    const mine=t===el&&bar?.classList.contains("on");
    if(!mine&&performance.now()-lastInput>1200)return; // ignore scrolls made by code
    if(!bar)make();
    el=t;if(!place())return off();
    bar.classList.add("on");later()},{capture:true,passive:true});
  addEventListener("resize",off);
  // a page change or closed panel must not leave the bar behind
  addEventListener("click",()=>setTimeout(()=>{if(bar?.classList.contains("on")&&!place())off()},60),true);
}
