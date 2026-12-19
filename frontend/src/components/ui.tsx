import {
  AlertTriangle,
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  ChevronLeft,
  ChevronRight,
  ChevronsUpDown,
  Loader2,
  RotateCw,
  Search,
  X,
} from 'lucide-react';
import { useEffect, useId, useRef } from 'react';
import type { ButtonHTMLAttributes, KeyboardEvent, ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { initials } from '../lib/format';
import type { SortState } from '../lib/hooks';

export function cx(...classes: Array<string | false | null | undefined>): string {
  return classes.filter(Boolean).join(' ');
}

export function PageHeader({ title, subtitle, actions }: { title: string; subtitle?: string; actions?: ReactNode }) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h2 className="text-xl font-semibold text-slate-900">{title}</h2>
        {subtitle && <p className="mt-0.5 text-sm text-slate-500">{subtitle}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  );
}

export function BackLink({ to, label }: { to: string; label: string }) {
  return (
    <Link to={to} className="inline-flex items-center gap-1.5 text-sm font-medium text-indigo-600 hover:text-indigo-800">
      <ArrowLeft className="h-4 w-4" /> {label}
    </Link>
  );
}

export function Card({ children, className }: { children: ReactNode; className?: string }) {
  return <div className={cx('rounded-xl border border-slate-200 bg-white shadow-sm', className)}>{children}</div>;
}

export function CardHeader({ title, actions }: { title: ReactNode; actions?: ReactNode }) {
  return (
    <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-5 py-3.5">
      <h3 className="text-sm font-semibold text-slate-900">{title}</h3>
      {actions}
    </div>
  );
}

type ButtonVariant = 'primary' | 'secondary' | 'danger' | 'ghost' | 'success-outline' | 'danger-outline';

const BUTTON_VARIANTS: Record<ButtonVariant, string> = {
  primary: 'bg-indigo-600 text-white hover:bg-indigo-700 shadow-sm',
  secondary: 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-50',
  danger: 'bg-rose-600 text-white hover:bg-rose-700',
  ghost: 'text-slate-600 hover:bg-slate-100',
  'success-outline': 'border border-emerald-300 bg-white text-emerald-700 hover:bg-emerald-50',
  'danger-outline': 'border border-rose-300 bg-white text-rose-600 hover:bg-rose-50',
};

export function Button({
  variant = 'primary',
  loading = false,
  className,
  disabled,
  children,
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: ButtonVariant; loading?: boolean }) {
  return (
    <button
      {...props}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={cx(
        'inline-flex items-center justify-center gap-1.5 rounded-lg px-3.5 py-2 text-sm font-medium transition disabled:cursor-not-allowed disabled:opacity-50',
        BUTTON_VARIANTS[variant],
        className
      )}
    >
      {loading && <Spinner className="h-4 w-4" />}
      {children}
    </button>
  );
}

export function Spinner({ className }: { className?: string }) {
  return <Loader2 aria-hidden className={cx('animate-spin text-indigo-600', className ?? 'h-5 w-5')} />;
}

/** Centered spinner for a card body or page section that has nothing to show yet. */
export function LoadingState({ label = 'Loading…', className }: { label?: string; className?: string }) {
  return (
    <div role="status" className={cx('flex items-center justify-center gap-2 py-10 text-sm text-slate-500', className)}>
      <Spinner />
      {label}
    </div>
  );
}

/** Covers a positioned parent while its content is being (re)loaded, blocking clicks on stale data. */
export function LoadingOverlay({ show, label = 'Loading…' }: { show: boolean; label?: string }) {
  if (!show) return null;
  return (
    <div role="status" className="absolute inset-0 z-30 flex items-start justify-center bg-white/60 pt-24 backdrop-blur-[1px]">
      <div className="flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-600 shadow-md">
        <Spinner className="h-4 w-4" />
        {label}
      </div>
    </div>
  );
}

export function LoadingRow({ colSpan, label = 'Loading…' }: { colSpan: number; label?: string }) {
  return (
    <tr>
      <td colSpan={colSpan}>
        <LoadingState label={label} />
      </td>
    </tr>
  );
}

/** Error banner for a failed query, with an optional retry action. */
export function QueryError({
  error,
  onRetry,
  message = 'Could not load data.',
  className,
}: {
  error: unknown;
  onRetry?: () => void;
  message?: string;
  className?: string;
}) {
  if (!error) return null;
  return (
    <div
      role="alert"
      className={cx('flex items-center gap-3 rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700', className)}
    >
      <AlertTriangle className="h-4 w-4 shrink-0" />
      <span className="min-w-0 flex-1">
        {message} <span className="text-rose-600/80">{(error as Error).message}</span>
      </span>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="inline-flex items-center gap-1 rounded-md border border-rose-300 bg-white px-2.5 py-1 text-xs font-medium text-rose-700 hover:bg-rose-100"
        >
          <RotateCw className="h-3.5 w-3.5" /> Retry
        </button>
      )}
    </div>
  );
}

