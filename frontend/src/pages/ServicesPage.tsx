import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Ban, Eye, Pencil, Plus } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import {
  Button,
  Card,
  clickableRowClass,
  clickableRowProps,
  CursorPager,
  EmptyRow,
  ErrorNote,
  ErrorRow,
  FilterSelect,
  LoadingOverlay,
  LoadingRow,
  PageHeader,
  SearchInput,
  SortableHeader,
  Spinner,
  StatusBadge,
  Tabs,
  tdClass,
  thClass,
} from '../components/ui';
import { formatMoney } from '../lib/format';
import { useCursorPagination, useDebouncedValue, useIsAdmin, useSort } from '../lib/hooks';
import type { ServiceSearchParams, ServiceSortField } from '../types/api';

type Filter = 'ALL' | 'ACTIVE' | 'INACTIVE';

const PAGE_SIZE = 15;

export function ServicesPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const isAdmin = useIsAdmin();
  const [filter, setFilter] = useState<Filter>('ALL');
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('');
  const [staffId, setStaffId] = useState('');
  const debouncedSearch = useDebouncedValue(search.trim());
  const { sort, toggle: toggleSort } = useSort<ServiceSortField>({ field: 'NAME', direction: 'ASC' });
  const pager = useCursorPagination(JSON.stringify([filter, debouncedSearch, category, staffId, sort]));

  const { data: allServices = [] } = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const { data: staff = [] } = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });
  const categories = useMemo(
    () => [...new Set(allServices.map((s) => s.category).filter(Boolean))].sort((a, b) => a.localeCompare(b)),
    [allServices]
  );
  const hasFilters = Boolean(search.trim() || category || staffId);

  const params: ServiceSearchParams = {
    search: debouncedSearch,
    status: filter === 'ALL' ? undefined : filter,
    category: category || undefined,
    staffId: staffId || undefined,
    sort: sort.field,
    direction: sort.direction,
    cursor: pager.cursor,
    limit: PAGE_SIZE,
  };
  const { data, isLoading, isPlaceholderData, isFetching, error, refetch } = useQuery({
    queryKey: ['services', 'search', params],
    queryFn: () => api.searchServices(params),
    placeholderData: keepPreviousData,
  });
  const services = data?.items ?? [];
  const counts = data?.counts ?? {};

  const deactivate = useMutation({
    mutationFn: api.deactivateService,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['services'] }),
  });

  return (
    <div className="space-y-6">
      <PageHeader
        title="Services"
        subtitle="Manage services, pricing, durations, and staff assignments."
        actions={
          isAdmin && (
            <Button onClick={() => navigate('/services/new')}>
              <Plus className="h-4 w-4" /> Add Service
            </Button>
          )
        }
      />

      <Card>
        <div className="flex flex-wrap items-center gap-3 px-5 pt-4">
          <SearchInput value={search} onChange={setSearch} placeholder="Search services..." />
          <FilterSelect
            value={category}
            onChange={setCategory}
            placeholder="All categories"
            options={categories.map((c) => ({ value: c, label: c }))}
          />
          <FilterSelect
            value={staffId}
            onChange={setStaffId}
            placeholder="All staff"
            options={staff.map((s) => ({ value: s.id, label: s.name }))}
          />
          {hasFilters && (
            <button
              type="button"
              onClick={() => {
                setSearch('');
                setCategory('');
                setStaffId('');
              }}
              className="text-sm font-medium text-indigo-600 hover:text-indigo-800"
            >
              Clear filters
            </button>
          )}
        </div>
        <div className="mt-3">
          <Tabs<Filter>
            value={filter}
            onChange={setFilter}
            tabs={[
              { value: 'ALL', label: 'All', count: counts.ALL },
              { value: 'ACTIVE', label: 'Active', count: counts.ACTIVE },
              { value: 'INACTIVE', label: 'Inactive', count: counts.INACTIVE },
            ]}
          />
        </div>
        {deactivate.error && (
          <div className="px-5 pt-3">
            <ErrorNote error={deactivate.error} />
          </div>
        )}
        <div className="relative overflow-x-auto" aria-busy={isFetching}>
          <LoadingOverlay show={isPlaceholderData && isFetching} />
          <table className="w-full">
            <thead className="bg-slate-50">
              <tr>
                <SortableHeader label="Service Name" field="NAME" sort={sort} onSort={toggleSort} />
                <SortableHeader label="Category" field="CATEGORY" sort={sort} onSort={toggleSort} />
                <SortableHeader label="Duration" field="DURATION" sort={sort} onSort={toggleSort} />
                <SortableHeader label="Price" field="PRICE" sort={sort} onSort={toggleSort} />
                <th className={thClass}>Staff</th>
                <SortableHeader label="Status" field="STATUS" sort={sort} onSort={toggleSort} />
                <th className={`${thClass} text-right`}>Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {isLoading && <LoadingRow colSpan={7} label="Loading services…" />}
              {error && !data && <ErrorRow colSpan={7} error={error} onRetry={() => refetch()} />}
              {!isLoading && !error && services.length === 0 && (
                <EmptyRow colSpan={7} message={hasFilters ? 'No services match these filters.' : 'No services found.'} />
              )}
              {services.map((s) => (
                <tr key={s.id} {...clickableRowProps(() => navigate(`/services/${s.id}`))} className={clickableRowClass}>
                  <td className={`${tdClass} font-medium text-slate-900`}>{s.name}</td>
                  <td className={`${tdClass} text-slate-600`}>{s.category}</td>
                  <td className={`${tdClass} text-slate-600`}>{s.durationMinutes} min</td>
                  <td className={`${tdClass} text-slate-600`}>{formatMoney(s.price)}</td>
                  <td className={`${tdClass} text-slate-600`}>{s.assignedStaffIds.length}</td>
                  <td className={tdClass}>
                    <StatusBadge status={s.status} />
                  </td>
                  <td className={`${tdClass} text-right`} onClick={(e) => e.stopPropagation()}>
                    <div className="inline-flex items-center gap-1">
                      <button
                        title="View"
                        aria-label={`View ${s.name}`}
                        onClick={() => navigate(`/services/${s.id}`)}
                        className="rounded p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-800"
                      >
                        <Eye className="h-4 w-4" />
                      </button>
                      {isAdmin && (
                        <button
                          title="Edit"
                          aria-label={`Edit ${s.name}`}
                          onClick={() => navigate(`/services/${s.id}/edit`)}
                          className="rounded p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-800"
                        >
                          <Pencil className="h-4 w-4" />
                        </button>
                      )}
                      {isAdmin && s.status === 'ACTIVE' && (
                        <button
                          title="Deactivate"
                          aria-label={`Deactivate ${s.name}`}
                          disabled={deactivate.isPending}
                          onClick={() => {
                            if (window.confirm(`Deactivate "${s.name}"? It will no longer be available for new bookings.`)) {
                              deactivate.mutate(s.id);
                            }
                          }}
                          className="rounded p-1.5 text-slate-500 hover:bg-rose-50 hover:text-rose-600 disabled:cursor-wait"
                        >
                          {deactivate.isPending && deactivate.variables === s.id ? (
                            <Spinner className="h-4 w-4" />
                          ) : (
                            <Ban className="h-4 w-4" />
                          )}
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <CursorPager
          pageIndex={pager.pageIndex}
          pageSize={PAGE_SIZE}
          itemCount={services.length}
          total={counts[filter]}
          hasMore={!!data?.hasMore}
          noun="services"
          onPrev={pager.prev}
          onNext={() => data?.nextCursor && pager.next(data.nextCursor)}
        />
      </Card>
    </div>
  );
}
