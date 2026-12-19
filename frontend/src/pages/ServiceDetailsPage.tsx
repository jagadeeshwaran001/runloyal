import { useQuery } from '@tanstack/react-query';
import { CalendarPlus, Clock, DollarSign, Pencil, Scissors, Tag, Users } from 'lucide-react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { UpcomingBookings } from '../components/UpcomingBookings';
import { Avatar, BackLink, Button, Card, CardHeader, DetailRow, LoadingState, QueryError, StatusBadge } from '../components/ui';
import { formatMoney } from '../lib/format';
import { useIsAdmin } from '../lib/hooks';

export function ServiceDetailsPage() {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const isAdmin = useIsAdmin();
  const { data: service, isLoading, error, refetch } = useQuery({ queryKey: ['service', id], queryFn: () => api.getService(id) });
  const { data: staff = [] } = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });

  if (isLoading) return <LoadingState label="Loading service…" />;
  if (error) return <QueryError error={error} onRetry={() => refetch()} message="Could not load this service." />;
  if (!service) return <p className="text-sm text-rose-600">Service not found.</p>;

  const assigned = staff.filter((st) => service.assignedStaffIds.includes(st.id));

  return (
    <div className="space-y-4">
      <BackLink to="/services" label="Back to Services" />

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <div className="flex flex-wrap items-start justify-between gap-4 border-b border-slate-100 p-5">
            <div className="flex items-center gap-4">
              <span className="flex h-14 w-14 items-center justify-center rounded-xl bg-indigo-600 text-white">
                <Scissors className="h-6 w-6" />
              </span>
              <div>
                <div className="flex items-center gap-2">
                  <h2 className="text-lg font-semibold text-slate-900">{service.name}</h2>
                  <StatusBadge status={service.status} />
                </div>
                <p className="text-sm text-slate-500">{service.category}</p>
              </div>
            </div>
            <div className="flex gap-2">
              {service.status === 'ACTIVE' && (
                <Button onClick={() => navigate(`/bookings/new?serviceId=${service.id}`)}>
                  <CalendarPlus className="h-4 w-4" /> Book
                </Button>
              )}
              {isAdmin && (
                <Button variant="secondary" onClick={() => navigate(`/services/${service.id}/edit`)}>
                  <Pencil className="h-4 w-4" /> Edit Service
                </Button>
              )}
            </div>
          </div>
          <div className="p-5">
            <p className="text-sm text-slate-600">{service.description || 'No description provided.'}</p>
            <div className="mt-4 divide-y divide-slate-100 border-t border-slate-100">
              <DetailRow icon={<Clock className="h-4 w-4" />} label="Duration">
                {service.durationMinutes} minutes
              </DetailRow>
              <DetailRow icon={<DollarSign className="h-4 w-4" />} label="Price">
                {formatMoney(service.price)}
              </DetailRow>
              <DetailRow icon={<Tag className="h-4 w-4" />} label="Category">
                {service.category}
              </DetailRow>
              <DetailRow icon={<Users className="h-4 w-4" />} label="Staff">
                {assigned.length} assigned
              </DetailRow>
            </div>
          </div>
        </Card>

        <Card>
          <CardHeader title={`Assigned Staff (${assigned.length})`} />
          <div className="divide-y divide-slate-100">
            {assigned.length === 0 && <p className="px-5 py-8 text-center text-sm text-slate-400">No staff assigned yet.</p>}
            {assigned.map((st) => (
              <Link key={st.id} to={`/staff/${st.id}`} className="flex items-center gap-3 px-5 py-3 hover:bg-slate-50">
                <Avatar name={st.name} />
                <div className="min-w-0">
                  <div className="truncate text-sm font-medium text-slate-900">{st.name}</div>
                  <div className="truncate text-xs text-slate-500">{st.email || '—'}</div>
                </div>
              </Link>
            ))}
          </div>
          {isAdmin && (
            <div className="border-t border-slate-100 px-5 py-3">
              <Link
                to={`/services/${service.id}/edit`}
                className="text-sm font-medium text-indigo-600 hover:text-indigo-800"
              >
                Manage Staff
              </Link>
            </div>
          )}
        </Card>
      </div>

      <UpcomingBookings serviceId={service.id} />
    </div>
  );
}
