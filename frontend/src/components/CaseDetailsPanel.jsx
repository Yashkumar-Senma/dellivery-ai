import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';

import {
  X,
  Package,
  MessagesSquare,
  RefreshCw,
  Info,
} from 'lucide-react';

import { opsApi } from '../api/opsApi';
import { useAuth } from '../context/AuthContext';
import StatusBadge from './StatusBadge';
import ShipmentTimeline from './ShipmentTimeline';

import {
  LoadingState,
  ErrorState,
} from './LoadingState';

import {
  formatCurrency,
  formatDateTime,
  formatLanguage,
  formatLabel,
} from '../utils/formatters';

function DetailField({ label, children }) {
  return (
    <div className="ndr-detail-field">
      <span>{label}</span>
      <div>{children ?? '-'}</div>
    </div>
  );
}

export default function CaseDetailsPanel({ caseId, onClose }) {
  const { apiKey, logout } = useAuth();
  const navigate = useNavigate();

  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [refreshVersion, setRefreshVersion] = useState(0);

  const refresh = () => {
    setRefreshVersion(value => value + 1);
  };

  useEffect(() => {
    const controller = new AbortController();
    let active = true;

    async function loadDetails() {
      setLoading(true);
      setError('');
      setResult(null);

      try {
        const [details, timeline] = await Promise.all([
          opsApi.getCase(apiKey, caseId, controller.signal),
          opsApi.getTimeline(apiKey, caseId, controller.signal),
        ]);

        if (!active) return;

        setResult({
          details,
          timeline: Array.isArray(timeline)
            ? timeline
            : timeline?.value || [],
        });
      } catch (err) {
        if (!active || err.name === 'AbortError') return;

        if (err.status === 401) {
          logout();
          return;
        }

        setError(err.message || 'Unable to load case details.');
      } finally {
        if (active) setLoading(false);
      }
    }

    loadDetails();

    return () => {
      active = false;
      controller.abort();
    };
  }, [apiKey, caseId, refreshVersion, logout]);

  const details = result?.details;

  function openConversation() {
    if (!details?.conversationId) return;

    const params = new URLSearchParams({
      caseId: details.caseId,
    });

    navigate(`/conversations?${params}`);
  }

  return (
    <aside className="ndr-details-panel">
      <header className="ndr-details-header">
        <div>
          <span className="page-eyebrow">SHIPMENT INTELLIGENCE</span>
          <h2>Case details</h2>
        </div>

        <div className="ndr-actions">
          <button
            className="ndr-icon-button"
            onClick={refresh}
            disabled={loading}
            aria-label="Refresh case details"
          >
            <RefreshCw size={17} />
          </button>

          <button
            className="ndr-icon-button"
            onClick={onClose}
            aria-label="Close case details"
          >
            <X size={19} />
          </button>
        </div>
      </header>

      {loading ? (
        <LoadingState message="Loading case details..." />
      ) : error ? (
        <ErrorState message={error} onRetry={refresh} />
      ) : details ? (
        <div className="ndr-details-content">
          <div className="ndr-shipment-identity">
            <div className="ndr-package-icon">
              <Package size={25} />
            </div>

            <div>
              <h3>{details.awb}</h3>
              <p>{details.brand || 'Unknown brand'}</p>
            </div>
          </div>

          <div className="ndr-detail-grid">
            <DetailField label="Workflow status">
              <StatusBadge value={details.workflowStatus} />
            </DetailField>

            <DetailField label="Local shipment status">
              <StatusBadge value={details.shipmentStatus} />
            </DetailField>

            <DetailField label="Failure reason">
              {formatLabel(details.reasonCode)}
            </DetailField>

            <DetailField label="Attempt number">
              {details.attemptNo ?? '-'}
            </DetailField>

            <DetailField label="Recorded COD amount">
              {formatCurrency(details.codAmount)}
            </DetailField>

            <DetailField label="Recorded payment mode">
              {details.paymentMode || '-'}
            </DetailField>

            <DetailField label="Conversation language">
              {formatLanguage(details.language)}
            </DetailField>

            <DetailField label="Conversation state">
              <StatusBadge value={details.conversationState} />
            </DetailField>

            <DetailField label="Human takeover">
              {details.humanTakeover ? 'Active' : 'No'}
            </DetailField>

            <DetailField label="Shipment opted out">
              {details.optedOut ? 'Yes' : 'No'}
            </DetailField>

            <DetailField label="Failed attempt recorded">
              {formatDateTime(details.attemptedAt)} IST
            </DetailField>

            <DetailField label="Last local update">
              {formatDateTime(details.updatedAt)} IST
            </DetailField>
          </div>

          <div className="ndr-information">
            <Info size={18} />
            <span>
              Shipment status and payment details are locally
              recorded values. A completed workflow does not
              establish successful delivery.
            </span>
          </div>

          <ShipmentTimeline events={result.timeline} />

          <button
            className="ndr-primary-button"
            onClick={openConversation}
            disabled={!details.conversationId}
          >
            <MessagesSquare size={18} />
            View conversation
          </button>
        </div>
      ) : null}
    </aside>
  );
}