export function ErrorRow({ colSpan, error, onRetry }: { colSpan: number; error: unknown; onRetry?: () => void }) {
  return (
    <tr>
      <td colSpan={colSpan} className="px-5 py-6">
        <QueryError error={error} onRetry={onRetry} />
      </td>
    </tr>
  );
}

const BADGE_TONES: Record<string, string> = {
  ACTIVE: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  CONFIRMED: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  COMPLETED: 'bg-sky-50 text-sky-700 ring-sky-200',
  INACTIVE: 'bg-rose-50 text-rose-600 ring-rose-200',
  CANCELLED: 'bg-rose-50 text-rose-600 ring-rose-200',
  WORKING: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
  BREAK: 'bg-amber-50 text-amber-700 ring-amber-200',
  UNAVAILABLE: 'bg-slate-100 text-slate-600 ring-slate-200',
  OFF: 'bg-slate-100 text-slate-600 ring-slate-200',
};

export function StatusBadge({ status }: { status: string }) {
  const label = status.charAt(0) + status.slice(1).toLowerCase();
  return (
    <span
      className={cx(
        'inline-flex items-center rounded-md px-2 py-0.5 text-xs font-medium ring-1 ring-inset',
        BADGE_TONES[status] || 'bg-slate-100 text-slate-600 ring-slate-200'
      )}
    >
      {label}
    </span>
  );
}

export function Tabs<T extends string>({
  tabs,
  value,
  onChange,
}: {
  tabs: Array<{ value: T; label: string; count?: number }>;
  value: T;
  onChange: (value: T) => void;
}) {
  return (
    <div className="flex gap-1 border-b border-slate-200 px-5">
      {tabs.map((t) => (
        <button
          key={t.value}
          onClick={() => onChange(t.value)}
          className={cx(
            '-mb-px border-b-2 px-3 py-2.5 text-sm font-medium transition',
            value === t.value
              ? 'border-indigo-600 text-indigo-700'
              : 'border-transparent text-slate-500 hover:text-slate-800'
          )}
        >
          {t.label}
          {t.count !== undefined && <span className="ml-1 text-xs text-slate-400">({t.count})</span>}
        </button>
      ))}
    </div>
  );
}

export function SearchInput({
  value,
  onChange,
  placeholder,
}: {
  value: string;
  onChange: (value: string) => void;
  placeholder: string;
}) {
  return (
    <div className="relative w-full max-w-sm">
      <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
      <input
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        className="w-full rounded-lg border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-100"
      />
    </div>
  );
}

const AVATAR_TONES = [
  'bg-indigo-100 text-indigo-700',
  'bg-emerald-100 text-emerald-700',
  'bg-amber-100 text-amber-700',
  'bg-rose-100 text-rose-700',
  'bg-sky-100 text-sky-700',
  'bg-violet-100 text-violet-700',
];

export function Avatar({ name, size = 'md' }: { name: string; size?: 'sm' | 'md' | 'lg' }) {
  const tone = AVATAR_TONES[[...name].reduce((a, c) => a + c.charCodeAt(0), 0) % AVATAR_TONES.length];
  const dims = size === 'lg' ? 'h-20 w-20 text-2xl' : size === 'sm' ? 'h-7 w-7 text-xs' : 'h-9 w-9 text-sm';
  return (
    <span className={cx('inline-flex shrink-0 items-center justify-center rounded-full font-semibold', tone, dims)}>
      {initials(name) || '?'}
    </span>
  );
}

export function Field({ label, required, children }: { label: string; required?: boolean; children: ReactNode }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-xs font-medium text-slate-700">
        {label}
        {required && <span className="text-rose-500"> *</span>}
      </span>
      {children}
    </label>
  );
}

export const inputClass =
  'w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-100';

export function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const titleId = useId();
  const dialogRef = useRef<HTMLDivElement>(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;

  useEffect(() => {
    const previouslyFocused = document.activeElement as HTMLElement | null;
    const dialog = dialogRef.current;
    const firstField = dialog?.querySelector<HTMLElement>('input, select, textarea');
    (firstField ?? dialog)?.focus();

    const onKeyDown = (e: globalThis.KeyboardEvent) => {
      if (e.key === 'Escape') onCloseRef.current();
    };
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      previouslyFocused?.focus?.();
    };
  }, []);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        className="w-full max-w-md rounded-xl bg-white shadow-xl focus:outline-none"
      >
        <div className="flex items-center justify-between border-b border-slate-100 px-5 py-4">
          <h3 id={titleId} className="text-base font-semibold text-slate-900">
            {title}
          </h3>
          <button type="button" onClick={onClose} aria-label="Close" className="text-slate-400 hover:text-slate-600">
            <X className="h-5 w-5" />
          </button>
        </div>
        <div className="p-5">{children}</div>
      </div>
    </div>
  );
}

