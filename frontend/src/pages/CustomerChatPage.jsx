import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Truck, ShieldCheck, Send, LoaderCircle,
  AlertCircle, RefreshCw, Check, Headphones
} from 'lucide-react';

import { customerApi } from '../api/customerApi';
import './CustomerChatPage.css';

function formatTime(value) {
  if (!value) return '';

  return new Date(value).toLocaleTimeString('en-IN', {
    hour: '2-digit',
    minute: '2-digit',
    timeZone: 'Asia/Kolkata',
  });
}

function isOfficialPaymentLink(value) {
  try {
    const url = new URL(value);

    return (
      url.protocol === 'https:' &&
      url.hostname === 'pay.dellivery.example' &&
      (!url.port || url.port === '443') &&
      !url.username &&
      !url.password &&
      !url.search &&
      !url.hash &&
      /^\/[A-Za-z0-9_-]{1,128}$/.test(url.pathname)
    );
  } catch {
    return false;
  }
}

function MessageText({ message }) {
  const text = message.text || '';

  if (message.role !== 'ASSISTANT') {
    return text;
  }

  const parts = text.split(/(https?:\/\/[^\s<>"']+)/gi);

  return parts.map((part, index) => {
    const candidate = part.replace(/[.,;!?)]}]+$/, '');
    const suffix = part.slice(candidate.length);

    if (!isOfficialPaymentLink(candidate)) {
      return <span key={index}>{part}</span>;
    }

    return (
      <span key={index}>
        <a
          className="customer-payment-link"
          href={candidate}
          target="_blank"
          rel="noopener noreferrer"
        >
          {candidate}
        </a>
        {suffix}
      </span>
    );
  });
}

function ChatMessage({ message }) {
  const isCustomer =
    message.role === 'USER' || message.role === 'CUSTOMER';

  return (
    <div className={`customer-message-row ${
      isCustomer ? 'outgoing' : 'incoming'
    }`}>
      <div className="customer-message-bubble">
        <div className="customer-message-text">
          <MessageText message={message} />
        </div>

        <div className="customer-message-meta">
          {formatTime(message.createdAt)}
          {isCustomer && <Check size={14} aria-label="Message recorded" />}
        </div>
      </div>
    </div>
  );
}

export default function CustomerChatPage() {
  const [params] = useSearchParams();
  const token = params.get('token') || '';

  return <CustomerChatSession key={token} token={token} />;
}

