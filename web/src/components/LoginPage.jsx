import { ArrowRight, Check, Lock, Stethoscope } from 'lucide-react';

export default function LoginPage({ authReady, authError, onSignIn }) {
  return (
    <main className="proto-login-page">
      <section className="proto-login-hero">
        <div className="proto-brand">
          <span className="proto-brandmark"><Stethoscope size={20} /></span>
          <span>ClearClaim</span>
        </div>

        <div className="proto-hero-copy">
          <span className="proto-hero-eyebrow">CODING REVIEW WORKSPACE</span>
          <h1>Confidence in every claim decision.</h1>
          <p>
            Bring clinical evidence, coding recommendations, and claim checks together in one calm, auditable review experience.
          </p>
          <div className="proto-hero-points">
            <div className="proto-point"><span className="proto-check"><Check size={13} /></span> Evidence-linked recommendations</div>
            <div className="proto-point"><span className="proto-check"><Check size={13} /></span> Human approval built into the workflow</div>
            <div className="proto-point"><span className="proto-check"><Check size={13} /></span> Clear visibility into denial risk</div>
          </div>
        </div>

        <div className="proto-hero-foot">Secure workspace · Synthetic demo environment</div>
      </section>

      <section className="proto-login-panel">
        <div className="proto-login-card">
          <div className="eyebrow">WELCOME BACK</div>
          <h2>Sign in to ClearClaim</h2>
          <p>Continue to your secure coding review workspace.</p>

          <div className="proto-identity">
            <span className="avatar">CC</span>
            <div>
              <strong>Keycloak Single Sign-On</strong>
              <div className="proto-identity-sub">Realm: clearclaim · PKCE S256</div>
            </div>
          </div>

          <button className="proto-signin-btn" disabled={!authReady && !authError} onClick={onSignIn}>
            {authReady ? <>Continue with SSO <ArrowRight size={16} /></> : authError ? <>Retry SSO sign-in <ArrowRight size={16} /></> : 'Checking session…'}
          </button>

          {authError && <div className="proto-error-note">{authError}</div>}

          <div className="proto-secure-note">
            <Lock size={12} /> Your organization manages authentication through single sign-on.
          </div>

          <div className="proto-demo-note">
            <strong>Local demo accounts</strong><br />
            Coder: <b>coder</b> / <b>coder-demo-25</b><br />
            Admin: <b>admin</b> / <b>admin-demo-25</b><br />
            Auditor (read-only): <b>auditor</b> / <b>auditor-demo-25</b>
          </div>
        </div>
      </section>
    </main>
  );
}
