import { formatNumber } from '../utils/formatters';

export default function StatCard({
  title,
  value,
  icon: Icon,
  description,
  color = 'blue',
}) {
  return (
    <article className="stat-card">
      <div className={`stat-icon ${color}`}>
        <Icon size={22} />
      </div>

      <p className="stat-label">{title}</p>
      <h2>{(typeof value === 'string' ? value : formatNumber(value))}</h2>
      <p className="stat-description">{description}</p>
    </article>
  );
}