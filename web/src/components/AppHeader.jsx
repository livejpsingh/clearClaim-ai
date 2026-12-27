import {Bell, ChevronDown, LogOut, UserRound} from 'lucide-react';

export default function AppHeader({profile, keycloak, userMenu, setUserMenu, onEditProfile, onSignOut}) {
  const displayName = profile.displayName || keycloak.tokenParsed?.name || 'Coder';
  const initials = displayName.split(' ').map(part => part[0]).slice(0, 2).join('');
  return <header className="topbar">
    <div className="crumb">Revenue cycle <span>/</span> <b>Review dashboard</b></div>
    <div className="top-actions">
      <span className="env-pill"><i/> LOCAL DEMO</span>
      <button className="icon-button notify" aria-label="Notifications"><Bell size={18}/><i/></button>
      <div className="account-menu">
        <button className="account-trigger" aria-expanded={userMenu} onClick={() => setUserMenu(!userMenu)}>
          <span className="mini-avatar">{initials}</span>
          <span className="account-name">{displayName}<small>{profile.jobTitle || 'Reviewer account'}</small></span>
          <ChevronDown size={15}/>
        </button>
        {userMenu && <div className="account-dropdown">
          <div className="dropdown-identity"><b>{displayName}</b><span>{profile.email || keycloak.tokenParsed?.email || keycloak.tokenParsed?.preferred_username}</span></div>
          <button onClick={onEditProfile}><UserRound size={16}/> Profile settings</button>
          <button onClick={onSignOut}><LogOut size={16}/> Sign out</button>
        </div>}
      </div>
    </div>
  </header>;
}
