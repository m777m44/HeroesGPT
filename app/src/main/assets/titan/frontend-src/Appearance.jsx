import{useEffect,useRef,useState}from"react";import*as I from"./lib/icons";import{kind}from"./lib/keys";import{useLook,setTheme,setFont}from"./lib/look";import{LANGS,useLang,tr,currentMeta,refreshLanguages}from"./lib/i18n";import{switchLanguage,switchFont}from"./lib/transition";const LIGHT={bg:"#f7f7f5",side:"#e9e9e6",line:"#b9b9b4",box:"#fff"};const DARK={bg:"#1c1c1e",side:"#27272a",line:"#6b6b70",box:"#2f2f33"};const Window=({c})=><g>
    <rect width="96"height="62"fill={c.bg}/><rect width="22"height="62"fill={c.side}/>
    {[10,17,24].map(y=><rect key={y}x="5"y={y}width="12"height="3"rx="1.5"fill={c.line}opacity=".7"/>)}
    <rect x="52"y="9"width="36"height="10"rx="5"fill={c.side}/>
    <rect x="30"y="26"width="46"height="3"rx="1.5"fill={c.line}/><rect x="30"y="33"width="32"height="3"rx="1.5"fill={c.line}/>
    <rect x="29"y="43"width="60"height="13"rx="6.5"fill={c.box}stroke={c.line}strokeOpacity=".45"/>
</g>;const Preview=({mode})=><svg viewBox="0 0 96 62"aria-hidden="true"preserveAspectRatio="xMidYMid slice">
    {mode==="system"?<><Window c={LIGHT}/><g style={{clipPath:"polygon(100% 0, 100% 100%, 0 100%)"}}><Window c={DARK}/></g></>:<Window c={mode==="dark"?DARK:LIGHT}/>}
</svg>;function useDismiss(open,box,close){useEffect(()=>{if(!open)return;const out=e=>{if(!box.current.contains(e.target))close()};const esc=e=>{if(e.key==="Escape"){e.preventDefault();e.stopImmediatePropagation();close()}};addEventListener("pointerdown",out);addEventListener("keydown",esc,true);return()=>{removeEventListener("pointerdown",out);removeEventListener("keydown",esc,true)}},[open])}
function Expander({icon,title,value,open,setOpen,onToggle,children}){const box=useRef(null);useDismiss(open,box,()=>setOpen(false));useEffect(()=>{if(open)setTimeout(()=>(box.current?.querySelector(".ap-done")||box.current)?.scrollIntoView({block:"nearest",behavior:"smooth"}),340)},[open]);return<div className="ap-font"ref={box}>
    <button type="button"className="ap-row"aria-expanded={open}onClick={()=>{onToggle?.();setOpen(!open)}}>
        {icon}<span className="grow">{title}<small>{value}</small></span><I.ChevronDown size={17}className="ap-chev"/>
    </button>
    <div className={`ap-acc ${open?"open":""}`}inert={!open}><div><div className="ap-acc-in">{children}</div></div></div>
</div>}
function FontMenu(){const{font}=useLook();const[open,setOpen]=useState(false);const K=kind();const SysIcon=K==="touch"?I.Smartphone:K==="tv"?I.Tv:I.Monitor;const sys=K==="touch"?"Phone font":K==="tv"?"TV font":"Computer font";const items=[["default","Default","Titan fonts",<span className="ap-aa"key="a">Aa</span>],["system","System",sys,<SysIcon size={18}key="s"/>]];return<Expander icon={<I.Type size={19}/>}title="Font style"value={font==="system"?"System":"Default"}open={open}setOpen={setOpen}>
    <div className="ap-opts"role="radiogroup">
        {items.map(([id,label,hint,icon])=><button type="button"role="radio"aria-checked={font===id}className={font===id?"sel":""}key={id}onClick={()=>{setOpen(false);setTimeout(()=>switchFont(id),200)}}>
            <span className="ap-mi">{icon}</span><span className="grow">{label}<small>{hint}</small></span><I.Check size={16}className="ap-check"/>
        </button>)}
    </div>
</Expander>}
const fold=s=>s.normalize("NFKD").replace(/[\u0300-\u036f\u064b-\u065f\u0591-\u05c7]/g,"").replace(/[أإآ]/g,"ا").toLowerCase();
const near=(q,s)=>{if(s.includes(q))return true;let i=0;for(const ch of s)if(ch===q[i])i++;return i===q.length};
function LangMenu(){const lang=useLang();const[open,setOpen]=useState(false);const[pick,setPick]=useState(lang);const[q,setQ]=useState("");const current=currentMeta();const[,setList]=useState(LANGS);const query=fold(q.trim());const match=l=>!query||[l.name,l.english,l.code,tr(l.english)].some(x=>near(query,fold(x)));
    return<Expander icon={<I.Globe size={19}/>}title="Language"value={<bdi translate="no">{current.name}</bdi>}open={open}setOpen={setOpen}onToggle={()=>{setPick(lang);setQ("");refreshLanguages().then(setList)}}>
        <label className="ap-search"><I.Search size={16}/><input value={q}onChange={e=>setQ(e.target.value)}placeholder="Search languages"aria-label="Search languages"/></label>
        <div className="ap-list ap-opts"role="radiogroup"aria-label="Language">
            {LANGS.map(l=><div className={`ap-lang-item ${match(l)?"":"hide"}`}key={l.code}><div><button type="button"role="radio"aria-checked={pick===l.code}className={pick===l.code?"sel":""}onClick={()=>setPick(l.code)}>
                <span className="grow"><bdi translate="no">{l.name}</bdi><small translate="no">{l.english}</small></span><I.Check size={16}className="ap-check"/>
            </button></div></div>)}
            {!LANGS.some(match)&&<div className="ap-empty">No matching language</div>}
        </div>
        <div className="ap-foot"><button type="button"className="ap-done"disabled={pick===lang}onClick={()=>{setOpen(false);switchLanguage(pick)}}>Done</button></div>
    </Expander>}
export default function Appearance(){const{theme}=useLook();const pick=(id,e)=>{const r=e.currentTarget.querySelector(".ap-pic").getBoundingClientRect();setTheme(id,{x:r.left+r.width/2,y:r.top+r.height/2})};return<section className={`appearance ap-${kind()}`}aria-label="Appearance">
        <div className="ap-card">
            <div className="ap-head"><I.Moon size={19}/>Color mode</div>
            <div className="ap-modes"role="radiogroup"aria-label="Color mode">
                {["light","dark","system"].map(id=><button type="button"role="radio"aria-checked={theme===id}className={theme===id?"sel":""}key={id}onClick={e=>pick(id,e)}>
                    <span className="ap-pic"><Preview mode={id}/></span><span>{id[0].toUpperCase()+id.slice(1)}</span></button>)}
            </div>
        </div>
        <div className="ap-card ap-card-font">
            <FontMenu/>
        </div>
        <div className="ap-card ap-card-font ap-card-lang">
            <LangMenu/>
        </div>
    </section>}
