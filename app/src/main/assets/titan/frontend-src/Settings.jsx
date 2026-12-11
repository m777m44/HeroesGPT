import{useEffect,useLayoutEffect,useRef,useState}from"react";import{api,enc,followRun,applyEvent}from"./lib/api";import{Markdown}from"./lib/markdown";import{useApp,Аватар}from"./App";import*as I from"./lib/icons";import{Pick,ask}from"./lib/ui";import Appearance from"./Appearance";import{kind,INFO,DEFAULTS,getMap,combo,pretty,setBinding,setMany,resetKeys}from"./lib/keys";const Spin=()=><I.Loader2 size={14}className="spin"/>;function useLoad(path,deps=[]){const[d,setD]=useState(null),[err,setErr]=useState("");const reload=()=>api(path).then(x=>{setD(x);setErr("")}).catch(e=>setErr(e.message));useEffect(()=>{reload()},deps);return[d,reload,err]}const Field=({label,children,hint})=><label className="field"><span>{label}</span>{children}{hint&&<small className="muted">{hint}</small>}</label>;const Тумблер=({on,onChange,children,hint})=><button type="button"className="set-row"onClick={()=>onChange(!on)}><span className="grow">{children}{hint&&<small className="muted block">{hint}</small>}</span><span className={`switch ${on?"on":""}`}><span/></span></button>;const Появится=({when,children})=>when?<span className="reveal">{children}</span>:null;const Err=({e})=>e?<div className="msg-err">{e}</div>:null;function General(){const A=useApp();const[ov]=useLoad("/api/overview");const setDefault=async name=>{try{await api("/api/models/default","POST",{name});A.loadBoot();A.notify("Default model updated")}catch(e){A.notify(e.message)}};return<div className="set-sec">
        <h3>Default model</h3><small className="muted">Saved as soon as you pick.</small>
        <Pick variant="sheet"title="Default model"value={A.boot?.default_model||""}onChange={setDefault}options={(A.boot?.models||[]).map(m=>({value:m.name,label:m.name,hint:m.provider}))}/>
        <h3>New chats</h3>
        <div className="set-card">
            <Тумблер on={!!A.draft.auto_approve}onChange={v=>A.setDraft(d=>({...d,auto_approve:v}))}hint="Run commands without asking">Auto-approve</Тумблер>
            <Тумблер on={!!A.draft.thinking}onChange={v=>A.setDraft(d=>({...d,thinking:v}))}hint="Think before answering">Extended thinking</Тумблер>
        </div>
        <h3>Default effort</h3><small className="muted">How much work the agent puts into new chats.</small>
        <div className="seg">{[["low","Low"],["medium","Medium"],["high","High"],["max","Max"]].map(([id,l])=><button key={id}className={(A.draft.effort||"medium")===id?"on":""}onClick={()=>A.setDraft(d=>({...d,effort:id}))}>{l}</button>)}</div>
        <h3>System</h3>
        {!ov?<Spin/>:<div className="stats">
            {Object.entries(ov.counts||{}).map(([k,v])=><div key={k}><b>{v}</b><small>{k}</small></div>)}
            <div><b>{ov.python}</b><small>python</small></div><div><b>{ov.platform}</b><small>platform</small></div>
        </div>}
        {ov&&<div className="checks">{Object.entries(ov.checks||{}).map(([k,v])=><span key={k}className={`pill ${v?"ok":""}`}>{v?<I.Check size={12}/>:<I.X size={12}/>}{k}</span>)}</div>}
        <div className="row"><button className="btn ghost"onClick={async()=>{try{await api("/api/app/warm","POST",{});A.notify("Warming up…")}catch(e){A.notify(e.message)}}}><I.Zap size={15}/>Warm up engine</button>
            <span className="muted small">Engine: {A.boot?.engine?.ready?"ready":"not loaded yet"}{A.boot?.engine?.mcp?" · MCP connected":""}</span></div>
    </div>}const Моно=({t,big})=><span className={`pv-mono ${big?"big":""}`}aria-hidden="true">{(t||"?").replace(/[^A-Za-z0-9]/g,"").slice(0,2)||"?"}</span>;function Мягко({children,className=""}){const out=useRef(null),inn=useRef(null);useEffect(()=>{const el=inn.current,o=out.current;if(!el||!o)return;let h=el.offsetHeight;o.style.height=h+"px";const ro=new ResizeObserver(()=>{const n=el.offsetHeight;if(n===h)return;o.style.height=n+"px";h=n});ro.observe(el);return()=>ro.disconnect()},[]);return<div ref={out}className={`soft ${className}`}><div ref={inn}>{children}</div></div>}function МодельСтрока({m,i,A,reload}){const[t,setT]=useState(null);const run=async()=>{setT({busy:true});try{const r=await api("/api/test","POST",{model:m.name});setT({text:`${r.text} (${Number(r.seconds).toFixed(1)}s)`})}catch(e){setT({err:e.message})}};const def=async()=>{try{await api("/api/models/default","POST",{name:m.name});reload();A.loadBoot();A.notify(`${m.name} is the default`)}catch(e){A.notify(e.message)}};return<div className={`pv-model ${m.default?"def":""}`}style={{"--i":Math.min(i,14)}}>
        <div className="grow ell"><span className="mono">{m.name}</span>{m.default&&<small className="badge">default</small>}
            {t&&<small className={`block ${t.err?"err":"muted"}`}dir="auto">{t.busy?"Testing…":t.err||t.text}</small>}</div>
        <button className="btn ghost sm"onClick={run}>Test</button>
        {!m.default&&<button className="icon-btn sm"title="Make default"onClick={def}><I.Star size={15}/></button>}
    </div>}function КартаПровайдера({p,models,A,reload,onEdit}){const[open,setOpen]=useState(false);const[busy,setBusy]=useState(false);const sync=async()=>{setBusy(true);try{const r=await api(`/api/providers/${enc(p.name)}/sync`,"POST",{});A.notify(`${r.models.length} models${r.added.length?` · ${r.added.length} new`:""}`);reload();A.loadBoot()}catch(e){A.notify(e.message)}setBusy(false)};const del=async()=>{if(await ask(`Remove ${p.label||p.name} and its models?`)){await api(`/api/providers/${enc(p.name)}`,"DELETE").catch(e=>A.notify(e.message));reload();A.loadBoot()}};return<div className={`pv-card ${open?"open":""}`}>
        <button className="pv-head"onClick={()=>setOpen(!open)}aria-expanded={open}>
            <Моно t={p.label||p.name}/><span className="grow ell"><b>{p.label||p.name}</b><small className="muted block ell">{p.kind==="anthropic"?"Anthropic API":"OpenAI-compatible"} · {models.length} model{models.length===1?"":"s"}{p.api_key?` · ${p.api_key}`:""}</small></span>
            <I.ChevronDown size={17}className="pv-chev"/></button>
        <div className="pv-body"><div>
            {p.file_exists!==false&&<div className="pv-tools">
                <button className="btn ghost sm"onClick={sync}disabled={busy}>{busy?<Spin/>:<I.RefreshCw size={14}/>}Refresh models</button>
                <button className="btn ghost sm"onClick={onEdit}><I.KeyRound size={14}/>Change key</button>
                <span className="grow"/><button className="icon-btn sm"onClick={del}title="Remove provider"><I.Trash2 size={15}/></button>
            </div>}
            <div className="pv-models">{models.map((m,i)=><МодельСтрока key={m.name}m={m}i={i}A={A}reload={reload}/>)}
                {!models.length&&<div className="muted small">No models yet. Refresh to look again.</div>}</div>
        </div></div>
    </div>}function МоделиВсе(){const A=useApp();const[n,setN]=useState(0);const[list,reloadP,err]=useLoad("/api/providers",[n]);const[models,reloadM]=useLoad("/api/models",[n]);const[presets]=useLoad("/api/presets");const[sel,setSel]=useState(null);const[f,setF]=useState(null);const[busy,setBusy]=useState(false);const[res,setRes]=useState(null);const reload=()=>{reloadP();reloadM()};const mine=list||[];const byProv=name=>(models||[]).filter(m=>m.provider===name);const builtin=(models||[]).filter(m=>!mine.some(p=>p.name===m.provider));const pick=pr=>{if(sel===pr.id){setSel(null);return}const was=mine.find(x=>x.name===pr.id);setRes(null);setSel(pr.id);setF({name:pr.id==="custom"?"":pr.id,label:pr.id==="custom"?"":pr.label,kind:was?.kind||pr.kind,base_url:was?.base_url||pr.base_url,api_key:was?.api_key||"",needKey:pr.key,custom:pr.id==="custom"})};const edit=p=>{const pr=(presets||[]).find(x=>x.id===p.name);setRes(null);setSel(pr?pr.id:"custom");setF({name:p.name,label:p.label||p.name,kind:p.kind,base_url:p.base_url,api_key:p.api_key||"",needKey:true,custom:!pr,old:true});setTimeout(()=>document.querySelector(".pv-form")?.scrollIntoView({behavior:"smooth",block:"center"}),60)};const connect=async()=>{setBusy(true);setRes(null);const name=f.custom&&!f.old?(f.name||f.label).trim().toLowerCase().replace(/[^a-z0-9_]+/g,"_").replace(/^[^a-z]+/,""):f.name;try{const r=await api("/api/providers/connect","POST",{name,label:f.label||name,kind:f.kind,base_url:f.base_url.trim(),api_key:f.api_key.trim()});setRes(r);reload();A.loadBoot()}catch(e){setRes({error:e.message})}setBusy(false)};const готов=f&&f.base_url.trim()&&(!f.needKey||f.api_key.trim())&&(!f.custom||f.old||(f.label||f.name).trim());const cur=(presets||[]).find(x=>x.id===sel);return<div className="set-sec models-all">
        <Подключить готово={()=>setN(x=>x+1)}/>
        <h3>Your providers</h3><Err e={err}/>
        <div className="pv-list">
            {mine.map(p=><КартаПровайдера key={p.name}p={p}models={byProv(p.name)}A={A}reload={reload}onEdit={()=>edit(p)}/>)}
            {builtin.length>0&&<КартаПровайдера p={{name:"built-in",label:"Built-in (model.py)",kind:"openai",file_exists:false}}models={builtin}A={A}reload={reload}/>}
            {list&&!mine.length&&!builtin.length&&<div className="muted small">Nothing connected yet. Pick a provider below.</div>}
        </div>
        <h3>Add a provider</h3>
        <small className="muted">Pick one, paste your key. The models your key can use are added for you.</small>
        <div className="pv-grid">{(presets||[]).map((pr,i)=>{const on=mine.some(x=>x.name===pr.id);return<button key={pr.id}style={{"--i":i}}className={`pv-tile ${sel===pr.id?"sel":""} ${on?"have":""}`}onClick={()=>pick(pr)}>
            <Моно t={pr.id==="custom"?"+":pr.label}/><span className="ell">{pr.id==="custom"?"Custom":pr.label.replace(" (local)","")}</span>{pr.base_url.includes("localhost")&&<small>local</small>}{on&&<I.Check size={13}className="pv-on"/>}</button>})}</div>
        <Мягко className="pv-form-wrap">{f&&sel&&<div className="pv-form"key={sel+(f.old?":e":"")}>
            <div className="pv-form-h"><Моно t={f.custom?f.label||"+":cur?.label}big/><div className="grow"><b>{f.old?`Update ${f.label}`:f.custom?"Custom provider":`Connect ${cur?.label}`}</b><small className="muted block">{f.custom?"Any OpenAI- or Anthropic-style API":f.kind==="anthropic"?"Anthropic Messages API":"OpenAI-compatible API"}</small></div>
                <button className="icon-btn sm"onClick={()=>{setSel(null);setF(null);setRes(null)}}aria-label="Close"><I.X size={16}/></button></div>
            {f.custom&&!f.old&&<Field label="Name"><input value={f.label}onChange={e=>setF({...f,label:e.target.value})}placeholder="My provider"/></Field>}
            {f.custom&&<Field label="API style"><div className="seg">{[["openai","OpenAI"],["anthropic","Anthropic"]].map(([id,l])=><button key={id}type="button"className={f.kind===id?"on":""}onClick={()=>setF({...f,kind:id})}>{l}</button>)}</div></Field>}
            <Field label="API key"hint={f.needKey?f.old?"Leave as is to keep the saved key":"":"Not needed for a local server"}><input type="password"autoComplete="off"value={f.api_key}onChange={e=>setF({...f,api_key:e.target.value})}placeholder={f.needKey?f.kind==="anthropic"?"sk-ant-…":"sk-…":"optional"}/></Field>
            <Field label="API URL"><input value={f.base_url}onChange={e=>setF({...f,base_url:e.target.value})}placeholder="https://…/v1"dir="ltr"/></Field>
            <button className={`btn primary pv-go ${busy?"busy":""}`}disabled={!готов||busy}onClick={connect}>{busy?<><Spin/>Finding your models…</>:<>{f.old?"Save & refresh models":"Connect"}<I.ArrowRight size={15}/></>}</button>
            {res?.error&&<div className="msg-err">{res.error}</div>}
            {res?.models&&<div className="pv-found"><div className="cn-ok"><I.Check size={15}/>{res.models.length} models ready{res.added.length&&res.added.length!==res.models.length?` · ${res.added.length} new`:""}{res.removed?.length?` · ${res.removed.length} removed`:""}</div>
                <div className="pv-chips">{res.models.slice(0,60).map((id,i)=><span key={id}className="pv-chip mono"style={{"--i":Math.min(i,20)}}>{id}</span>)}{res.models.length>60&&<span className="pv-chip">+{res.models.length-60}</span>}</div></div>}
        </div>}</Мягко>
        <Local/>
    </div>}function Local(){const A=useApp();const[list,reload,err]=useLoad("/api/local");const[jobs,setJobs]=useState([]);const[f,setF]=useState({name:"",repo:""});const[files,setFiles]=useState({});useEffect(()=>{const t=setInterval(()=>api("/api/local/jobs").then(j=>{setJobs(j);if(j.some(x=>x.done||x.status==="done"))reload()}).catch(()=>{}),2500);return()=>clearInterval(t)},[]);const listFiles=async l=>{setFiles(x=>({...x,[l.name]:"loading"}));try{const r=await api("/api/local/files","POST",{repo:l.repo});setFiles(x=>({...x,[l.name]:r.files}))}catch(e){setFiles(x=>({...x,[l.name]:null}));A.notify(e.message)}};const download=async(l,file)=>{try{await api("/api/local/download","POST",{name:l.name,file:typeof file==="string"?file:file.name||file.file});A.notify("Download started")}catch(e){A.notify(e.message)}};return<div className="set-sec">
        <h3>Local GGUF models</h3><Err e={err}/>
        <p className="muted small">Android does not embed a GGUF inference engine. Downloads are stored on this device; to run one, set <b>TITAN_LOCAL_URL</b> in Environment to an Ollama or llama.cpp OpenAI-compatible server that serves the model. Until then it will not appear in the model picker.</p>
        {jobs.filter(j=>!j.done).map((j,i)=><div key={i}className="pill">{j.name||j.file}: {j.status||""} {j.progress!=null?`${Math.round(j.progress*(j.progress<=1?100:1))}%`:""} {j.error||""}</div>)}
        <div className="list">{(list||[]).map(l=><div className="li col"key={l.name}>
            <div className="row"><I.HardDrive size={16}/><div className="grow"><b>{l.name}</b>{l.runnable?<small className="badge ok">ready</small>:l.downloaded?<small className="badge">needs runtime</small>:null}<small className="muted block">{l.repo}{l.file?` · ${l.file}`:""}{l.size?` · ${l.size}`:""}</small></div>
                <button className="btn ghost sm"onClick={()=>listFiles(l)}>{l.downloaded?"Files":"Download…"}</button>
                <button className="icon-btn sm"onClick={async()=>{if(await ask(`Remove ${l.name}? (also delete downloaded files)`)){await api(`/api/local/${enc(l.name)}?files=1`,"DELETE").catch(e=>A.notify(e.message));reload();A.loadBoot()}}}><I.Trash2 size={15}/></button></div>
            {files[l.name]==="loading"&&<Spin/>}
            {Array.isArray(files[l.name])&&<div className="list scroll">{files[l.name].map(x=>{const n=typeof x==="string"?x:x.name||x.file;return<div className="li"key={n}><span className="grow mono small">{n}{x.size?` · ${x.size}`:""}</span><button className="btn ghost sm"onClick={()=>download(l,x)}>Download</button></div>})}</div>}
        </div>)}</div>
        <h3>Add from HuggingFace</h3>
        <div className="row"><input placeholder="name"value={f.name}onChange={e=>setF({...f,name:e.target.value})}/><input placeholder="user/repo-GGUF"value={f.repo}onChange={e=>setF({...f,repo:e.target.value})}/>
            <Появится when={f.name&&f.repo}><button className="btn primary"onClick={async()=>{try{await api("/api/local","POST",f);setF({name:"",repo:""});reload()}catch(e){A.notify(e.message)}}}>Add</button></Появится></div>
    </div>}function Поле({значение,задать,отправить,placeholder,моно,строк=3,занят,подпись="Send"}){const есть=!!значение.trim();return<div className={`grow-box ${есть?"has":""}`}>
        <textarea rows={строк}dir="auto"className={моно?"mono":""}value={значение}placeholder={placeholder}spellCheck={false}onChange={e=>задать(e.target.value)}onKeyDown={e=>{if(e.key==="Enter"&&(e.metaKey||e.ctrlKey)&&есть)отправить()}}/>
        <div className="gb-bar"><span className="grow"/><button type="button"className="gb-send"disabled={!есть||занят}onClick={отправить}>{занят?<Spin/>:<>{подпись}<I.ArrowUp size={15}/></>}</button></div>
    </div>}function Подключить({готово}){const A=useApp();const[curl,setCurl]=useState("");const[чат,setЧат]=useState(null);const[ход,setХод]=useState(null);const[ответ,setОтвет]=useState("");const[итог,setИтог]=useState(null);const стоп=useRef(null);useEffect(()=>()=>стоп.current?.abort(),[]);const следить=async cid=>{const ac=new AbortController;стоп.current=ac;const L={blocks:[],files:[],status:"working"};setХод({...L});await followRun(cid,0,{signal:ac.signal,onEvent:ev=>{applyEvent(L,ev);setХод({...L,blocks:[...L.blocks]})}});if(ac.signal.aborted)return;setХод(h=>({...h,done:true}));try{const r=await api("/api/builder/register","POST",{chat:cid});setИтог(r);A.loadBoot();готово?.()}catch(e){setИтог({error:e.message})}};const начать=async()=>{setИтог(null);try{const r=await api("/api/builder/start","POST",{curl});setЧат(r.chat);следить(r.chat)}catch(e){A.notify(e.message)}};const вопрос=ход?.blocks.slice().reverse().find(b=>b.type==="ask"&&b.a==null);const шаги=(ход?.blocks||[]).filter(b=>b.type==="tool").slice(-4);const текст=(ход?.blocks||[]).filter(b=>b.type==="text").map(b=>b.text).join("").replace(/REGISTER:.*$/m,"").trim();const ответить=async()=>{try{await api(`/api/chats/${чат}/answer`,"POST",{id:вопрос.id,ok:true,text:ответ.trim()});setОтвет("")}catch(e){A.notify(e.message)}};return<div className="connect">
        <div className="cn-head"><span className="cn-ic"><I.Plug size={16}/></span><div><b>Connect an API</b><small className="muted block">Paste a curl command. The agent tests it and writes the provider file.</small></div></div>
        {!чат&&<Поле значение={curl}задать={setCurl}отправить={начать}моно строк={4}подпись="Connect"placeholder={['curl -N "https://api.example.com/v1/chat" \\','  -H "Content-Type: application/json" \\',`  -d '{"prompt":"hi"}'`].join("\n")}/>}
        {чат&&<div className="cn-run">
            {шаги.map((b,i)=><div key={b.id||i}className={`cn-step ${b.status}`}>{b.status==="run"?<Spin/>:b.status==="err"?<I.X size={13}/>:<I.Check size={13}/>}<span className="ell">{b.title||b.label||b.kind}</span></div>)}
            {!ход?.done&&!вопрос&&<div className="cn-step run"><Spin/><span>{ход?.status==="thinking"?"Thinking…":"Working…"}</span></div>}
            {вопрос&&<div className="cn-ask"><Markdown content={вопрос.q}/><Поле значение={ответ}задать={setОтвет}отправить={ответить}строк={2}placeholder="Your answer"/></div>}
            {ход?.done&&текст&&<div className="cn-sum"><Markdown content={текст}/></div>}
            {итог&&(итог.error?<div className="msg-err">{итог.error}</div>:<div className="cn-ok"><I.Check size={15}/>api/{итог.provider}.py ready{итог.added?.length?` · added ${итог.added.join(", ")}`:""}</div>)}
            {ход?.done&&<button className="btn ghost sm"onClick={()=>{setЧат(null);setХод(null);setИтог(null);setCurl("")}}>Connect another</button>}
        </div>}
    </div>}function Mcp(){const A=useApp();const[list,reload,err]=useLoad("/api/mcp");const[cat,reloadCat]=useLoad("/api/mcp-catalog");const[live,setLive]=useState(null);useEffect(()=>{let жив=true;const го=()=>api("/api/mcp-live").then(d=>жив&&setLive(d)).catch(()=>{});го();const t=setInterval(го,2500);return()=>{жив=false;clearInterval(t)}},[]);const state=n=>(live?.servers||[]).find(x=>x.name===n);const empty={name:"",type:"stdio",command:"",args:"",url:"",env:""};const[f,setF]=useState(null);const[исх,setИсх]=useState(null);const[ключи,setКлючи]=useState(null);useEffect(()=>{if(f&&!исх)setИсх(f);if(!f)setИсх(null)},[f]);const грязно=f&&исх&&JSON.stringify(f)!==JSON.stringify(исх);const edit=s=>setF({name:s.name,type:s.type==="sse"?"http":s.type,command:s.command||"",args:(s.args||[]).map(a=>/\s/.test(a)?JSON.stringify(a):a).join(" "),url:s.url||"",env:Object.entries(s.env||{}).map(([k,v])=>`${k}=${v}`).join("\n"),old:true});const kv=t=>{const o={};for(const line of t.split("\n")){const i=line.indexOf("=");if(i>0)o[line.slice(0,i).trim()]=line.slice(i+1).trim()}return o};const save=async()=>{try{const r=await api(`/api/mcp/${enc(f.name)}`,"PUT",f.type==="http"?{url:f.url,headers:kv(f.env)}:{command:f.command,args:f.args,env:kv(f.env)});A.notify(r?.note||"Saved");setF(null);reload();reloadCat()}catch(e){A.notify(e.message)}};const добавить=async(c,env)=>{try{await api(`/api/mcp/${enc(c.id)}`,"PUT",{command:c.command,args:c.args,env});A.notify(`${c.name} added, connecting…`);setКлючи(null);reload();reloadCat()}catch(e){A.notify(e.message)}};const клик=c=>{if(c.added)return;if((c.env||[]).length)setКлючи({c,v:{}});else добавить(c,{})};return<div className="set-sec">
        <h3>MCP servers</h3><Err e={err}/>
        <p className="muted small">Every connected server's tools are handed to the model. Changes apply at once. Text-only models get images and audio as files plus a text description.</p>
        <div className="list">{(list||[]).map(s=>{const st=state(s.name);return<div className="li"key={s.name}><span className={`dot-s ${st?.state==="ready"?"ok":st?.state==="connecting"?"wait":st?.state==="error"?"bad":""}`}/><div className="grow"><b>{s.name}</b><small className="badge">{s.type==="sse"?"http":s.type}</small>
            {st&&<small className="badge">{st.state==="ready"?`${st.tools} tools`:st.state}</small>}
            <small className="muted block mono ell">{st?.state==="error"?st.error:s.url?s.url:`${s.command} ${(s.args||[]).join(" ")}`}</small></div>
            <button className="btn ghost sm"onClick={()=>edit(s)}>Edit</button>
            <button className="icon-btn sm"onClick={async()=>{if(await ask(`Delete MCP server ${s.name}?`)){await api(`/api/mcp/${enc(s.name)}`,"DELETE").catch(e=>A.notify(e.message));reload();reloadCat()}}}><I.Trash2 size={15}/></button></div>})}</div>
        <h3>Ready-made</h3>
        <div className="mcp-cat">{(cat||[]).map(c=><button key={c.id}className={`mcp-card ${c.added?"done":""}`}onClick={()=>клик(c)}disabled={c.added}title={c.runtime_ok?"":`Needs ${c.needs} on this machine`}>
            <span className="mc-ic"><I.IconByName name={c.icon}size={17}/></span>
            <span className="mc-t"><b>{c.name}</b><small>{c.desc}</small></span>
            <span className="mc-act">{c.added?<I.Check size={15}/>:<I.Plus size={15}/>}</span>
            {!c.runtime_ok&&!c.added&&<em className="mc-warn">needs {c.needs}</em>}</button>)}</div>
        {ключи&&<div className="form-box"><b>{ключи.c.name}</b>
            {ключи.c.env.map(e=><Field key={e.key}label={e.label}><input type={e.secret?"password":"text"}autoFocus value={ключи.v[e.key]||""}onChange={x=>setКлючи({...ключи,v:{...ключи.v,[e.key]:x.target.value}})}placeholder={e.key}/></Field>)}
            <div className="row"><Появится when={ключи.c.env.every(e=>(ключи.v[e.key]||"").trim())}><button className="btn primary"onClick={()=>добавить(ключи.c,ключи.v)}>Add</button></Появится><button className="btn ghost"onClick={()=>setКлючи(null)}>Cancel</button></div></div>}
        {!f?<button className="btn ghost"onClick={()=>setF(empty)}><I.Plus size={15}/>Add custom server</button>:<div className="form-box">
            <div className="grid2">
                <Field label="Name"><input value={f.name}disabled={f.old}onChange={e=>setF({...f,name:e.target.value})}/></Field>
                <Field label="Transport"><Pick title="Transport"value={f.type}onChange={v=>setF({...f,type:v})}options={[{value:"stdio",label:"stdio",hint:"Runs a command"},{value:"http",label:"HTTP / SSE",hint:"Connects to a URL"}]}/></Field>
                {f.type==="http"?<Field label="URL"><input value={f.url}onChange={e=>setF({...f,url:e.target.value})}placeholder="https://host/mcp"/></Field>:<>
                    <Field label="Command"><input value={f.command}onChange={e=>setF({...f,command:e.target.value})}placeholder="npx"/></Field>
                    <Field label="Arguments"><input value={f.args}onChange={e=>setF({...f,args:e.target.value})}placeholder="-y @modelcontextprotocol/server-memory"/></Field></>}
            </div>
            <Field label={f.type==="http"?"Headers (Name=value per line)":"Environment (KEY=value per line)"}><textarea rows={3}value={f.env}onChange={e=>setF({...f,env:e.target.value})}/></Field>
            <div className="row"><Появится when={грязно&&f.name}><button className="btn primary"onClick={save}>Save</button></Появится><button className="btn ghost"onClick={()=>setF(null)}>{грязно?"Cancel":"Close"}</button></div>
        </div>}
        <Абилки/>
    </div>}function Абилки(){const A=useApp();const[models,reload]=useLoad("/api/models");const ALL=["image","audio","video"];const set=async(m,mods)=>{try{await api(`/api/modalities/${enc(m.name)}`,"PUT",{mods});reload()}catch(e){A.notify(e.message)}};if(!models?.length)return null;return<><h3>What each model can see</h3>
        <p className="muted small">Text always works. A model that can't see a type gets it as a saved file plus a text description.</p>
        <div className="list">{models.slice(0,40).map(m=><div className="li"key={m.name+m.provider}><div className="grow ell"><b>{m.name}</b></div>
            {ALL.map(k=>{const on=(m.mods||[]).includes(k);return<button key={k}className={`btn sm ${on?"primary":"ghost"}`}onClick={()=>set(m,["text",...ALL.filter(x=>x===k?!on:(m.mods||[]).includes(x))])}>{k}</button>})}</div>)}</div></>}function Editor({kind:kind2}){const A=useApp();const[list,reload,err]=useLoad(`/api/${kind2}`);const[q,setQ]=useState("");const[cur,setCur]=useState(null);const[gen,setGen]=useState({desc:"",busy:false});const open=async n=>{try{const d=await api(`/api/${kind2}/${enc(n)}`);const c=d.content??d.text??"";setCur({name:n,content:c,base:c,custom:d.custom})}catch(e){A.notify(e.message)}};const save=async()=>{try{await api(`/api/${kind2}/${enc(cur.name)}`,"PUT",{content:cur.content});A.notify("Saved");setCur({...cur,base:cur.content,isNew:false});reload()}catch(e){A.notify(e.message)}};const generate=async()=>{setGen(g=>({...g,busy:true}));try{const r=await api("/api/generate","POST",{kind:kind2==="skills"?"skill":"tool",description:gen.desc,model:A.boot?.default_model});const nm=(r.content.match(/^name:\s*([a-z0-9_-]+)/m)||[])[1];setCur({name:cur?.name||nm||"",content:r.content,isNew:true})}catch(e){A.notify(e.message)}setGen(g=>({...g,busy:false}))};const shown=(list||[]).filter(x=>!q||x.name.toLowerCase().includes(q.toLowerCase())||(x.description||x.doc||"").toLowerCase().includes(q.toLowerCase()));if(cur)return<div className="set-sec">
        <div className="row"><button className="icon-btn sm"onClick={()=>setCur(null)}><I.ChevronLeft size={16}/></button>
            {cur.isNew?<input placeholder={kind2==="skills"?"skill-name":"tool_name"}value={cur.name}onChange={e=>setCur({...cur,name:e.target.value})}/>:<b>{cur.name}</b>}
            <span className="grow"/><Появится when={cur.name&&cur.content!==(cur.base??"")}><button className="btn primary sm"onClick={save}>Save</button></Появится>
            {!cur.isNew&&<button className="icon-btn sm"title="Delete"onClick={async()=>{if(await ask(`Delete ${cur.name}?`)){try{await api(`/api/${kind2}/${enc(cur.name)}`,"DELETE");setCur(null);reload()}catch(e){A.notify(e.message)}}}}><I.Trash2 size={15}/></button>}</div>
        {cur.isNew&&<div className="row"><input className="grow"placeholder={`Describe the ${kind2==="skills"?"skill":"tool"}, the model writes it`}value={gen.desc}onChange={e=>setGen({...gen,desc:e.target.value})}/><button className="btn ghost"disabled={!gen.desc||gen.busy}onClick={generate}>{gen.busy?<Spin/>:<I.Sparkles size={14}/>}Write it</button></div>}
        <textarea className="code-edit"spellCheck={false}dir="auto"value={cur.content}onChange={e=>setCur({...cur,content:e.target.value})}placeholder={kind2==="skills"?"---\nname: my-skill\ndescription: When to use it\n---\n\nInstructions…":'# What the tool does and how to call it\n\ndef run(arg):\n    return "result"\n'}/>
    </div>;return<div className="set-sec">
        <div className="row"><h3 className="grow">{kind2==="skills"?`Skills (${list?.length??"…"})`:`Tools (${list?.length??"…"})`}</h3><button className="btn ghost sm"onClick={()=>setCur({name:"",content:"",isNew:true})}><I.Plus size={14}/>New</button></div>
        <Err e={err}/>
        <div className="pop-search"><I.Search size={14}/><input placeholder="Search…"value={q}onChange={e=>setQ(e.target.value)}/></div>
        {!list?<Spin/>:<div className="list">{shown.slice(0,200).map(x=><button className="li btn-li"key={x.name}onClick={()=>open(x.name)}>
            {kind2==="skills"?<I.BookOpen size={16}/>:<I.Wrench size={16}/>}
            <div className="grow ell"><b>{x.name}</b>{x.custom&&<small className="badge">custom</small>}{x.syntax_error&&<small className="badge err">syntax error</small>}<small className="muted block ell">{x.description||x.doc||(x.functions||[]).join(", ")}</small></div><I.ChevronRight size={15}/></button>)}
            {shown.length>200&&<div className="muted small">200 of {shown.length}. Search to narrow it.</div>}</div>}
    </div>}function Env(){const A=useApp();const[d,reload,err]=useLoad("/api/env");const[f,setF]=useState({key:"",value:""});const save=async()=>{try{await api("/api/env","PUT",f);setF({key:"",value:""});reload()}catch(e){A.notify(e.message)}};return<div className="set-sec">
        <h3>Environment variables</h3><Err e={err}/>
        <div className="list">{(d?.vars||[]).map(v=><div className="li"key={v.key}><I.KeyRound size={16}/><div className="grow"><b className="mono">{v.key}</b><small className="muted block mono">{v.value}</small></div>
            <button className="icon-btn sm"onClick={async()=>{await api(`/api/env/${enc(v.key)}`,"DELETE").catch(e=>A.notify(e.message));reload()}}><I.Trash2 size={15}/></button></div>)}</div>
        <div className="row"><input placeholder="KEY"value={f.key}onChange={e=>setF({...f,key:e.target.value})}/><input type="password"placeholder="value"value={f.value}onChange={e=>setF({...f,value:e.target.value})}/><Появится when={f.key&&f.value}><button className="btn primary"onClick={save}>Set</button></Появится></div>
        {d?.hints?.length>0&&<><h3>Suggestions</h3><div className="list">{d.hints.map(h=><button key={h.key}className="li btn-li"onClick={()=>setF({key:h.key,value:""})}><span className="mono">{h.key}</span><small className="muted grow">{h.desc}</small></button>)}</div></>}
    </div>}function сжать(файл){return new Promise((ok,fail)=>{const img=new Image;const url=URL.createObjectURL(файл);img.onload=()=>{const n=256,c=document.createElement("canvas");c.width=c.height=n;const k=Math.min(img.width,img.height);c.getContext("2d").drawImage(img,(img.width-k)/2,(img.height-k)/2,k,k,0,0,n,n);URL.revokeObjectURL(url);ok(c.toDataURL("image/jpeg",.86))};img.onerror=()=>fail(new Error("Can't read that image"));img.src=url})}function Профиль(){const A=useApp();const п=A.профиль||{};const[имя,setИмя]=useState(п.name||"");const[старый,setСтарый]=useState("");const[новый,setНовый]=useState("");const[занят,setЗанят]=useState("");const фото=useRef(null);const сохранить=async(тело,что)=>{setЗанят(что);try{A.задатьПрофиль(await api("/api/auth/profile","POST",тело));A.notify("Saved");return true}catch(e){A.notify(e.message);return false}finally{setЗанят("")}};return<div className="set-sec profile">
        <div className="pf-top">
            <div className="pf-pic">
                <Аватар email={п.email}src={п.avatar}size={88}/>
                <button className="pf-pen"onClick={()=>фото.current?.click()}aria-label="Change photo">{занят==="pic"?<Spin/>:<I.Pencil size={13}/>}</button>
                <input ref={фото}type="file"accept="image/*"hidden onChange={async e=>{const f=e.target.files[0];e.target.value="";if(!f)return;try{await сохранить({avatar:await сжать(f)},"pic")}catch(x){A.notify(x.message)}}}/>
            </div>
            <div className="pf-who"><b>{п.name||(п.email||"").split("@")[0]}</b><small className="muted">{п.email}</small><span className="pf-badge">Admin</span></div>
        </div>
        {п.avatar&&<button className="btn ghost sm"onClick={()=>сохранить({avatar:""},"pic")}>Use generated picture</button>}
        <label className="pf-field"><span>Name</span><input value={имя}maxLength={60}placeholder={(п.email||"").split("@")[0]}onChange={e=>setИмя(e.target.value)}/></label>
        <Появится when={имя.trim()!==(п.name||"")}><button className="btn primary sm"disabled={занят==="name"}onClick={()=>сохранить({name:имя.trim()},"name")}>{занят==="name"?<Spin/>:"Save"}</button></Появится>
        <label className="pf-field"><span>Email</span><input value={п.email||""}disabled/></label>
        <h3>Password</h3>
        <label className="pf-field"><span>Current</span><input type="password"autoComplete="current-password"value={старый}onChange={e=>setСтарый(e.target.value)}/></label>
        <label className="pf-field"><span>New</span><input type="password"autoComplete="new-password"value={новый}onChange={e=>setНовый(e.target.value)}/></label>
        {новый&&новый.length<8&&<small className="muted">8+ characters</small>}
        <Появится when={старый&&новый.length>=8}><button className="btn primary sm"disabled={занят==="pw"}onClick={async()=>{if(await сохранить({old:старый,new:новый},"pw")){setСтарый("");setНовый("")}}}>{занят==="pw"?<Spin/>:"Change password"}</button></Появится>
        <h3>Session</h3>
        <button className="btn sm danger"onClick={A.выйти}>Log out</button>
    </div>}function Keys(){const K=kind(),tv=K==="tv";const[map,setMap]=useState(()=>getMap(K));const[cap,setCap]=useState(null);useEffect(()=>{const f=()=>setMap(getMap(K));addEventListener("ps-keys",f);return()=>removeEventListener("ps-keys",f)},[K]);useEffect(()=>{if(!cap)return;const h=e=>{e.preventDefault();e.stopPropagation();if(e.key==="Escape"&&!tv)return setCap(null);const c=combo(e);if(!c)return;setBinding(K,cap,c);setCap(null)};addEventListener("keydown",h,true);return()=>removeEventListener("keydown",h,true)},[cap,K,tv]);const sendBy=map.send==="Enter"&&map.newline==="Shift+Enter"?"enter":map.send==="Mod+Enter"&&map.newline==="Enter"?"mod":"";return<div className="set-sec">
        <h3>{tv?"Remote buttons":"Keyboard shortcuts"}</h3>
        <small className="muted">{tv?"Choose which remote button does what. Arrow keys and OK always move around the screen.":"Click a shortcut, then press the keys you want. If the keys are already used, the two shortcuts swap."}</small>
        {!tv&&<><h3>Message box</h3>
            <div className="seg seg-keys">
                <button className={sendBy==="enter"?"on":""}onClick={()=>setMany(K,{send:"Enter",newline:"Shift+Enter"})}>Enter sends</button>
                <button className={sendBy==="mod"?"on":""}onClick={()=>setMany(K,{send:"Mod+Enter",newline:"Enter"})}>{pretty("Mod+Enter")} sends</button>
            </div></>}
        <h3>{tv?"Buttons":"Shortcuts"}</h3>
        <div className="set-card">
            {INFO[K].map(([id,l,d])=><div key={id}className="set-row">
                <span className="grow">{l}{d&&<small className="muted block">{d}</small>}</span>
                <span className="kb-act"><button type="button"className={`btn sm ${cap===id?"primary":""}`}onClick={()=>setCap(cap===id?null:id)}>{cap===id?tv?"Press a button…":"Press keys…":pretty(map[id])}</button>
                    <button type="button"className="icon-btn sm kb-x"disabled={!map[id]}aria-label={`Remove shortcut: ${l}`}title="Remove shortcut"onClick={()=>{setCap(null);setBinding(K,id,"")}}><I.X size={14}/></button></span>
            </div>)}
        </div>
        <div className="row"><button className="btn ghost"onClick={()=>{setCap(null);resetKeys(K)}}><I.RotateCcw size={15}/>Reset to defaults</button></div>
    </div>}const TABS_ALL=[["profile","Profile",I.User||I.Settings],["general","General",I.Settings],["models","Models & APIs",I.Bot],["mcp","MCP",I.Plug],["skills","Skills",I.BookOpen],["tools","Tools",I.Wrench],["env","Environment",I.KeyRound]];const TILE_D={keys:kind()==="tv"?"Remote buttons":"Keys and commands",general:"Model and chat defaults",models:"Providers and keys",mcp:"Connected servers",skills:"Agent know-how",tools:"Custom tools",env:"Variables"};const мобильный=()=>matchMedia("(max-width: 700px)").matches;export default function SettingsModal({onClose}){const[узко,setУзко]=useState(мобильный);useEffect(()=>{const m=matchMedia("(max-width: 700px)"),f=()=>setУзко(m.matches);m.addEventListener("change",f);return()=>m.removeEventListener("change",f)},[]);useEffect(()=>{if(!узко)setTab(t=>t||"profile")},[узко]);const A=useApp();const K=kind();const TABS=K==="touch"?TABS_ALL:[...TABS_ALL,["keys",K==="tv"?"Remote":"Shortcuts",K==="tv"?I.Tv:I.Keyboard]];const п=A.профиль||{};const[tab,setTab]=useState(()=>{const t=window.__psTab;window.__psTab="";return t&&TABS.some(x=>x[0]===t)?t:мобильный()?null:"profile"});useEffect(()=>{const k=e=>{if(e.key==="Escape"){if(tab&&мобильный())setTab(null);else выйтиRef.current()}};addEventListener("keydown",k);return()=>removeEventListener("keydown",k)},[onClose,tab]);const выйтиRef=useRef(()=>onClose());const[уходит,setУходит]=useState(false);const выйти=()=>{if(уходит)return;setУходит(true);setTimeout(onClose,kind()==="touch"?360:340)};выйтиRef.current=выйти;const назад=()=>tab&&мобильный()?setTab(null):выйти();const имя=TABS.find(t=>t[0]===tab)?.[1];const листом=K==="touch";const страница=useRef(null);useLayoutEffect(()=>{const pg=страница.current,hd=pg?.querySelector(".modal-head");if(!hd)return;const put=()=>pg.style.setProperty("--sh",hd.offsetHeight-14+"px");put();const ro=new ResizeObserver(put);ro.observe(hd);return()=>ro.disconnect()},[]);const[открывается,setОткрывается]=useState(true);useLayoutEffect(()=>{const el=страница.current;if(el&&!листом){const sb=document.querySelector(".sidebar");el.style.setProperty("--sb-w",`${Math.round(Math.max(sb?sb.getBoundingClientRect().width:0,56))}px`)}if(el&&листом){const b=[...document.querySelectorAll(".side-gear")].map(x=>x.getBoundingClientRect()).find(r2=>r2.width&&r2.right>0&&r2.left<innerWidth);const r=b||{top:innerHeight-64,left:12,width:52,height:52,right:64,bottom:innerHeight-12};Object.entries({"--ft":r.top,"--fr":el.clientWidth-r.right,"--fb":el.clientHeight-r.bottom,"--fl":r.left,"--frad":r.height/2}).forEach(([k,v])=>el.style.setProperty(k,Math.max(0,v)+"px"))}const t=setTimeout(()=>setОткрывается(false),560);return()=>clearTimeout(t)},[]);return<div ref={страница}className={`settings-page ${листом?"sp-sheet":"sp-panel"} ${tab?"in-tab":"at-root"} ${открывается?"opening":""} ${уходит?"leaving":""}`}onPointerDown={e=>{if(!листом&&e.target===e.currentTarget)выйти()}}>
        <div className="modal settings"role="dialog"aria-label="Settings">
            <div className="modal-head"><button className="icon-btn"onClick={назад}aria-label="Back"><I.ChevronLeft size={18}/></button>
                <h2><span className="t-root">Settings</span><span className="t-tab">{имя}</span></h2><span className="grow"/>
                <button className="icon-btn close-x"onClick={выйти}aria-label="Close"><I.X size={18}/></button></div>
            <div className="settings-body">
                <nav className="set-nav">
                    <button className={`set-me ${tab==="profile"?"on":""}`}onClick={()=>setTab("profile")}><Аватар email={п.email}src={п.avatar}size={40}/><span className="grow ell"><b>{п.name||(п.email||"").split("@")[0]}</b><small className="muted block ell">{п.email}</small></span><I.ChevronRight size={16}className="m-only"/></button>
                    <div className="set-group">{TABS.slice(1).map(([id,l,Ic])=><button key={id}className={tab===id?"on":""}onClick={()=>setTab(id)}><span className="set-ic"><Ic size={16}/></span><span className="grow">{l}<small className="tile-d">{TILE_D[id]}</small></span><I.ChevronRight size={15}className="m-only"/></button>)}</div>
                    {узко&&<Appearance/>}
                    <div className="credit">Developed by <b>DarkPs</b> · <a href="https://dark.ps"target="_blank"rel="noopener noreferrer">dark.ps</a><br/>Licensed under <bdi>DarkPs/FanuonAI</bdi></div>
                </nav>
                {tab&&<div className="set-content"key={tab}>
                    {tab==="profile"&&<><Профиль/>{!узко&&<Appearance/>}</>}
                    {tab==="general"&&<General/>}
                    {tab==="models"&&<МоделиВсе/>}
                    {tab==="mcp"&&<Mcp/>}
                    {tab==="skills"&&<Editor key="s"kind="skills"/>}
                    {tab==="tools"&&<Editor key="t"kind="tools"/>}
                    {tab==="env"&&<Env/>}
                    {tab==="keys"&&<Keys/>}
                </div>}
            </div>
        </div>
    </div>}
