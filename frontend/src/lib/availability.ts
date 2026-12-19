import type { AvailabilityOverride, AvailabilityWindow, BookingItem } from '../types/api';
import { clockToMinutes, isoDayOfWeekYmd, minutesInZone, ymdInZone } from './format';

export type StaffSlotState = 'free' | 'booked' | 'break' | 'unavailable' | 'off';
export type CellState = 'available' | 'booked' | 'break' | 'unavailable' | 'closed' | 'past';

export interface MinuteRange {
  start: number;
  end: number;
}

const overlaps = (a: MinuteRange, b: MinuteRange) => a.start < b.end && b.start < a.end;

/** Windows of one type on a weekday, as minute ranges in the tenant's local day. */
export function windowsOn(windows: AvailabilityWindow[], dayOfWeek: number, type: AvailabilityWindow['type']): MinuteRange[] {
  return windows
    .filter((w) => w.dayOfWeek === dayOfWeek && w.type === type)
    .map((w) => ({ start: clockToMinutes(w.startTime), end: clockToMinutes(w.endTime) }));
}

/**
 * Effective windows on one tenant date: that weekday's weekly windows plus the date's overrides.
 * Overrides are re-labelled with the weekday so they can be passed to {@link windowsOn} / {@link staffSlotState}.
 */
export function windowsForDate(
  weekly: AvailabilityWindow[],
  overrides: AvailabilityOverride[],
  ymd: string
): AvailabilityWindow[] {
  const dow = isoDayOfWeekYmd(ymd);
  return [
    ...weekly.filter((w) => w.dayOfWeek === dow),
    ...overrides.filter((o) => o.date === ymd).map((o) => ({ ...o, dayOfWeek: dow })),
  ];
}

/** Confirmed bookings clipped to a tenant calendar date, as minute ranges. */
export function bookingRangesOn(bookings: BookingItem[], ymd: string, timeZone?: string): MinuteRange[] {
  const out: MinuteRange[] = [];
  for (const b of bookings) {
    if (b.status !== 'CONFIRMED') continue;
    const s = new Date(b.startAt);
    const e = new Date(b.endAt);
    const sYmd = ymdInZone(s, timeZone);
    const eYmd = ymdInZone(e, timeZone);
    if (sYmd > ymd || eYmd < ymd) continue;
    const start = sYmd < ymd ? 0 : minutesInZone(s, timeZone);
    const end = eYmd > ymd ? 24 * 60 : minutesInZone(e, timeZone);
    if (end > start) out.push({ start, end });
  }
  return out;
}

export function staffSlotState(
  windows: AvailabilityWindow[],
  dayOfWeek: number,
  slot: MinuteRange,
  bookedRanges: MinuteRange[]
): StaffSlotState {
  const working = windowsOn(windows, dayOfWeek, 'WORKING').some((w) => w.start <= slot.start && w.end >= slot.end);
  if (!working) return 'off';
  if (bookedRanges.some((r) => overlaps(r, slot))) return 'booked';
  if (windowsOn(windows, dayOfWeek, 'BREAK').some((r) => overlaps(r, slot))) return 'break';
  if (windowsOn(windows, dayOfWeek, 'UNAVAILABLE').some((r) => overlaps(r, slot))) return 'unavailable';
  return 'free';
}

/** A slot is bookable if any relevant staff member is free; otherwise the most informative reason wins. */
export function combineStaffStates(states: StaffSlotState[]): Exclude<CellState, 'past'> {
  if (states.includes('free')) return 'available';
  if (states.includes('booked')) return 'booked';
  if (states.includes('break')) return 'break';
  if (states.includes('unavailable')) return 'unavailable';
  return 'closed';
}

export const CELL_STYLES: Record<CellState, { bg: string; label: string; swatch: string }> = {
  available: { bg: 'bg-emerald-50 hover:bg-emerald-100', label: 'Available', swatch: 'bg-emerald-100 border-emerald-300' },
  booked: { bg: 'bg-indigo-50/60', label: 'Fully booked', swatch: 'bg-indigo-100 border-indigo-300' },
  break: {
    bg: 'bg-[repeating-linear-gradient(45deg,#fef3c7_0,#fef3c7_4px,#fffbeb_4px,#fffbeb_8px)]',
    label: 'Break',
    swatch: 'bg-amber-100 border-amber-300',
  },
  unavailable: { bg: 'bg-rose-50', label: 'Unavailable', swatch: 'bg-rose-100 border-rose-300' },
  closed: { bg: 'bg-slate-200/60', label: 'Off hours', swatch: 'bg-slate-200 border-slate-300' },
  past: {
    bg: 'bg-[repeating-linear-gradient(135deg,#ffffff_0,#ffffff_5px,#f1f5f9_5px,#f1f5f9_10px)]',
    label: 'Past',
    swatch: 'bg-[repeating-linear-gradient(135deg,#ffffff_0,#ffffff_2px,#e2e8f0_2px,#e2e8f0_4px)] border-slate-200',
  },
};
