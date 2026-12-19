import { useIsFetching, useIsMutating } from '@tanstack/react-query';
import {
  CalendarCheck,
  CalendarDays,
  Clock,
  LayoutDashboard,
  LogOut,
  PawPrint,
  Scissors,
  Users,
} from 'lucide-react';
import { Suspense } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { LOGOUT_URL } from '../api/client';
import { useMe } from '../lib/hooks';
import { ErrorBoundary } from './ErrorBoundary';
import { Avatar, LoadingState } from './ui';

const navSections = [
  { label: null, items: [{ to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard }] },
  {
    label: 'Manage',
    items: [
      { to: '/services', label: 'Services', icon: Scissors },
      { to: '/staff', label: 'Staff', icon: Users },
      { to: '/availability', label: 'Availability', icon: Clock },
      { to: '/bookings', label: 'Bookings', icon: CalendarCheck },
      { to: '/calendar', label: 'Services Calendar', icon: CalendarDays },
    ],
  },
];

function TopProgressBar() {
  const busy = useIsFetching() + useIsMutating() > 0;
  if (!busy) return null;
  return (
    <div role="progressbar" aria-label="Loading" className="absolute inset-x-0 bottom-0 h-0.5 overflow-hidden bg-indigo-100">
      <div className="animate-top-progress h-full w-1/4 bg-indigo-500" />
    </div>
  );
}

export function AppShell() {
  const location = useLocation();
  const { data: me } = useMe();
  const displayName = me?.fullName || 'Authenticated User';
  const roleLabel = me?.role === 'TENANT_ADMIN' ? 'Tenant Admin' : me?.role === 'STAFF' ? 'Staff' : '';

  return (
    <div className="flex h-screen overflow-hidden bg-slate-50">
      <aside className="flex w-60 shrink-0 flex-col bg-[#1b1f3b] text-slate-300">
        <div className="flex items-center gap-2.5 px-5 py-5">
          <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-500 text-white">
            <PawPrint className="h-4 w-4" />
          </span>
          <div className="min-w-0">
            <div className="truncate text-sm font-semibold text-white">{me?.tenantName || 'RunLoyal'}</div>
            <div className="text-[11px] text-slate-400">Admin Portal</div>
          </div>
        </div>

        <nav className="flex-1 space-y-5 overflow-y-auto px-3 py-2">
          {navSections.map((section, idx) => (
            <div key={idx}>
              {section.label && (
                <div className="mb-1.5 px-3 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                  {section.label}
                </div>
              )}
              <div className="space-y-0.5">
                {section.items.map(({ to, label, icon: Icon }) => (
                  <NavLink
                    key={to}
                    to={to}
                    className={({ isActive }) =>
                      `flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition ${
                        isActive ? 'bg-indigo-500/90 text-white' : 'text-slate-300 hover:bg-white/5 hover:text-white'
                      }`
                    }
                  >
                    <Icon className="h-4 w-4" />
                    {label}
                  </NavLink>
                ))}
              </div>
            </div>
          ))}
        </nav>

        <div className="border-t border-white/10 p-3">
          <form method="POST" action={LOGOUT_URL}>
            <button
              type="submit"
              className="flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium text-slate-300 hover:bg-white/5 hover:text-white"
            >
              <LogOut className="h-4 w-4" /> Sign Out
            </button>
          </form>
        </div>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="relative flex h-14 shrink-0 items-center justify-end gap-3 border-b border-slate-200 bg-white px-6">
          <TopProgressBar />
          <div className="text-right">
            <div className="text-sm font-medium text-slate-900">{displayName}</div>
            <div className="text-xs text-slate-500">
              {roleLabel}
              {me?.timezone ? ` · ${me.timezone}` : ''}
            </div>
          </div>
          <Avatar name={displayName} />
        </header>

        <main className="flex-1 overflow-auto p-6">
          <ErrorBoundary key={location.pathname}>
            <Suspense fallback={<LoadingState label="Loading page…" />}>
              <Outlet />
            </Suspense>
          </ErrorBoundary>
        </main>
      </div>
    </div>
  );
}
