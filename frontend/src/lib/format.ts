import type { BookingItem } from '../types/api';

export const DAYS_OF_WEEK = [
  { num: 1, label: 'Monday', short: 'Mon' },
  { num: 2, label: 'Tuesday', short: 'Tue' },
  { num: 3, label: 'Wednesday', short: 'Wed' },
  { num: 4, label: 'Thursday', short: 'Thu' },
  { num: 5, label: 'Friday', short: 'Fri' },
  { num: 6, label: 'Saturday', short: 'Sat' },
  { num: 7, label: 'Sunday', short: 'Sun' },
];

const formatterCache = new Map<string, Intl.DateTimeFormat>();

/** Intl.DateTimeFormat construction is expensive; reuse one instance per locale + options. */
function dateTimeFormat(locale: string | undefined, options: Intl.DateTimeFormatOptions): Intl.DateTimeFormat {
  const key = `${locale ?? ''}|${JSON.stringify(options)}`;
  let formatter = formatterCache.get(key);
  if (!formatter) {
    formatter = new Intl.DateTimeFormat(locale, options);
    formatterCache.set(key, formatter);
  }
  return formatter;
}

export function formatTime(value: string | Date, timeZone?: string): string {
  const d = typeof value === 'string' ? new Date(value) : value;
  return dateTimeFormat(undefined, { hour: '2-digit', minute: '2-digit', ...(timeZone ? { timeZone } : {}) }).format(d);
}

export function zonedTimeToDate(dateStr: string, hour: number, minute: number, timeZone?: string): Date {
  const [y, m, d] = dateStr.split('-').map(Number);
  if (!timeZone) {
    return new Date(y, m - 1, d, hour, minute, 0, 0);
  }
  const targetUtcMs = Date.UTC(y, m - 1, d, hour, minute, 0, 0);
  let guess = new Date(targetUtcMs);
  const formatter = dateTimeFormat('en-US', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  });
  for (let i = 0; i < 2; i++) {
    const parts = formatter.formatToParts(guess);
    const get = (type: string) => Number(parts.find((p) => p.type === type)?.value ?? 0);
    const asUtcMs = Date.UTC(get('year'), get('month') - 1, get('day'), get('hour'), get('minute'), get('second'));
    const diff = targetUtcMs - asUtcMs;
    if (diff === 0) break;
    guess = new Date(guess.getTime() + diff);
  }
  return guess;
}

export function formatHHMMInZone(d: Date, timeZone?: string): string {
  if (!timeZone) {
    return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
  }
  const parts = dateTimeFormat('en-US', {
    timeZone,
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(d);
  const h = parts.find((p) => p.type === 'hour')?.value ?? '00';
  const m = parts.find((p) => p.type === 'minute')?.value ?? '00';
  return `${h}:${m}`;
}

/** Calendar date (YYYY-MM-DD) of an instant as observed in the given IANA zone. */
export function ymdInZone(d: Date, timeZone?: string): string {
  const parts = dateTimeFormat('en-US', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(d);
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? '';
  return `${get('year')}-${get('month')}-${get('day')}`;
}

/** Minutes since local midnight of an instant as observed in the given IANA zone. */
export function minutesInZone(d: Date, timeZone?: string): number {
  return clockToMinutes(formatHHMMInZone(d, timeZone));
}

export function clockToMinutes(hhmm: string): number {
  const [h, m] = hhmm.split(':').map(Number);
  return h * 60 + m;
}

export function minutesToClock(mins: number): string {
  return `${String(Math.floor(mins / 60)).padStart(2, '0')}:${String(mins % 60).padStart(2, '0')}`;
}

export function addDaysYmd(ymd: string, days: number): string {
  const [y, m, d] = ymd.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d + days)).toISOString().slice(0, 10);
}

/** Backend dayOfWeek (1=Mon..7=Sun) of a calendar date. */
export function isoDayOfWeekYmd(ymd: string): number {
  const [y, m, d] = ymd.split('-').map(Number);
  const day = new Date(Date.UTC(y, m - 1, d)).getUTCDay();
  return day === 0 ? 7 : day;
}

export function mondayOfYmd(ymd: string): string {
  return addDaysYmd(ymd, 1 - isoDayOfWeekYmd(ymd));
}

/** Formats a calendar date without shifting it through the browser's zone. */
export function formatYmd(ymd: string, opts: Intl.DateTimeFormatOptions = {}): string {
  const [y, m, d] = ymd.split('-').map(Number);
  return dateTimeFormat(undefined, {
    weekday: 'short',
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    ...opts,
    timeZone: 'UTC',
  }).format(new Date(Date.UTC(y, m - 1, d, 12)));
}

export function formatClock(hhmmss: string): string {
  const [h, m] = hhmmss.split(':').map(Number);
  const d = new Date();
  d.setHours(h, m, 0, 0);
  return formatTime(d);
}

export function formatDate(value: string | Date, opts: Intl.DateTimeFormatOptions = {}): string {
  const d = typeof value === 'string' ? new Date(value) : value;
  return dateTimeFormat(undefined, { weekday: 'short', month: 'short', day: 'numeric', year: 'numeric', ...opts }).format(d);
}

export function formatMoney(value: number): string {
  return new Intl.NumberFormat(undefined, { style: 'currency', currency: 'USD' }).format(value);
}

export function bookingCode(id: string): string {
  return `BK-${id.replace(/-/g, '').slice(0, 8).toUpperCase()}`;
}

export function initials(name: string): string {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]!.toUpperCase())
    .join('');
}

export type BookingDisplayStatus = 'CONFIRMED' | 'COMPLETED' | 'CANCELLED';

export function bookingDisplayStatus(b: BookingItem, now = new Date()): BookingDisplayStatus {
  if (b.status === 'CANCELLED') return 'CANCELLED';
  return new Date(b.endAt) < now ? 'COMPLETED' : 'CONFIRMED';
}

const SERVICE_PALETTE = [
  { chip: 'bg-indigo-100 text-indigo-800 border-indigo-200', dot: 'bg-indigo-500' },
  { chip: 'bg-emerald-100 text-emerald-800 border-emerald-200', dot: 'bg-emerald-500' },
  { chip: 'bg-sky-100 text-sky-800 border-sky-200', dot: 'bg-sky-500' },
  { chip: 'bg-amber-100 text-amber-800 border-amber-200', dot: 'bg-amber-500' },
  { chip: 'bg-rose-100 text-rose-800 border-rose-200', dot: 'bg-rose-500' },
  { chip: 'bg-violet-100 text-violet-800 border-violet-200', dot: 'bg-violet-500' },
  { chip: 'bg-teal-100 text-teal-800 border-teal-200', dot: 'bg-teal-500' },
];

export function serviceColor(index: number) {
  return SERVICE_PALETTE[((index % SERVICE_PALETTE.length) + SERVICE_PALETTE.length) % SERVICE_PALETTE.length];
}
