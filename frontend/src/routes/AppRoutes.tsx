import { Navigate, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { Stack } from '@mui/material';
import { AppShell } from '../layout/AppShell';
import { LoadingState } from '../components/common/LoadingState';
import { AccessDeniedState, ErrorState, RetryButton } from '../components/common/ErrorState';
import { LoginPage } from '../features/auth/LoginPage';
import { RequiredPasswordChangePage } from '../features/auth/RequiredPasswordChangePage';
import { useAuth } from '../features/auth/AuthProvider';
import { CommandCenterPage } from '../pages/CommandCenterPage';
import { PlaceholderPage } from '../pages/PlaceholderPage';
import { AdminUsersPage } from '../features/admin/AdminUsersPage';
import { ProductsPage } from '../features/group-b/ProductsPage';
import { ProductDetailPage } from '../features/group-b/ProductDetailPage';
import { PortfoliosPage } from '../features/group-b/PortfoliosPage';
import { PortfolioDetailPage } from '../features/group-b/PortfolioDetailPage';
import { PatentsPage } from '../features/group-b/PatentsPage';
import { PatentDetailPage } from '../features/group-b/PatentDetailPage';

const requiredPasswordChangePath = '/change-password-required';

function ProtectedLayout() {
  const { status, user, refreshSession } = useAuth();
  const location = useLocation();

  if (status === 'loading') return <LoadingState label="Checking your session…" fullPage />;
  if (status === 'error') {
    return <Stack maxWidth={620} mx="auto" mt={8}>
      <ErrorState title="Unable to connect" message="IPGUARD could not check your session. Check your connection and try again." action={<RetryButton onRetry={() => void refreshSession()} />} />
    </Stack>;
  }
  if (status === 'unauthenticated') return <Navigate to="/login" replace state={{ from: location }} />;
  if (user?.mustChangePassword && location.pathname !== requiredPasswordChangePath) {
    return <Navigate to={requiredPasswordChangePath} replace state={{ from: location }} />;
  }
  return <Outlet />;
}

function LoginRoute() {
  const { status, user } = useAuth();
  if (status === 'loading') return <LoadingState label="Checking your session…" fullPage />;
  if (status === 'error') return <LoginPage />;
  if (status === 'authenticated') return <Navigate to={user?.mustChangePassword ? requiredPasswordChangePath : '/command-center'} replace />;
  return <LoginPage />;
}

function RequiredPasswordChangeRoute() {
  const { status, user } = useAuth();
  if (status === 'loading') return <LoadingState label="Checking your session…" fullPage />;
  if (status === 'error') return <Stack maxWidth={620} mx="auto" mt={8}><ErrorState title="Unable to connect" message="IPGUARD could not check your session. Check your connection and try again." /></Stack>;
  if (status === 'unauthenticated') return <Navigate to="/login" replace />;
  if (!user?.mustChangePassword) return <Navigate to="/command-center" replace />;
  return <RequiredPasswordChangePage />;
}

function AdministrationRoute() {
  const { user } = useAuth();
  if (!user?.roles.includes('ADMIN')) {
    return <AccessDeniedState />;
  }
  return <AdminUsersPage />;
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginRoute />} />
      <Route element={<ProtectedLayout />}>
        <Route path={requiredPasswordChangePath} element={<RequiredPasswordChangeRoute />} />
        <Route element={<AppShell />}>
          <Route path="/" element={<Navigate to="/command-center" replace />} />
          <Route path="/command-center" element={<CommandCenterPage />} />
          <Route path="/portfolios" element={<PortfoliosPage />} />
          <Route path="/portfolios/:id" element={<PortfolioDetailPage />} />
          <Route path="/products" element={<ProductsPage />} />
          <Route path="/products/:id" element={<ProductDetailPage />} />
          <Route path="/patents" element={<PatentsPage />} />
          <Route path="/patents/:id" element={<PatentDetailPage />} />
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
