import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { X } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { api } from '../api/client';
import { BackLink, Button, Card, CardHeader, ErrorNote, Field, inputClass, LoadingState, QueryError } from '../components/ui';
import type { ResourceStatus } from '../types/api';

export function ServiceFormPage() {
  const { id } = useParams();
  const isEdit = Boolean(id);
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const {
    data: existing,
    isLoading: loadingExisting,
    error: existingError,
    refetch: refetchExisting,
  } = useQuery({
    queryKey: ['service', id],
    queryFn: () => api.getService(id!),
    enabled: isEdit,
  });
  const { data: staff = [] } = useQuery({ queryKey: ['staff'], queryFn: api.listStaff });

  const [name, setName] = useState('');
  const [category, setCategory] = useState('Grooming');
  const [durationMinutes, setDurationMinutes] = useState(60);
  const [price, setPrice] = useState(50);
  const [description, setDescription] = useState('');
  const [status, setStatus] = useState<ResourceStatus>('ACTIVE');
  const [staffIds, setStaffIds] = useState<string[]>([]);

  useEffect(() => {
    if (!existing) return;
    setName(existing.name);
    setCategory(existing.category);
    setDurationMinutes(existing.durationMinutes);
    setPrice(existing.price);
    setDescription(existing.description || '');
    setStatus(existing.status);
    setStaffIds(existing.assignedStaffIds);
  }, [existing]);

  // Staff assignment can fail after the create succeeded; a retry must update that service, not create another.
  const createdIdRef = useRef<string | null>(null);

  const save = useMutation({
    mutationFn: async () => {
      const payload = {
        name: name.trim(),
        category: category.trim(),
        durationMinutes,
        price,
        description: description.trim() || undefined,
        status,
      };
      const targetId = id ?? createdIdRef.current;
      const saved = targetId ? await api.updateService(targetId, payload) : await api.createService(payload);
      if (!targetId) createdIdRef.current = saved.id;
      const before = new Set(saved.assignedStaffIds);
      const after = new Set(staffIds);
      await Promise.all([
        ...staffIds.filter((s) => !before.has(s)).map((s) => api.assignStaff(saved.id, s)),
        ...saved.assignedStaffIds.filter((s) => !after.has(s)).map((s) => api.unassignStaff(saved.id, s)),
      ]);
      return saved;
    },
    onSettled: (saved) => {
      const savedId = saved?.id ?? id ?? createdIdRef.current;
      queryClient.invalidateQueries({ queryKey: ['services'] });
      if (savedId) queryClient.invalidateQueries({ queryKey: ['service', savedId] });
      queryClient.invalidateQueries({ queryKey: ['staff'] });
    },
    onSuccess: (saved) => navigate(`/services/${saved.id}`),
  });

  const unassignedStaff = staff.filter((st) => !staffIds.includes(st.id));
  const valid = name.trim() && category.trim() && durationMinutes > 0 && price >= 0;

  if (loadingExisting) return <LoadingState label="Loading service…" />;
  if (existingError)
    return <QueryError error={existingError} onRetry={() => refetchExisting()} message="Could not load this service." />;

  return (
    <div className="max-w-3xl space-y-4">
      <BackLink to={isEdit ? `/services/${id}` : '/services'} label={isEdit ? 'Back to Service' : 'Back to Services'} />

      <Card>
        <CardHeader title={isEdit ? 'Edit Service' : 'Create Service'} />
        <div className="space-y-5 p-5">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field label="Service Name" required>
              <input value={name} onChange={(e) => setName(e.target.value)} placeholder="Full Grooming" className={inputClass} />
            </Field>
            <Field label="Category" required>
              <input value={category} onChange={(e) => setCategory(e.target.value)} placeholder="Grooming" className={inputClass} />
            </Field>
            <Field label="Duration (minutes)" required>
              <input
                type="number"
                min={1}
                value={durationMinutes}
                onChange={(e) => setDurationMinutes(Number(e.target.value))}
                className={inputClass}
              />
            </Field>
            <Field label="Price (USD)" required>
              <input
                type="number"
                min={0}
                step="0.01"
                value={price}
                onChange={(e) => setPrice(Number(e.target.value))}
                className={inputClass}
              />
            </Field>
          </div>

          <Field label="Description">
            <textarea
              rows={3}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Full grooming service includes bath, brush, haircut, nail trim, ear cleaning and fragrance."
              className={inputClass}
            />
          </Field>

          <div>
            <span className="mb-1.5 block text-xs font-medium text-slate-700">Status</span>
            <div className="flex gap-6">
              {(['ACTIVE', 'INACTIVE'] as const).map((s) => (
                <label key={s} className="flex items-center gap-2 text-sm text-slate-700">
                  <input
                    type="radio"
                    checked={status === s}
                    onChange={() => setStatus(s)}
                    className="h-4 w-4 accent-indigo-600"
                  />
                  {s === 'ACTIVE' ? 'Active' : 'Inactive'}
                </label>
              ))}
            </div>
          </div>

          <div>
            <span className="mb-1.5 block text-xs font-medium text-slate-700">Assign Staff</span>
            <div className="flex min-h-[42px] flex-wrap items-center gap-2 rounded-lg border border-slate-300 bg-white p-2">
              {staffIds.map((sid) => {
                const st = staff.find((s) => s.id === sid);
                return (
                  <span
                    key={sid}
                    className="inline-flex items-center gap-1 rounded-md bg-indigo-50 px-2 py-1 text-xs font-medium text-indigo-700"
                  >
                    {st?.name || 'Staff'}
                    <button
                      type="button"
                      aria-label={`Remove ${st?.name || 'staff'}`}
                      onClick={() => setStaffIds(staffIds.filter((x) => x !== sid))}
                      className="hover:text-indigo-900"
                    >
                      <X className="h-3 w-3" />
                    </button>
                  </span>
                );
              })}
              {unassignedStaff.length > 0 && (
                <select
                  value=""
                  onChange={(e) => e.target.value && setStaffIds([...staffIds, e.target.value])}
                  className="min-w-[140px] flex-1 border-0 bg-transparent text-sm text-slate-500 focus:outline-none"
                >
                  <option value="">Add staff...</option>
                  {unassignedStaff.map((st) => (
                    <option key={st.id} value={st.id}>
                      {st.name}
                    </option>
                  ))}
                </select>
              )}
            </div>
          </div>

          <ErrorNote error={save.error} />
        </div>

        <div className="flex justify-end gap-2 border-t border-slate-100 px-5 py-4">
          <Button variant="secondary" onClick={() => navigate(-1)}>
            Cancel
          </Button>
          <Button disabled={!valid} loading={save.isPending} onClick={() => save.mutate()}>
            {save.isPending ? 'Saving...' : 'Save Service'}
          </Button>
        </div>
      </Card>
    </div>
  );
}
