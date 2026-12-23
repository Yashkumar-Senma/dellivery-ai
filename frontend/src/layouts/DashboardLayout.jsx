import { useEffect, useState } from 'react';
import { NavLink, Outlet } from 'react-router-dom';

import {
  Truck,
  LayoutDashboard,
  Package,
  MessagesSquare,
  Users,
  ChartNoAxesCombined,
  Settings,
  LogOut,
  Menu,
  X,
  ShieldCheck,
  CircleUserRound,
} from 'lucide-react';

import { useAuth } from '../context/AuthContext';

const navigation = [
  { to: '/', label: 'Overview', icon: LayoutDashboard },
  { to: '/cases', label: 'NDR Cases', icon: Package },
  { to: '/conversations', label: 'Conversations', icon: MessagesSquare },
  { to: '/escalations', label: 'Escalations', icon: Users },
  { to: '/analytics', label: 'Analytics', icon: ChartNoAxesCombined },
  { to: '/settings', label: 'Settings', icon: Settings },
];

export default function DashboardLayout() {
  const { logout } = useAuth();

  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [connection, setConnection] = useState('checking');

  useEffect(() => {
    let active = true;
    let controller;

    async function checkHealth() {
      controller?.abort();
      controller = new AbortController();

      try {
        const response = await fetch('/api/health', {
          signal: controller.signal,
          cache: 'no-store',
        });

        if (!response.ok) throw new Error('Unavailable');

        const data = await response.json();

        if (active) {
          setConnection(data.status === 'UP' ? 'online' : 'offline');
        }
      } catch (error) {
        if (active && error.name !== 'AbortError') {
          setConnection('offline');
        }
      }
    }

    checkHealth();

    const timer = window.setInterval(checkHealth, 30000);

    return () => {
      active = false;
      controller?.abort();
      window.clearInterval(timer);
    };
  }, []);

  const connectionLabels = {
    checking: 'Checking backend',
    online: 'Backend connected',
    offline: 'Backend unavailable',
  };

  return (
    <div className="dashboard-shell">
      {sidebarOpen && (
        <button
          className="sidebar-overlay"
          aria-label="Close navigation"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      <aside className={`sidebar ${sidebarOpen ? 'sidebar-open' : ''}`}>
        <div className="sidebar-brand">
          <div className="brand-icon">
            <Truck size={25} />
          </div>

          <div>
            <strong>Dellivery AI</strong>
            <small>OPERATIONS CONSOLE</small>
          </div>

          <button
            className="mobile-close"
            aria-label="Close navigation"
            onClick={() => setSidebarOpen(false)}
          >
            <X size={21} />
          </button>
        </div>

        <p className="nav-section-label">WORKSPACE</p>

        <nav className="sidebar-nav" aria-label="Workspace">
          {navigation.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              end={to === '/'}
              className={({ isActive }) =>
                `nav-item ${isActive ? 'nav-active' : ''}`
              }
              onClick={() => setSidebarOpen(false)}
            >
              <Icon size={19} />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-bottom">
          <div className="tenant-security">
            <ShieldCheck size={18} />
            <div>
              <strong>Tenant workspace</strong>
              <small>Scoped data access</small>
            </div>
          </div>

          <button className="logout-button" onClick={logout}>
            <LogOut size={18} />
            Sign out
          </button>

          <small className="sidebar-version">Dellivery AI v0.1.0</small>
        </div>
      </aside>

      <div className="dashboard-main">
        <header className="dashboard-header">
          <div className="header-left">
            <button
              className="mobile-menu"
              aria-label="Open navigation"
              aria-expanded={sidebarOpen}
              onClick={() => setSidebarOpen(true)}
            >
              <Menu size={24} />
            </button>

            <span className="header-title">Operations Workspace</span>
          </div>

          <div className="header-right">
            <div className={`connection-pill ${connection}`} role="status">
              <span className="connection-dot" />
              {connectionLabels[connection]}
            </div>

            <div className="operator-avatar" title="Sandbox operator">
              <CircleUserRound size={24} />
            </div>
          </div>
        </header>

        <main className="dashboard-content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}