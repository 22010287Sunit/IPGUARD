import { Navigate, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { Stack } from '@mui/material';
import { AppShell } from '../layout/AppShell';
import { LoadingState } from '../components/common/LoadingState';
import { AccessDeniedState, ErrorState, RetryButton } from '../components/common/ErrorState';
import { LoginPage } from '../features/auth/LoginPage';
import { useAuth } from '../features/auth/AuthProvider';
import { CommandCenterPage } from '../pages/CommandCenterPage';
import { PlaceholderPage } from '../pages/PlaceholderPage';

function ProtectedLayout() {
  const { status, refreshSession } = useAuth();
  const location = useLocation();

  if (status === 'loading') return <LoadingState label="Checking your session…" fullPage />;
  if (status === 'error') {
    return <Stack maxWidth={620} mx="auto" mt={8}>
      <ErrorState title="Unable to connect" message="IPGUARD could not check your session. Check your connection and try again." action={<RetryButton onRetry={() => void refreshSession()} />} />
    </Stack>;
  }
  if (status === 'unauthenticated') return <Navigate to="/login" replace state={{ from: location }} />;
  return <Outlet />;
}

function LoginRoute() {
  const { status } = useAuth();
  if (status === 'loading') return <LoadingState label="Checking your session…" fullPage />;
  if (status === 'error') return <LoginPage />;
  if (status === 'authenticated') return <Navigate to="/command-center" replace />;
  return <LoginPage />;
}

function AdministrationRoute() {
  const { user } = useAuth();
  if (!user?.roles.includes('ADMIN')) {
    return <AccessDeniedState />;
  }
  return <PlaceholderPage title="Administration" description="Manage workspace access and installation settings." />;
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginRoute />} />
      <Route element={<ProtectedLayout />}>
        <Route element={<AppShell />}>
          <Route path="/" element={<Navigate to="/command-center" replace />} />
          <Route path="/command-center" element={<CommandCenterPage />} />
          <Route path="/portfolios" element={<PlaceholderPage title="Portfolios" description="Organize products and patent records into portfolios." />} />
          <Route path="/products" element={<PlaceholderPage title="Products" description="Review products and their recorded protection relationships." />} />
          <Route path="/patents" element={<PlaceholderPage title="Patents" description="Review patent records, status observations, and source provenance." />} />
          <Route path="/patent-families" element={<PlaceholderPage title="Patent Families" description="Explore patent family records and their members." />} />
          <Route path="/protection-timeline" element={<PlaceholderPage title="Protection Timeline" description="Review patent expiry, regulatory exclusivity, and other protection observations." showDisclaimer />} />
          <Route path="/legal-matters" element={<PlaceholderPage title="Legal Matters" description="A future workspace for legal matter coordination." />} />
          <Route path="/tasks-deadlines" element={<PlaceholderPage title="Tasks and Deadlines" description="A future workspace for tasks and important dates." />} />
          <Route path="/approvals" element={<PlaceholderPage title="Approvals" description="A future workspace for review and verification queues." />} />
          <Route path="/notifications" element={<PlaceholderPage title="Notifications" description="A future workspace for activity and notification preferences." />} />
          <Route path="/administration" element={<AdministrationRoute />} />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/command-center" replace />} />
    </Routes>
  );
}
