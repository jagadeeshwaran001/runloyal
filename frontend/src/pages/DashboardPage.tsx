import { useQuery } from '@tanstack/react-query';
import { CalendarCheck, CalendarDays, Plus, Scissors, Users } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import {
  Button,
  Card,
  CardHeader,
  clickableRowClass,
  clickableRowProps,
  EmptyRow,
  LoadingRow,
  LoadingState,
  PageHeader,
  QueryError,
  Spinner,
  StatusBadge,
  tdClass,
  thClass,
} from '../components/ui';
import { addDaysYmd, bookingDisplayStatus, formatTime, formatYmd, ymdInZone, zonedTimeToDate } from '../lib/format';
import { useMe } from '../lib/hooks';

function StatCard({ label, value, hint, icon }: { label: string; value: ReactNode; hint: string; icon: ReactNode }) {
  return (
    <Card className="p-5">
      <div className="flex items-start justify-between">
        <div>
          <div className="text-xs font-medium text-slate-500">{label}</div>
          <div className="mt-2 text-2xl font-semibold text-slate-900">{value}</div>
        </div>
        <span className="rounded-lg bg-indigo-50 p-2 text-indigo-600">{icon}</span>
      </div>
      <div className="mt-2 text-xs text-slate-500">{hint}</div>
    </Card>
  );
}

