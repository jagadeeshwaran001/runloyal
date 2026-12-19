import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Eye, Plus, Power } from 'lucide-react';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import {
  Avatar,
  Button,
  Card,
  clickableRowClass,
  clickableRowProps,
  CursorPager,
  EmptyRow,
  ErrorNote,
  ErrorRow,
  LoadingOverlay,
  LoadingRow,
  Field,
  inputClass,
  Modal,
  PageHeader,
  SearchInput,
  SortableHeader,
  Spinner,
  StatusBadge,
  Tabs,
  tdClass,
  thClass,
} from '../components/ui';
import { useCursorPagination, useDebouncedValue, useIsAdmin, useSort } from '../lib/hooks';
import type { StaffSearchParams, StaffSortField } from '../types/api';

type Filter = 'ALL' | 'ACTIVE' | 'INACTIVE';

const PAGE_SIZE = 15;

export function StaffPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const isAdmin = useIsAdmin();
  const [filter, setFilter] = useState<Filter>('ALL');
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search.trim());
  const { sort, toggle: toggleSort } = useSort<StaffSortField>({ field: 'NAME', direction: 'ASC' });
  const pager = useCursorPagination(JSON.stringify([filter, debouncedSearch, sort]));

  const params: StaffSearchParams = {
    search: debouncedSearch,
    status: filter === 'ALL' ? undefined : filter,
    sort: sort.field,
    direction: sort.direction,
    cursor: pager.cursor,
    limit: PAGE_SIZE,
  };
  const { data, isLoading, isPlaceholderData, isFetching, error, refetch } = useQuery({
    queryKey: ['staff', 'search', params],
    queryFn: () => api.searchStaff(params),
    placeholderData: keepPreviousData,
  });
  const staffList = data?.items ?? [];
  const counts = data?.counts ?? {};
  const { data: services = [] } = useQuery({ queryKey: ['services'], queryFn: api.listServices });
  const [showAdd, setShowAdd] = useState(false);
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');

  const createMutation = useMutation({
    mutationFn: api.createStaff,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['staff'] });
      setShowAdd(false);
      setName('');
      setEmail('');
    },
  });

  const toggleMutation = useMutation({
    mutationFn: (st: { id: string; name: string; email?: string; status: 'ACTIVE' | 'INACTIVE' }) =>
      api.updateStaff(st.id, { name: st.name, email: st.email, status: st.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['staff'] }),
  });

  const serviceName = Object.fromEntries(services.map((s) => [s.id, s.name]));

  return (
    <div className="space-y-6">
      <PageHeader
        title="Staff"
        subtitle="Manage staff profiles and booking eligibility."
        actions={
          isAdmin && (
            <Button onClick={() => setShowAdd(true)}>
              <Plus className="h-4 w-4" /> Add Staff
            </Button>
          )
        }
      />

      <Card>
        <div className="px-5 pt-4">
          <SearchInput value={search} onChange={setSearch} placeholder="Search staff..." />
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
        {toggleMutation.error && (
          <div className="px-5 pt-3">
            <ErrorNote error={toggleMutation.error} />
          </div>
        )}
        <div className="relative overflow-x-auto" aria-busy={isFetching}>
          <LoadingOverlay show={isPlaceholderData && isFetching} />
          <table className="w-full">
            <thead className="bg-slate-50">
              <tr>
                <SortableHeader label="Staff Name" field="NAME" sort={sort} onSort={toggleSort} />
                <SortableHeader label="Email" field="EMAIL" sort={sort} onSort={toggleSort} />
                <th className={thClass}>Services</th>
                <SortableHeader label="Status" field="STATUS" sort={sort} onSort={toggleSort} />
                <th className={`${thClass} text-right`}>Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {isLoading && <LoadingRow colSpan={5} label="Loading staff…" />}
              {error && !data && <ErrorRow colSpan={5} error={error} onRetry={() => refetch()} />}
              {!isLoading && !error && staffList.length === 0 && <EmptyRow colSpan={5} message="No staff found." />}
              {staffList.map((st) => (
                <tr key={st.id} {...clickableRowProps(() => navigate(`/staff/${st.id}`))} className={clickableRowClass}>
                  <td className={tdClass}>
                    <div className="flex items-center gap-3">
                      <Avatar name={st.name} size="sm" />
                      <span className="font-medium text-slate-900">{st.name}</span>
                    </div>
                  </td>
                  <td className={`${tdClass} text-slate-600`}>{st.email || '—'}</td>
                  <td className={`${tdClass} max-w-xs truncate text-slate-600`}>
                    {st.assignedServiceIds.map((sid) => serviceName[sid]).filter(Boolean).join(', ') || '—'}
                  </td>
                  <td className={tdClass}>
                    <StatusBadge status={st.status} />
                  </td>
                  <td className={`${tdClass} text-right`} onClick={(e) => e.stopPropagation()}>
                    <div className="inline-flex items-center gap-1">
                      <button
                        title="View"
                        aria-label={`View ${st.name}`}
                        onClick={() => navigate(`/staff/${st.id}`)}
                        className="rounded p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-800"
                      >
                        <Eye className="h-4 w-4" />
                      </button>
                      {isAdmin && (
                        <button
                          title={st.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                          aria-label={`${st.status === 'ACTIVE' ? 'Deactivate' : 'Activate'} ${st.name}`}
                          disabled={toggleMutation.isPending}
                          onClick={() => toggleMutation.mutate(st)}
                          className={`rounded p-1.5 disabled:cursor-wait ${
                            st.status === 'ACTIVE'
                              ? 'text-slate-500 hover:bg-rose-50 hover:text-rose-600'
                              : 'text-slate-500 hover:bg-emerald-50 hover:text-emerald-600'
                          }`}
                        >
                          {toggleMutation.isPending && toggleMutation.variables?.id === st.id ? (
                            <Spinner className="h-4 w-4" />
                          ) : (
                            <Power className="h-4 w-4" />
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
          itemCount={staffList.length}
          total={counts[filter]}
          hasMore={!!data?.hasMore}
          noun="staff"
          onPrev={pager.prev}
          onNext={() => data?.nextCursor && pager.next(data.nextCursor)}
        />
      </Card>

      {showAdd && (
        <Modal title="Add Staff" onClose={() => setShowAdd(false)}>
          <div className="space-y-4">
            <Field label="Full Name" required>
              <input value={name} onChange={(e) => setName(e.target.value)} placeholder="John Smith" className={inputClass} />
            </Field>
            <Field label="Email">
              <input
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="john.smith@pawsandplay.com"
                className={inputClass}
              />
            </Field>
            <ErrorNote error={createMutation.error} />
            <div className="flex justify-end gap-2">
              <Button variant="secondary" onClick={() => setShowAdd(false)}>
                Cancel
              </Button>
              <Button
                disabled={!name.trim()}
                loading={createMutation.isPending}
                onClick={() => createMutation.mutate({ name: name.trim(), email: email.trim() || undefined, status: 'ACTIVE' })}
              >
                {createMutation.isPending ? 'Saving...' : 'Add Staff'}
              </Button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}
