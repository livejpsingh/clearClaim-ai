import React, {useEffect, useMemo, useState} from 'react';
import {createRoot} from 'react-dom/client';
import Keycloak from 'keycloak-js';
import {AlertTriangle, ArrowRight, Check, CheckCircle2, CircleHelp, ClipboardCheck, Clock3, FileStack, FileText, MoreHorizontal, RefreshCw, Search, ShieldCheck, Sparkles, X} from 'lucide-react';
import AppHeader from './components/AppHeader';
import AppSidebar from './components/AppSidebar';
import AppFooter from './components/AppFooter';
import ProfileDialog from './components/ProfileDialog';
import LoginPage from './components/LoginPage';
import DocumentsPage from './components/DocumentsPage';
import './style.css';

const keycloak = new Keycloak({url:window.CLEARCLAIM_CONFIG?.keycloakUrl||'http://localhost:8080',realm:'clearclaim',clientId:'clearclaim-web'});
const fallback = [
 {id:'CLM-24091',patient:'Maya R.',date:'2026-11-18',payer:'Northstar Health',provider:'Dr. Elena Brooks',status:'Needs review',risk:'High',score:82,summary:'Type 2 diabetes follow-up · authorization gap',codes:[{code:'E11.9',system:'ICD-10-CM',label:'Type 2 diabetes mellitus without complications',confidence:.94,evidence:'Assessment: type 2 diabetes without stated complication.'},{code:'A4239',system:'HCPCS',label:'Supply allowance for therapeutic CGM',confidence:.78,evidence:'Plan requests a continuous glucose monitor.'}],gaps:['Verify payer authorization for the requested CGM.'],checks:[{title:'Authorization status',detail:'No authorization reference attached to the encounter.',severity:'High'},{title:'Diagnosis support',detail:'Diagnosis is supported by the assessment text.',severity:'Low'}],note:'Follow-up visit for type 2 diabetes. A1c 8.1%. Assessment documents diabetes without stated complication. Continue metformin. Prior authorization for the requested continuous glucose monitor is not in the encounter packet.'},
 {id:'CLM-24088',patient:'Jordan K.',date:'2026-11-18',payer:'Cedar Mutual',provider:'Dr. Marcus Lee',status:'Needs review',risk:'Medium',score:57,summary:'Knee pain evaluation · laterality unclear',codes:[{code:'M25.562',system:'ICD-10-CM',label:'Pain in left knee',confidence:.84,evidence:'History: left knee pain for three weeks.'}],gaps:['Confirm laterality is recorded in the finalized diagnosis field.'],checks:[{title:'Documentation specificity',detail:'Laterality appears in history but is absent from diagnosis field.',severity:'Medium'},{title:'Procedure support',detail:'Imaging order is present; confirm medical necessity under payer policy.',severity:'Medium'}],note:'Patient reports left knee pain for three weeks. Examination notes reduced range of motion. Imaging order is present. Assessment lists knee pain but does not specify laterality in the diagnosis field.'},
 {id:'CLM-24076',patient:'Avery S.',date:'2026-11-17',payer:'Northstar Health',provider:'Dr. Priya Shah',status:'Ready for review',risk:'Low',score:18,summary:'Hypertension follow-up · complete documentation',codes:[{code:'I10',system:'ICD-10-CM',label:'Essential (primary) hypertension',confidence:.96,evidence:'Assessment: essential hypertension.'}],gaps:[],checks:[{title:'Required fields',detail:'Encounter and provider fields are present.',severity:'Low'},{title:'Duplicate check',detail:'No matching synthetic claim found.',severity:'Low'}],note:'Routine follow-up for essential hypertension. Blood pressure 128/78. Continue current medication. No additional procedure requested.'}
];

