import {
  Clock3,
  CircleAlert,
  CalendarCheck,
  MapPin,
  CreditCard,
  ShieldOff,
  Users,
  Bell,
  Truck,
} from 'lucide-react';

import {
  formatLabel,
  formatDateTime,
} from '../utils/formatters';

const eventConfig = {
  NDR_ATTEMPT: {
    title: 'Delivery attempt failed',
    icon: CircleAlert,
    color: 'danger',
  },
  REATTEMPT_REQUESTED: {
    title: 'Delivery reattempt requested',
    icon: CalendarCheck,
    color: 'success',
  },
  ADDRESS_UPDATED: {
    title: 'Delivery address updated',
    icon: MapPin,
    color: 'success',
  },
  PAYMENT_LINK_SENT: {
    title: 'Prepaid payment link requested',
    icon: CreditCard,
    color: 'success',
  },
  OPT_OUT_CONFIRMED: {
    title: 'Customer opt-out confirmed',
    icon: ShieldOff,
    color: 'danger',
  },
  OPT_OUT_PENDING: {
    title: 'Customer opt-out pending',
    icon: Clock3,
    color: 'warning',
  },
  HUMAN_TAKEOVER: {
    title: 'Human takeover activated',
    icon: Users,
    color: 'warning',
  },
  REMINDER_SENT: {
    title: 'Automated reminder recorded',
    icon: Bell,
    color: 'info',
  },
};

export default function ShipmentTimeline({ events = [] }) {
  const sortedEvents = [...events].sort(
    (a, b) =>
      new Date(a.occurredAt).getTime() -
      new Date(b.occurredAt).getTime()
  );

  return (
    <section className="ndr-timeline">
      <div className="ndr-section-heading">
        <h3>
          <Clock3 size={18} />
          Shipment timeline
        </h3>
        <span>{events.length} events</span>
      </div>

      {sortedEvents.length === 0 ? (
        <div className="ndr-empty">
          No shipment events recorded.
        </div>
      ) : (
        <ol className="ndr-timeline-list">
          {sortedEvents.map(event => {
            const config = eventConfig[event.eventType] || {
              title: formatLabel(event.eventType),
              icon: Truck,
              color: 'info',
            };

            const Icon = config.icon;

            return (
              <li key={event.id} className="ndr-timeline-item">
                <div className={`ndr-event-icon ${config.color}`}>
                  <Icon size={18} />
                </div>

                <div className="ndr-event-content">
                  <strong>{config.title}</strong>
                  <time dateTime={event.occurredAt}>
                    {formatDateTime(event.occurredAt)} IST
                  </time>
                  <small>{event.eventType}</small>
                </div>
              </li>
            );
          })}
        </ol>
      )}

      <p className="ndr-note">
        Timeline timestamps represent recorded event times,
        not promised delivery times.
      </p>
    </section>
  );
}