function CustomerChatSession({ token }) {
  const [chat, setChat] = useState(null);
  const [draft, setDraft] = useState('');
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  const [unauthorized, setUnauthorized] = useState(false);
  const [pending, setPending] = useState(null);
  const [refreshVersion, setRefreshVersion] = useState(0);

  const bottomRef = useRef(null);
  const sendingRef = useRef(false);
  const requestVersion = useRef(0);
  const mountedRef = useRef(false);
  const sendController = useRef(null);

  useEffect(() => {
    mountedRef.current = true;

    return () => {
      mountedRef.current = false;
      sendController.current?.abort();
    };
  }, []);

  useEffect(() => {
    if (!/^[A-Za-z0-9_-]{43}$/.test(token)) {
      setUnauthorized(true);
      setError('This customer chat link is invalid.');
      setLoading(false);
      return;
    }

    if (unauthorized) return;

    let active = true;
    let refreshing = false;
    const controller = new AbortController();

    async function refreshChat() {
      if (sendingRef.current || refreshing) return;

      refreshing = true;
      const version = ++requestVersion.current;

      try {
        const response = await customerApi.getChat(
          token, controller.signal
        );

        if (!active || version !== requestVersion.current) return;

        setChat(response);
        setError('');
      } catch (err) {
        if (!active || err.name === 'AbortError') return;
        if (version !== requestVersion.current) return;

        if (err.status === 401 || err.status === 403) {
          setUnauthorized(true);
          setChat(null);
        }

        setError(err.message || 'Unable to load conversation.');
      } finally {
        refreshing = false;
        if (active) setLoading(false);
      }
    }

    refreshChat();

    const timer = setInterval(refreshChat, 5000);

    return () => {
      active = false;
      clearInterval(timer);
      controller.abort();
    };
  }, [token, refreshVersion, unauthorized]);

  const messageCount = chat?.messages?.length || 0;

  useEffect(() => {
    bottomRef.current?.scrollIntoView({
      behavior: 'smooth',
      block: 'end',
    });
  }, [messageCount, sending]);

  async function submitMessage(event) {
    event?.preventDefault();

    if (sendingRef.current || unauthorized || !chat) return;

    const text = pending?.text || draft.trim();

    if (!text || text.length > 4000) return;

    const message = pending || {
      messageId: crypto.randomUUID(),
      text,
    };

    sendingRef.current = true;
    requestVersion.current++;

    setPending(message);
    setSending(true);
    setError('');

    const controller = new AbortController();
    sendController.current = controller;

    try {
      const response = await customerApi.sendMessage(
        token,
        message.messageId,
        message.text,
        controller.signal
      );

      if (!mountedRef.current) return;

      setChat(response);
      setDraft('');
      setPending(null);
    } catch (err) {
      if (!mountedRef.current || err.name === 'AbortError') return;

      if (err.status === 401 || err.status === 403) {
        setUnauthorized(true);
        setChat(null);
      }

      setError(err.message || 'Message could not be sent.');
    } finally {
      sendingRef.current = false;

      if (mountedRef.current) {
        setSending(false);
      }
    }
  }

  const closed = chat?.state === 'CLOSED';

  const stopped = ['STOPPED', 'STOP_PENDING'].includes(
    chat?.workflowStatus
  );

  const completed = chat?.workflowStatus === 'COMPLETED';

  const messages = Array.isArray(chat?.messages)
    ? chat.messages
    : [];

  const canSend = Boolean(
    chat && !unauthorized && !closed && !stopped
  );

  return (
    <main className="customer-chat-page">
      <section className="customer-chat-shell">

        <header className="customer-chat-header">
          <div className="customer-chat-avatar">
            <Truck size={25} />
          </div>

          <div className="customer-chat-heading">
            <h1>Dellivery Assistant</h1>
            <p>Delivery support - AI assistant</p>
          </div>

          <ShieldCheck size={24} />
        </header>

        <div className="customer-security-notice">
          <ShieldCheck size={15} />
          Private delivery support session
        </div>

        {chat?.humanTakeover && (
          <div className="customer-takeover-notice">
            <Headphones size={18} />
            Human support requested. Automated replies are paused.
          </div>
        )}

        {completed && !closed && (
          <div className="customer-takeover-notice">
            Your delivery request has been processed.
          </div>
        )}

        <div
          className="customer-chat-messages"
          role="log"
          aria-label="Conversation messages"
          aria-live="polite"
        >
          {loading ? (
            <div className="customer-chat-placeholder">
              <LoaderCircle className="customer-spinner" size={28} />
              <p>Connecting to delivery support...</p>
            </div>
          ) : unauthorized ? (
            <div className="customer-chat-placeholder">
              <AlertCircle size={32} />
              <h2>Chat unavailable</h2>
              <p>Please request a new link from delivery support.</p>
            </div>
          ) : (
            <>
              {messages.length === 0 && (
                <div className="customer-chat-placeholder">
                  <p>No messages yet.</p>
                </div>
              )}

              {messages.map((message, index) => (
                <ChatMessage
                  key={`${message.messageId}-${message.role}-${index}`}
                  message={message}
                />
              ))}

              {sending && (
                <div className="customer-typing">
                  <LoaderCircle
                    size={15}
                    className="customer-spinner"
                  />
                  Processing your message...
                </div>
              )}
            </>
          )}

          <div ref={bottomRef} />
        </div>

        {error && (
          <div className="customer-chat-error" role="alert">
            <AlertCircle size={18} />
            <span>{error}</span>

            {!unauthorized && !pending && (
              <button
                type="button"
                aria-label="Refresh conversation"
                onClick={() => setRefreshVersion(v => v + 1)}
              >
                <RefreshCw size={17} />
              </button>
            )}
          </div>
        )}

        {canSend ? (
          <form
            className="customer-chat-composer"
            onSubmit={submitMessage}
          >
            <textarea
              value={pending?.text || draft}
              onChange={event => setDraft(event.target.value)}
              placeholder="Type a message..."
              aria-label="Customer message"
              maxLength={4000}
              rows={1}
              disabled={sending || Boolean(pending)}
              onKeyDown={event => {
                if (
                  event.key === 'Enter' &&
                  !event.shiftKey &&
                  !event.nativeEvent.isComposing
                ) {
                  event.preventDefault();
                  submitMessage();
                }
              }}
            />

            <button
              type="submit"
              disabled={
                sending || (!pending && !draft.trim())
              }
              aria-label={pending ? 'Retry message' : 'Send message'}
              title={pending ? 'Retry message' : 'Send message'}
            >
              {sending ? (
                <LoaderCircle
                  size={21}
                  className="customer-spinner"
                />
              ) : pending ? (
                <RefreshCw size={21} />
              ) : (
                <Send size={21} />
              )}
            </button>
          </form>
        ) : closed || stopped ? (
          <div className="customer-chat-closed">
            {stopped
              ? 'You have opted out of automated delivery messages.'
              : 'This conversation has ended.'}
          </div>
        ) : null}

        <footer className="customer-chat-footer">
          Never share passwords, card details or OTPs.
          <br />
          Powered by Dellivery AI
        </footer>

      </section>
    </main>
  );
}