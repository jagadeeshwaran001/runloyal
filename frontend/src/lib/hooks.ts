import { useQueries, useQuery } from '@tanstack/react-query';
import type { UseQueryResult } from '@tanstack/react-query';
import { useCallback, useEffect, useState } from 'react';
import { api } from '../api/client';
import type { AvailabilityOverride, AvailabilityWindow, SortDirection } from '../types/api';

export function useMe() {
  return useQuery({ queryKey: ['me'], queryFn: api.getMe, staleTime: 5 * 60_000 });
}

/** UI-only gate; the backend enforces the same role on every admin endpoint. */
export function useIsAdmin(): boolean {
  return useMe().data?.role === 'TENANT_ADMIN';
}

export function useNow(refreshMs = 60_000): Date {
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    const id = setInterval(() => setNow(new Date()), refreshMs);
    return () => clearInterval(id);
  }, [refreshMs]);
  return now;
}

export interface StaffMapResult<T> {
  byStaff: Record<string, T[]>;
  isLoading: boolean;
  error: unknown;
  refetch: () => void;
}

/**
 * Stable `combine` for per-staff useQueries. useQueries memoizes the combined value (and structurally
 * shares it) only while this function keeps its identity, so it must depend on ids by value.
 */
function useCombineByStaff<T>(staffIds: string[], enabled: boolean) {
  const idsKey = staffIds.join(',');
  return useCallback(
    (results: Array<UseQueryResult<T[]>>): StaffMapResult<T> => {
      const ids = idsKey ? idsKey.split(',') : [];
      const byStaff: Record<string, T[]> = {};
      ids.forEach((id, i) => {
        byStaff[id] = results[i]?.data ?? [];
      });
      return {
        byStaff,
        isLoading: enabled && results.some((r) => r.isPending),
        error: results.find((r) => r.error)?.error ?? null,
        refetch: () => results.forEach((r) => r.error && r.refetch()),
      };
    },
    [idsKey, enabled]
  );
}

/** Weekly availability windows for several staff members, keyed by staff id. */
export function useStaffAvailabilityMap(staffIds: string[]): StaffMapResult<AvailabilityWindow> {
  return useQueries({
    queries: staffIds.map((id) => ({
      queryKey: ['staff-availability', id],
      queryFn: () => api.getStaffAvailability(id),
      staleTime: 60_000,
    })),
    combine: useCombineByStaff<AvailabilityWindow>(staffIds, true),
  });
}

/** Date-specific overrides between two tenant-local dates (inclusive) for several staff members. */
export function useStaffOverridesMap(
  staffIds: string[],
  from: string,
  to: string,
  enabled = true
): StaffMapResult<AvailabilityOverride> {
  return useQueries({
    queries: staffIds.map((id) => ({
      queryKey: ['staff-overrides', id, from, to],
      queryFn: () => api.getStaffOverrides(id, from, to),
      enabled,
      staleTime: 60_000,
    })),
    combine: useCombineByStaff<AvailabilityOverride>(staffIds, enabled),
  });
}

export function useDebouncedValue<T>(value: T, delayMs = 300): T {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const id = setTimeout(() => setDebounced(value), delayMs);
    return () => clearTimeout(id);
  }, [value, delayMs]);
  return debounced;
}

export interface SortState<F extends string> {
  field: F;
  direction: SortDirection;
}

/**
 * Column sort state. Clicking the active column flips direction; clicking a new column
 * starts with that column's preferred direction (e.g. newest-first for dates).
 */
export function useSort<F extends string>(initial: SortState<F>, preferredDirection: Partial<Record<F, SortDirection>> = {}) {
  const [sort, setSort] = useState<SortState<F>>(initial);
  const toggle = (field: F) =>
    setSort((current) =>
      current.field === field
        ? { field, direction: current.direction === 'ASC' ? 'DESC' : 'ASC' }
        : { field, direction: preferredDirection[field] ?? 'ASC' }
    );
  return { sort, toggle };
}

/**
 * Keeps the stack of cursors visited so far, so keyset pagination can step back as well as forward.
 * The stack resets to the first page whenever `resetKey` changes (filters, search, or sort).
 */
export function useCursorPagination(resetKey: string) {
  const [state, setState] = useState<{ key: string; cursors: Array<string | undefined> }>({
    key: resetKey,
    cursors: [undefined],
  });

  let cursors = state.cursors;
  if (state.key !== resetKey) {
    cursors = [undefined];
    setState({ key: resetKey, cursors });
  }

  const pageIndex = cursors.length - 1;
  return {
    cursor: cursors[pageIndex],
    pageIndex,
    next: (nextCursor: string) => setState((s) => ({ ...s, cursors: [...s.cursors, nextCursor] })),
    prev: () => setState((s) => ({ ...s, cursors: s.cursors.length > 1 ? s.cursors.slice(0, -1) : s.cursors })),
  };
}
