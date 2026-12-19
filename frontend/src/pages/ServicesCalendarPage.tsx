import { useQuery } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight, Plus } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { Button, Card, cx, LoadingOverlay, PageHeader, QueryError, Spinner } from '../components/ui';
import {
  bookingRangesOn,
  CELL_STYLES,
  combineStaffStates,
  staffSlotState,
  windowsForDate,
  type CellState,
} from '../lib/availability';
import {
  addDaysYmd,
  formatTime,
  formatYmd,
  isoDayOfWeekYmd,
  minutesInZone,
  minutesToClock,
  mondayOfYmd,
  serviceColor,
  ymdInZone,
  zonedTimeToDate,
} from '../lib/format';
import { useMe, useNow, useStaffAvailabilityMap, useStaffOverridesMap } from '../lib/hooks';
import type { BookingItem } from '../types/api';

const START_HOUR = 8;
const END_HOUR = 20;
const HOUR_PX = 56;
const SLOT_MIN = 30;
const SLOT_PX = (HOUR_PX * SLOT_MIN) / 60;
const SLOT_STARTS = Array.from(
  { length: ((END_HOUR - START_HOUR) * 60) / SLOT_MIN },
  (_, i) => START_HOUR * 60 + i * SLOT_MIN
);

export function ServicesCalendarPage() {
  const now = useNow();
  const navigate = useNavigate();
  const { data: me } = useMe();
  const tz = me?.timezone;
  const todayYmd = ymdInZone(now, tz);

  const [viewMode, setViewMode] = useState<'week' | 'day'>('week');
  const [anchorOverride, setAnchorOverride] = useState<string | null>(null);
  const [hiddenServices, setHiddenServices] = useState<Set<string>>(new Set());
  const [staffFilter, setStaffFilter] = useState('');

  const anchor = anchorOverride ?? (viewMode === 'week' ? mondayOfYmd(todayYmd) : todayYmd);
  const days = useMemo(
    () => Array.from({ length: viewMode === 'week' ? 7 : 1 }, (_, i) => addDaysYmd(anchor, i)),
    [anchor, viewMode]
  );
  const rangeFrom = zonedTimeToDate(days[0], 0, 0, tz).toISOString();
  const rangeTo = zonedTimeToDate(addDaysYmd(days[days.length - 1], 1), 0, 0, tz).toISOString();

  const servicesQuery = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const staffQuery = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });
  const bookingsQuery = useQuery({
    queryKey: ['bookings', rangeFrom, rangeTo, staffFilter],
    queryFn: () => api.listBookings(rangeFrom, rangeTo, undefined, staffFilter || undefined),
    enabled: Boolean(me),
  });
  const services = useMemo(() => servicesQuery.data ?? [], [servicesQuery.data]);
  const staff = useMemo(() => staffQuery.data ?? [], [staffQuery.data]);
  const bookings = useMemo(() => bookingsQuery.data ?? [], [bookingsQuery.data]);

  const visibleServiceIds = useMemo(
    () => new Set(services.filter((s) => s.status === 'ACTIVE' && !hiddenServices.has(s.id)).map((s) => s.id)),
    [services, hiddenServices]
  );
  const relevantStaff = useMemo(
    () =>
      staff.filter(
        (st) =>
          st.status === 'ACTIVE' &&
          (staffFilter ? st.id === staffFilter : st.assignedServiceIds.some((sid) => visibleServiceIds.has(sid)))
      ),
    [staff, staffFilter, visibleServiceIds]
  );
  const availability = useStaffAvailabilityMap(relevantStaff.map((s) => s.id));
  const availabilityByStaff = availability.byStaff;
  const overrides = useStaffOverridesMap(
    relevantStaff.map((s) => s.id),
    days[0],
    days[days.length - 1],
    Boolean(me)
  );
  const overridesByStaff = overrides.byStaff;

  const loadError =
    servicesQuery.error || staffQuery.error || bookingsQuery.error || availability.error || overrides.error;
  const retryLoad = () => {
    if (servicesQuery.error) servicesQuery.refetch();
    if (staffQuery.error) staffQuery.refetch();
    if (bookingsQuery.error) bookingsQuery.refetch();
    availability.refetch();
    overrides.refetch();
  };
  const loadingGrid =
    !loadError &&
    (!me ||
      servicesQuery.isPending ||
      staffQuery.isPending ||
      bookingsQuery.isPending ||
      availability.isLoading ||
      overrides.isLoading);
  const refreshing = !loadingGrid && bookingsQuery.isFetching;

  const cellStates = useMemo(() => {
    const nowMin = minutesInZone(now, tz);
    const result: Record<string, CellState[]> = {};
    const bookingsByStaff = new Map<string, BookingItem[]>();
    for (const b of bookings) {
      const list = bookingsByStaff.get(b.staffId);
      if (list) list.push(b);
      else bookingsByStaff.set(b.staffId, [b]);
    }
    for (const ymd of days) {
      const dow = isoDayOfWeekYmd(ymd);
      const bookedByStaff = Object.fromEntries(
        relevantStaff.map((st) => [st.id, bookingRangesOn(bookingsByStaff.get(st.id) ?? [], ymd, tz)])
      );
      const windowsByStaff = Object.fromEntries(
        relevantStaff.map((st) => [
          st.id,
          windowsForDate(availabilityByStaff[st.id] ?? [], overridesByStaff[st.id] ?? [], ymd),
        ])
      );
      result[ymd] = SLOT_STARTS.map((start) => {
        if (ymd < todayYmd || (ymd === todayYmd && start < nowMin)) return 'past';
        const slot = { start, end: start + SLOT_MIN };
        return combineStaffStates(
          relevantStaff.map((st) => staffSlotState(windowsByStaff[st.id], dow, slot, bookedByStaff[st.id]))
        );
      });
    }
    return result;
  }, [days, relevantStaff, availabilityByStaff, overridesByStaff, bookings, tz, now, todayYmd]);

  const serviceIndex = Object.fromEntries(services.map((s, i) => [s.id, i]));
  const serviceName = Object.fromEntries(services.map((s) => [s.id, s.name]));
  const staffName = Object.fromEntries(staff.map((s) => [s.id, s.name]));
  const visible = bookings.filter((b) => b.status === 'CONFIRMED' && !hiddenServices.has(b.serviceId));
  const visibleByDay = new Map<string, BookingItem[]>();
  for (const b of visible) {
    const ymd = ymdInZone(new Date(b.startAt), tz);
    const list = visibleByDay.get(ymd);
    if (list) list.push(b);
    else visibleByDay.set(ymd, [b]);
  }

  const step = viewMode === 'week' ? 7 : 1;
  const toggleService = (id: string) => {
    const next = new Set(hiddenServices);
    if (next.has(id)) next.delete(id);
    else next.add(id);
    setHiddenServices(next);
  };

  const startBooking = (ymd: string, startMin: number) => {
    const params = new URLSearchParams({ date: ymd, time: minutesToClock(startMin) });
    if (visibleServiceIds.size === 1) params.set('serviceId', [...visibleServiceIds][0]);
    if (staffFilter) params.set('staffId', staffFilter);
    navigate(`/bookings/new?${params.toString()}`);
  };

  const rangeLabel =
    viewMode === 'week'
      ? `${formatYmd(days[0], { weekday: undefined, year: undefined })} – ${formatYmd(days[6], { weekday: undefined })}`
      : formatYmd(days[0], { weekday: 'long' });

  const hasOpenSlots = days.some((ymd) => cellStates[ymd]?.includes('available'));
  const showNoSlotsHint = !loadingGrid && !loadError && !hasOpenSlots && visible.length === 0;

  const nowMin = minutesInZone(now, tz);
  const nowTop = ((nowMin - START_HOUR * 60) / 60) * HOUR_PX;
  const gridHeight = (END_HOUR - START_HOUR) * HOUR_PX;

  return (
    <div className="space-y-6">
      <PageHeader
        title="Services Calendar"
        subtitle={`Click a green slot to start a booking.${tz ? ` Times are shown in ${tz}.` : ''}`}
        actions={
          <Button onClick={() => navigate('/bookings/new')}>
            <Plus className="h-4 w-4" /> New Booking
          </Button>
        }
      />

      <Card>
        <div className="flex flex-wrap items-center gap-2 border-b border-slate-100 px-5 py-3">
          <button
            onClick={() => setAnchorOverride(null)}
            className="rounded-lg border border-slate-300 px-3 py-1.5 text-sm font-medium hover:bg-slate-50"
          >
            Today
          </button>
          <button
            aria-label="Previous"
            onClick={() => setAnchorOverride(addDaysYmd(anchor, -step))}
            className="rounded-lg border border-slate-300 p-1.5 hover:bg-slate-50"
          >
            <ChevronLeft className="h-4 w-4" />
          </button>
          <button
            aria-label="Next"
            onClick={() => setAnchorOverride(addDaysYmd(anchor, step))}
            className="rounded-lg border border-slate-300 p-1.5 hover:bg-slate-50"
          >
            <ChevronRight className="h-4 w-4" />
          </button>
          <span className="ml-2 text-sm font-semibold text-slate-800">{rangeLabel}</span>
          {refreshing && (
            <span className="inline-flex items-center gap-1.5 text-xs text-slate-500" role="status">
              <Spinner className="h-3.5 w-3.5" /> Updating…
            </span>
          )}

          <div className="ml-auto flex items-center gap-2">
            <select
              value={staffFilter}
              onChange={(e) => setStaffFilter(e.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm"
            >
              <option value="">All Staff</option>
              {staff.map((st) => (
                <option key={st.id} value={st.id}>
                  {st.name}
                </option>
              ))}
            </select>
            <div className="inline-flex overflow-hidden rounded-lg border border-slate-300 text-sm">
              {(['week', 'day'] as const).map((m) => (
                <button
                  key={m}
                  onClick={() => {
                    setViewMode(m);
                    setAnchorOverride(m === 'week' && anchorOverride ? mondayOfYmd(anchorOverride) : null);
                  }}
                  className={cx('px-3 py-1.5 font-medium', viewMode === m ? 'bg-indigo-600 text-white' : 'text-slate-700')}
                >
                  {m === 'week' ? 'Week' : 'Day'}
                </button>
              ))}
            </div>
          </div>
        </div>

        {Boolean(loadError) && (
          <div className="border-b border-slate-100 px-5 py-3">
            <QueryError error={loadError} onRetry={retryLoad} message="Could not load the calendar." />
          </div>
        )}
        {showNoSlotsHint && (
          <div className="flex flex-wrap items-center gap-3 border-b border-slate-100 bg-slate-50 px-5 py-3 text-sm text-slate-600">
            <span>
              No open slots in this {viewMode}. Earlier times have passed, and no staff are scheduled to work on the
              remaining {viewMode === 'week' ? 'days' : 'hours'}.
            </span>
            <button
              onClick={() => setAnchorOverride(addDaysYmd(anchor, step))}
              className="font-medium text-indigo-600 hover:text-indigo-800"
            >
              Next {viewMode} →
            </button>
          </div>
        )}

        <div className="flex">
          <div className="w-48 shrink-0 space-y-6 border-r border-slate-100 p-4">
            <div>
              <div className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Services</div>
              <div className="space-y-1.5">
                {servicesQuery.isPending && <Spinner className="h-4 w-4" />}
                {services.map((s, i) => (
                  <label key={s.id} className="flex cursor-pointer items-center gap-2 text-sm text-slate-700">
                    <input
                      type="checkbox"
                      checked={!hiddenServices.has(s.id)}
                      onChange={() => toggleService(s.id)}
                      className="h-3.5 w-3.5 accent-indigo-600"
                    />
                    <span className={cx('h-2.5 w-2.5 rounded-sm', serviceColor(i).dot)} />
                    <span className="truncate">{s.name}</span>
                  </label>
                ))}
                {services.length > 0 && (
                  <button
                    onClick={() => setHiddenServices(new Set())}
                    className="pt-1 text-xs font-medium text-indigo-600 hover:text-indigo-800"
                  >
                    Show all
                  </button>
                )}
              </div>
            </div>
            <div>
              <div className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Legend</div>
              <div className="space-y-1.5" data-testid="calendar-legend">
                {(['available', 'booked', 'break', 'unavailable', 'closed', 'past'] as const).map((state) => (
                  <div key={state} className="flex items-center gap-2 text-xs text-slate-600">
                    <span className={cx('h-3 w-3 rounded-sm border', CELL_STYLES[state].swatch)} />
                    {CELL_STYLES[state].label}
                  </div>
                ))}
              </div>
            </div>
          </div>

          <div className="relative min-w-0 flex-1 overflow-x-auto" aria-busy={loadingGrid}>
            <LoadingOverlay show={loadingGrid} label="Loading calendar…" />
            <div
              className="grid"
              style={{ gridTemplateColumns: `56px repeat(${days.length}, minmax(${viewMode === 'week' ? 120 : 240}px, 1fr))` }}
            >
              <div className="border-b border-slate-100" />
              {days.map((ymd) => (
                <div key={ymd} className="border-b border-l border-slate-100 px-2 py-2 text-center">
                  <div className="text-[11px] uppercase text-slate-500">
                    {formatYmd(ymd, { month: undefined, day: undefined, year: undefined })}
                  </div>
                  <div
                    className={cx(
                      'mx-auto mt-0.5 flex h-7 w-7 items-center justify-center rounded-full text-sm font-semibold',
                      ymd === todayYmd ? 'bg-indigo-600 text-white' : 'text-slate-800'
                    )}
                  >
                    {Number(ymd.slice(8))}
                  </div>
                </div>
              ))}

              <div className="relative" style={{ height: gridHeight }}>
                {Array.from({ length: END_HOUR - START_HOUR }, (_, i) => (
                  <div key={i} className="absolute right-2 -translate-y-1/2 text-[10px] text-slate-400" style={{ top: i * HOUR_PX }}>
                    {i > 0 && formatTime(new Date(2000, 0, 1, START_HOUR + i))}
                  </div>
                ))}
              </div>

              {days.map((ymd) => {
                const dayBookings = visibleByDay.get(ymd) ?? [];
                return (
                  <div
                    key={ymd}
                    data-testid={`calendar-day-${ymd}`}
                    className="relative border-l border-slate-100"
                    style={{ height: gridHeight }}
                  >
                    {SLOT_STARTS.map((start, i) => {
                      const state = cellStates[ymd]?.[i] ?? 'closed';
                      const style = {
                        top: ((start - START_HOUR * 60) / 60) * HOUR_PX,
                        height: SLOT_PX,
                      };
                      const className = cx(
                        'absolute left-0 right-0 border-b',
                        start % 60 === 30 ? 'border-slate-200/70' : 'border-slate-100',
                        CELL_STYLES[state].bg
                      );
                      const title = `${minutesToClock(start)} · ${CELL_STYLES[state].label}`;
                      return state === 'available' ? (
                        <button
                          key={start}
                          type="button"
                          title={title}
                          data-state={state}
                          onClick={() => startBooking(ymd, start)}
                          className={cx(className, 'cursor-pointer')}
                          style={style}
                        />
                      ) : (
                        <div key={start} title={title} data-state={state} className={className} style={style} />
                      );
                    })}

                    {dayBookings.map((b) => {
                      const s = new Date(b.startAt);
                      const e = new Date(b.endAt);
                      const top = ((minutesInZone(s, tz) - START_HOUR * 60) / 60) * HOUR_PX;
                      const height = ((e.getTime() - s.getTime()) / 3_600_000) * HOUR_PX;
                      return (
                        <button
                          key={b.id}
                          onClick={() => navigate(`/bookings/${b.id}`)}
                          className={cx(
                            'absolute left-1 right-1 z-10 overflow-hidden rounded-md border px-2 py-1 text-left text-[11px] shadow-sm hover:brightness-95',
                            serviceColor(serviceIndex[b.serviceId] ?? 0).chip
                          )}
                          style={{ top: Math.max(top, 0), height: Math.max(height - 2, 22) }}
                        >
                          <div className="truncate font-semibold">{serviceName[b.serviceId] || 'Service'}</div>
                          <div className="truncate opacity-80">
                            {formatTime(s, tz)} · {b.petName || b.customerName}
                          </div>
                          <div className="truncate opacity-70">{staffName[b.staffId] || ''}</div>
                        </button>
                      );
                    })}

                    {ymd === todayYmd && nowTop >= 0 && nowTop <= gridHeight && (
                      <div className="pointer-events-none absolute left-0 right-0 z-20 flex items-center" style={{ top: nowTop }}>
                        <span className="-ml-1 h-2.5 w-2.5 rounded-full bg-rose-500" />
                        <span className="h-0.5 flex-1 bg-rose-500" />
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      </Card>
    </div>
  );
}
