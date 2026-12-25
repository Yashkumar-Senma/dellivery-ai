import { lazy, Suspense } from 'react';
import ErrorBoundary from './components/ErrorBoundary';

import {
  HashRouter,
  Routes,
  Route,
  Navigate,
} from 'react-router-dom';

import { Construction } from 'lucide-react';

import { AuthProvider, useAuth } from './context/AuthContext';
import DashboardLayout from './layouts/DashboardLayout';
import { LoadingState } from './components/LoadingState';

const LoginPage = lazy(() => import('./pages/LoginPage'));
const CustomerChatPage = lazy(() => import('./pages/CustomerChatPage'));
const OverviewPage = lazy(() => import('./pages/OverviewPage'));
const ConversationsPage = lazy(() => import('./pages/ConversationsPage'));
const NdrCasesPage = lazy(() => import('./pages/NdrCasesPage'));
const EscalationsPage = lazy(() => import('./pages/EscalationsPage'));
const AnalyticsPage = lazy(() => import('./pages/AnalyticsPage'));

function ProtectedRoute({ children }) {
  const { isAuthenticated } = useAuth();

  return isAuthenticated
    ? children
    : <Navigate to="/login" replace />;
}

function LazyPage({ children }) {
  return (
    <Suspense fallback={<LoadingState message="Loading module..." />}>
      {children}
    </Suspense>
  );
}

function LoginRoute() {
  const { isAuthenticated } = useAuth();

  return isAuthenticated
    ? <Navigate to="/" replace />
    : (
      <LazyPage>
        <LoginPage />
      </LazyPage>
    );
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
        path="/chat"
        element={
          <LazyPage>
            <CustomerChatPage />
          </LazyPage>
        }
      />

      <Route
        element={
          <ProtectedRoute>
            <DashboardLayout />
          </ProtectedRoute>
        }
      >
        <Route
          index
          element={
            <LazyPage>
              <OverviewPage />
            </LazyPage>
          }
        />

        <Route
          path="/cases"
          element={
            <LazyPage>
              <NdrCasesPage />
            </LazyPage>
          }
        />

        <Route
          path="/conversations"
          element={
            <LazyPage>
              <ConversationsPage />
            </LazyPage>
          }
        />

        <Route
          path="/escalations"
          element={
            <LazyPage>
              <EscalationsPage />
            </LazyPage>
          }
        />

        <Route
          path="/analytics"
          element={
            <LazyPage>
              <AnalyticsPage />
            </LazyPage>
          }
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
    <ErrorBoundary>
      <AuthProvider>
        <HashRouter>
          <AppRoutes />
        </HashRouter>
      </AuthProvider>
    </ErrorBoundary>
  );
}
