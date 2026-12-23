import { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';

import {
  Users,
  Search,
  RefreshCw,
  MessagesSquare,
  ShieldCheck,
  Bot,
} from 'lucide-react';

import { opsApi } from '../api/opsApi';
import { useAuth } from '../context/AuthContext';

import StatusBadge from '../components/StatusBadge';
import TakeoverControls from '../components/TakeoverControls';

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

const PAGE_SIZE = 100;

export default function EscalationsPage() {
  const { apiKey, logout } = useAuth();
  const navigate = useNavigate();

  const [cases, setCases] = useState([]);
  const [summary, setSummary] = useState(null);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [updatedAt, setUpdatedAt] = useState(null);
  const [refreshVersion, setRefreshVersion] = useState(0);

  function refresh() {
    setRefreshVersion(value => value + 1);
  }

  useEffect(() => {
    let active = true;
    let inFlight = false;
    const controller = new AbortController();

    async function loadEscalations() {
      if (inFlight) return;

      inFlight = true;

      try {
        const firstPage = await opsApi.getCases(apiKey, {
          page: 0,
          size: PAGE_SIZE,
          signal: controller.signal,
        });

        if (!active) return;

        const allCases = [...(firstPage.cases || [])];
        const totalPages = firstPage.totalPages || 0;

        // Read all pages, not just the first 100 cases.
        for (let page = 1; page < totalPages; page++) {
          if (!active) return;

          const response = await opsApi.getCases(apiKey, {
            page,
            size: PAGE_SIZE,
            signal: controller.signal,
          });

          allCases.push(...(response.cases || []));
        }

        const latestSummary = await opsApi.getSummary(
          apiKey,
          controller.signal
        );

        if (!active) return;

        const uniqueCases = [
          ...new Map(
            allCases.map(item => [item.caseId, item])
          ).values(),
        ];

        setCases(uniqueCases);
        setSummary(latestSummary);
        setUpdatedAt(new Date());
        setError('');

      } catch (err) {
        if (!active || err.name === 'AbortError') return;

        if (err.status === 401) {
          logout();
          return;
        }

        setError(
          err.message || 'Unable to load escalation records.'
        );

      } finally {
        inFlight = false;

        if (active) {
          setLoading(false);
        }
      }
    }

    setLoading(true);
    loadEscalations();

    const timer = window.setInterval(
      loadEscalations,
      30000
    );

    return () => {
      active = false;
      controller.abort();
      window.clearInterval(timer);
    };
  }, [apiKey, logout, refreshVersion]);

  const escalated = useMemo(() => {
    return cases.filter(item =>
      item.conversationId && item.humanTakeover
    );
  }, [cases]);

  const filtered = useMemo(() => {
    const query = search.trim().toLowerCase();

    return escalated.filter(item =>
      !query ||
      String(item.awb || '').toLowerCase().includes(query) ||
      String(item.brand || '').toLowerCase().includes(query) ||
      formatLanguage(item.language).toLowerCase().includes(query)
    );
  }, [escalated, search]);

  function openConversation(item) {
    const params = new URLSearchParams({
      caseId: item.caseId,
    });

    navigate(`/conversations?${params}`);
  }

  function handleChanged(result) {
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

    refresh();
  }

  return (
    <section className="escalations-page">
      <div className="page-heading">
        <div>
          <span className="page-eyebrow">
            HUMAN INTERVENTION
          </span>

          <h1>Escalations</h1>

          <p>
            Monitor conversations requiring human assistance.
          </p>
        </div>

        <button
          className="secondary-button"
          disabled={loading}
          onClick={refresh}
        >
          <RefreshCw
            size={17}
            className={loading ? 'spin' : ''}
          />
          Refresh
        </button>
      </div>

      <div className="escalation-summary-grid">
        <div className="escalation-summary-card">
          <div className="escalation-metric-icon amber">
            <Users size={23} />
          </div>

          <div>
            <span>Human takeovers</span>
            <strong>
              {summary?.humanTakeovers ?? '-'}
            </strong>
          </div>
        </div>

        <div className="escalation-summary-card">
          <div className="escalation-metric-icon blue">
            <Bot size={23} />
          </div>

          <div>
            <span>Open conversations</span>
            <strong>
              {summary?.openConversations ?? '-'}
            </strong>
          </div>
        </div>

        <div className="escalation-summary-card">
          <div className="escalation-metric-icon green">
            <ShieldCheck size={23} />
          </div>

          <div>
            <span>Completed workflows</span>
            <strong>
              {summary?.completedWorkflows ?? '-'}
            </strong>
          </div>
        </div>
      </div>

      <div className="escalation-information">
        <ShieldCheck size={20} />

        <div>
          <strong>Human intervention safety</strong>

          <p>
            Human takeover pauses automated AI replies.
            This workspace does not send human-written
            messages to customers.
          </p>
        </div>
      </div>

      <div className="ndr-table-panel">
        <div className="escalation-table-heading">
          <div>
            <h2>Human takeover queue</h2>
            <p>
              {filtered.length} matching records
              {' / '}
              {escalated.length} escalated cases
            </p>
          </div>

          <div className="ndr-search">
            <Search size={17} />

            <input
              value={search}
              onChange={event => setSearch(event.target.value)}
              placeholder="Search AWB, brand or language..."
              aria-label="Search escalations"
            />
          </div>
        </div>

        {loading ? (
          <LoadingState message="Loading escalations..." />
        ) : error ? (
          <ErrorState message={error} onRetry={refresh} />
        ) : filtered.length === 0 ? (
          <EmptyState
            title={
              escalated.length
                ? 'No matching escalations'
                : 'No human takeovers'
            }
            message={
              escalated.length
                ? 'Try a different search.'
                : 'Conversations requiring human assistance will appear here.'
            }
          />
        ) : (
          <div className="ndr-table-scroll">
            <table className="ndr-table escalation-table">
              <thead>
                <tr>
                  <th>Shipment / Brand</th>
                  <th>NDR reason</th>
                  <th>Language</th>
                  <th>Status</th>
                  <th>Last local update</th>
                  <th>Actions</th>
                </tr>
              </thead>

              <tbody>
                {filtered.map(item => (
                  <tr key={item.caseId}>
                    <td>
                      <div className="ndr-awb">
                        <strong>{item.awb}</strong>
                        <span>{item.brand || 'Unknown brand'}</span>
                      </div>
                    </td>

                    <td>{formatLabel(item.reasonCode)}</td>

                    <td>{formatLanguage(item.language)}</td>

                    <td>
                      <StatusBadge value="HUMAN_TAKEOVER" />
                    </td>

                    <td>{formatDateTime(item.updatedAt)}</td>

                    <td>
                      <div className="escalation-row-actions">
                        <button
                          className="ndr-view-button"
                          onClick={() => openConversation(item)}
                        >
                          <MessagesSquare size={16} />
                          View chat
                        </button>

                        <TakeoverControls
                          compact
                          conversation={{
                            conversationId: item.conversationId,
                            state: item.conversationState,
                            workflowStatus: item.workflowStatus,
                            humanTakeover: item.humanTakeover,
                          }}
                          optedOut={Boolean(item.optedOut)}
                          onChanged={handleChanged}
                        />
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <footer className="escalation-footer">
          <span>Automatically refreshed every 30 seconds.</span>

          <span>
            {updatedAt
              ? `Updated: ${formatDateTime(updatedAt)} IST`
              : 'Waiting for data'}
          </span>
        </footer>
      </div>
    </section>
  );
}