import { useMutation, useQueries, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Check, CheckCircle2 } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import { Button, Card, cx, ErrorNote, Field, inputClass, PageHeader, Spinner } from '../components/ui';
import { bookingCode, formatDate, formatHHMMInZone, formatMoney, formatTime, ymdInZone, zonedTimeToDate } from '../lib/format';
import { useMe } from '../lib/hooks';
import type { BookingItem } from '../types/api';

const SLOT_START_HOUR = 8;
const SLOT_END_HOUR = 19;
const SLOT_STEP_MIN = 30;

function slotsFor(date: string, timeZone?: string): Date[] {
  const out: Date[] = [];
  for (let mins = SLOT_START_HOUR * 60; mins <= SLOT_END_HOUR * 60; mins += SLOT_STEP_MIN) {
    out.push(zonedTimeToDate(date, Math.floor(mins / 60), mins % 60, timeZone));
  }
  return out;
}

const STEPS = ['Select Slot', 'Customer & Pet', 'Confirm'];

function Stepper({ step }: { step: number }) {
  return (
    <div className="flex items-center gap-3">
      {STEPS.map((label, i) => {
        const done = i < step;
        const active = i === step;
        return (
          <div key={label} className="flex items-center gap-3">
            {i > 0 && <span className={cx('h-px w-10', done || active ? 'bg-indigo-400' : 'bg-slate-200')} />}
            <div className="flex items-center gap-2">
              <span
                className={cx(
                  'flex h-6 w-6 items-center justify-center rounded-full text-xs font-semibold',
                  done && 'bg-emerald-500 text-white',
                  active && 'bg-indigo-600 text-white',
                  !done && !active && 'bg-slate-100 text-slate-500'
                )}
              >
                {done ? <Check className="h-3.5 w-3.5" /> : i + 1}
              </span>
              <span className={cx('text-sm font-medium', active ? 'text-slate-900' : 'text-slate-500')}>{label}</span>
            </div>
          </div>
        );
      })}
    </div>
  );
}

function SummaryRow({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex gap-4 py-2 text-sm">
      <span className="w-28 shrink-0 text-slate-500">{label}</span>
      <span className="font-medium text-slate-900">{children}</span>
    </div>
  );
}

