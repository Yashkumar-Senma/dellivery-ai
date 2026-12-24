import { useEffect, useMemo, useState, useRef } from 'react';
import { useSearchParams } from 'react-router-dom';

import {
  MessagesSquare,
  Search,
  RefreshCw,
  UserRound,
  ShieldCheck,
  Users,
  ChevronLeft,
  ChevronRight,
} from 'lucide-react';

import { opsApi } from '../api/opsApi';
import { useAuth } from '../context/AuthContext';
import useConversation from '../hooks/useConversation';

import ChatMessage from '../components/ChatMessage';
import TakeoverControls from '../components/TakeoverControls';
import CustomerSessionPanel from '../components/CustomerSessionPanel';
import StatusBadge from '../components/StatusBadge';

import {
  LoadingState,
  ErrorState,
  EmptyState,
} from '../components/LoadingState';

import {
  formatLanguage,
  formatLabel,
  formatDateTime,
} from '../utils/formatters';

const PAGE_SIZE = 20;

export default function ConversationsPage() {
  const { apiKey, logout } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const linkedCaseId = searchParams.get('caseId');

  const [cases, setCases] = useState([]);
  const [selectedId, setSelectedId] = useState(null);
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [refreshVersion, setRefreshVersion] = useState(0);

  const chatBodyRef = useRef(null);

  const {
    conversation,
    loading: conversationLoading,
    error: conversationError,
    updatedAt,
    refresh: refreshConversation,
  } = useConversation(selectedId);

  useEffect(() => {
    const controller = new AbortController();
    let active = true;

    async function loadCases() {
      setLoading(true);
      setError('');

      try {
        const response = await opsApi.getCases(apiKey, {
          page,
          size: PAGE_SIZE,
          signal: controller.signal,
        });

        if (!active) return;

        let available = (response.cases || [])
          .filter(item => item.conversationId);

        // Load a directly linked case even if it is not
        // included in the current conversation list page.
        if (linkedCaseId) {
          const linked = await opsApi.getCase(
            apiKey,
            linkedCaseId,
            controller.signal
          );

          if (!active) return;

          if (linked.conversationId) {
            available = [
              linked,
              ...available.filter(
                item => item.conversationId !== linked.conversationId
              ),
            ];
          }
        }

        setCases(available);
        setTotalPages(response.totalPages || 0);

        setSelectedId(previous => {
          if (linkedCaseId) {
            const linked = available.find(
              item => item.caseId === linkedCaseId
            );

            if (linked?.conversationId) {
              return linked.conversationId;
            }
          }
          if (available.some(item =>
            item.conversationId === previous
          )) {
            return previous;
          }

          return available[0]?.conversationId || null;
        });
      } catch (err) {
        if (!active || err.name === 'AbortError') return;

        if (err.status === 401) {
          logout();
          return;
        }

        setError(err.message || 'Unable to load conversations.');
      } finally {
        if (active) setLoading(false);
      }
    }

    loadCases();

    return () => {
      active = false;
      controller.abort();
    };
  }, [apiKey, page, refreshVersion, logout, linkedCaseId]);

  const filteredCases = useMemo(() => {
    const query = search.trim().toLowerCase();

    if (!query) return cases;

    return cases.filter(item =>
      String(item.awb || '').toLowerCase().includes(query) ||
      String(item.brand || '').toLowerCase().includes(query) ||
      formatLanguage(item.language).toLowerCase().includes(query)
    );
  }, [cases, search]);

  const selectedCase = cases.find(
    item => item.conversationId === selectedId
  );

  const messages = conversation?.messages || [];
  const lastMessageId = messages.at(-1)?.messageId;

  useEffect(() => {
    const element = chatBodyRef.current;

    if (element) {
      element.scrollTop = element.scrollHeight;
    }
  }, [selectedId, lastMessageId, messages.length]);

  function refreshAll() {
    setRefreshVersion(value => value + 1);
    refreshConversation();
  }

  return (
    <section className="conversations-page">
      <div className="page-heading">
        <div>
          <span className="page-eyebrow">CUSTOMER ENGAGEMENT</span>
          <h1>Conversations</h1>
          <p>Monitor multilingual AI and customer interactions.</p>
        </div>

        <button
          className="secondary-button"
          onClick={refreshAll}
          disabled={loading}
        >
          <RefreshCw
            size={17}
            className={loading ? 'spin' : ''}
          />
          Refresh
        </button>
      </div>

      <div className="conversation-workspace">
        <aside className="conversation-list">
          <div className="conversation-list-heading">
            <h2>
              <MessagesSquare size={20} />
              Conversations
            </h2>

            <p>{cases.length} conversations on this page</p>

            <div className="conversation-search">
              <Search size={18} />

              <input
                value={search}
                onChange={event => setSearch(event.target.value)}
                placeholder="Search current page..."
                aria-label="Search conversations"
              />
            </div>
          </div>

          <div className="conversation-list-body">
            {loading ? (
              <LoadingState message="Loading conversations..." />
            ) : error ? (
              <ErrorState message={error} onRetry={refreshAll} />
            ) : filteredCases.length === 0 ? (
              <EmptyState
                title="No conversations found"
                message="Try another search or page."
              />
            ) : (
              filteredCases.map(item => {
                const selected = selectedId === item.conversationId;

                const live = selected ? conversation : null;

                const takeover =
                  live?.humanTakeover ?? item.humanTakeover;

                return (
                  <button
                    type="button"
                    key={item.caseId}
                    className={`conversation-list-item ${
                      selected ? 'selected' : ''
                    }`}
                    onClick={() => {
                      setSelectedId(item.conversationId);

                      if (linkedCaseId) {
                        setSearchParams({}, { replace: true });
                      }
                    }}
                    aria-pressed={selected}
                  >
                    <div className="conversation-avatar">
                      <UserRound size={21} />
                    </div>

                    <div className="conversation-list-details">
                      <strong>{item.awb}</strong>

                      <span>
                        {item.brand || 'Unknown brand'}
                        {' - '}
                        {formatLanguage(live?.language || item.language)}
                      </span>

                      <StatusBadge value={
                        takeover
                          ? 'HUMAN_TAKEOVER'
                          : live?.workflowStatus || item.workflowStatus
                      } />
                    </div>
                  </button>
                );
              })
            )}
          </div>

          <div className="conversation-pagination">
            <button
              className="secondary-button"
              aria-label="Previous page"
              disabled={page === 0 || loading}
              onClick={() => setPage(value => value - 1)}
            >
              <ChevronLeft size={17} />
            </button>

            <span>
              {totalPages ? page + 1 : 0} / {totalPages}
            </span>

            <button
              className="secondary-button"
              aria-label="Next page"
              disabled={page + 1 >= totalPages || loading}
              onClick={() => setPage(value => value + 1)}
            >
              <ChevronRight size={17} />
            </button>
          </div>
        </aside>

        <div className="conversation-chat">
          {!selectedId ? (
            <EmptyState
              title="Select a conversation"
              message="Choose a shipment to view its conversation."
            />
          ) : (
            <>
              <header className="chat-header">
                <div className="conversation-avatar">
                  <UserRound size={23} />
                </div>

                <div className="chat-header-details">
                  <h2>{selectedCase?.awb || 'Conversation'}</h2>

                  <p>
                    {formatLanguage(
                      conversation?.language || selectedCase?.language
                    )}
                    {' - '}
                    {formatLabel(selectedCase?.reasonCode)}
                  </p>
                </div>

                <StatusBadge value={
                  (conversation?.humanTakeover ??
                    selectedCase?.humanTakeover)
                    ? 'HUMAN_TAKEOVER'
                    : conversation?.workflowStatus ||
                      selectedCase?.workflowStatus
                } />
              </header>

              {conversation && (
                <TakeoverControls
                  key={selectedId}
                  conversation={conversation}
                  optedOut={Boolean(selectedCase?.optedOut)}
                  unavailable={Boolean(conversationError)}
                  onChanged={result => {
                    if (result) {
                      setCases(previous => previous.map(item =>
                        item.conversationId === result.conversationId
                          ? {
                              ...item,
                              humanTakeover: result.humanTakeover,
                              workflowStatus: result.workflowStatus,
                              conversationState: result.state,
                            }
                          : item
                      ));
                    }

                    refreshAll();
                  }}
                />
              )}

              {conversation &&
                conversation.conversationId === selectedId && (
                  <CustomerSessionPanel
                    key={selectedId}
                    apiKey={apiKey}
                    conversationId={selectedId}
                    disabled={
                      conversation.state === 'CLOSED' ||
                      conversation.workflowStatus === 'COMPLETED' ||
                      Boolean(selectedCase?.optedOut) ||
                      Boolean(conversationError)
                    }
                  />
              )}

              {conversation?.humanTakeover && (
                <div className="human-takeover-banner">
                  <Users size={18} />
                  Human takeover active. Automated replies are paused.
                </div>
              )}

              <div
                className="chat-body"
                ref={chatBodyRef}
                aria-label="Conversation history"
              >
                {conversationLoading ? (
                  <LoadingState message="Loading messages..." />
                ) : conversationError && !conversation ? (
                  <ErrorState
                    message={conversationError}
                    onRetry={refreshConversation}
                  />
                ) : (
                  <>
                    <div className="chat-date-label">
                      Conversation history
                    </div>

                    {conversationError && (
                      <div className="inline-error" role="alert">
                        Refresh failed. Showing previously loaded messages.
                      </div>
                    )}

                    {messages.length === 0 ? (
                      <EmptyState
                        title="No messages yet"
                        message="Conversation messages will appear here."
                      />
                    ) : (
                      messages.map((message, index) => (
                        <ChatMessage
                          key={`${message.messageId}-${message.role}-${index}`}
                          message={message}
                        />
                      ))
                    )}
                  </>
                )}
              </div>

              <footer className="chat-footer">
                <div>
                  <ShieldCheck size={17} />

                  <span>
                    Read-only transcript. Sensitive data is masked
                    where detected.
                  </span>
                </div>

                <small>
                  {updatedAt
                    ? `Updated: ${formatDateTime(updatedAt)} IST`
                    : 'Waiting for conversation data'}
                </small>
              </footer>
            </>
          )}
        </div>
      </div>
    </section>
  );
}