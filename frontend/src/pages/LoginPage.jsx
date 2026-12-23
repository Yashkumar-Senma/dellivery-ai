import { useState } from 'react';
import {
  Truck,
  LockKeyhole,
  KeyRound,
  Eye,
  EyeOff,
  ShieldCheck,
  MessagesSquare,
  RefreshCw,
  ArrowRight,
  LoaderCircle,
  AlertCircle,
} from 'lucide-react';

import { useAuth } from '../context/AuthContext';

const features = [
  {
    icon: MessagesSquare,
    label: 'Multilingual AI conversation agent',
  },
  {
    icon: RefreshCw,
    label: 'Automated TMS write-backs',
  },
  {
    icon: ShieldCheck,
    label: 'Tenant-scoped data protection',
  },
];

export default function LoginPage() {
  const { login } = useAuth();

  const [credential, setCredential] = useState('');
  const [showKey, setShowKey] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  async function handleSubmit(event) {
    event.preventDefault();

    if (loading) return;

    setError('');
    setLoading(true);

    try {
      await login(credential);
      setCredential('');
    } catch (err) {
      setError(err.message || 'Unable to sign in.');
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="login-page">
      <section className="login-brand-panel">
        <div className="login-brand">
          <div className="brand-icon">
            <Truck size={26} />
          </div>
          <span>Dellivery <strong>AI</strong></span>
        </div>

        <div className="login-brand-content">
          <span className="login-eyebrow">
            INTELLIGENT LOGISTICS
          </span>

          <h1>
            Resolve exceptions.
            <br />
            <span>Recover deliveries.</span>
          </h1>

          <p>
            AI-powered NDR resolution and operational
            intelligence for smarter last-mile delivery.
          </p>

          <div className="login-features">
            {features.map(({ icon: Icon, label }) => (
              <div className="login-feature" key={label}>
                <Icon size={20} />
                <span>{label}</span>
              </div>
            ))}
          </div>
        </div>

        <footer className="login-brand-footer">
          DELLIVERY AI / 2026
        </footer>
      </section>

      <section className="login-form-panel">
        <div className="login-form-container">
          <div className="login-lock-icon">
            <LockKeyhole size={26} />
          </div>

          <h2>Welcome back</h2>

          <p className="login-subtitle">
            Sign in to your operations workspace.
          </p>

          <form onSubmit={handleSubmit}>
            <label htmlFor="tenant-api-key">
              Sandbox tenant API key
            </label>

            <div className="credential-input">
              <KeyRound size={19} />

              <input
                id="tenant-api-key"
                type={showKey ? 'text' : 'password'}
                value={credential}
                onChange={(event) => {
                  setCredential(event.target.value);
                  setError('');
                }}
                placeholder="Enter your API key"
                autoComplete="off"
                spellCheck={false}
                autoCapitalize="none"
                maxLength={4096}
                disabled={loading}
                required
              />

              <button
                type="button"
                className="visibility-button"
                onClick={() => setShowKey(value => !value)}
                aria-label={showKey ? 'Hide API key' : 'Show API key'}
                aria-pressed={showKey}
              >
                {showKey ? <EyeOff size={19} /> : <Eye size={19} />}
              </button>
            </div>

            {error && (
              <div className="login-error" role="alert">
                <AlertCircle size={18} />
                <span>{error}</span>
              </div>
            )}

            <button
              className="login-submit"
              type="submit"
              disabled={loading || !credential.trim()}
            >
              {loading ? (
                <>
                  <LoaderCircle className="spin" size={19} />
                  Validating credentials...
                </>
              ) : (
                <>
                  Access workspace
                  <ArrowRight size={19} />
                </>
              )}
            </button>
          </form>

          <div className="login-security-note">
            <ShieldCheck size={18} />
            <span>
              Credentials are not saved in browser storage.
            </span>
          </div>

          <p className="login-help">
            Use a registered Dellivery sandbox tenant API key.
          </p>
        </div>
      </section>
    </main>
  );
}