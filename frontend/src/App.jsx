import {
  HashRouter,
  Routes,
  Route,
  Navigate,
} from 'react-router-dom';

import { Construction } from 'lucide-react';

import { AuthProvider, useAuth } from './context/AuthContext';
import DashboardLayout from './layouts/DashboardLayout';
import LoginPage from './pages/LoginPage';
import OverviewPage from './pages/OverviewPage';
import ConversationsPage from './pages/ConversationsPage';
import NdrCasesPage from './pages/NdrCasesPage';
import EscalationsPage from './pages/EscalationsPage';

function ProtectedRoute({ children }) {
  const { isAuthenticated } = useAuth();

  return isAuthenticated
    ? children
    : <Navigate to="/login" replace />;
}

function LoginRoute() {
  const { isAuthenticated } = useAuth();

  return isAuthenticated
    ? <Navigate to="/" replace />
    : <LoginPage />;
}

function PendingPage({ title }) {
  return (
    <section>
      <div className="page-heading">
        <div>
          <h1>{title}</h1>
          <p>Operations workspace</p>
        </div>
      </div>

      <div className="panel state-panel">
        <Construction size={36} />
        <h3>Module under development</h3>
        <p>This module will be connected in the next implementation phase.</p>
      </div>
    </section>
  );
}

function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginRoute />} />

      <Route
        element={
          <ProtectedRoute>
            <DashboardLayout />
          </ProtectedRoute>
        }
      >
        <Route index element={<OverviewPage />} />

        <Route
          path="/cases"
          element={<NdrCasesPage />}
        />

        <Route
          path="/conversations"
          element={<ConversationsPage />}
        />

        <Route
          path="/escalations"
          element={<EscalationsPage />}
        />

        <Route
          path="/analytics"
          element={<PendingPage title="Analytics" />}
        />

        <Route
          path="/settings"
          element={<PendingPage title="Settings" />}
        />
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <HashRouter>
        <AppRoutes />
      </HashRouter>
    </AuthProvider>
  );
}