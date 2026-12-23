import { LoaderCircle, AlertCircle, Inbox } from 'lucide-react';

export function LoadingState({ message = 'Loading workspace...' }) {
  return (
    <div className="state-panel" role="status">
      <LoaderCircle className="spin" size={30} />
      <p>{message}</p>
    </div>
  );
}

export function ErrorState({ message, onRetry }) {
  return (
    <div className="state-panel error-state" role="alert">
      <AlertCircle size={30} />
      <h3>Something went wrong</h3>
      <p>{message}</p>

      {onRetry && (
        <button className="primary-button" onClick={onRetry}>
          Try again
        </button>
      )}
    </div>
  );
}

export function EmptyState({
  title = 'No records found',
  message = 'Records will appear here when available.',
}) {
  return (
    <div className="state-panel">
      <Inbox size={32} />
      <h3>{title}</h3>
      <p>{message}</p>
    </div>
  );
}