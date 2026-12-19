import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarClock, Check, Mail, Pencil } from 'lucide-react';
import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '../api/client';
import {
  Avatar,
  BackLink,
  Button,
  Card,
  CardHeader,
  DetailRow,
  ErrorNote,
  Field,
  inputClass,
  LoadingState,
  Modal,
  QueryError,
  Spinner,
  StatusBadge,
} from '../components/ui';
import { UpcomingBookings } from '../components/UpcomingBookings';
import { DAYS_OF_WEEK, formatClock } from '../lib/format';
import { useIsAdmin } from '../lib/hooks';
import type { ResourceStatus } from '../types/api';

export function StaffDetailsPage() {
  const { id = '' } = useParams();
  const queryClient = useQueryClient();
  const { data: staff, isLoading, error, refetch } = useQuery({ queryKey: ['staff', id], queryFn: () => api.getStaff(id) });
  const { data: services = [], isPending: servicesPending } = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const { data: windows = [] } = useQuery({
    queryKey: ['staff-availability', id],
    queryFn: () => api.getStaffAvailability(id),
  });
  const isAdmin = useIsAdmin();

  const [editing, setEditing] = useState(false);
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [status, setStatus] = useState<ResourceStatus>('ACTIVE');

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['staff'] });
    queryClient.invalidateQueries({ queryKey: ['services'] });
  };

  const update = useMutation({
    mutationFn: () => api.updateStaff(id, { name: name.trim(), email: email.trim() || undefined, status }),
    onSuccess: () => {
      invalidate();
      setEditing(false);
    },
  });

  const toggleService = useMutation({
    mutationFn: ({ serviceId, assigned }: { serviceId: string; assigned: boolean }) =>
      assigned ? api.unassignStaff(serviceId, id) : api.assignStaff(serviceId, id),
    onSuccess: invalidate,
  });

  if (isLoading) return <LoadingState label="Loading staff member…" />;
  if (error) return <QueryError error={error} onRetry={() => refetch()} message="Could not load this staff member." />;
  if (!staff) return <p className="text-sm text-rose-600">Staff member not found.</p>;

  const openEdit = () => {
    setName(staff.name);
    setEmail(staff.email || '');
    setStatus(staff.status);
    setEditing(true);
  };

  return (
    <div className="space-y-4">
      <BackLink to="/staff" label="Back to Staff" />

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-5">
        <Card className="lg:col-span-2">
          <div className="flex flex-col items-center border-b border-slate-100 p-6 text-center">
            <Avatar name={staff.name} size="lg" />
            <h2 className="mt-3 text-lg font-semibold text-slate-900">{staff.name}</h2>
            <div className="mt-1.5">
              <StatusBadge status={staff.status} />
            </div>
          </div>
          <div className="divide-y divide-slate-100 px-5">
            <DetailRow icon={<Mail className="h-4 w-4" />} label="Email">
              {staff.email || '—'}
            </DetailRow>
            <DetailRow icon={<Check className="h-4 w-4" />} label="Services">
              {staff.assignedServiceIds.length}
            </DetailRow>
          </div>
          <div className="flex gap-2 border-t border-slate-100 p-5">
            {isAdmin && (
              <Button className="flex-1" onClick={openEdit}>
                <Pencil className="h-4 w-4" /> Edit Staff
              </Button>
            )}
            <Link
              to={`/availability?view=weekly&staffId=${staff.id}`}
              className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              <CalendarClock className="h-4 w-4" /> Availability
            </Link>
          </div>
        </Card>

        <Card className="lg:col-span-3">
          <CardHeader title="Services (Can Perform)" />
          <div className="divide-y divide-slate-100">
            {servicesPending && <LoadingState label="Loading services…" />}
            {!servicesPending && services.length === 0 && (
              <p className="px-5 py-8 text-center text-sm text-slate-400">No services yet.</p>
            )}
            {services.map((svc) => {
              const assigned = staff.assignedServiceIds.includes(svc.id);
              const saving = toggleService.isPending && toggleService.variables?.serviceId === svc.id;
              return (
                <label key={svc.id} className="flex cursor-pointer items-center gap-3 px-5 py-3 hover:bg-slate-50">
                  {saving ? (
                    <Spinner className="h-4 w-4" />
                  ) : (
                    <input
                      type="checkbox"
                      checked={assigned}
                      disabled={!isAdmin || toggleService.isPending}
                      onChange={() => toggleService.mutate({ serviceId: svc.id, assigned })}
                      className="h-4 w-4 rounded accent-emerald-600"
                    />
                  )}
                  <span className="flex-1 text-sm font-medium text-slate-800">{svc.name}</span>
                  <span className="text-xs text-slate-500">{svc.category}</span>
                </label>
              );
            })}
          </div>
          {toggleService.error && (
            <div className="px-5 pb-4">
              <ErrorNote error={toggleService.error} />
            </div>
          )}
        </Card>
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-5">
        <Card className="lg:col-span-2">
          <CardHeader
            title="Weekly Availability"
            actions={
              <Link
                to={`/availability?view=weekly&staffId=${staff.id}`}
                className="text-xs font-medium text-indigo-600 hover:text-indigo-800"
              >
                {isAdmin ? 'Edit' : 'Open'}
              </Link>
            }
          />
          <div className="divide-y divide-slate-100" data-testid="staff-weekly-availability">
            {DAYS_OF_WEEK.map((d) => {
              const dayWins = windows
                .filter((w) => w.dayOfWeek === d.num)
                .sort((a, b) => a.startTime.localeCompare(b.startTime));
              const working = dayWins.filter((w) => w.type === 'WORKING');
              const other = dayWins.filter((w) => w.type !== 'WORKING');
              return (
                <div key={d.num} className="flex items-start gap-3 px-5 py-2 text-sm">
                  <span className="w-12 shrink-0 font-medium text-slate-700">{d.short}</span>
                  {working.length === 0 ? (
                    <span className="text-slate-400">Off</span>
                  ) : (
                    <div className="space-y-0.5">
                      <div className="text-slate-800">
                        {working.map((w) => `${formatClock(w.startTime)} – ${formatClock(w.endTime)}`).join(', ')}
                      </div>
                      {other.map((w) => (
                        <div key={w.id} className={w.type === 'BREAK' ? 'text-xs text-amber-700' : 'text-xs text-rose-600'}>
                          {w.type === 'BREAK' ? 'Break' : 'Unavailable'} {formatClock(w.startTime)} – {formatClock(w.endTime)}
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        </Card>
        <div className="lg:col-span-3">
          <UpcomingBookings staffId={staff.id} />
        </div>
      </div>

      {editing && (
        <Modal title="Edit Staff" onClose={() => setEditing(false)}>
          <div className="space-y-4">
            <Field label="Full Name" required>
              <input value={name} onChange={(e) => setName(e.target.value)} className={inputClass} />
            </Field>
            <Field label="Email">
              <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} className={inputClass} />
            </Field>
            <Field label="Status">
              <select value={status} onChange={(e) => setStatus(e.target.value as ResourceStatus)} className={inputClass}>
                <option value="ACTIVE">Active</option>
                <option value="INACTIVE">Inactive</option>
              </select>
            </Field>
            <ErrorNote error={update.error} />
            <div className="flex justify-end gap-2">
              <Button variant="secondary" onClick={() => setEditing(false)}>
                Cancel
              </Button>
              <Button disabled={!name.trim()} loading={update.isPending} onClick={() => update.mutate()}>
                {update.isPending ? 'Saving...' : 'Save Changes'}
              </Button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}
