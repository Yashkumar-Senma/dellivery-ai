import { useState, useRef } from 'react';

import {
  Users,
  Bot,
  Hand,
  Play,
  AlertTriangle,
  LoaderCircle,
} from 'lucide-react';

import { opsApi } from '../api/opsApi';
import { useAuth } from '../context/AuthContext';

export default function TakeoverControls({
  conversation,
  optedOut = false,
  unavailable = false,
  onChanged,
  compact = false,
}) {
  const { apiKey, logout } = useAuth();

  const [confirmation, setConfirmation] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const requestInFlight = useRef(false);

  const takeover = Boolean(conversation?.humanTakeover);

  const terminalStatuses = [
    'COMPLETED',
    'CLOSED',
    'STOPPED',
    'STOP_PENDING',
    'CUSTOMER_OPTED_OUT',
    'RTO',
  ];

  const eligible =
    Boolean(conversation?.conversationId) &&
    conversation?.state === 'OPEN' &&
    !terminalStatuses.includes(conversation?.workflowStatus) &&
    !optedOut &&
    !unavailable;

  const action = takeover ? 'release' : 'takeover';

  async function executeAction() {
    if (
      !eligible ||
      requestInFlight.current ||
      confirmation !== action
    ) {
      setConfirmation(null);
      return;
    }

    requestInFlight.current = true;
    setBusy(true);
    setError('');
    setNotice('');

    try {
      // Recheck the current server state before mutation.
      const latest = await opsApi.getConversation(
        apiKey,
        conversation.conversationId
      );

      if (
        latest.state !== 'OPEN' ||
        terminalStatuses.includes(latest.workflowStatus) ||
        Boolean(latest.humanTakeover) !== takeover
      ) {
        setError(
          'Conversation state changed. Review its latest status.'
        );

        onChanged?.(latest);
        return;
      }

      const result = action === 'release'
        ? await opsApi.releaseTakeover(
            apiKey,
            conversation.conversationId
          )
        : await opsApi.activateTakeover(
            apiKey,
            conversation.conversationId
          );

      const expected = action === 'takeover';

      if (Boolean(result.humanTakeover) !== expected) {
        setError('The requested state could not be confirmed.');
      } else {
        setNotice(
          expected
            ? 'Human takeover activated.'
            : 'AI automation resumed.'
        );
      }

      onChanged?.(result);

    } catch (err) {
      if (err.status === 401) {
        logout();
        return;
      }

      setError(
        err.status === 409
          ? 'This conversation is no longer eligible for the action.'
          : 'Unable to confirm the action. Refresh and check its status.'
      );

      onChanged?.();

    } finally {
      setBusy(false);
      setConfirmation(null);
      requestInFlight.current = false;
    }
  }

  return (
    <div className={`takeover-controls ${compact ? 'compact' : ''}`}>
      <div className="takeover-control-row">
        {!compact && (
          <div className="takeover-description">
            <div className={`takeover-symbol ${takeover ? 'human' : 'ai'}`}>
              {takeover ? <Users size={19} /> : <Bot size={19} />}
            </div>

            <div>
              <strong>
                {!eligible
                  ? 'Automation controls unavailable'
                  : takeover
                    ? 'Human assistance active'
                    : 'AI automation active'}
              </strong>

              <p>
                {!eligible
                  ? 'This conversation cannot currently be modified.'
                  : takeover
                    ? 'Automated AI replies are paused.'
                    : 'The AI agent handles customer messages.'}
              </p>
            </div>
          </div>
        )}

        <button
          type="button"
          className={`takeover-button ${takeover ? 'resume' : 'pause'}`}
          disabled={!eligible || busy}
          onClick={() => {
            setError('');
            setNotice('');
            setConfirmation(action);
          }}
        >
          {busy
            ? <LoaderCircle size={16} className="spin" />
            : takeover
              ? <Play size={16} />
              : <Hand size={16} />}

          {busy
            ? 'Processing...'
            : takeover
              ? 'Resume AI'
              : 'Take over'}
        </button>
      </div>

      {confirmation && (
        <div className="takeover-confirmation" role="group"
          aria-label="Confirm automation change">

          <div className="takeover-confirmation-text">
            <AlertTriangle size={19} />

            <div>
              <strong>
                {confirmation === 'release'
                  ? 'Resume AI automation?'
                  : 'Activate human takeover?'}
              </strong>

              <p>
                {confirmation === 'release'
                  ? 'The AI agent may respond to future customer messages.'
                  : 'Automated AI replies will pause. Pending resolution details may be cleared.'}
              </p>
            </div>
          </div>

          <div className="takeover-confirmation-actions">
            <button
              type="button"
              className="secondary-button"
              disabled={busy}
              onClick={() => setConfirmation(null)}
            >
              Cancel
            </button>

            <button
              type="button"
              className="takeover-confirm-button"
              disabled={
                busy ||
                !eligible ||
                confirmation !== action
              }
              onClick={executeAction}
            >
              {busy ? 'Processing...' : 'Confirm'}
            </button>
          </div>
        </div>
      )}

      {error && (
        <div className="takeover-error" role="alert">
          {error}
        </div>
      )}

      {notice && (
        <div className="takeover-notice" role="status">
          {notice}
        </div>
      )}
    </div>
  );
}