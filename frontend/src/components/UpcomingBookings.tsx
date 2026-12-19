import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { bookingCode, formatDate, formatTime } from '../lib/format';
import { useMe } from '../lib/hooks';
import { Card, CardHeader, LoadingState, QueryError } from './ui';

const LIMIT = 8;

export function UpcomingBookings({ serviceId, staffId }: { serviceId?: string; staffId?: string }) {
  const tz = useMe().data?.timezone;
  const params = { status: 'UPCOMING' as const, serviceId, staffId, sort: 'START_AT' as const, direction: 'ASC' as const, limit: LIMIT };
  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['bookings', 'search', params],
    queryFn: () => api.searchBookings(params),
  });
  const { data: services = [] } = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const { data: staff = [] } = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });
  const serviceName = Object.fromEntries(services.map((s) => [s.id, s.name]));
  const staffName = Object.fromEntries(staff.map((s) => [s.id, s.name]));
  const items = data?.items ?? [];
  const total = data?.counts?.UPCOMING;

  return (
    <Card>
      <CardHeader title={`Upcoming Bookings${total !== undefined ? ` (${total})` : ''}`} />
      <div className="divide-y divide-slate-100" data-testid="upcoming-bookings">
        {isLoading && <LoadingState label="Loading bookings…" />}
        {error && (
          <div className="px-5 py-4">
            <QueryError error={error} onRetry={() => refetch()} message="Could not load bookings." />
          </div>
        )}
        {!isLoading && !error && items.length === 0 && (
          <p className="px-5 py-6 text-center text-sm text-slate-400">No upcoming bookings.</p>
        )}
        {items.map((b) => (
          <Link key={b.id} to={`/bookings/${b.id}`} className="flex items-center gap-4 px-5 py-3 hover:bg-slate-50">
            <div className="w-36 shrink-0 text-sm">
              <div className="font-medium text-slate-900">{formatDate(b.startAt, tz ? { timeZone: tz, year: undefined } : { year: undefined })}</div>
              <div className="text-xs text-slate-500">
                {formatTime(b.startAt, tz)} – {formatTime(b.endAt, tz)}
              </div>
            </div>
            <div className="min-w-0 flex-1 text-sm">
              <div className="truncate font-medium text-slate-800">
                {b.customerName}
                {b.petName ? ` · ${b.petName}` : ''}
              </div>
              <div className="truncate text-xs text-slate-500">
                {staffId ? serviceName[b.serviceId] || 'Service' : staffName[b.staffId] || 'Staff'}
              </div>
            </div>
            <span className="text-xs text-slate-400">{bookingCode(b.id)}</span>
          </Link>
        ))}
      </div>
      {data?.hasMore && (
        <div className="border-t border-slate-100 px-5 py-3">
          <Link
            to={`/bookings?${new URLSearchParams({ ...(serviceId ? { serviceId } : {}), ...(staffId ? { staffId } : {}) }).toString()}`}
            className="text-sm font-medium text-indigo-600 hover:text-indigo-800"
          >
            View all
          </Link>
        </div>
      )}
    </Card>
  );
}
