import { Link } from 'react-router-dom';
import { Card } from '../components/ui';

export function NotFoundPage() {
  return (
    <Card className="mx-auto max-w-md p-8 text-center">
      <h2 className="text-xl font-semibold text-slate-900">Page not found</h2>
      <p className="mt-1 text-sm text-slate-500">The page you are looking for does not exist or has moved.</p>
      <Link
        to="/dashboard"
        className="mt-5 inline-flex items-center rounded-lg bg-indigo-600 px-3.5 py-2 text-sm font-medium text-white shadow-sm hover:bg-indigo-700"
      >
        Go to dashboard
      </Link>
    </Card>
  );
}