export function NewBookingPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [params] = useSearchParams();

  const [step, setStep] = useState(0);
  const [serviceId, setServiceId] = useState(params.get('serviceId') || '');
  const [dateOverride, setDate] = useState<string | null>(params.get('date'));
  const [slotIso, setSlotIso] = useState<string | null>(null);
  const [staffId, setStaffId] = useState(params.get('staffId') || '');
  const [customerName, setCustomerName] = useState('');
  const [petName, setPetName] = useState('');
  const [notes, setNotes] = useState('');
  const [created, setCreated] = useState<BookingItem | null>(null);

  const { data: me } = useMe();
  const tenantTz = me?.timezone;
  const todayYmd = ymdInZone(new Date(), tenantTz);
  const date = dateOverride ?? todayYmd;
  // One key per booking attempt: a retry of the same slot reuses it, a different slot gets a new one.
  const [idempotencyKey, setIdempotencyKey] = useState(() => crypto.randomUUID());
  useEffect(() => {
    setIdempotencyKey(crypto.randomUUID());
  }, [serviceId, staffId, slotIso]);
  const { data: servicesData } = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const services = useMemo(() => servicesData ?? [], [servicesData]);
  const activeServices = useMemo(() => services.filter((s) => s.status === 'ACTIVE'), [services]);
  const service = services.find((s) => s.id === serviceId);
  const { data: staff = [] } = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });

  useEffect(() => {
    if (!serviceId && activeServices[0]) setServiceId(activeServices[0].id);
  }, [activeServices, serviceId]);

  const slots = useMemo(() => {
    const now = new Date();
    return slotsFor(date, tenantTz).filter((s) => s > now);
  }, [date, tenantTz]);

  const slotQueries = useQueries({
    queries: slots.map((s) => ({
      queryKey: ['eligible-staff', serviceId, s.toISOString()],
      queryFn: () => api.getAvailableStaff(serviceId, s.toISOString()),
      enabled: Boolean(serviceId && tenantTz),
      staleTime: 30_000,
    })),
  });

  useEffect(() => {
    const t = params.get('time');
    if (!t || slotIso) return;
    const match = slots.find((s) => formatHHMMInZone(s, tenantTz) === t);
    if (match) setSlotIso(match.toISOString());
  }, [params, slots, slotIso, tenantTz]);

  const slotIdx = slots.findIndex((s) => s.toISOString() === slotIso);
  const slotStaffData = slotIdx >= 0 ? slotQueries[slotIdx]?.data : undefined;
  const availableForSlot = useMemo(() => slotStaffData ?? [], [slotStaffData]);

  useEffect(() => {
    if (slotIso && availableForSlot.length > 0 && !availableForSlot.some((s) => s.id === staffId)) {
      setStaffId(availableForSlot[0].id);
    }
  }, [availableForSlot, slotIso, staffId]);

  const createMutation = useMutation({
    mutationFn: () =>
      api.createBooking(
        {
          serviceId,
          staffId,
          startAt: slotIso!,
          customerName: customerName.trim(),
          petName: petName.trim() || undefined,
          notes: notes.trim() || undefined,
        },
        idempotencyKey
      ),
    onSuccess: (booking) => {
      queryClient.invalidateQueries({ queryKey: ['bookings'] });
      queryClient.invalidateQueries({ queryKey: ['eligible-staff'] });
      setCreated(booking);
    },
    onError: () => queryClient.invalidateQueries({ queryKey: ['eligible-staff'] }),
  });

  const staffName = (id: string) => staff.find((s) => s.id === id)?.name || availableForSlot.find((s) => s.id === id)?.name || '—';
  const slotEnd = slotIso && service ? new Date(new Date(slotIso).getTime() + service.durationMinutes * 60_000) : null;
  const dateTimeLabel =
    slotIso && slotEnd
      ? `${formatDate(slotIso, tenantTz ? { timeZone: tenantTz } : {})}, ${formatTime(slotIso, tenantTz)} – ${formatTime(slotEnd, tenantTz)}`
      : '—';

  if (created) {
    return (
      <div className="mx-auto max-w-lg">
        <Card className="p-8 text-center">
          <CheckCircle2 className="mx-auto h-14 w-14 text-emerald-500" />
          <h2 className="mt-3 text-xl font-semibold text-slate-900">Booking Created Successfully!</h2>
          <p className="mt-1 text-sm text-slate-500">The booking has been confirmed.</p>
          <div className="mt-6 divide-y divide-slate-100 rounded-lg border border-slate-200 px-4 text-left">
            <SummaryRow label="Booking ID">{bookingCode(created.id)}</SummaryRow>
            <SummaryRow label="Date & Time">
              {formatDate(created.startAt, tenantTz ? { timeZone: tenantTz } : {})}, {formatTime(created.startAt, tenantTz)} –{' '}
              {formatTime(created.endAt, tenantTz)}
            </SummaryRow>
            <SummaryRow label="Service">{service?.name}</SummaryRow>
            <SummaryRow label="Staff">{staffName(created.staffId)}</SummaryRow>
            <SummaryRow label="Customer">{created.customerName}</SummaryRow>
            {created.petName && <SummaryRow label="Pet">{created.petName}</SummaryRow>}
            {service && <SummaryRow label="Amount">{formatMoney(service.price)}</SummaryRow>}
          </div>
          <div className="mt-6 grid grid-cols-2 gap-3">
            <Button onClick={() => navigate(`/bookings/${created.id}`)}>View Booking</Button>
            <Button variant="secondary" onClick={() => navigate('/calendar')}>
              Back to Calendar
            </Button>
          </div>
        </Card>
      </div>
    );
  }

  return (
    <div className="max-w-4xl space-y-6">
      <PageHeader title="New Booking" />

      <Card>
        <div className="flex flex-wrap items-center gap-4 border-b border-slate-100 px-5 py-4">
          <button
            onClick={() => (step === 0 ? navigate(-1) : setStep(step - 1))}
            className="inline-flex items-center gap-1 text-sm font-medium text-slate-600 hover:text-slate-900"
          >
            <ArrowLeft className="h-4 w-4" /> Back
          </button>
          <Stepper step={step} />
        </div>

        {step === 0 && (
          <div className="space-y-5 p-5">
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <Field label="Service" required>
                <select
                  value={serviceId}
                  onChange={(e) => {
                    setServiceId(e.target.value);
                    setSlotIso(null);
                  }}
                  className={inputClass}
                >
                  {activeServices.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.name} ({s.durationMinutes} mins)
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Date" required>
                <input
                  type="date"
                  min={todayYmd}
                  value={date}
                  onChange={(e) => {
                    setDate(e.target.value);
                    setSlotIso(null);
                  }}
                  className={inputClass}
                />
              </Field>
            </div>

            <div>
              <h4 className="mb-3 text-sm font-semibold text-slate-900">
                Available Time Slots{tenantTz ? ` (${tenantTz})` : ''}
              </h4>
              {slots.length === 0 ? (
                <p className="rounded-lg bg-slate-50 p-4 text-sm text-slate-500">No remaining slots for this date.</p>
              ) : (
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
                  {slots.map((s, i) => {
                    const q = slotQueries[i];
                    const avail = q?.data || [];
                    const checking = !tenantTz || !serviceId || q?.isPending;
                    const disabled = checking || avail.length === 0;
                    const selected = slotIso === s.toISOString();
                    const end = service ? new Date(s.getTime() + service.durationMinutes * 60_000) : null;
                    return (
                      <button
                        key={s.toISOString()}
                        disabled={disabled}
                        onClick={() => setSlotIso(s.toISOString())}
                        className={cx(
                          'rounded-lg border px-3 py-2.5 text-left transition',
                          selected
                            ? 'border-indigo-500 bg-indigo-50 ring-2 ring-indigo-200'
                            : disabled
                              ? 'cursor-not-allowed border-slate-200 bg-slate-50 opacity-60'
                              : 'border-emerald-200 bg-emerald-50/60 hover:border-emerald-400'
                        )}
                      >
                        <div className={cx('text-sm font-semibold', selected ? 'text-indigo-700' : 'text-slate-800')}>
                          {formatTime(s, tenantTz)}
                          {end && ` – ${formatTime(end, tenantTz)}`}
                        </div>
                        <div className="mt-0.5 truncate text-xs text-slate-500">
                          {checking ? (
                            <span className="inline-flex items-center gap-1">
                              <Spinner className="h-3 w-3" /> Checking...
                            </span>
                          ) : q?.error
                            ? 'Could not check'
                            : avail.length === 0
                              ? 'Not available'
                              : avail.length === 1
                                ? avail[0].name
                                : `${avail.length} staff available`}
                        </div>
                      </button>
                    );
                  })}
                </div>
              )}
              <div className="mt-3 flex gap-5 text-xs text-slate-500">
                <span className="flex items-center gap-1.5">
                  <span className="h-2.5 w-2.5 rounded-full border border-emerald-300 bg-emerald-100" /> Available
                </span>
                <span className="flex items-center gap-1.5">
                  <span className="h-2.5 w-2.5 rounded-full border border-slate-300 bg-slate-100" /> Not available / booked
                </span>
              </div>
            </div>

            {slotIso && availableForSlot.length > 1 && (
              <div className="max-w-xs">
                <Field label="Staff">
                  <select value={staffId} onChange={(e) => setStaffId(e.target.value)} className={inputClass}>
                    {availableForSlot.map((st) => (
                      <option key={st.id} value={st.id}>
                        {st.name}
                      </option>
                    ))}
                  </select>
                </Field>
              </div>
            )}

            <div className="flex justify-end">
              <Button disabled={!slotIso || !staffId} onClick={() => setStep(1)}>
                Continue
              </Button>
            </div>
          </div>
        )}

        {step === 1 && (
          <div className="space-y-5 p-5">
            <div className="grid grid-cols-1 gap-4 rounded-lg bg-slate-50 p-4 text-sm sm:grid-cols-3">
              <div>
                <div className="text-xs text-slate-500">Service</div>
                <div className="font-medium text-slate-900">{service?.name}</div>
              </div>
              <div>
                <div className="text-xs text-slate-500">Date & Time</div>
                <div className="font-medium text-slate-900">{dateTimeLabel}</div>
              </div>
              <div>
                <div className="text-xs text-slate-500">Staff</div>
                <div className="font-medium text-slate-900">{staffName(staffId)}</div>
              </div>
            </div>
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <Field label="Customer Name" required>
                <input
                  value={customerName}
                  onChange={(e) => setCustomerName(e.target.value)}
                  placeholder="Alex Johnson"
                  className={inputClass}
                />
              </Field>
              <Field label="Pet Name">
                <input value={petName} onChange={(e) => setPetName(e.target.value)} placeholder="Bruno" className={inputClass} />
              </Field>
            </div>
            <Field label="Notes (Optional)">
              <textarea
                rows={3}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder="Add any notes..."
                className={inputClass}
              />
            </Field>
            <div className="flex justify-end">
              <Button disabled={!customerName.trim()} onClick={() => setStep(2)}>
                Continue
              </Button>
            </div>
          </div>
        )}

        {step === 2 && (
          <div className="space-y-5 p-5">
            <div>
              <h4 className="mb-2 text-sm font-semibold text-slate-900">Booking Summary</h4>
              <div className="divide-y divide-slate-100 rounded-lg border border-slate-200 px-4">
                <SummaryRow label="Service">
                  {service?.name} ({service?.durationMinutes} mins)
                </SummaryRow>
                <SummaryRow label="Date & Time">{dateTimeLabel}</SummaryRow>
                <SummaryRow label="Staff">{staffName(staffId)}</SummaryRow>
                <SummaryRow label="Customer">{customerName}</SummaryRow>
                {petName.trim() && <SummaryRow label="Pet">{petName}</SummaryRow>}
                {service && <SummaryRow label="Price">{formatMoney(service.price)}</SummaryRow>}
                {notes.trim() && <SummaryRow label="Notes">{notes}</SummaryRow>}
              </div>
            </div>
            <ErrorNote error={createMutation.error} />
            <div className="flex justify-between">
              <Button variant="secondary" onClick={() => setStep(1)}>
                Back
              </Button>
              <Button loading={createMutation.isPending} onClick={() => createMutation.mutate()}>
                {createMutation.isPending ? 'Creating...' : 'Create Booking'}
              </Button>
            </div>
          </div>
        )}
      </Card>
    </div>
  );
}
