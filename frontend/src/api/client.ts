import { requiredEnv } from '../lib/env';
import type {
  AvailabilityOverride,
  AvailabilityOverridePayload,
  AvailabilityWindow,
  AvailabilityWindowPayload,
  BookingItem,
  BookingSearchParams,
  CreateBookingPayload,
  CursorPage,
  MeResponse,
  ServiceItem,
  ServicePayload,
  ServiceSearchParams,
  StaffItem,
  StaffPayload,
  StaffSearchParams,
} from '../types/api';

const BASE_URL = requiredEnv('VITE_API_BASE_URL', import.meta.env.VITE_API_BASE_URL, 'http://localhost:7657');

export const LOGIN_URL = `${BASE_URL}/oauth2/authorization/okta`;
export const LOGOUT_URL = `${BASE_URL}/logout`;

export class ApiError extends Error {
  readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

let signInRedirectStarted = false;

export function redirectToSignIn() {
  if (signInRedirectStarted) return;
  signInRedirectStarted = true;
  window.location.assign(LOGIN_URL);
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (init.body != null) {
    headers.set('Content-Type', 'application/json');
  }
  headers.set('X-Correlation-Id', crypto.randomUUID());

  const res = await fetch(`${BASE_URL}${path}`, {
    ...init,
    headers,
    credentials: 'include',
  });
  if (res.status === 401) {
    if (path !== '/api/me') {
      redirectToSignIn();
    }
    throw new ApiError('Your session has expired. Please sign in again.', res.status);
  }
  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const problem = await res.json();
      message = problem.detail || problem.title || message;
    } catch {
      // ignore non-JSON body
    }
    throw new ApiError(message, res.status);
  }
  if (res.status === 204) {
    return undefined as T;
  }
  return res.json() as Promise<T>;
}

function toQueryString(params: object): string {
  const query = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      query.set(key, String(value));
    }
  }
  return query.toString();
}

export const api = {
  getMe: () => request<MeResponse>('/api/me'),

  listServices: () => request<ServiceItem[]>('/api/services'),
  searchServices: (params: ServiceSearchParams) =>
    request<CursorPage<ServiceItem>>(`/api/services/search?${toQueryString(params)}`),
  getService: (id: string) => request<ServiceItem>(`/api/services/${id}`),
  createService: (body: ServicePayload) =>
    request<ServiceItem>('/api/services', { method: 'POST', body: JSON.stringify(body) }),
  updateService: (id: string, body: ServicePayload) =>
    request<ServiceItem>(`/api/services/${id}`, { method: 'PUT', body: JSON.stringify(body) }),
  deactivateService: (id: string) =>
    request<void>(`/api/services/${id}`, { method: 'DELETE' }),
  assignStaff: (serviceId: string, staffId: string) =>
    request<void>(`/api/services/${serviceId}/staff/${staffId}`, { method: 'POST' }),
  unassignStaff: (serviceId: string, staffId: string) =>
    request<void>(`/api/services/${serviceId}/staff/${staffId}`, { method: 'DELETE' }),

  listStaff: () => request<StaffItem[]>('/api/staff'),
  searchStaff: (params: StaffSearchParams) =>
    request<CursorPage<StaffItem>>(`/api/staff/search?${toQueryString(params)}`),
  getStaff: (id: string) => request<StaffItem>(`/api/staff/${id}`),
  createStaff: (body: StaffPayload) =>
    request<StaffItem>('/api/staff', { method: 'POST', body: JSON.stringify(body) }),
  updateStaff: (id: string, body: StaffPayload) =>
    request<StaffItem>(`/api/staff/${id}`, { method: 'PUT', body: JSON.stringify(body) }),

  getStaffAvailability: (staffId: string) =>
    request<AvailabilityWindow[]>(`/api/staff/${staffId}/availability`),
  addStaffAvailability: (staffId: string, body: AvailabilityWindowPayload) =>
    request<AvailabilityWindow>(`/api/staff/${staffId}/availability`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  deleteStaffAvailability: (staffId: string, windowId: string) =>
    request<void>(`/api/staff/${staffId}/availability/${windowId}`, { method: 'DELETE' }),
  getStaffOverrides: (staffId: string, from: string, to: string) =>
    request<AvailabilityOverride[]>(`/api/staff/${staffId}/availability/overrides?${toQueryString({ from, to })}`),
  addStaffOverride: (staffId: string, body: AvailabilityOverridePayload) =>
    request<AvailabilityOverride>(`/api/staff/${staffId}/availability/overrides`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  deleteStaffOverride: (staffId: string, overrideId: string) =>
    request<void>(`/api/staff/${staffId}/availability/overrides/${overrideId}`, { method: 'DELETE' }),

  getAvailableStaff: (serviceId: string, startAt: string) =>
    request<StaffItem[]>(
      `/api/services/${serviceId}/available-staff?startAt=${encodeURIComponent(startAt)}`
    ),

  listBookings: (from: string, to: string, serviceId?: string, staffId?: string) => {
    const params = new URLSearchParams({ from, to });
    if (serviceId) params.set('serviceId', serviceId);
    if (staffId) params.set('staffId', staffId);
    return request<BookingItem[]>(`/api/bookings?${params.toString()}`);
  },
  searchBookings: (params: BookingSearchParams) =>
    request<CursorPage<BookingItem>>(`/api/bookings/search?${toQueryString(params)}`),
  getBooking: (id: string) => request<BookingItem>(`/api/bookings/${id}`),
  /** Retries of the same booking attempt must reuse `idempotencyKey` so the server returns the original booking. */
  createBooking: (body: CreateBookingPayload, idempotencyKey: string) =>
    request<BookingItem>('/api/bookings', {
      method: 'POST',
      headers: { 'Idempotency-Key': idempotencyKey },
      body: JSON.stringify(body),
    }),
  cancelBooking: (id: string) =>
    request<BookingItem>(`/api/bookings/${id}/cancel`, { method: 'POST' }),
};