export function ErrorNote({ error }: { error: unknown }) {
  if (!error) return null;
  return <div className="rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700">{(error as Error).message}</div>;
}

export const clickableRowClass =
  'cursor-pointer hover:bg-slate-50 focus-visible:bg-slate-50 focus-visible:outline focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-indigo-500';

/** Makes a table row behave like a link for mouse and keyboard users. */
export function clickableRowProps(onActivate: () => void) {
  return {
    role: 'link',
    tabIndex: 0,
    onClick: onActivate,
    onKeyDown: (e: KeyboardEvent<HTMLElement>) => {
      if (e.key === 'Enter' && e.target === e.currentTarget) {
        e.preventDefault();
        onActivate();
      }
    },
  };
}

export function EmptyRow({ colSpan, message }: { colSpan: number; message: string }) {
  return (
    <tr>
      <td colSpan={colSpan} className="px-5 py-10 text-center text-sm text-slate-400">
        {message}
      </td>
    </tr>
  );
}

export const thClass = 'px-5 py-3 text-left text-xs font-medium uppercase tracking-wide text-slate-500';
export const tdClass = 'px-5 py-3 text-sm';

export function SortableHeader<F extends string>({
  label,
  field,
  sort,
  onSort,
}: {
  label: string;
  field: F;
  sort: SortState<F>;
  onSort: (field: F) => void;
}) {
  const active = sort.field === field;
  const Icon = !active ? ChevronsUpDown : sort.direction === 'ASC' ? ArrowUp : ArrowDown;
  return (
    <th className={thClass} aria-sort={active ? (sort.direction === 'ASC' ? 'ascending' : 'descending') : 'none'}>
      <button
        type="button"
        onClick={() => onSort(field)}
        className={cx(
          'inline-flex items-center gap-1 uppercase tracking-wide transition hover:text-slate-800',
          active && 'text-slate-800'
        )}
      >
        {label}
        <Icon className={cx('h-3.5 w-3.5', !active && 'text-slate-300')} />
      </button>
    </th>
  );
}

export function FilterSelect({
  value,
  onChange,
  placeholder,
  options,
}: {
  value: string;
  onChange: (value: string) => void;
  placeholder: string;
  options: Array<{ value: string; label: string }>;
}) {
  return (
    <select value={value} onChange={(e) => onChange(e.target.value)} className={cx(inputClass, 'w-auto min-w-[10rem]')}>
      <option value="">{placeholder}</option>
      {options.map((o) => (
        <option key={o.value} value={o.value}>
          {o.label}
        </option>
      ))}
    </select>
  );
}

export function CursorPager({
  pageIndex,
  pageSize,
  itemCount,
  total,
  hasMore,
  noun,
  onPrev,
  onNext,
}: {
  pageIndex: number;
  pageSize: number;
  itemCount: number;
  total?: number;
  hasMore: boolean;
  noun: string;
  onPrev: () => void;
  onNext: () => void;
}) {
  const first = itemCount === 0 ? 0 : pageIndex * pageSize + 1;
  const last = pageIndex * pageSize + itemCount;
  const navClass =
    'inline-flex h-7 items-center gap-1 rounded-md border border-slate-300 px-2 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40';
  return (
    <div className="flex items-center justify-between border-t border-slate-100 px-5 py-3 text-xs text-slate-500">
      <span>
        Showing {first} to {last}
        {total !== undefined && ` of ${total}`} {noun}
      </span>
      {(pageIndex > 0 || hasMore) && (
        <div className="flex gap-1">
          <button type="button" className={navClass} disabled={pageIndex === 0} onClick={onPrev}>
            <ChevronLeft className="h-3.5 w-3.5" /> Previous
          </button>
          <button type="button" className={navClass} disabled={!hasMore} onClick={onNext}>
            Next <ChevronRight className="h-3.5 w-3.5" />
          </button>
        </div>
      )}
    </div>
  );
}

export function DetailRow({ icon, label, children }: { icon?: ReactNode; label: string; children: ReactNode }) {
  return (
    <div className="flex items-start gap-3 py-2.5 text-sm">
      {icon && <span className="mt-0.5 text-slate-400">{icon}</span>}
      <span className="w-28 shrink-0 text-slate-500">{label}</span>
      <span className="font-medium text-slate-900">{children}</span>
    </div>
  );
}
