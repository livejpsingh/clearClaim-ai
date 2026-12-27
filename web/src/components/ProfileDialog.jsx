import {X} from 'lucide-react';

export default function ProfileDialog({profileDraft, setProfileDraft, busy, onClose, onSave}) {
  return <div className="modal-backdrop" onMouseDown={event => {if (event.target === event.currentTarget) onClose();}}>
    <section className="profile-modal" role="dialog" aria-modal="true" aria-labelledby="profile-title">
      <header><div><span className="eyebrow">ACCOUNT</span><h2 id="profile-title">Profile settings</h2></div><button className="icon-button" onClick={onClose} aria-label="Close profile"><X size={18}/></button></header>
      <p className="profile-help">Your reviewer details are stored by the ClearClaim user management service.</p>
      <form onSubmit={onSave}>
        <label>Display name<input required maxLength="160" value={profileDraft.displayName || ''} onChange={event => setProfileDraft({...profileDraft, displayName: event.target.value})}/></label>
        <label>Email<input type="email" maxLength="254" value={profileDraft.email || ''} onChange={event => setProfileDraft({...profileDraft, email: event.target.value})}/></label>
        <label>Job title<input maxLength="120" value={profileDraft.jobTitle || ''} onChange={event => setProfileDraft({...profileDraft, jobTitle: event.target.value})}/></label>
        <label>Phone<input maxLength="40" value={profileDraft.phone || ''} onChange={event => setProfileDraft({...profileDraft, phone: event.target.value})}/></label>
        <div className="profile-actions"><button type="button" className="profile-cancel" onClick={onClose}>Cancel</button><button type="submit" className="profile-save" disabled={busy}>{busy ? 'Saving...' : 'Save profile'}</button></div>
      </form>
    </section>
  </div>;
}
