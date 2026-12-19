export type UserRole = 'TENANT_ADMIN' | 'STAFF';
export type ResourceStatus = 'ACTIVE' | 'INACTIVE';
export type AvailabilityType = 'WORKING' | 'BREAK' | 'UNAVAILABLE';
export type BookingStatus = 'CONFIRMED' | 'CANCELLED';

export interface MeResponse {
  userId: string;
  tenantId: string;
  tenantName: string;
  timezone: string;
  email: string;
  fullName: string;
  role: UserRole;
}

export interface ServiceItem {
  id: string;
  tenantId: string;
  name: string;
  description?: string;
  category: string;
  durationMinutes: number;
  price: number;
  status: ResourceStatus;
  assignedStaffIds: string[];
}

export interface ServicePayload {
  name: string;
  description?: string;
  category: string;
  durationMinutes: number;
  price: number;
  status: ResourceStatus;
}

export interface StaffItem {
  id: string;
  tenantId: string;
  name: string;
  email?: string;
  status: ResourceStatus;
  assignedServiceIds: string[];
}

export interface StaffPayload {
  name: string;
  email?: string;
  status: ResourceStatus;
}

export interface AvailabilityWindow {
  id: string;
  staffId: string;
  dayOfWeek: number; // 1=Mon .. 7=Sun
  startTime: string; // HH:mm:ss
  endTime: string;
  type: AvailabilityType;
}

export interface AvailabilityWindowPayload {
  dayOfWeek: number;
  startTime: string;
  endTime: string;
  type: AvailabilityType;
}

/** A one-off window for a single date, added on top of that weekday's weekly windows. */
export interface AvailabilityOverride {
  id: string;
  staffId: string;
  date: string; // YYYY-MM-DD in tenant timezone
  startTime: string; // HH:mm:ss
  endTime: string;
  type: AvailabilityType;
}

export interface AvailabilityOverridePayload {
  date: string;
  startTime: string;
  endTime: string;
  type: AvailabilityType;
}

export interface BookingItem {
  id: string;
  tenantId: string;
  serviceId: string;
  staffId: string;
  startAt: string;
  endAt: string;
  status: BookingStatus;
  customerName: string;
  petName?: string;
  notes?: string;
}

export type SortDirection = 'ASC' | 'DESC';

export interface CursorPage<T> {
  items: T[];
  nextCursor: string | null;
  hasMore: boolean;
  /** Per-tab totals computed with the same search filters; keys are 'ALL' plus each status value. */
  counts: Record<string, number>;
}

interface CursorQuery<S extends string> {
  search?: string;
  sort?: S;
  direction?: SortDirection;
  cursor?: string;
  limit?: number;
}

export type ServiceSortField = 'NAME' | 'CATEGORY' | 'DURATION' | 'PRICE' | 'STATUS' | 'CREATED_AT';
export interface ServiceSearchParams extends CursorQuery<ServiceSortField> {
  status?: ResourceStatus;
  category?: string;
  staffId?: string;
}

export type StaffSortField = 'NAME' | 'EMAIL' | 'STATUS' | 'CREATED_AT';
export interface StaffSearchParams extends CursorQuery<StaffSortField> {
  status?: ResourceStatus;
}

export type BookingView = 'UPCOMING' | 'COMPLETED' | 'CANCELLED';
export type BookingSortField = 'START_AT' | 'CUSTOMER_NAME' | 'PET_NAME' | 'STATUS' | 'CREATED_AT';
export interface BookingSearchParams extends CursorQuery<BookingSortField> {
  status?: BookingView;
  serviceId?: string;
  staffId?: string;
  from?: string;
  to?: string;
}

export interface CreateBookingPayload {
  serviceId: string;
  staffId: string;
  startAt: string;
  customerName: string;
  petName?: string;
  notes?: string;
}
