import { Bot, UserRound, Bell } from 'lucide-react';
import { formatLabel, formatDateTime } from '../utils/formatters';

export default function ChatMessage({ message }) {
  const role = String(message.role || '').toUpperCase();

  const isCustomer = role === 'USER' || role === 'CUSTOMER';
  const isReminder = message.intent === 'REMINDER';

  const Icon = isReminder ? Bell : isCustomer ? UserRound : Bot;

  const sender = isCustomer
    ? 'Customer'
    : role === 'ASSISTANT'
      ? 'AI Agent'
      : formatLabel(role);

  return (
    <div className={`chat-message-row ${
      isCustomer ? 'customer-message' : 'agent-message'
    }`}>
      <div className="chat-message-avatar">
        <Icon size={17} />
      </div>

      <article className="chat-bubble">
        <div className="chat-sender">
          {sender}

          {isReminder && (
            <span className="reminder-tag">Reminder</span>
          )}
        </div>

        <p className="chat-message-text" dir="auto">
          {message.content}
        </p>

        <div className="chat-message-footer">
          {message.intent && !isCustomer && (
            <span>{formatLabel(message.intent)}</span>
          )}

          <time dateTime={message.createdAt}>
            {formatDateTime(message.createdAt)} IST
          </time>
        </div>
      </article>
    </div>
  );
}