function App(){
 const [auth,setAuth]=useState(false),[authReady,setAuthReady]=useState(false),[authError,setAuthError]=useState('');
 const [page,setPage]=useState('queue'),[claims,setClaims]=useState(fallback),[selected,setSelected]=useState(fallback[0]),[drawerOpen,setDrawerOpen]=useState(false),[activeTab,setActiveTab]=useState('clinical');
 const [filter,setFilter]=useState('All claims'),[sortBy,setSortBy]=useState('priority'),[query,setQuery]=useState(''),[audit,setAudit]=useState([]),[toast,setToast]=useState(''),[busy,setBusy]=useState(false),[comment,setComment]=useState(''),[editable,setEditable]=useState([]);
 const [profile,setProfile]=useState({displayName:'',email:'',jobTitle:'',phone:''}),[profileDraft,setProfileDraft]=useState({displayName:'',email:'',jobTitle:'',phone:''}),[userMenu,setUserMenu]=useState(false),[profileOpen,setProfileOpen]=useState(false),[profileBusy,setProfileBusy]=useState(false);
 const [batches,setBatches]=useState([]);
 const [ragResult,setRagResult]=useState(null),[ragBusy,setRagBusy]=useState(false),[ragError,setRagError]=useState('');

 useEffect(()=>{
  keycloak.init({onLoad:'check-sso',pkceMethod:'S256',checkLoginIframe:false})
   .then(ok=>{setAuth(ok);setAuthReady(true);if(ok){void load();void loadProfile();}})
   .catch(()=>{setAuthReady(true);setAuthError('Keycloak is starting. Click Retry after the local stack is ready.');});
 },[]);

 const api=async(path,opts={})=>{const token=keycloak.token;if(token)await keycloak.updateToken(25);const res=await fetch('/api'+path,{...opts,headers:{'Content-Type':'application/json',...(keycloak.token?{Authorization:`Bearer ${keycloak.token}`}:{})}});if(!res.ok){const err=new Error((await res.text())||'Request failed');err.status=res.status;throw err;}return res.json();};
 async function load(){try{const data=await api('/dashboard');if(data?.length){setClaims(data);setSelected(prev=>data.find(c=>c.id===prev?.id)||data[0]);}}catch(e){setToast('API is connecting. Demo preview is shown until it is ready.');}}
 async function loadProfile(){try{const data=await api('/profile');setProfile(data);setProfileDraft(data);}catch(e){setToast('Could not load your profile from the user management service.');}}
 async function saveProfile(e){e.preventDefault();setProfileBusy(true);try{const data=await api('/profile',{method:'PUT',body:JSON.stringify(profileDraft)});setProfile(data);setProfileDraft(data);setProfileOpen(false);setToast('Profile updated.');}catch(err){setToast(`Could not update profile: ${err.message}`);}finally{setProfileBusy(false);setTimeout(()=>setToast(''),3500);}}
 function signIn(){keycloak.login({redirectUri:location.origin});}
 function signOut(){keycloak.logout({redirectUri:location.origin});}

 useEffect(()=>{setRagResult(null);setRagError('');if(selected){setEditable((selected.codes||[]).map(x=>({...x})));if(auth){api(`/claims/${selected.id}`).then(full=>setSelected(full)).catch(()=>{});api(`/claims/${selected.id}/audit`).then(setAudit).catch(()=>{});}}},[selected?.id,auth]);

 async function runRagAnalysis(){
  if(!selected)return;
  setRagBusy(true);setRagError('');
  try{
   const data=await api('/analyze',{method:'POST',body:JSON.stringify({encounter_id:selected.id,note:selected.note||selected.summary})});
   setRagResult(data);
   setToast(`RAG analysis complete (${data.analysisMode||'rules'}).`);
  }catch(e){
   setRagError(e.message||'Analysis failed.');
   setToast('Could not run RAG analysis.');
  }finally{
   setRagBusy(false);setTimeout(()=>setToast(''),3500);
  }
 }

 const rows=useMemo(()=>{
  const filtered=claims.filter(c=>{
   const matchFilter=filter==='All claims'||(filter==='High risk'&&c.risk==='High')||(filter==='Medium risk'&&c.risk==='Medium')||(filter==='Low risk'&&c.risk==='Low')||(filter==='Needs review'&&c.status.toLowerCase().includes('review'));
   const matchQuery=`${c.id} ${c.patient} ${c.payer} ${c.summary}`.toLowerCase().includes(query.toLowerCase());
   return matchFilter&&matchQuery;
  });
  return [...filtered].sort((a,b)=>sortBy==='newest'?b.date.localeCompare(a.date):(b.score||0)-(a.score||0));
 },[claims,filter,sortBy,query]);

 async function review(action){
  if(!comment.trim()){setToast('Add a reviewer note before recording a decision.');return;}
  setBusy(true);
  try{
   await api(`/claims/${selected.id}/review`,{method:'POST',body:JSON.stringify({action,comment,codes:action==='modify'?editable:undefined})});
   setToast(`Decision recorded: ${action}.`);
   setComment('');
   await load();
   const a=await api(`/claims/${selected.id}/audit`);
   setAudit(a);
   setActiveTab('audit');
  }catch(e){
   setToast(e.status===403||e.message.includes('403')?'Your Keycloak user needs the coder role.':`Could not save decision: ${e.message}`);
  }finally{
   setBusy(false);
   setTimeout(()=>setToast(''),3500);
  }
 }

 if(!auth)return <LoginPage authReady={authReady} authError={authError} onSignIn={signIn}/>;

 const openCount=claims.filter(x=>!x.status.toLowerCase().includes('approved')).length;
 const approvedCount=claims.filter(x=>x.status.toLowerCase().includes('approved')).length;
 const highRiskCount=claims.filter(x=>x.risk==='High').length;

 return <div className="shell">
  <AppSidebar profile={profile} keycloak={keycloak} page={page} setPage={setPage} openClaimCount={openCount} setFilter={setFilter} onOpenClaim={()=>{setPage('queue');setDrawerOpen(true);}} onEditProfile={()=>{setProfileDraft(profile);setProfileOpen(true);}}/>
  <main className="main">
   <AppHeader profile={profile} keycloak={keycloak} userMenu={userMenu} setUserMenu={setUserMenu} onEditProfile={()=>{setProfileDraft(profile);setProfileOpen(true);setUserMenu(false);}} onSignOut={signOut}/>
   {page==='documents' ? (
    <DocumentsPage claims={claims} batches={batches} setBatches={setBatches} setToast={msg=>{setToast(msg);setTimeout(()=>setToast(''),3000);}}/>
   ) : (
    <div className="content">
     <div className="welcome">
      <div>
       <div className="eyebrow">CODING OPERATIONS / WORK QUEUE <span className="live-dot"/></div>
       <h1>Good morning, {(profile.displayName||keycloak.tokenParsed?.given_name||'Coder').split(' ')[0]}</h1>
       <p>Prioritize claims, inspect evidence, and record a confident decision.</p>
      </div>
      <div className="header-actions">
       <button className="export" onClick={()=>setPage('documents')}><FileStack size={15}/> Documents</button>
       <button className="export" onClick={()=>{void load();setToast('Queue refreshed.');setTimeout(()=>setToast(''),2200);}}><RefreshCw size={14}/> Refresh</button>
       <button className="proto-btn-primary" onClick={()=>{const next=rows[0]||claims[0];if(next){setSelected(next);setActiveTab('clinical');setDrawerOpen(true);}}}>Open next claim <ArrowRight size={15}/></button>
      </div>
     </div>
     <section className="stats">
      <Stat icon={<FileText/>} label="Awaiting review" value={openCount} foot="Across 2 payers" tone="blue"/>
      <Stat icon={<AlertTriangle/>} label="High denial risk" value={highRiskCount} foot="Review first" tone="orange"/>
      <Stat icon={<Clock3/>} label="Avg. review time" value="4.2 min" foot="−18% this month" tone="green"/>
      <Stat icon={<CheckCircle2/>} label="Coder approved" value={approvedCount} foot="Today" tone="purple"/>
     </section>
     <section className="queue-card">
      <div className="queue-head">
       <div>
        <div className="section-title">Claims requiring attention <span className="queue-total">{rows.length}</span></div>
        <p>AI findings are ready for certified coder review</p>
       </div>
       <div className="filter-row">
        <select className="proto-select" aria-label="Filter by risk" value={filter} onChange={e=>setFilter(e.target.value)}>
         <option value="All claims">All risk levels</option>
         <option value="High risk">High risk</option>
         <option value="Medium risk">Medium risk</option>
         <option value="Low risk">Low risk</option>
         <option value="Needs review">Needs review</option>
        </select>
        <select className="proto-select" aria-label="Sort claims" value={sortBy} onChange={e=>setSortBy(e.target.value)}>
         <option value="priority">Priority: highest first</option>
         <option value="newest">Newest first</option>
        </select>
       </div>
      </div>
      <div className="table-tools">
       <label className="search"><Search size={15}/><input value={query} onChange={e=>setQuery(e.target.value)} placeholder="Search patient, claim or payer"/></label>
       <span className="updated"><span className="dot green"/> Updated just now</span>
      </div>
      <div className="table-wrap">
       <table>
        <thead><tr><th>CLAIM / PATIENT</th><th>PAYER</th><th>ENCOUNTER</th><th>DENIAL RISK</th><th>STATUS</th><th/></tr></thead>
        <tbody>
         {rows.map(c=>(
          <tr key={c.id} className={selected?.id===c.id&&drawerOpen?'selected':''} onClick={()=>{setSelected(c);setActiveTab('clinical');setDrawerOpen(true);}}>
           <td><div className="patient-cell"><div className={`patient-avatar ${c.risk.toLowerCase()}`}>{c.patient.replace('.','')[0]}</div><div><b>{c.patient}</b><span>{c.id} <i>·</i> {c.summary}</span></div></div></td>
           <td>{c.payer}</td>
           <td>{new Date(c.date+'T12:00:00').toLocaleDateString('en-US',{month:'short',day:'numeric'})}</td>
           <td><span className={`risk ${c.risk.toLowerCase()}`}><i/>{c.risk}</span><div className="riskbar"><i className={c.risk.toLowerCase()} style={{width:`${c.score}%`}}/></div></td>
           <td><span className={`status ${c.status.toLowerCase().includes('approved')?'approved':''}`}>{c.status.toLowerCase().includes('approved')?<Check size={12}/>:null}{c.status}</span></td>
           <td><MoreHorizontal size={18} className="muted"/></td>
          </tr>
         ))}
        </tbody>
       </table>
      </div>
      <div className="table-foot">
       <span>Showing <b>{rows.length}</b> of <b>{claims.length}</b> claims</span>
       <button onClick={()=>{setFilter('All claims');setQuery('');}}>View all claims <ArrowRight size={14}/></button>
      </div>
     </section>
     <div className="lower">
      <div className="workflow-note"><div className="spark"><Sparkles size={17}/></div><div><b>AI supports your judgment</b><p>Every suggested code links back to clinical evidence. Final coding decisions remain with you.</p></div><CircleHelp size={17} className="muted"/></div>
      <div className="stack-note"><span className="dot green"/> <span>All systems operational</span><span>·</span><span>Synthetic data only</span></div>
     </div>
    </div>
   )}
  </main>
  <AppFooter/>
  {profileOpen&&<ProfileDialog profileDraft={profileDraft} setProfileDraft={setProfileDraft} busy={profileBusy} onClose={()=>setProfileOpen(false)} onSave={saveProfile}/>}
  {selected&&drawerOpen&&(
   <div className="overlay" onMouseDown={e=>{if(e.target===e.currentTarget)setDrawerOpen(false)}}>
    <aside className="detail">
     <div className="detail-top"><div><span className="eyebrow">CLAIM REVIEW</span><h2>{selected.id}</h2></div><button className="icon-button" onClick={()=>setDrawerOpen(false)}><X size={19}/></button></div>
     <div className="detail-body">
      <div className="detail-person"><div className="patient-avatar large">{selected.patient.replace('.','')[0]}</div><div><h3>{selected.patient}</h3><p>{selected.payer} <span>·</span> {selected.date}</p></div><span className={`risk ${selected.risk.toLowerCase()}`}><i/>{selected.risk} risk</span></div>
      <div className="risk-meter"><div className="meter-label"><b>Denial risk score</b><strong>{selected.score}<small>/100</small></strong></div><div className="meter"><i style={{width:`${selected.score}%`}} className={selected.risk.toLowerCase()}/></div><div className="meter-caption"><span>Lower risk</span><span>Higher risk</span></div></div>

      <div className="proto-tabs">
       <button className={`proto-tab ${activeTab==='clinical'?'active':''}`} onClick={()=>setActiveTab('clinical')}>Clinical &amp; coding</button>
       <button className={`proto-tab ${activeTab==='checks'?'active':''}`} onClick={()=>setActiveTab('checks')}>Claim checks</button>
       <button className={`proto-tab ${activeTab==='audit'?'active':''}`} onClick={()=>setActiveTab('audit')}>Audit trail {audit.length>0?`(${audit.length})`:''}</button>
      </div>

      {activeTab==='clinical' && (
       <>
        <div className="note-preview"><div className="detail-section-head"><h4><FileText size={15}/> Clinical note</h4><span>SYNTHETIC</span></div><p>{selected.note||selected.summary}</p></div>
        <div className="detail-section rag-section">
         <div className="detail-section-head">
          <h4><Sparkles size={15}/> Local pgvector RAG</h4>
          <button type="button" className="rag-run-btn" disabled={ragBusy} onClick={runRagAnalysis}><Sparkles size={13}/>{ragBusy?'Analyzing…':'Analyze with RAG'}</button>
         </div>
         {ragError&&<div className="gap"><AlertTriangle size={15}/><span>{ragError}</span></div>}
         {ragResult ? (
          <div className="rag-results">
           <div className="rag-meta">
            <span className={`rag-mode-badge ${ragResult.analysisMode==='pgvector-rag'?'rag-live':'rag-fallback'}`}>{ragResult.analysisMode||'rules'}</span>
            <span className="rag-count">{ragResult.retrievedReferences?.length||0} coding reference{(ragResult.retrievedReferences?.length||0)===1?'':'s'} retrieved</span>
           </div>
           {ragResult.retrievedReferences?.length>0 ? ragResult.retrievedReferences.map((ref,i)=>(
            <div className="code-card rag-ref-card" key={`${ref.code}-${i}`}>
             <div className="code-top"><span className="code-id">{ref.code}</span><span className="code-system">{ref.system}</span><span className="confidence">{Math.round((ref.similarity||0)*100)}% cosine</span></div>
             <b>{ref.label}</b>
             <p className="rag-guidance">{ref.guidance}</p>
            </div>
           )) : <div className="clear-check"><CircleHelp size={15}/> No matching coding references retrieved.</div>}
          </div>
         ) : <p className="rag-hint">Run semantic similarity search against local <code>coding_knowledge</code> embeddings in PostgreSQL (offline, no external LLM).</p>}
        </div>
        <div className="detail-section"><div className="detail-section-head"><h4><Sparkles size={15}/> Suggested codes</h4><span>AI · evidence linked</span></div>{editable.map((code,i)=><div className="code-card" key={i}><div className="code-top"><span className="code-id">{code.code}</span><span className="code-system">{code.system}</span><span className="confidence">{Math.round(code.confidence*100)}% match</span></div><b>{code.label}</b><div className="evidence"><span>DOCUMENT EVIDENCE</span><p>“{code.evidence}”</p></div><button className="edit-code" onClick={()=>{const next=prompt('Edit proposed code',code.code);if(next){setEditable(editable.map((x,j)=>j===i?{...x,code:next}:x));setToast('Code updated in the review draft.')}}}>Edit code</button></div>)}</div>
        <div className="detail-section"><div className="detail-section-head"><h4><FileText size={15}/> Documentation gaps</h4><span>{selected.gaps?.length||0} found</span></div>{selected.gaps?.length?selected.gaps.map((g,i)=><div className="gap" key={i}><AlertTriangle size={15}/><span>{g}</span></div>):<div className="clear-check"><CheckCircle2 size={15}/> No documentation gaps identified</div>}</div>
       </>
      )}

      {activeTab==='checks' && (
       <div className="detail-section"><div className="detail-section-head"><h4><ShieldCheck size={15}/> Claim validation</h4><span>MOCK PAYER RULES</span></div>{selected.checks?.map((c,i)=><div className="check-row" key={i}><span className={`check-icon ${c.severity.toLowerCase()}`}>{c.severity==='Low'?<Check size={13}/>:<AlertTriangle size={13}/>}</span><div><b>{c.title}</b><p>{c.detail}</p></div><span className={`severity ${c.severity.toLowerCase()}`}>{c.severity}</span></div>)}<div className="note-preview" style={{marginTop:14}}><p>Eligibility, authorization, duplicate, and medical necessity checks use illustrative demo rules and mock payer data.</p></div></div>
      )}

      {activeTab==='audit' && (
       <div className="detail-section audit">
        <div className="detail-section-head"><h4><ClipboardCheck size={15}/> Decision history</h4><span>{audit.length} event{audit.length===1?'':'s'}</span></div>
        {audit.length>0 ? audit.map(a=><div className="audit-line" key={a.id}><b>{a.reviewer}</b> {a.action} · {new Date(a.createdAt).toLocaleString()}<small>{a.comment}</small></div>) : <div className="audit-line"><b>No reviewer decision recorded yet</b><small>Your decision and comment will appear here.</small></div>}
       </div>
      )}

      <div className="reviewer-box"><label htmlFor="review-note">REVIEWER NOTE <em>Required to record a decision</em></label><textarea id="review-note" value={comment} onChange={e=>setComment(e.target.value)} placeholder="Add rationale or provider clarification…"/></div>
      <div className="decision-note"><ShieldCheck size={15}/><span>Only your approved decision can finalize code changes.</span></div>
     </div>
     <div className="detail-actions"><button className="reject" disabled={busy} onClick={()=>review('reject')}><X size={15}/> Return</button><button className="modify" disabled={busy} onClick={()=>review('modify')}>Modify &amp; approve</button><button className="approve" disabled={busy} onClick={()=>review('approve')}><Check size={16}/>{busy?'Saving…':'Approve'}</button></div>
    </aside>
   </div>
  )}
  {toast&&<div className="toast">{toast}</div>}
 </div>;
}
function Stat({icon,label,value,foot,tone}){return <div className="stat"><div className={`stat-icon ${tone}`}>{React.cloneElement(icon,{size:18})}</div><div className="stat-label">{label}</div><strong>{value}</strong><div className="stat-foot">{foot}</div></div>}

createRoot(document.getElementById('root')).render(<App/>);
