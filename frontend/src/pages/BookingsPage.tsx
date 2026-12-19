import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Eye, Plus } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import {
  Button,
  Card,
  clickableRowClass,
  clickableRowProps,
  CursorPager,
  EmptyRow,
  ErrorRow,
  FilterSelect,
  LoadingOverlay,
  LoadingRow,
  PageHeader,
  SearchInput,
  SortableHeader,
  StatusBadge,
  Tabs,
  tdClass,
  thClass,
} from '../components/ui';
import { addDaysYmd, bookingCode, bookingDisplayStatus, formatDate, formatTime, ymdInZone, zonedTimeToDate } from '../lib/format';
import { useCursorPagination, useDebouncedValue, useMe, useSort } from '../lib/hooks';
import type { BookingSearchParams, BookingSortField, BookingView } from '../types/api';

type Filter = 'ALL' | BookingView;

const PAGE_SIZE = 15;

export function BookingsPage() {
  const navigate = useNavigate();
  const [urlParams] = useSearchParams();
  const [filter, setFilter] = useState<Filter>('ALL');
  const [search, setSearch] = useState('');
  const [serviceId, setServiceId] = useState(() => urlParams.get('serviceId') ?? '');
  const [staffId, setStaffId] = useState(() => urlParams.get('staffId') ?? '');
  const debouncedSearch = useDebouncedValue(search.trim());
  const { sort, toggle: toggleSort } = useSort<BookingSortField>(
    { field: 'START_AT', direction: 'DESC' },
    { START_AT: 'DESC', CREATED_AT: 'DESC' }
  );
  const pager = useCursorPagination(JSON.stringify([filter, debouncedSearch, serviceId, staffId, sort]));

  const { data: me } = useMe();
  const tz = me?.timezone;
  const { from, to } = useMemo(() => {
    const todayYmd = ymdInZone(new Date(), tz);
    return {
      from: zonedTimeToDate(addDaysYmd(todayYmd, -90), 0, 0, tz).toISOString(),
      to: zonedTimeToDate(addDaysYmd(todayYmd, 90), 0, 0, tz).toISOString(),
    };
  }, [tz]);

  const params: BookingSearchParams = {
    search: debouncedSearch,
    status: filter === 'ALL' ? undefined : filter,
    serviceId: serviceId || undefined,
    staffId: staffId || undefined,
    from,
    to,
    sort: sort.field,
    direction: sort.direction,
    cursor: pager.cursor,
    limit: PAGE_SIZE,
  };
  const {
    data,
    isLoading: bookingsLoading,
    isPlaceholderData,
    isFetching,
    error,
    refetch,
  } = useQuery({
    queryKey: ['bookings', 'search', params],
    queryFn: () => api.searchBookings(params),
    placeholderData: keepPreviousData,
    enabled: Boolean(me),
  });
  const isLoading = bookingsLoading || !me;
  const bookings = data?.items ?? [];
  const counts = data?.counts ?? {};

  const { data: services = [] } = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const { data: staff = [] } = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });
  const serviceName = Object.fromEntries(services.map((s) => [s.id, s.name]));
  const staffName = Object.fromEntries(staff.map((s) => [s.id, s.name]));

  return (
    <div className="space-y-6">
      <PageHeader
        title="Bookings"
        subtitle="Bookings from the last 90 days and the next 90 days."
        actions={
          <Button onClick={() => navigate('/bookings/new')}>
            <Plus className="h-4 w-4" /> New Booking
          </Button>
        }
      />

      <Card>
        <div className="flex flex-wrap items-center gap-3 px-5 pt-4">
          <SearchInput value={search} onChange={setSearch} placeholder="Search bookings..." />
          <FilterSelect
            value={serviceId}
            onChange={setServiceId}
            placeholder="All services"
            options={services.map((s) => ({ value: s.id, label: s.name }))}
          />
          <FilterSelect
            value={staffId}
            onChange={setStaffId}
            placeholder="All staff"
            options={staff.map((s) => ({ value: s.id, label: s.name }))}
          />
        </div>
        <div className="mt-3">
          <Tabs<Filter>
            value={filter}
            onChange={setFilter}
            tabs={[
              { value: 'ALL', label: 'All', count: counts.ALL },
              { value: 'UPCOMING', label: 'Upcoming', count: counts.UPCOMING },
              { value: 'COMPLETED', label: 'Completed', count: counts.COMPLETED },
              { value: 'CANCELLED', label: 'Cancelled', count: counts.CANCELLED },
            ]}
          />
        </div>
        <div className="relative overflow-x-auto" aria-busy={isFetching}>
          <LoadingOverlay show={isPlaceholderData && isFetching} />
          <table className="w-full">
            <thead className="bg-slate-50">
              <tr>
                <th className={thClass}>Booking ID</th>
                <SortableHeader label="Date & Time" field="START_AT" sort={sort} onSort={toggleSort} />
                <th className={thClass}>Service</th>
                <th className={thClass}>Staff</th>
                <SortableHeader label="Customer" field="CUSTOMER_NAME" sort={sort} onSort={toggleSort} />
                <SortableHeader label="Pet" field="PET_NAME" sort={sort} onSort={toggleSort} />
                <SortableHeader label="Status" field="STATUS" sort={sort} onSort={toggleSort} />
                <th className={`${thClass} text-right`}>Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {isLoading && <LoadingRow colSpan={8} label="Loading bookings…" />}
              {error && !data && <ErrorRow colSpan={8} error={error} onRetry={() => refetch()} />}
              {!isLoading && !error && bookings.length === 0 && <EmptyRow colSpan={8} message="No bookings found." />}
              {bookings.map((b) => (
                <tr key={b.id} {...clickableRowProps(() => navigate(`/bookings/${b.id}`))} className={clickableRowClass}>
                  <td className={`${tdClass} font-medium text-slate-900`}>{bookingCode(b.id)}</td>
                  <td className={`${tdClass} whitespace-nowrap text-slate-600`}>
                    {formatDate(b.startAt, { weekday: undefined, ...(tz ? { timeZone: tz } : {}) })}, {formatTime(b.startAt, tz)}
                  </td>
                  <td className={`${tdClass} text-slate-700`}>{serviceName[b.serviceId] || '—'}</td>
                  <td className={`${tdClass} text-slate-700`}>{staffName[b.staffId] || '—'}</td>
                  <td className={`${tdClass} text-slate-700`}>{b.customerName}</td>
                  <td className={`${tdClass} text-slate-700`}>{b.petName || '—'}</td>
                  <td className={tdClass}>
                    <StatusBadge status={bookingDisplayStatus(b)} />
                  </td>
                  <td className={`${tdClass} text-right`}>
                    <Eye className="ml-auto h-4 w-4 text-slate-400" />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <CursorPager
          pageIndex={pager.pageIndex}
          pageSize={PAGE_SIZE}
          itemCount={bookings.length}
          total={counts[filter]}
          hasMore={!!data?.hasMore}
          noun="bookings"
          onPrev={pager.prev}
          onNext={() => data?.nextCursor && pager.next(data.nextCursor)}
        />
      </Card>
    </div>
  );
}