export function DashboardPage() {
  const navigate = useNavigate();
  const meQuery = useMe();
  const tz = meQuery.data?.timezone;
  const todayYmd = ymdInZone(new Date(), tz);
  const from = zonedTimeToDate(addDaysYmd(todayYmd, -30), 0, 0, tz).toISOString();
  const to = zonedTimeToDate(addDaysYmd(todayYmd, 14), 0, 0, tz).toISOString();

  const servicesQuery = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const staffQuery = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });
  const bookingsQuery = useQuery({
    queryKey: ['bookings', from, to],
    queryFn: () => api.listBookings(from, to),
    enabled: Boolean(meQuery.data),
  });
  const services = servicesQuery.data ?? [];
  const staff = staffQuery.data ?? [];
  const bookings = bookingsQuery.data ?? [];
  const bookingsLoading = bookingsQuery.isPending && !meQuery.error;
  const loadError = meQuery.error || servicesQuery.error || staffQuery.error || bookingsQuery.error;
  const retryLoad = () =>
    [meQuery, servicesQuery, staffQuery, bookingsQuery].forEach((q) => {
      if (q.error) q.refetch();
    });
  const statValue = (pending: boolean, value: number) => (pending ? <Spinner className="mt-1 h-6 w-6" /> : value);

  const serviceName = Object.fromEntries(services.map((s) => [s.id, s.name]));
  const staffName = Object.fromEntries(staff.map((s) => [s.id, s.name]));

  const sorted = [...bookings].sort((a, b) => a.startAt.localeCompare(b.startAt));
  const todays = sorted.filter((b) => ymdInZone(new Date(b.startAt), tz) === todayYmd);
  const tomorrow = zonedTimeToDate(addDaysYmd(todayYmd, 1), 0, 0, tz);
  const upcoming = sorted.filter((b) => b.status === 'CONFIRMED' && new Date(b.startAt) >= tomorrow).slice(0, 8);

  const upcomingByDay = upcoming.reduce<Record<string, typeof upcoming>>((acc, b) => {
    const key = ymdInZone(new Date(b.startAt), tz);
    (acc[key] ||= []).push(b);
    return acc;
  }, {});

  return (
    <div className="space-y-6">
      <PageHeader
        title="Dashboard"
        subtitle={formatYmd(todayYmd, { weekday: 'long' })}
        actions={
          <Button onClick={() => navigate('/bookings/new')}>
            <Plus className="h-4 w-4" /> New Booking
          </Button>
        }
      />

      <QueryError error={loadError} onRetry={retryLoad} message="Some dashboard data could not be loaded." />

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard
          label="Total Bookings"
          value={statValue(bookingsLoading, bookings.filter((b) => b.status === 'CONFIRMED').length)}
          hint="Last 30 days and next 14 days"
          icon={<CalendarCheck className="h-5 w-5" />}
        />
        <StatCard
          label="Today's Bookings"
          value={statValue(bookingsLoading, todays.filter((b) => b.status === 'CONFIRMED').length)}
          hint={`${todays.filter((b) => b.status === 'CANCELLED').length} cancelled today`}
          icon={<CalendarDays className="h-5 w-5" />}
        />
        <StatCard
          label="Staff Members"
          value={statValue(staffQuery.isPending, staff.length)}
          hint={`${staff.filter((s) => s.status === 'ACTIVE').length} active`}
          icon={<Users className="h-5 w-5" />}
        />
        <StatCard
          label="Services"
          value={statValue(servicesQuery.isPending, services.length)}
          hint={`${services.filter((s) => s.status === 'ACTIVE').length} active`}
          icon={<Scissors className="h-5 w-5" />}
        />
      </div>

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-3">
        <Card className="xl:col-span-2">
          <CardHeader
            title={`Today's Schedule (${formatYmd(todayYmd, { weekday: undefined, year: undefined })})`}
            actions={
              <Link to="/calendar" className="text-xs font-medium text-indigo-600 hover:text-indigo-800">
                View calendar
              </Link>
            }
          />
          <div className="overflow-x-auto">
            <table className="w-full">
              <thead className="bg-slate-50">
                <tr>
                  <th className={thClass}>Time</th>
                  <th className={thClass}>Service</th>
                  <th className={thClass}>Staff</th>
                  <th className={thClass}>Customer / Pet</th>
                  <th className={thClass}>Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {bookingsLoading && <LoadingRow colSpan={5} label="Loading today's schedule…" />}
                {!bookingsLoading && todays.length === 0 && <EmptyRow colSpan={5} message="No bookings scheduled today." />}
                {todays.map((b) => (
                  <tr key={b.id} {...clickableRowProps(() => navigate(`/bookings/${b.id}`))} className={clickableRowClass}>
                    <td className={`${tdClass} whitespace-nowrap text-slate-600`}>{formatTime(b.startAt, tz)}</td>
                    <td className={`${tdClass} font-medium text-indigo-700`}>{serviceName[b.serviceId] || 'Service'}</td>
                    <td className={`${tdClass} text-slate-700`}>{staffName[b.staffId] || 'Staff'}</td>
                    <td className={`${tdClass} text-slate-700`}>
                      {b.customerName}
                      {b.petName && <span className="text-slate-400"> · {b.petName}</span>}
                    </td>
                    <td className={tdClass}>
                      <StatusBadge status={bookingDisplayStatus(b)} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>

        <Card>
          <CardHeader
            title="Upcoming Bookings"
            actions={
              <Link to="/bookings" className="text-xs font-medium text-indigo-600 hover:text-indigo-800">
                View all
              </Link>
            }
          />
          <div className="divide-y divide-slate-100">
            {bookingsLoading && <LoadingState label="Loading upcoming bookings…" />}
            {!bookingsLoading && upcoming.length === 0 && (
              <p className="px-5 py-10 text-center text-sm text-slate-400">Nothing upcoming.</p>
            )}
            {Object.entries(upcomingByDay).map(([day, items]) => (
              <div key={day} className="px-5 py-3">
                <div className="mb-2 text-xs font-semibold text-slate-500">
                  {formatYmd(day, { weekday: undefined })}
                </div>
                <div className="space-y-2">
                  {items.map((b) => (
                    <Link
                      key={b.id}
                      to={`/bookings/${b.id}`}
                      className="flex items-center gap-3 rounded-lg px-2 py-1.5 text-sm hover:bg-slate-50"
                    >
                      <span className="w-16 shrink-0 text-xs text-slate-500">{formatTime(b.startAt, tz)}</span>
                      <span className="truncate font-medium text-slate-800">{serviceName[b.serviceId] || 'Service'}</span>
                    </Link>
                  ))}
                </div>
              </div>
            ))}
          </div>
        </Card>
      </div>
    </div>
  );
}
