import { useEffect, useState } from 'react';

const statusLabels = {
  checking: 'Checking backend',
  online: 'Backend connected',
  offline: 'Backend unavailable',
};

export default function App() {
  const [connection, setConnection] = useState({ state: 'checking', application: null });

  useEffect(() => {
    let mounted = true;

    async function checkHealth() {
      try {
        const response = await fetch('/api/health', { headers: { Accept: 'application/json' } });
        if (!response.ok) throw new Error(`Health check failed (${response.status})`);
        const health = await response.json();
        if (mounted) {
          setConnection({
            state: health.status === 'UP' ? 'online' : 'offline',
            application: health.application ?? null,
          });
        }
      } catch {
        if (mounted) setConnection({ state: 'offline', application: null });
      }
    }

    checkHealth();
    const intervalId = window.setInterval(checkHealth, 30_000);
    return () => {
      mounted = false;
      window.clearInterval(intervalId);
    };
  }, []);

  return (
    <main className="page-shell">
      <nav className="topbar" aria-label="Main navigation">
        <a className="brand" href="/" aria-label="Dellivery AI home">
          <span className="brand-mark" aria-hidden="true">d</span>
          <span>Dellivery<span className="brand-light"> AI</span></span>
        </a>
        <span className="foundation-tag"><span className="tag-dot" /> FOUNDATION</span>
      </nav>

      <section className="hero" aria-labelledby="page-title">
        <div className="hero-copy">
          <div className="eyebrow"><span className="eyebrow-line" /> INTELLIGENT EXCEPTION MANAGEMENT</div>
          <h1 id="page-title">Resolve delivery<br /><span>exceptions</span> with clarity.</h1>
          <p className="intro">Meet Dellivery AI — your intelligent NDR resolution agent. A clearer path from delivery exception to confident resolution starts here.</p>
          <div className={`connection-card ${connection.state}`} role="status" aria-live="polite">
            <span className="connection-indicator" />
            <span className="connection-copy">
              <strong>{statusLabels[connection.state]}</strong>
              <small>{connection.application ? `${connection.application} · /api/health` : 'Live health check · refreshes every 30 seconds'}</small>
            </span>
            <span className="connection-arrow" aria-hidden="true">↗</span>
          </div>
        </div>

        <div className="visual" aria-hidden="true">
          <div className="orbit orbit-outer" />
          <div className="orbit orbit-inner" />
          <div className="orbit-core">
            <div className="core-symbol"><span /><span /><span /></div>
            <div className="core-caption">DELIVERY<br />INTELLIGENCE</div>
          </div>
          <div className="orbit-node node-top"><span className="node-icon">✳</span></div>
          <div className="orbit-node node-right"><span className="node-icon">↗</span></div>
          <div className="orbit-node node-bottom"><span className="node-icon">✓</span></div>
          <span className="visual-label label-top">SIGNAL</span>
          <span className="visual-label label-bottom">RESOLUTION</span>
          <div className="visual-index">01 <span>/ FOUNDATION</span></div>
        </div>
      </section>

      <footer className="footer">
        <span>INTELLIGENT NDR RESOLUTION AGENT</span>
        <span className="footer-center">BUILT FOR BETTER DELIVERIES</span>
        <span>DELLIVERY AI <span className="footer-year">· 2026</span></span>
      </footer>
    </main>
  );
}
