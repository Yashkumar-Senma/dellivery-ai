import { formatLabel } from '../utils/formatters';

export default function StatusBadge({ value }) {
  const status = String(value || 'UNKNOWN').toUpperCase();

  const colors = {
    ACTIVE: 'blue',
    OPEN: 'blue',
    NDR: 'amber',
    COMPLETED: 'green',
    DELIVERED: 'green',
    CLOSED: 'gray',
    AWAITING_ADDRESS: 'amber',
    AWAITING_CONFIRMATION: 'amber',
    HUMAN_TAKEOVER: 'purple',
    PREPAID_PENDING: 'purple',
    STOPPED: 'red',
    STOP_PENDING: 'amber',
    CUSTOMER_OPTED_OUT: 'red',
    RTO: 'red',
  };

  return (
    <span className={`status-badge ${colors[status] || 'gray'}`}>
      <span className="status-dot" />
      {formatLabel(status)}
    </span>
  );
}