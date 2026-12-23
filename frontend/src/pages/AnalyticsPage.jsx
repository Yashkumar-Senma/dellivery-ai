import { useEffect, useState } from 'react';

import {
  Package,
  TrendingUp,
  Users,
  Activity,
  RefreshCw,
  ShieldCheck,
  Bell,
  ShieldOff,
  Info,
} from 'lucide-react';

import {
  PieChart,
  Pie,
  Cell,
  Tooltip,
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

import {
  LoadingState,
  ErrorState,
  EmptyState,
} from '../components/LoadingState';

import {
  formatNumber,
  formatLabel,
  formatLanguage,
  formatDateTime,
} from '../utils/formatters';

const COLORS = [
  '#2563eb',
  '#14b8a6',
  '#8b5cf6',
  '#f59e0b',
  '#ef4444',
  '#64748b',
];

function toChartData(values, formatter = formatLabel) {
  return Object.entries(values || {})
    .map(([key, value]) => ({
      key,
      name: formatter(key),
      value: Number(value),
    }))
    .filter(item =>
      Number.isFinite(item.value) && item.value > 0
    )
    .sort((a, b) => b.value - a.value);
}

function percentage(value, total) {
  return total > 0
    ? `${((value / total) * 100).toFixed(1)}%`
    : 'N/A';
}

function ChartPanel({ title, description, children }) {
  return (
    <article className="panel analytics-panel">
      <div className="panel-heading">
        <div>
          <h2>{title}</h2>
          <p>{description}</p>
        </div>
      </div>

      {children}
    </article>
  );
}

function DistributionChart({ data, color = '#2563eb' }) {
  if (!data.length) {
    return <EmptyState message="No analytics data available yet." />;
  }

  const total = data.reduce(
    (sum, item) => sum + item.value, 0
  );

  return (
    <div className="analytics-distribution">
      {data.map(item => (
        <div className="analytics-distribution-item" key={item.key}>
          <div className="analytics-distribution-label">
            <span>{item.name}</span>

            <strong>
              {formatNumber(item.value)}
              <small>{percentage(item.value, total)}</small>
            </strong>
          </div>

          <div className="analytics-progress-track">
            <div
              className="analytics-progress-fill"
              style={{
                width: `${(item.value / total) * 100}%`,
                backgroundColor: color,
              }}
            />
          </div>
        </div>
      ))}
    </div>
  );
}

function DonutChart({ data, colors = COLORS }) {
  if (!data.length) {
    return <EmptyState message="No distribution data available." />;
  }

  const total = data.reduce(
    (sum, item) => sum + item.value, 0
  );

  return (
    <div className="analytics-donut-layout">
      <div className="analytics-donut">
        <ResponsiveContainer width="100%" height={230}>
          <PieChart>
            <Pie
              data={data}
              dataKey="value"
              nameKey="name"
              innerRadius={58}
              outerRadius={88}
              paddingAngle={2}
              isAnimationActive={false}
            >
              {data.map((item, index) => (
                <Cell
                  key={item.key}
                  fill={colors[index % colors.length]}
                />
              ))}
            </Pie>

            <Tooltip />
          </PieChart>
        </ResponsiveContainer>

        <div className="analytics-donut-center">
          <strong>{formatNumber(total)}</strong>
          <span>Total</span>
        </div>
      </div>

      <div className="analytics-legend">
        {data.map((item, index) => (
          <div className="analytics-legend-row" key={item.key}>
            <span
              className="analytics-legend-dot"
              style={{
                backgroundColor: colors[index % colors.length],
              }}
            />

            <span>{item.name}</span>

            <strong>{formatNumber(item.value)}</strong>

            <small>{percentage(item.value, total)}</small>
          </div>
        ))}
      </div>
    </div>
  );
}

function EventChart({ data }) {
  if (!data.length) {
    return <EmptyState message="No shipment events recorded." />;
  }

  return (
    <div className="analytics-event-chart">
      <ResponsiveContainer
        width="100%"
        height={Math.max(220, data.length * 44)}
      >
        <BarChart
          data={data}
          layout="vertical"
          margin={{ top: 10, right: 24, bottom: 10, left: 5 }}
        >
          <CartesianGrid
            strokeDasharray="3 3"
            horizontal={false}
          />

          <XAxis type="number" allowDecimals={false} />

          <YAxis
            type="category"
            dataKey="name"
            width={150}
            tick={{ fontSize: 11 }}
          />

          <Tooltip />

          <Bar
            dataKey="value"
            name="Recorded events"
            fill="#2563eb"
            radius={[0, 5, 5, 0]}
            maxBarSize={28}
            isAnimationActive={false}
          />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export default function AnalyticsPage() {
  const { apiKey, logout } = useAuth();

  const [data, setData] = useState(null);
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

    async function loadAnalytics() {
      if (inFlight) return;

      inFlight = true;
      setLoading(true);

      try {
        const [summary, analytics] = await Promise.all([
          opsApi.getSummary(apiKey, controller.signal),
          opsApi.getAnalytics(apiKey, controller.signal),
        ]);

        if (!active) return;

        setData({ summary, analytics });
        setUpdatedAt(new Date());
        setError('');

      } catch (err) {
        if (!active || err.name === 'AbortError') return;

        if (err.status === 401) {
          logout();
          return;
        }

        setError(err.message || 'Unable to load analytics.');

      } finally {
        inFlight = false;

        if (active) setLoading(false);
      }
    }

    loadAnalytics();

    const timer = window.setInterval(
      loadAnalytics,
      30000
    );

    return () => {
      active = false;
      controller.abort();
      window.clearInterval(timer);
    };
  }, [apiKey, logout, refreshVersion]);

  if (loading && !data) {
    return <LoadingState message="Loading analytics..." />;
  }

  if (error && !data) {
    return <ErrorState message={error} onRetry={refresh} />;
  }

  if (!data) return <EmptyState />;

  const { summary, analytics } = data;

  const total = Number(summary.totalConversations || 0);
  const completed = Number(summary.completedWorkflows || 0);
  const remaining = Math.max(0, total - completed);

  const completionRate = percentage(completed, total);

  const reasonData = toChartData(
    analytics.reasonBreakdown
  );

  const workflowData = toChartData(
    analytics.workflowBreakdown
  );

  const languageData = toChartData(
    analytics.languageBreakdown,
    formatLanguage
  );

  const eventData = toChartData(
    analytics.eventBreakdown
  );

  const completionData = [
    {
      key: 'completed',
      name: 'Completed',
      value: completed,
    },
    {
      key: 'remaining',
      name: 'Not completed',
      value: remaining,
    },
  ];

  const metrics = [
    {
      title: 'Total NDR Cases',
      value: summary.totalNdrCases,
      icon: Package,
      color: 'blue',
      description: 'Registered delivery exceptions',
    },
    {
      title: 'Workflow Completion',
      value: completionRate,
      icon: TrendingUp,
      color: 'green',
      description: `${completed} of ${total} conversations`,
    },
    {
      title: 'Human Takeovers',
      value: summary.humanTakeovers,
      icon: Users,
      color: 'purple',
      description: 'Current human-controlled conversations',
    },
    {
      title: 'Timeline Events',
      value: summary.timelineEvents,
      icon: Activity,
      color: 'blue',
      description: 'Recorded shipment activity',
    },
  ];

  const safetyMetrics = [
    {
      title: 'Human takeovers',
      value: summary.humanTakeovers,
      icon: Users,
      description: 'Conversations currently under human control',
    },
    {
      title: 'Opted-out shipments',
      value: summary.optedOutShipments,
      icon: ShieldOff,
      description: 'Shipments marked as opted out',
    },
    {
      title: 'Reminders sent',
      value: summary.remindersSent,
      icon: Bell,
      description: 'Conversations with a recorded reminder',
    },
  ];

  return (
    <section className="analytics-page">
      <div className="page-heading">
        <div>
          <span className="page-eyebrow">
            PERFORMANCE INTELLIGENCE
          </span>

          <h1>Analytics</h1>

          <p>
            Monitor NDR resolution and AI agent performance.
          </p>
        </div>

        <button
          className="secondary-button"
          onClick={refresh}
          disabled={loading}
        >
          <RefreshCw
            size={17}
            className={loading ? 'spin' : ''}
          />

          Refresh
        </button>
      </div>

      <p className="last-updated">
        Tenant-wide snapshot
        {' | '}
        Updated: {formatDateTime(updatedAt)} IST
        {' | '}
        Refreshes every 30 seconds
      </p>

      {error && (
        <div className="inline-error" role="alert">
          Refresh failed. Showing last loaded data. {error}
        </div>
      )}

      <section className="analytics-kpi-grid">
        {metrics.map(metric => (
          <StatCard key={metric.title} {...metric} />
        ))}
      </section>

      <div className="analytics-information">
        <Info size={20} />

        <div>
          <strong>Understanding these metrics</strong>

          <p>
            Workflow completion measures agent processing outcomes.
            It does not represent confirmed delivery success,
            actual shipment rescue, or financial savings.
          </p>
        </div>
      </div>

      <section className="analytics-chart-grid">

        <ChartPanel
          title="Workflow Completion"
          description="Completed workflows versus all other conversations"
        >
          {total > 0 ? (
            <>
              <div className="analytics-completion-value">
                {completionRate}
                <span>completed</span>
              </div>

              <DonutChart
                data={completionData}
                colors={['#10b981', '#e2e8f0']}
              />
            </>
          ) : (
            <EmptyState message="No conversations recorded yet." />
          )}
        </ChartPanel>

        <ChartPanel
          title="NDR Failure Reasons"
          description="Distribution of registered delivery exceptions"
        >
          <DistributionChart data={reasonData} />
        </ChartPanel>

        <ChartPanel
          title="Conversation Languages"
          description="Current language preferences across conversations"
        >
          <DonutChart data={languageData} />
        </ChartPanel>

        <ChartPanel
          title="Workflow Distribution"
          description="Current conversation workflow states"
        >
          <DistributionChart
            data={workflowData}
            color="#14b8a6"
          />
        </ChartPanel>

        <ChartPanel
          title="Recorded Shipment Events"
          description="Counts of NDR attempts, resolution actions and intervention events"
        >
          <EventChart data={eventData} />
        </ChartPanel>

        <ChartPanel
          title="Safety and Intervention"
          description="Current safety and human assistance metrics"
        >
          <div className="analytics-safety-list">
            {safetyMetrics.map(item => {
              const Icon = item.icon;

              return (
                <div className="analytics-safety-row" key={item.title}>
                  <div className="analytics-safety-icon">
                    <Icon size={21} />
                  </div>

                  <div className="analytics-safety-description">
                    <strong>{item.title}</strong>
                    <p>{item.description}</p>
                  </div>

                  <strong className="analytics-safety-value">
                    {formatNumber(item.value)}
                  </strong>
                </div>
              );
            })}
          </div>
        </ChartPanel>

      </section>

      <article className="panel analytics-methodology">
        <div className="panel-heading">
          <div>
            <h2>Metric Definitions</h2>
            <p>How dashboard measurements are calculated</p>
          </div>

          <ShieldCheck size={22} />
        </div>

        <div className="analytics-definition-grid">
          <div>
            <strong>Workflow completion rate</strong>
            <p>
              Completed workflows divided by total conversations,
              multiplied by 100.
            </p>
          </div>

          <div>
            <strong>Language distribution</strong>
            <p>
              Current conversation language, not the language of
              every historical message.
            </p>
          </div>

          <div>
            <strong>Timeline event counts</strong>
            <p>
              Recorded events grouped by type. Multiple events
              may belong to the same shipment.
            </p>
          </div>

          <div>
            <strong>Reporting scope</strong>
            <p>
              Aggregate records for the authenticated tenant.
              Historical date-range reporting is not available.
            </p>
          </div>
        </div>
      </article>
    </section>
  );
}