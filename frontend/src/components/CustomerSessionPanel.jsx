import { useState, useRef, useEffect } from 'react';
import {
  Link2,
  Copy,
  ExternalLink,
  ShieldOff,
  LoaderCircle,
} from 'lucide-react';

import { customerSessionApi } from '../api/customerSessionApi';
import './CustomerSessionPanel.css';

export default function CustomerSessionPanel(props) {
  return (
    <SessionPanel
      key={props.conversationId}
      {...props}
    />
  );
}

function SessionPanel({
  apiKey,
  conversationId,
  disabled = false,
}) {
  const [session, setSession] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const busyRef = useRef(false);
  const mountedRef = useRef(false);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const link = session
    ? customerSessionApi.buildLink(session.token)
    : '';

  async function generate() {
    if (busyRef.current || disabled) return;

    if (!window.confirm(
      'Generate a customer link? Any previous link will be revoked.'
    )) return;

    busyRef.current = true;
    setBusy(true);
    setError('');
    setNotice('');

    try {
      const result = await customerSessionApi.create(
        apiKey,
        conversationId
      );

      customerSessionApi.buildLink(result.token);

      if (!mountedRef.current) return;

      setSession(result);
      setNotice('Customer link generated.');
    } catch (err) {
      if (mountedRef.current) {
        setError(err.message);
      }
    } finally {
      busyRef.current = false;
      if (mountedRef.current) setBusy(false);
    }
  }

  async function revoke() {
    if (busyRef.current) return;

    if (!window.confirm(
      'Revoke all customer links for this conversation?'
    )) return;

    busyRef.current = true;
    setBusy(true);
    setError('');
    setNotice('');

    try {
      await customerSessionApi.revoke(
        apiKey,
        conversationId
      );

      if (!mountedRef.current) return;

      setSession(null);
      setNotice('Customer links revoked.');
    } catch (err) {
      if (mountedRef.current) {
        setError(err.message);
      }
    } finally {
      busyRef.current = false;
      if (mountedRef.current) setBusy(false);
    }
  }

  async function copyLink() {
    try {
      await navigator.clipboard.writeText(link);
      setNotice('Customer link copied.');
      setError('');
    } catch {
      setError('Copy failed. Select and copy the link manually.');
    }
  }

  return (
    <section className="customer-session-panel">
      <div className="customer-session-heading">
        <Link2 size={20} />

        <div>
          <h3>Customer chat link</h3>
          <p>Invite the customer to a private delivery chat.</p>
        </div>
      </div>

      {session && (
        <>
          <input
            className="customer-session-url"
            aria-label="Customer chat link"
            value={link}
            readOnly
            onFocus={event => event.target.select()}
          />

          <p className="customer-session-expiry">
            Expires: {new Date(session.expiresAt).toLocaleString('en-IN', {
              timeZone: 'Asia/Kolkata',
            })} IST
          </p>
        </>
      )}

      <div className="customer-session-actions">
        <button
          type="button"
          onClick={generate}
          disabled={busy || disabled}
        >
          {busy
            ? <LoaderCircle size={16} />
            : <Link2 size={16} />}

          {session ? 'Regenerate link' : 'Generate link'}
        </button>

        {session && (
          <>
            <button
              type="button"
              onClick={copyLink}
              disabled={busy}
            >
              <Copy size={16} />
              Copy link
            </button>

            <a
              href={link}
              target="_blank"
              rel="noopener noreferrer"
            >
              <ExternalLink size={16} />
              Open chat
            </a>
          </>
        )}

        <button
          type="button"
          className="customer-session-revoke"
          onClick={revoke}
          disabled={busy}
        >
          <ShieldOff size={16} />
          Revoke links
        </button>
      </div>

      {error && (
        <p className="customer-session-error" role="alert">
          {error}
        </p>
      )}

      {notice && (
        <p className="customer-session-notice" role="status">
          {notice}
        </p>
      )}

      <p className="customer-session-warning">
        Share this link only with the intended customer.
        Anyone holding the link can access this conversation.
      </p>
    </section>
  );
}