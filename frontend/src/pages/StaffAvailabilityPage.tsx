import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight, Plus, Trash2 } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import {
  Avatar,
  Button,
  Card,
  cx,
  ErrorNote,
  Field,
  inputClass,
  LoadingOverlay,
  Modal,
  PageHeader,
  QueryError,
  Spinner,
  StatusBadge,
  tdClass,
  thClass,
} from '../components/ui';
import { bookingRangesOn, windowsForDate, windowsOn } from '../lib/availability';
import {
  addDaysYmd,
  clockToMinutes,
  DAYS_OF_WEEK,
  formatClock,
  formatTime,
  formatYmd,
  isoDayOfWeekYmd,
  minutesToClock,
  mondayOfYmd,
  ymdInZone,
  zonedTimeToDate,
} from '../lib/format';
import { useIsAdmin, useMe, useNow, useStaffAvailabilityMap, useStaffOverridesMap } from '../lib/hooks';
import type { AvailabilityOverride, AvailabilityType, AvailabilityWindow, BookingItem } from '../types/api';

type View = 'team' | 'weekly' | 'day';

const DAY_START_HOUR = 7;
const DAY_END_HOUR = 21;
const HOUR_PX = 48;

export function StaffAvailabilityPage() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const isAdmin = useIsAdmin();
  const { data: me } = useMe();
  const tz = me?.timezone;
  const now = useNow();
  const todayYmd = ymdInZone(now, tz);

  const { data: staffList = [] } = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });
  const staffId = params.get('staffId') || staffList[0]?.id || '';
  const view = (params.get('view') as View) || 'team';
  const dayYmd = params.get('date') || todayYmd;
  const [weekOverride, setWeekOverride] = useState<string | null>(null);
  const weekStart = weekOverride ?? mondayOfYmd(dayYmd);

  const setQuery = (next: Record<string, string>) => setParams({ view, staffId, ...next });

  useEffect(() => {
    if (!params.get('staffId') && staffList[0]) {
      const date = params.get('date');
      setParams({ view, staffId: staffList[0].id, ...(date ? { date } : {}) }, { replace: true });
    }
  }, [params, setParams, staffList, view]);

  const [showAdd, setShowAdd] = useState(false);
  const [day, setDay] = useState(1);
  const [startTime, setStartTime] = useState('09:00');
  const [endTime, setEndTime] = useState('17:00');
  const [type, setType] = useState<AvailabilityType>('WORKING');

  const windowsQuery = useQuery({
    queryKey: ['staff-availability', staffId],
    queryFn: () => api.getStaffAvailability(staffId),
    enabled: Boolean(staffId),
  });
  const windows = useMemo(() => windowsQuery.data ?? [], [windowsQuery.data]);
  const windowsLoading = !staffId || windowsQuery.isPending;

  const overridesQuery = useQuery({
    queryKey: ['staff-overrides', staffId, dayYmd, dayYmd],
    queryFn: () => api.getStaffOverrides(staffId, dayYmd, dayYmd),
    enabled: Boolean(staffId) && view === 'day',
  });
  const dayOverrides = useMemo(() => overridesQuery.data ?? [], [overridesQuery.data]);

  const dayIsPast = dayYmd < todayYmd;
  const addingForDate = view === 'day';

  const addMutation = useMutation({
    mutationFn: (): Promise<unknown> =>
      addingForDate
        ? api.addStaffOverride(staffId, { date: dayYmd, startTime, endTime, type })
        : api.addStaffAvailability(staffId, { dayOfWeek: day, startTime, endTime, type }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: [addingForDate ? 'staff-overrides' : 'staff-availability', staffId] });
      setShowAdd(false);
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (windowId: string) => api.deleteStaffAvailability(staffId, windowId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['staff-availability', staffId] }),
  });

  const deleteOverrideMutation = useMutation({
    mutationFn: (overrideId: string) => api.deleteStaffOverride(staffId, overrideId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['staff-overrides', staffId] }),
  });

  const openAdd = (dayNum: number) => {
    if (addingForDate && dayIsPast) return;
    setDay(dayNum);
    addMutation.reset();
    setShowAdd(true);
  };

  const viewTabs: Array<{ value: View; label: string }> = [
    { value: 'team', label: 'Team week' },
    { value: 'weekly', label: 'Weekly schedule' },
    { value: 'day', label: 'Day' },
  ];

  return (
    <div className="space-y-6">
      <PageHeader
        title="Staff Availability"
        subtitle={`Working hours, breaks, time off, and bookings${tz ? ` (${tz})` : ''}.`}
        actions={
          <>
            {view !== 'team' && (
              <select
                value={staffId}
                onChange={(e) => setQuery({ staffId: e.target.value, ...(view === 'day' ? { date: dayYmd } : {}) })}
                className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                {staffList.map((st) => (
                  <option key={st.id} value={st.id}>
                    {st.name}
                  </option>
                ))}
              </select>
            )}
            <div className="inline-flex overflow-hidden rounded-lg border border-slate-300 bg-white text-sm">
              {viewTabs.map((v) => (
                <button
                  key={v.value}
                  onClick={() => setParams({ view: v.value, staffId, ...(v.value === 'day' ? { date: dayYmd } : {}) })}
                  className={cx('px-3 py-2 font-medium', view === v.value ? 'bg-indigo-600 text-white' : 'text-slate-700')}
                >
                  {v.label}
                </button>
              ))}
            </div>
            {isAdmin && (view === 'weekly' || view === 'day') && (
              <Button
                disabled={!staffId || (addingForDate && dayIsPast)}
                title={addingForDate && dayIsPast ? 'Past dates cannot be changed' : undefined}
                onClick={() => openAdd(addingForDate ? isoDayOfWeekYmd(dayYmd) : 1)}
              >
                <Plus className="h-4 w-4" /> {addingForDate ? 'Add Slot for This Date' : 'Add Time Slot'}
              </Button>
            )}
          </>
        }
      />

      {view === 'team' && (
        <TeamWeekView
          weekStart={weekStart}
          todayYmd={todayYmd}
          tz={tz}
          onPrev={() => setWeekOverride(addDaysYmd(weekStart, -7))}
          onNext={() => setWeekOverride(addDaysYmd(weekStart, 7))}
          onToday={() => setWeekOverride(null)}
          onOpenDay={(sid, ymd) => setParams({ view: 'day', staffId: sid, date: ymd })}
        />
      )}

      {view === 'weekly' && (
        <Card className="relative">
          <p className="border-b border-slate-100 px-5 py-3 text-xs text-slate-500">
            Recurring template: these slots apply every week on that weekday. Changes apply to new bookings from now on,
            and existing bookings are not affected. To change a single date, such as extra hours or a day off,
            open the <span className="font-medium text-slate-700">Day</span> view.
          </p>
          <LoadingOverlay show={windowsLoading && !windowsQuery.error} label="Loading schedule…" />
          {windowsQuery.error && (
            <div className="px-5 pt-4">
              <QueryError error={windowsQuery.error} onRetry={() => windowsQuery.refetch()} message="Could not load the schedule." />
            </div>
          )}
          <table className="w-full">
            <thead className="bg-slate-50">
              <tr>
                <th className={thClass}>Day</th>
                <th className={thClass}>Time Slots</th>
                <th className={thClass}>Status</th>
                {isAdmin && <th className={`${thClass} text-right`}>Actions</th>}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {DAYS_OF_WEEK.map((d) => {
                const dayWins = windows
                  .filter((w) => w.dayOfWeek === d.num)
                  .sort((a, b) => a.startTime.localeCompare(b.startTime));
                const working = dayWins.some((w) => w.type === 'WORKING');
                return (
                  <tr key={d.num} className="align-top">
                    <td className={`${tdClass} w-44 font-medium text-slate-900`}>
                      Every {d.label}
                      {d.num === isoDayOfWeekYmd(todayYmd) && (
                        <span className="ml-2 rounded bg-indigo-100 px-1.5 py-0.5 text-[10px] font-semibold text-indigo-700">
                          Today
                        </span>
                      )}
                    </td>
                    <td className={tdClass}>
                      {dayWins.length === 0 ? (
                        <span className="text-slate-400">—</span>
                      ) : (
                        <div className="space-y-1.5">
                          {dayWins.map((w) => (
                            <WindowLine
                              key={w.id}
                              w={w}
                              onDelete={isAdmin ? () => deleteMutation.mutate(w.id) : undefined}
                              deleting={deleteMutation.isPending && deleteMutation.variables === w.id}
                            />
                          ))}
                        </div>
                      )}
                    </td>
                    <td className={tdClass}>
                      <StatusBadge status={working ? 'WORKING' : 'OFF'} />
                    </td>
                    {isAdmin && (
                      <td className={`${tdClass} text-right`}>
                        <button
                          title="Add slot"
                          aria-label={`Add slot on ${d.label}`}
                          onClick={() => openAdd(d.num)}
                          className="rounded p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-800"
                        >
                          <Plus className="h-4 w-4" />
                        </button>
                      </td>
                    )}
                  </tr>
                );
              })}
            </tbody>
          </table>
          {deleteMutation.error && (
            <div className="px-5 pb-3">
              <ErrorNote error={deleteMutation.error} />
            </div>
          )}
          <Legend />
        </Card>
      )}

      {view === 'day' && staffId && (
        <StaffDayView
          staffId={staffId}
          staffName={staffList.find((s) => s.id === staffId)?.name ?? ''}
          ymd={dayYmd}
          tz={tz}
          windows={windows}
          overrides={dayOverrides}
          windowsLoading={windowsLoading || (Boolean(staffId) && overridesQuery.isPending)}
          windowsError={windowsQuery.error || overridesQuery.error}
          onRetryWindows={() => {
            if (windowsQuery.error) windowsQuery.refetch();
            if (overridesQuery.error) overridesQuery.refetch();
          }}
          isPast={dayIsPast}
          canEdit={isAdmin && !dayIsPast}
          onDeleteOverride={(id) => deleteOverrideMutation.mutate(id)}
          deletingOverrideId={deleteOverrideMutation.isPending ? deleteOverrideMutation.variables : undefined}
          deleteError={deleteOverrideMutation.error}
          onEditWeekly={() => setParams({ view: 'weekly', staffId })}
          onShift={(delta) => setQuery({ date: addDaysYmd(dayYmd, delta) })}
          onToday={() => setQuery({ date: todayYmd })}
          onOpenBooking={(id) => navigate(`/bookings/${id}`)}
        />
      )}

      {showAdd && (
        <Modal title={addingForDate ? 'Add Slot for This Date' : 'Add Weekly Time Slot'} onClose={() => setShowAdd(false)}>
          <div className="space-y-4">
            <div className="grid grid-cols-2 gap-4">
              {addingForDate ? (
                <Field label="Date">
                  <input value={formatYmd(dayYmd, { weekday: 'short' })} disabled className={inputClass} />
                </Field>
              ) : (
                <Field label="Repeats every">
                  <select value={day} onChange={(e) => setDay(Number(e.target.value))} className={inputClass}>
                    {DAYS_OF_WEEK.map((d) => (
                      <option key={d.num} value={d.num}>
                        {d.label}
                      </option>
                    ))}
                  </select>
                </Field>
              )}
              <Field label="Type">
                <select value={type} onChange={(e) => setType(e.target.value as AvailabilityType)} className={inputClass}>
                  <option value="WORKING">Working</option>
                  <option value="BREAK">Break</option>
                  <option value="UNAVAILABLE">Unavailable</option>
                </select>
              </Field>
              <Field label="Start">
                <input type="time" value={startTime} onChange={(e) => setStartTime(e.target.value)} className={inputClass} />
              </Field>
              <Field label="End">
                <input type="time" value={endTime} onChange={(e) => setEndTime(e.target.value)} className={inputClass} />
              </Field>
            </div>
            <p className="text-xs text-slate-500">
              {addingForDate
                ? 'Applies to this date only, on top of the weekly schedule. Use Working for extra hours, or Unavailable for time off.'
                : 'Repeats every week on the selected day.'}
              {type !== 'WORKING' && ' Breaks and unavailable time must fall inside working hours.'}
            </p>
            <ErrorNote error={addMutation.error} />
            <div className="flex justify-end gap-2">
              <Button variant="secondary" onClick={() => setShowAdd(false)}>
                Cancel
              </Button>
              <Button loading={addMutation.isPending} disabled={addingForDate && dayIsPast} onClick={() => addMutation.mutate()}>
                {addMutation.isPending ? 'Saving...' : 'Add Slot'}
              </Button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}

function Legend() {
  return (
    <div className="flex flex-wrap gap-5 border-t border-slate-100 px-5 py-3 text-xs text-slate-500">
      <span className="flex items-center gap-1.5">
        <span className="h-2.5 w-2.5 rounded-full bg-emerald-500" /> Working
      </span>
      <span className="flex items-center gap-1.5">
        <span className="h-2.5 w-2.5 rounded-full bg-amber-500" /> Break
      </span>
      <span className="flex items-center gap-1.5">
        <span className="h-2.5 w-2.5 rounded-full bg-rose-400" /> Unavailable
      </span>
      <span className="flex items-center gap-1.5">
        <span className="h-2.5 w-2.5 rounded-full bg-indigo-500" /> Booked
      </span>
      <span className="flex items-center gap-1.5">
        <span className="h-2.5 w-2.5 rounded-full bg-slate-300" /> Off
      </span>
    </div>
  );
}

function WeekNav({
  label,
  onPrev,
  onNext,
  onToday,
}: {
  label: string;
  onPrev: () => void;
  onNext: () => void;
  onToday: () => void;
}) {
  return (
    <div className="flex items-center gap-2 border-b border-slate-100 px-5 py-3">
      <button aria-label="Previous" onClick={onPrev} className="rounded-lg border border-slate-300 p-1.5 hover:bg-slate-50">
        <ChevronLeft className="h-4 w-4" />
      </button>
      <button onClick={onToday} className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium hover:bg-slate-50">
        Today
      </button>
      <button aria-label="Next" onClick={onNext} className="rounded-lg border border-slate-300 p-1.5 hover:bg-slate-50">
        <ChevronRight className="h-4 w-4" />
      </button>
      <span className="ml-2 text-sm font-medium text-slate-700">{label}</span>
    </div>
  );
}

function TeamWeekView({
  weekStart,
  todayYmd,
  tz,
  onPrev,
  onNext,
  onToday,
  onOpenDay,
}: {
  weekStart: string;
  todayYmd: string;
  tz?: string;
  onPrev: () => void;
  onNext: () => void;
  onToday: () => void;
  onOpenDay: (staffId: string, ymd: string) => void;
}) {
  const staffQuery = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });
  const staffList = useMemo(() => staffQuery.data ?? [], [staffQuery.data]);
  const days = useMemo(() => Array.from({ length: 7 }, (_, i) => addDaysYmd(weekStart, i)), [weekStart]);
  const from = zonedTimeToDate(days[0], 0, 0, tz).toISOString();
  const to = zonedTimeToDate(addDaysYmd(days[6], 1), 0, 0, tz).toISOString();
  const bookingsQuery = useQuery({
    queryKey: ['bookings', from, to, ''],
    queryFn: () => api.listBookings(from, to),
    enabled: Boolean(tz),
  });
  const bookingCounts = useMemo(() => {
    const counts = new Map<string, number>();
    for (const b of bookingsQuery.data ?? []) {
      if (b.status !== 'CONFIRMED') continue;
      const key = `${b.staffId}|${ymdInZone(new Date(b.startAt), tz)}`;
      counts.set(key, (counts.get(key) ?? 0) + 1);
    }
    return counts;
  }, [bookingsQuery.data, tz]);
  const availability = useStaffAvailabilityMap(staffList.map((s) => s.id));
  const byStaff = availability.byStaff;
  const overrides = useStaffOverridesMap(staffList.map((s) => s.id), days[0], days[6]);
  const overridesByStaff = overrides.byStaff;

  const loadError = staffQuery.error || bookingsQuery.error || availability.error || overrides.error;
  const retryLoad = () => {
    if (staffQuery.error) staffQuery.refetch();
    if (bookingsQuery.error) bookingsQuery.refetch();
    availability.refetch();
    overrides.refetch();
  };
  const loading =
    !loadError && (staffQuery.isPending || bookingsQuery.isPending || availability.isLoading || overrides.isLoading);

  return (
    <Card>
      <WeekNav
        label={`${formatYmd(days[0], { weekday: undefined, year: undefined })} – ${formatYmd(days[6], { weekday: undefined })}`}
        onPrev={onPrev}
        onNext={onNext}
        onToday={onToday}
      />
      {Boolean(loadError) && (
        <div className="border-b border-slate-100 px-5 py-3">
          <QueryError error={loadError} onRetry={retryLoad} message="Could not load the team week." />
        </div>
      )}
      <div className="relative min-h-[200px] overflow-x-auto" aria-busy={loading}>
        <LoadingOverlay show={loading} label="Loading team week…" />
        <table className="w-full min-w-[900px] table-fixed" data-testid="team-week">
          <thead className="bg-slate-50">
            <tr>
              <th className={cx(thClass, 'w-48')}>Staff</th>
              {days.map((ymd) => (
                <th key={ymd} className={cx(thClass, 'text-center', ymd === todayYmd && 'text-indigo-700')}>
                  {formatYmd(ymd, { year: undefined, month: undefined })}
                </th>
              ))}
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {staffList.map((st) => (
              <tr key={st.id}>
                <td className={tdClass}>
                  <div className="flex items-center gap-2">
                    <Avatar name={st.name} size="sm" />
                    <div className="min-w-0">
                      <div className="truncate font-medium text-slate-900">{st.name}</div>
                      {st.status === 'INACTIVE' && <StatusBadge status="INACTIVE" />}
                    </div>
                  </div>
                </td>
                {days.map((ymd) => {
                  const dow = isoDayOfWeekYmd(ymd);
                  const dateOverrides = (overridesByStaff[st.id] ?? []).filter((o) => o.date === ymd);
                  const wins = windowsForDate(byStaff[st.id] ?? [], dateOverrides, ymd);
                  const working = windowsOn(wins, dow, 'WORKING').sort((a, b) => a.start - b.start);
                  const breaks = windowsOn(wins, dow, 'BREAK').length;
                  const unavailable = windowsOn(wins, dow, 'UNAVAILABLE').length;
                  const count = bookingCounts.get(`${st.id}|${ymd}`) ?? 0;
                  const off = working.length === 0;
                  return (
                    <td key={ymd} className="p-1.5">
                      <button
                        type="button"
                        onClick={() => onOpenDay(st.id, ymd)}
                        className={cx(
                          'h-full w-full rounded-lg border px-2 py-2 text-left text-xs transition hover:ring-2 hover:ring-indigo-200',
                          off ? 'border-slate-200 bg-slate-50 text-slate-400' : 'border-emerald-200 bg-emerald-50/60 text-emerald-900'
                        )}
                      >
                        <div className="font-semibold">
                          {off ? 'OFF' : working.map((w) => `${minutesToClock(w.start)}–${minutesToClock(w.end)}`).join(', ')}
                        </div>
                        <div className="mt-1 flex flex-wrap gap-1">
                          {breaks > 0 && <span className="rounded bg-amber-100 px-1 text-amber-800">{breaks} break</span>}
                          {unavailable > 0 && <span className="rounded bg-rose-100 px-1 text-rose-700">time off</span>}
                          {dateOverrides.length > 0 && (
                            <span className="rounded bg-sky-100 px-1 text-sky-800" title="This date differs from the weekly schedule">
                              changed
                            </span>
                          )}
                          {count > 0 && (
                            <span className="rounded bg-indigo-100 px-1 text-indigo-800">
                              {count} booking{count > 1 ? 's' : ''}
                            </span>
                          )}
                        </div>
                      </button>
                    </td>
                  );
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <Legend />
    </Card>
  );
}

function StaffDayView({
  staffId,
  staffName,
  ymd,
  tz,
  windows,
  overrides,
  windowsLoading,
  windowsError,
  onRetryWindows,
  isPast,
  canEdit,
  onDeleteOverride,
  deletingOverrideId,
  deleteError,
  onEditWeekly,
  onShift,
  onToday,
  onOpenBooking,
}: {
  staffId: string;
  staffName: string;
  ymd: string;
  tz?: string;
  windows: AvailabilityWindow[];
  overrides: AvailabilityOverride[];
  windowsLoading: boolean;
  windowsError: unknown;
  onRetryWindows: () => void;
  isPast: boolean;
  canEdit: boolean;
  onDeleteOverride: (id: string) => void;
  deletingOverrideId?: string;
  deleteError: unknown;
  onEditWeekly: () => void;
  onShift: (deltaDays: number) => void;
  onToday: () => void;
  onOpenBooking: (id: string) => void;
}) {
  const from = zonedTimeToDate(ymd, 0, 0, tz).toISOString();
  const to = zonedTimeToDate(addDaysYmd(ymd, 1), 0, 0, tz).toISOString();
  const bookingsQuery = useQuery({
    queryKey: ['bookings', from, to, staffId],
    queryFn: () => api.listBookings(from, to, undefined, staffId),
    enabled: Boolean(tz),
  });
  const bookings = bookingsQuery.data ?? [];
  const loading = !bookingsQuery.error && !windowsError && (windowsLoading || bookingsQuery.isPending);
  const { data: services = [] } = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const serviceName = Object.fromEntries(services.map((s) => [s.id, s.name]));

  const dow = isoDayOfWeekYmd(ymd);
  const toTop = (min: number) => ((min - DAY_START_HOUR * 60) / 60) * HOUR_PX;
  const height = (DAY_END_HOUR - DAY_START_HOUR) * HOUR_PX;
  const overrideIds = new Set(overrides.map((o) => o.id));
  const effective = windowsForDate(windows, overrides, ymd)
    .map((w) => ({
      ...w,
      start: clockToMinutes(w.startTime),
      end: clockToMinutes(w.endTime),
      dateOnly: overrideIds.has(w.id),
    }))
    .sort((a, b) => a.start - b.start);
  const working = effective.filter((w) => w.type === 'WORKING');
  const blocked = effective.filter((w) => w.type !== 'WORKING');
  const weeklyToday = effective.filter((w) => !w.dateOnly);
  const dateOnly = effective.filter((w) => w.dateOnly);
  const confirmed = bookings.filter((b) => b.status === 'CONFIRMED');

  return (
    <Card>
      <WeekNav
        label={`${staffName} · ${formatYmd(ymd, { weekday: 'long' })}`}
        onPrev={() => onShift(-1)}
        onNext={() => onShift(1)}
        onToday={onToday}
      />
      {isPast && (
        <p className="border-b border-slate-100 bg-slate-50 px-5 py-2 text-xs text-slate-500">
          This date is in the past and is read-only.
        </p>
      )}
      {Boolean(windowsError) && (
        <div className="border-b border-slate-100 px-5 py-3">
          <QueryError error={windowsError} onRetry={onRetryWindows} message="Could not load availability." />
        </div>
      )}
      {bookingsQuery.error && (
        <div className="border-b border-slate-100 px-5 py-3">
          <QueryError error={bookingsQuery.error} onRetry={() => bookingsQuery.refetch()} message="Could not load bookings." />
        </div>
      )}
      <div className="relative grid grid-cols-[56px_1fr] p-4" data-testid="staff-day" aria-busy={loading}>
        <LoadingOverlay show={loading} label="Loading day…" />
        <div className="relative" style={{ height }}>
          {Array.from({ length: DAY_END_HOUR - DAY_START_HOUR }, (_, i) => (
            <div key={i} className="absolute right-2 -translate-y-1/2 text-[10px] text-slate-400" style={{ top: i * HOUR_PX }}>
              {i > 0 && formatClock(`${DAY_START_HOUR + i}:00`)}
            </div>
          ))}
        </div>
        <div
          className="relative rounded-lg border border-slate-200 bg-slate-50"
          style={{
            height,
            backgroundImage: `repeating-linear-gradient(to bottom, transparent 0, transparent ${HOUR_PX - 1}px, #e2e8f0 ${HOUR_PX - 1}px, #e2e8f0 ${HOUR_PX}px)`,
          }}
        >
          {!loading && working.length === 0 && (
            <div className="absolute inset-0 flex items-center justify-center text-sm font-medium text-slate-400">
              Not working this day
            </div>
          )}
          {working.map((w) => (
            <Block
              key={w.id}
              top={toTop(w.start)}
              h={toTop(w.end) - toTop(w.start)}
              tone={cx('bg-emerald-50 border-emerald-200 text-emerald-800', w.dateOnly && 'border-dashed border-emerald-400')}
            >
              Working {minutesToClock(w.start)} – {minutesToClock(w.end)}
              {w.dateOnly && ' · this date'}
            </Block>
          ))}
          {blocked.map((w) => (
            <Block
              key={w.id}
              top={toTop(w.start)}
              h={toTop(w.end) - toTop(w.start)}
              tone={cx(
                'z-10 left-1/2',
                w.type === 'BREAK' ? 'bg-amber-50 border-amber-200 text-amber-800' : 'bg-rose-50 border-rose-200 text-rose-700',
                w.dateOnly && 'border-dashed border-current'
              )}
            >
              {w.type === 'BREAK' ? 'Break' : 'Unavailable'} {minutesToClock(w.start)} – {minutesToClock(w.end)}
              {w.dateOnly && ' · this date'}
            </Block>
          ))}
          {confirmed.map((b: BookingItem) => {
            const r = bookingRangesOn([b], ymd, tz)[0];
            if (!r) return null;
            return (
              <button
                key={b.id}
                onClick={() => onOpenBooking(b.id)}
                className="absolute left-1/2 right-2 z-20 overflow-hidden rounded-md border border-indigo-200 bg-indigo-100 px-2 py-1 text-left text-[11px] text-indigo-900 shadow-sm hover:brightness-95"
                style={{ top: toTop(r.start), height: Math.max(toTop(r.end) - toTop(r.start) - 2, 20) }}
              >
                <div className="truncate font-semibold">
                  Booked · {serviceName[b.serviceId] || 'Service'}
                </div>
                <div className="truncate opacity-80">
                  {formatTime(b.startAt, tz)} – {formatTime(b.endAt, tz)} · {b.petName || b.customerName}
                </div>
              </button>
            );
          })}
        </div>
      </div>
      <div className="grid gap-4 border-t border-slate-100 px-5 py-4 text-sm sm:grid-cols-2">
        <div>
          <div className="mb-2 flex items-center justify-between">
            <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Weekly schedule (every {DAYS_OF_WEEK[dow - 1]?.label})</h3>
            <button onClick={onEditWeekly} className="text-xs font-medium text-indigo-600 hover:text-indigo-800">
              Edit weekly
            </button>
          </div>
          {weeklyToday.length === 0 ? (
            <p className="text-slate-400">No weekly slots.</p>
          ) : (
            <div className="space-y-1.5">
              {weeklyToday.map((w) => (
                <WindowLine key={w.id} w={w} />
              ))}
            </div>
          )}
        </div>
        <div>
          <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Changes for this date only</h3>
          {dateOnly.length === 0 ? (
            <p className="text-slate-400">
              None.{canEdit && ' Use “Add Slot for This Date” for extra hours or time off.'}
            </p>
          ) : (
            <div className="space-y-1.5">
              {dateOnly.map((w) => (
                <WindowLine
                  key={w.id}
                  w={w}
                  onDelete={canEdit ? () => onDeleteOverride(w.id) : undefined}
                  deleting={deletingOverrideId === w.id}
                />
              ))}
            </div>
          )}
          {Boolean(deleteError) && (
            <div className="mt-2">
              <ErrorNote error={deleteError} />
            </div>
          )}
        </div>
      </div>
      <Legend />
    </Card>
  );
}

function Block({ top, h, tone, children }: { top: number; h: number; tone: string; children: ReactNode }) {
  return (
    <div
      className={cx('absolute left-2 right-2 overflow-hidden rounded-md border px-2 py-1 text-[11px] font-medium', tone)}
      style={{ top: Math.max(top, 0), height: Math.max(h, 18) }}
    >
      {children}
    </div>
  );
}

function WindowLine({ w, onDelete, deleting }: { w: AvailabilityWindow; onDelete?: () => void; deleting?: boolean }) {
  const dot = w.type === 'WORKING' ? 'bg-emerald-500' : w.type === 'BREAK' ? 'bg-amber-500' : 'bg-rose-400';
  return (
    <div className="group flex items-center gap-2 text-slate-700">
      <span className={cx('h-2 w-2 rounded-full', dot)} />
      <span>
        {formatClock(w.startTime)} – {formatClock(w.endTime)}
      </span>
      {w.type !== 'WORKING' && <span className="text-xs text-slate-400">({w.type.toLowerCase()})</span>}
      {deleting ? (
        <Spinner className="ml-1 h-3.5 w-3.5" />
      ) : (
        onDelete && (
          <button
            title="Delete slot"
            aria-label={`Delete ${w.type.toLowerCase()} slot ${formatClock(w.startTime)} – ${formatClock(w.endTime)}`}
            onClick={onDelete}
            className="ml-1 rounded p-1 text-slate-400 opacity-0 transition hover:bg-rose-50 hover:text-rose-600 focus-visible:opacity-100 group-focus-within:opacity-100 group-hover:opacity-100"
          >
            <Trash2 className="h-3.5 w-3.5" />
          </button>
        )
      )}
    </div>
  );
}
