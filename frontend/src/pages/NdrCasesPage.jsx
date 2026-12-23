import { useEffect, useMemo, useState } from 'react';

import {
  Search,
  Filter,
  RefreshCw,
  Package,
  ChevronLeft,
  ChevronRight,
  ArrowUpRight,
} from 'lucide-react';

import { opsApi } from '../api/opsApi';
import { useAuth } from '../context/AuthContext';

import StatusBadge from '../components/StatusBadge';
import CaseDetailsPanel from '../components/CaseDetailsPanel';

import {
  LoadingState,
  ErrorState,
  EmptyState,
} from '../components/LoadingState';

import {
  formatCurrency,
  formatDateTime,
  formatLanguage,
  formatLabel,
} from '../utils/formatters';

export default function NdrCasesPage() {
  const { apiKey, logout } = useAuth();

  const [cases, setCases] = useState([]);
  const [reasons, setReasons] = useState({});
  const [reasonError, setReasonError] = useState(false);

  const [search, setSearch] = useState('');
  const [reason, setReason] = useState('');
  const [workflow, setWorkflow] = useState('');

  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(20);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);

  const [selectedCaseId, setSelectedCaseId] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [refreshVersion, setRefreshVersion] = useState(0);

  function refresh() {
    setRefreshVersion(value => value + 1);
  }

  useEffect(() => {
    const controller = new AbortController();
    let active = true;

    async function loadCases() {
      setLoading(true);
      setError('');

      try {
        const result = await opsApi.getCases(apiKey, {
          page,
          size: pageSize,
          reasonCode: reason,
          signal: controller.signal,
        });

        if (!active) return;

        setCases(result.cases || []);
        setTotalPages(result.totalPages || 0);
        setTotalElements(result.totalElements || 0);

        if (page > 0 && page >= result.totalPages) {
          setPage(Math.max(0, result.totalPages - 1));
        }
      } catch (err) {
        if (!active || err.name === 'AbortError') return;

        if (err.status === 401) {
          logout();
          return;
        }

        setError(err.message || 'Unable to load NDR cases.');
      } finally {
        if (active) setLoading(false);
      }
    }

    loadCases();

    return () => {
      active = false;
      controller.abort();
    };
  }, [apiKey, page, pageSize, reason, refreshVersion, logout]);

  useEffect(() => {
    const controller = new AbortController();
    let active = true;

    setReasonError(false);

    opsApi.getAnalytics(apiKey, controller.signal)
      .then(result => {
        if (active) {
          setReasons(result.reasonBreakdown || {});
        }
      })
      .catch(err => {
        if (!active || err.name === 'AbortError') return;

        if (err.status === 401) {
          logout();
          return;
        }

        setReasonError(true);
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [apiKey, refreshVersion, logout]);

  const filteredCases = useMemo(() => {
    const query = search.trim().toLowerCase();

    return cases.filter(item => {
      const matchesSearch =
        !query ||
        String(item.awb || '').toLowerCase().includes(query) ||
        String(item.brand || '').toLowerCase().includes(query);

      const matchesWorkflow =
        !workflow ||
        (workflow === 'HUMAN_TAKEOVER'
          ? item.humanTakeover
          : item.workflowStatus === workflow);

      return matchesSearch && matchesWorkflow;
    });
  }, [cases, search, workflow]);

  const reasonOptions = [...new Set([
    ...Object.keys(reasons),
    ...cases.map(item => item.reasonCode).filter(Boolean),
    ...(reason ? [reason] : []),
  ])].sort();

  const workflowOptions = [...new Set([
    'ACTIVE',
    'COMPLETED',
    'HUMAN_TAKEOVER',
    ...cases.map(item => item.workflowStatus).filter(Boolean),
  ])].sort();

  function resetFilters() {
    setSearch('');
    setReason('');
    setWorkflow('');
    setPage(0);
  }

  return (
    <section className="ndr-cases-page">
      <div className="page-heading">
        <div>
          <span className="page-eyebrow">EXCEPTION MANAGEMENT</span>
          <h1>NDR Cases</h1>
          <p>Monitor delivery exceptions and resolution activity.</p>
        </div>

        <button
          className="secondary-button"
          onClick={refresh}
          disabled={loading}
        >
          <RefreshCw size={17} />
          Refresh
        </button>
      </div>

      <div className="ndr-summary-strip">
        <div className="ndr-package-icon">
          <Package size={23} />
        </div>

        <div>
          <strong>{totalElements}</strong>
          <span>Cases matching server filter</span>
        </div>

        <div className="ndr-summary-divider" />

        <div>
          <strong>{filteredCases.length}</strong>
          <span>Visible on current page</span>
        </div>
      </div>

      <div className="ndr-table-panel">
        <div className="ndr-toolbar">
          <div className="ndr-search">
            <Search size={18} />
            <input
              value={search}
              onChange={event => setSearch(event.target.value)}
              placeholder="Search AWB or brand..."
              aria-label="Search current page by AWB or brand"
            />
          </div>

          <div className="ndr-filter">
            <Filter size={16} />
            <select
              aria-label="Filter by NDR reason"
              value={reason}
              onChange={event => {
                setReason(event.target.value);
                setPage(0);
              }}
            >
              <option value="">All NDR reasons</option>

              {reasonOptions.map(code => (
                <option key={code} value={code}>
                  {formatLabel(code)}
                </option>
              ))}
            </select>
          </div>

          <div className="ndr-filter">
            <select
              aria-label="Filter current page by workflow"
              value={workflow}
              onChange={event => setWorkflow(event.target.value)}
            >
              <option value="">All workflows</option>

              {workflowOptions.map(status => (
                <option key={status} value={status}>
                  {formatLabel(status)}
                </option>
              ))}
            </select>
          </div>

          <button
            className="secondary-button"
            onClick={resetFilters}
          >
            Clear filters
          </button>
        </div>

        <div className="ndr-filter-note">
          Reason filtering covers all cases.
          AWB, brand and workflow filters apply to the current page.
          {reasonError && (
            <span> Some reason options could not be loaded.</span>
          )}
        </div>

        {loading ? (
          <LoadingState message="Loading NDR cases..." />
        ) : error ? (
          <ErrorState message={error} onRetry={refresh} />
        ) : filteredCases.length === 0 ? (
          <EmptyState
            title="No matching NDR cases"
            message="Try clearing the filters or selecting another page."
          />
        ) : (
          <div className="ndr-table-scroll">
            <table className="ndr-table">
              <thead>
                <tr>
                  <th>Shipment / Brand</th>
                  <th>NDR reason</th>
                  <th>COD amount</th>
                  <th>Attempt</th>
                  <th>Language</th>
                  <th>Workflow</th>
                  <th>Failed attempt</th>
                  <th>Details</th>
                </tr>
              </thead>

              <tbody>
                {filteredCases.map(item => (
                  <tr key={item.caseId}>
                    <td>
                      <div className="ndr-awb">
                        <strong>{item.awb}</strong>
                        <span>{item.brand || 'Unknown brand'}</span>
                      </div>
                    </td>

                    <td>{formatLabel(item.reasonCode)}</td>

                    <td>
                      <div className="ndr-awb">
                        <strong>{formatCurrency(item.codAmount)}</strong>
                        <span>{item.paymentMode || '-'}</span>
                      </div>
                    </td>

                    <td>{item.attemptNo ?? '-'}</td>

                    <td>{formatLanguage(item.language)}</td>

                    <td>
                      <StatusBadge value={
                        item.humanTakeover
                          ? 'HUMAN_TAKEOVER'
                          : item.workflowStatus
                      } />
                    </td>

                    <td>
                      {formatDateTime(item.attemptedAt)}
                    </td>

                    <td>
                      <button
                        className="ndr-view-button"
                        onClick={() => setSelectedCaseId(item.caseId)}
                        aria-label={`View case ${item.awb}`}
                      >
                        View
                        <ArrowUpRight size={15} />
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <footer className="ndr-pagination">
          <div>
            <span>Rows per page: </span>
            <select
              aria-label="Rows per page"
              value={pageSize}
              onChange={event => {
                setPageSize(Number(event.target.value));
                setPage(0);
              }}
            >
              {[5, 10, 20, 50, 100].map(size => (
                <option key={size} value={size}>
                  {size}
                </option>
              ))}
            </select>
          </div>

          <div className="ndr-actions">
            <span>
              Page {totalPages ? page + 1 : 0} of {totalPages}
            </span>

            <button
              className="ndr-icon-button"
              disabled={loading || page === 0}
              onClick={() => setPage(value => value - 1)}
              aria-label="Previous page"
            >
              <ChevronLeft size={18} />
            </button>

            <button
              className="ndr-icon-button"
              disabled={loading || page + 1 >= totalPages}
              onClick={() => setPage(value => value + 1)}
              aria-label="Next page"
            >
              <ChevronRight size={18} />
            </button>
          </div>
        </footer>
      </div>

      {selectedCaseId && (
        <CaseDetailsPanel
          key={selectedCaseId}
          caseId={selectedCaseId}
          onClose={() => setSelectedCaseId(null)}
        />
      )}
    </section>
  );
}