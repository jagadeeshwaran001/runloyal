import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { lazy } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { ApiError, LOGIN_URL } from './api/client';
import { AppShell } from './components/AppShell';
import { ErrorNote, LoadingState } from './components/ui';
import { useMe } from './lib/hooks';
import { DashboardPage } from './pages/DashboardPage';

const BookingDetailsPage = lazy(() => import('./pages/BookingDetailsPage').then((m) => ({ default: m.BookingDetailsPage })));
const BookingsPage = lazy(() => import('./pages/BookingsPage').then((m) => ({ default: m.BookingsPage })));
const NewBookingPage = lazy(() => import('./pages/NewBookingPage').then((m) => ({ default: m.NewBookingPage })));
const NotFoundPage = lazy(() => import('./pages/NotFoundPage').then((m) => ({ default: m.NotFoundPage })));
const ServiceDetailsPage = lazy(() => import('./pages/ServiceDetailsPage').then((m) => ({ default: m.ServiceDetailsPage })));
const ServiceFormPage = lazy(() => import('./pages/ServiceFormPage').then((m) => ({ default: m.ServiceFormPage })));
const ServicesCalendarPage = lazy(() =>
  import('./pages/ServicesCalendarPage').then((m) => ({ default: m.ServicesCalendarPage }))
);
const ServicesPage = lazy(() => import('./pages/ServicesPage').then((m) => ({ default: m.ServicesPage })));
const StaffAvailabilityPage = lazy(() =>
  import('./pages/StaffAvailabilityPage').then((m) => ({ default: m.StaffAvailabilityPage }))
);
const StaffDetailsPage = lazy(() => import('./pages/StaffDetailsPage').then((m) => ({ default: m.StaffDetailsPage })));
const StaffPage = lazy(() => import('./pages/StaffPage').then((m) => ({ default: m.StaffPage })));

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      retry: (failureCount, error) =>
        !(error instanceof ApiError && error.status >= 400 && error.status < 500) && failureCount < 1,
      refetchOnWindowFocus: false,
    },
  },
});

function SignInCard({ message, error }: { message: string; error?: unknown }) {
  return (
    <div className="min-h-screen flex items-center justify-center bg-slate-50 p-6">
      <div className="bg-white rounded-xl border border-slate-200 p-8 max-w-sm w-full text-center space-y-4 shadow-sm">
        <h1 className="text-2xl font-bold text-indigo-700">RunLoyal</h1>
        <p className="text-sm text-slate-600">{message}</p>
        <ErrorNote error={error} />
        <a
          href={LOGIN_URL}
          className="block w-full py-2.5 rounded-lg bg-indigo-600 text-white text-sm font-medium hover:bg-indigo-700"
        >
          Sign in with Okta
        </a>
      </div>
    </div>
  );
}

function ProtectedShell() {
  const { data: me, isPending, error } = useMe();

  if (isPending) {
    return <LoadingState label="Loading authentication…" className="min-h-screen" />;
  }

  if (error instanceof ApiError && error.status === 401) {
    return <SignInCard message="Sign in with Okta to access your multi-tenant admin portal." />;
  }

  if (error || !me) {
    return <SignInCard message="We could not verify your session." error={error} />;
  }

  return <AppShell />;
}

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <Routes>
        <Route element={<ProtectedShell />}>
          <Route path="/" element={<Navigate to="/dashboard" replace />} />
          <Route path="/dashboard" element={<DashboardPage />} />
          <Route path="/calendar" element={<ServicesCalendarPage />} />
          <Route path="/availability" element={<StaffAvailabilityPage />} />
          <Route path="/services" element={<ServicesPage />} />
          <Route path="/services/new" element={<ServiceFormPage />} />
          <Route path="/services/:id" element={<ServiceDetailsPage />} />
          <Route path="/services/:id/edit" element={<ServiceFormPage />} />
          <Route path="/staff" element={<StaffPage />} />
          <Route path="/staff/:id" element={<StaffDetailsPage />} />
          <Route path="/bookings" element={<BookingsPage />} />
          <Route path="/bookings/new" element={<NewBookingPage />} />
          <Route path="/bookings/:id" element={<BookingDetailsPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </QueryClientProvider>
  );
}
