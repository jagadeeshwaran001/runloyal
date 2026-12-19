import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarPlus, XCircle } from 'lucide-react';
import { useNavigate, useParams } from 'react-router-dom';
import { api } from '../api/client';
import {
  Avatar,
  BackLink,
  Button,
  Card,
  CardHeader,
  cx,
  DetailRow,
  ErrorNote,
  LoadingState,
  QueryError,
  StatusBadge,
} from '../components/ui';
import { bookingCode, bookingDisplayStatus, formatDate, formatMoney, formatTime } from '../lib/format';
import { useIsAdmin, useMe } from '../lib/hooks';

export function BookingDetailsPage() {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { data: me } = useMe();
  const tz = me?.timezone;
  const isAdmin = useIsAdmin();
  const { data: booking, isLoading, error, refetch } = useQuery({ queryKey: ['booking', id], queryFn: () => api.getBooking(id) });
  const { data: services = [] } = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const { data: staff = [] } = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });

  const cancel = useMutation({
    mutationFn: () => api.cancelBooking(id),
    onSuccess: (updated) => {
      queryClient.setQueryData(['booking', id], updated);
      queryClient.invalidateQueries({ queryKey: ['bookings'] });
      queryClient.invalidateQueries({ queryKey: ['eligible-staff'] });
    },
  });

  if (isLoading) return <LoadingState label="Loading booking…" />;
  if (error) return <QueryError error={error} onRetry={() => refetch()} message="Could not load this booking." />;
  if (!booking) return <p className="text-sm text-rose-600">Booking not found.</p>;

  const service = services.find((s) => s.id === booking.serviceId);
  const member = staff.find((s) => s.id === booking.staffId);
  const status = bookingDisplayStatus(booking);

  const timeline = [
    { label: 'Booking Confirmed', at: null as string | null, done: true, tone: 'bg-emerald-500' },
    {
      label: status === 'CANCELLED' ? 'Cancelled' : status === 'COMPLETED' ? 'Completed' : 'Scheduled',
      at: status === 'CANCELLED' ? null : booking.startAt,
      done: status !== 'CONFIRMED',
      tone: status === 'CANCELLED' ? 'bg-rose-500' : status === 'COMPLETED' ? 'bg-sky-500' : 'bg-slate-300',
    },
  ];

  return (
    <div className="space-y-4">
      <BackLink to="/bookings" label="Back to Bookings" />

      <div className="flex flex-wrap items-center gap-3">
        <h2 className="text-xl font-semibold text-slate-900">Booking #{bookingCode(booking.id)}</h2>
        <StatusBadge status={status} />
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <CardHeader title="Booking Information" />
          <div className="grid grid-cols-1 gap-6 p-5 md:grid-cols-2">
            <div className="divide-y divide-slate-100">
              <DetailRow label="Service">
                {service?.name || 'Service'}
                {service && <span className="font-normal text-slate-500"> ({service.durationMinutes} mins)</span>}
              </DetailRow>
              <DetailRow label="Date & Time">
                <div>{formatDate(booking.startAt, tz ? { timeZone: tz } : {})}</div>
                <div className="font-normal text-slate-600">
                  {formatTime(booking.startAt, tz)} – {formatTime(booking.endAt, tz)}
                  {tz && <span className="text-xs text-slate-400"> ({tz})</span>}
                </div>
              </DetailRow>
              <DetailRow label="Staff">
                <span className="flex items-center gap-2">
                  <Avatar name={member?.name || 'Staff'} size="sm" />
                  <span>
                    <div>{member?.name || 'Staff'}</div>
                    {member?.email && <div className="text-xs font-normal text-slate-500">{member.email}</div>}
                  </span>
                </span>
              </DetailRow>
              <DetailRow label="Customer">
                <span className="flex items-center gap-2">
                  <Avatar name={booking.customerName} size="sm" />
                  {booking.customerName}
                </span>
              </DetailRow>
              {booking.petName && <DetailRow label="Pet">{booking.petName}</DetailRow>}
              {service && <DetailRow label="Price">{formatMoney(service.price)}</DetailRow>}
              <DetailRow label="Notes">
                <span className="font-normal text-slate-600">{booking.notes || '—'}</span>
              </DetailRow>
            </div>

            <div>
              <h4 className="mb-3 text-sm font-semibold text-slate-900">Booking Timeline</h4>
              <ol className="relative space-y-5 border-l border-slate-200 pl-5">
                {timeline.map((t) => (
                  <li key={t.label} className="relative">
                    <span className={cx('absolute -left-[26px] top-1 h-3 w-3 rounded-full ring-4 ring-white', t.tone)} />
                    <div className={cx('text-sm font-medium', t.done ? 'text-slate-900' : 'text-slate-500')}>{t.label}</div>
                    {t.at && (
                      <div className="text-xs text-slate-500">
                        {formatDate(t.at, tz ? { timeZone: tz } : {})}, {formatTime(t.at, tz)}
                      </div>
                    )}
                  </li>
                ))}
              </ol>
            </div>
          </div>
        </Card>

        <Card>
          <CardHeader title="Actions" />
          <div className="space-y-2.5 p-5">
            <Button
              variant="secondary"
              className="w-full"
              onClick={() =>
                navigate(`/bookings/new?serviceId=${booking.serviceId}`)
              }
            >
              <CalendarPlus className="h-4 w-4" /> Book Again
            </Button>
            {isAdmin && booking.status === 'CONFIRMED' && status !== 'COMPLETED' && (
              <Button
                variant="danger-outline"
                className="w-full"
                loading={cancel.isPending}
                onClick={() => cancel.mutate()}
              >
                {!cancel.isPending && <XCircle className="h-4 w-4" />} {cancel.isPending ? 'Cancelling...' : 'Cancel Booking'}
              </Button>
            )}
            <ErrorNote error={cancel.error} />
          </div>
        </Card>
      </div>
    </div>
  );
}
