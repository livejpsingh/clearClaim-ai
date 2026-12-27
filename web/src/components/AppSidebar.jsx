import {Activity, ClipboardCheck, FileStack, LayoutDashboard, ShieldCheck, Stethoscope, UserRound} from 'lucide-react';

export default function AppSidebar({profile, keycloak, page, setPage, openClaimCount, setFilter, onOpenClaim, onEditProfile}) {
  const displayName = profile.displayName || keycloak.tokenParsed?.name || 'Coder';
  const roles = keycloak.tokenParsed?.realm_access?.roles || [];
  const defaultRole = roles.includes('coder') ? 'Certified coder' : roles.includes('auditor') ? 'Auditor (read-only)' : roles.includes('billing') ? 'Billing (read-only)' : 'Reviewer account';
  return <aside className="sidebar">
    <div className="brand"><div className="brand-mark"><Stethoscope size={21}/></div><div><strong>clearclaim</strong><small>CODING INTELLIGENCE</small></div></div>
    <div className="workspace-label">WORKSPACE</div>
    <button className={`nav ${page==='queue'?'active':''}`} onClick={() => setPage('queue')}><LayoutDashboard size={17}/> Claim queue {openClaimCount > 0 && <span className="nav-count">{openClaimCount}</span>}</button>
    <button className="nav" onClick={onOpenClaim}><Activity size={17}/> Claim review</button>
    <button className={`nav ${page==='documents'?'active':''}`} onClick={() => setPage('documents')}><FileStack size={17}/> Documents &amp; uploads</button>
    <button className="nav" onClick={() => { setPage('queue'); setFilter('High risk'); }}><ClipboardCheck size={17}/> High denial risk</button>
    <div className="workspace-label" style={{marginTop:14}}>ACCOUNT</div>
    <button className="nav" onClick={onEditProfile}><UserRound size={17}/> My profile</button>
    <div className="side-spacer"/>
    <div className="secure-card"><div className="secure-icon"><ShieldCheck size={17}/></div><strong>Human review required</strong><p>Every recommendation is reviewed by a coder before it can be finalized.</p><div className="secure-foot"><span className="dot green"/> Secure local session</div></div>
    <button className="profile profile-button" onClick={onEditProfile}><div className="avatar">{displayName[0]}</div><div className="profile-copy"><b>{displayName}</b><span>{profile.jobTitle || defaultRole}</span></div><UserRound size={16}/></button>
  </aside>;
}
