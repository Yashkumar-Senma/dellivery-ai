import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

import {
  Package,
  MessagesSquare,
  CircleCheck,
  Users,
  Bell,
  ShieldOff,
  RefreshCw,
  ArrowRight,
} from 'lucide-react';

import {
  PieChart,
  Pie,
  Cell,
  Tooltip,
  Legend,
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
} from 'recharts';

import { opsApi } from '../api/opsApi';
import { useAuth } from '../context/AuthContext';
import StatCard from '../components/StatCard';
import StatusBadge from '../components/StatusBadge';

import {
  LoadingState,
  ErrorState,
  EmptyState,
} from '../components/LoadingState';

import {
  formatLabel,
  formatLanguage,
  formatDateTime,
  formatCurrency,
} from '../utils/formatters';

const chartColors = [
  '#2563eb',
  '#14b8a6',
  '#8b5cf6',
  '#f59e0b',
  '#ef4444',
  '#64748b',
];

function toChartData(values, formatter = formatLabel) {
  return Object.entries(values || {}).map(([key, value]) => ({
    name: formatter(key),
    value: Number(value),
  }));
}

export default function OverviewPage() {
  const { apiKey, logout } = useAuth();

  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [refreshVersion, setRefreshVersion] = useState(0);
  const [updatedAt, setUpdatedAt] = useState(null);

  const refresh = () => setRefreshVersion(value => value + 1);

  useEffect(() => {
    const controller = new AbortController();
    let active = true;

    async function loadDashboard() {
      setLoading(true);
      setError('');

      try {
        const [summary, analytics, recentCases] = await Promise.all([
          opsApi.getSummary(apiKey, controller.signal),
          opsApi.getAnalytics(apiKey, controller.signal),
          opsApi.getCases(apiKey, {
            page: 0,
            size: 5,
            signal: controller.signal,
          }),
        ]);

        if (active) {
          setData({ summary, analytics, recentCases });
          setUpdatedAt(new Date());
        }
      } catch (err) {
        if (!active || err.name === 'AbortError') return;

        if (err.status === 401) {
          logout();
          return;
        }

        setError(err.message || 'Unable to load dashboard.');
      } finally {
        if (active) setLoading(false);
      }
    }

    loadDashboard();

    return () => {
      active = false;
      controller.abort();
    };
  }, [apiKey, refreshVersion, logout]);

  if (loading && !data) return <LoadingState />;

  if (error && !data) {
    return <ErrorState message={error} onRetry={refresh} />;
  }

  if (!data) return <EmptyState />;

  const { summary, analytics, recentCases } = data;

  const languageData = toChartData(
    analytics.languageBreakdown,
    formatLanguage
  );

  const workflowData = toChartData(analytics.workflowBreakdown);

  const metrics = [
    {
      title: 'Total NDR Cases',
      value: summary.totalNdrCases,
      icon: Package,
      color: 'blue',
      description: 'Registered delivery exceptions',
    },
    {
      title: 'Open Conversations',
      value: summary.openConversations,
      icon: MessagesSquare,
      color: 'amber',
      description: 'Currently open conversations',
    },
    {
      title: 'Completed Workflows',
      value: summary.completedWorkflows,
      icon: CircleCheck,
      color: 'green',
      description: 'Completed agent workflows',
    },
    {
      title: 'Human Takeovers',
      value: summary.humanTakeovers,
      icon: Users,
      color: 'purple',
      description: 'Human-controlled conversations',
    },
    {
      title: 'Reminders Sent',
      value: summary.remindersSent,
      icon: Bell,
      color: 'blue',
      description: 'Recorded automated reminders',
    },
    {
      title: 'Opted-out Shipments',
      value: summary.optedOutShipments,
      icon: ShieldOff,
      color: 'red',
      description: 'Shipments marked opted out',
    },
  ];

  return (
    <div className="overview-page">
      <div className="page-heading">
        <div>
          <span className="page-eyebrow">OPERATIONS INTELLIGENCE</span>
          <h1>Operations Overview</h1>
          <p>Monitor NDR resolution activity across your workspace.</p>
        </div>

        <button
          className="secondary-button"
          onClick={refresh}
          disabled={loading}
        >
          <RefreshCw size={17} className={loading ? 'spin' : ''} />
          Refresh
        </button>
      </div>

      <p className="last-updated">
        Last updated: {formatDateTime(updatedAt)} IST
      </p>

      {error && (
        <div className="inline-error" role="alert">
          Refresh failed. Showing last loaded data. {error}
        </div>
      )}

      <section className="stats-grid" aria-label="Operational metrics">
        {metrics.map(metric => (
          <StatCard key={metric.title} {...metric} />
        ))}
      </section>

      <section className="charts-grid">
        <article className="panel">
          <div className="panel-heading">
            <div>
              <h2>Conversation Languages</h2>
              <p>Language distribution across conversations</p>
            </div>
          </div>

          {languageData.some(item => item.value > 0) ? (
            <div className="chart-container">
              <ResponsiveContainer width="100%" height={280}>
                <PieChart>
                  <Pie
                    data={languageData}
                    dataKey="value"
                    nameKey="name"
                    innerRadius={65}
                    outerRadius={95}
                    paddingAngle={3}
                  >
                    {languageData.map((item, index) => (
                      <Cell
                        key={item.name}
                        fill={chartColors[index % chartColors.length]}
                      />
                    ))}
                  </Pie>
                  <Tooltip />
                  <Legend />
                </PieChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <EmptyState message="No language data available yet." />
          )}
        </article>

        <article className="panel">
          <div className="panel-heading">
            <div>
              <h2>Workflow Distribution</h2>
              <p>Conversation workflow states</p>
            </div>
          </div>

          {workflowData.length > 0 ? (
            <div className="chart-container">
              <ResponsiveContainer width="100%" height={280}>
                <BarChart
                  data={workflowData}
                  layout="vertical"
                  margin={{ left: 10, right: 20 }}
                >
                  <CartesianGrid strokeDasharray="3 3" horizontal={false} />
                  <XAxis type="number" allowDecimals={false} />
                  <YAxis
                    type="category"
                    dataKey="name"
                    width={115}
                    tick={{ fontSize: 11 }}
                  />
                  <Tooltip />
                  <Bar
                    dataKey="value"
                    name="Conversations"
                    fill="#2563eb"
                    radius={[0, 5, 5, 0]}
                    maxBarSize={32}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <EmptyState message="No workflow data available yet." />
          )}
        </article>
      </section>

      <section className="panel">
        <div className="panel-heading">
          <div>
            <h2>Recent NDR Cases</h2>
            <p>Latest delivery exception records</p>
          </div>

          <Link className="text-link" to="/cases">
            View all <ArrowRight size={16} />
          </Link>
        </div>

        {recentCases.cases.length === 0 ? (
          <EmptyState
            title="No NDR cases yet"
            message="Ingest sandbox NDR cases to populate the dashboard."
          />
        ) : (
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th>AWB</th>
                  <th>Brand</th>
                  <th>NDR Reason</th>
                  <th>COD Amount</th>
                  <th>Language</th>
                  <th>Workflow</th>
                  <th>Last Attempt (IST)</th>
                </tr>
              </thead>

              <tbody>
                {recentCases.cases.map(item => (
                  <tr key={item.caseId}>
                    <td className="awb-cell">{item.awb}</td>
                    <td>{item.brand || '-'}</td>
                    <td>{formatLabel(item.reasonCode)}</td>
                    <td>{formatCurrency(item.codAmount)}</td>
                    <td>{formatLanguage(item.language)}</td>
                    <td>
                      <StatusBadge value={
                        item.humanTakeover
                          ? 'HUMAN_TAKEOVER'
                          : item.workflowStatus
                      } />
                    </td>
                    <td>{formatDateTime(item.attemptedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <p className="dashboard-footnote">
        Completed workflows represent agent processing outcomes,
        not confirmed successful deliveries.
      </p>
    </div>
  );
}