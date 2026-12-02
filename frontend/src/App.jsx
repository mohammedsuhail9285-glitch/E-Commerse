import { useCallback, useEffect, useState } from 'react';
import {
  CheckCircle2,
  Database,
  Layers,
  RefreshCw,
  Server,
  ShoppingBag,
  XCircle,
  AlertTriangle,
} from 'lucide-react';
import api from './services/api';

function StatusBadge({ status }) {
  if (status === 'UP') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700 ring-1 ring-inset ring-emerald-600/20">
        <CheckCircle2 className="h-3.5 w-3.5" />
        UP
      </span>
    );
  }
  if (status === 'DEGRADED') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-50 px-3 py-1 text-xs font-semibold text-amber-700 ring-1 ring-inset ring-amber-600/20">
        <AlertTriangle className="h-3.5 w-3.5" />
        DEGRADED
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-3 py-1 text-xs font-semibold text-rose-700 ring-1 ring-inset ring-rose-600/20">
      <XCircle className="h-3.5 w-3.5" />
      {status || 'DOWN'}
    </span>
  );
}

function App() {
  const [health, setHealth] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const fetchHealth = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const response = await api.get('/health');
      setHealth(response.data);
    } catch (err) {
      setHealth(null);
      setError(
        err.response?.data?.message ||
          err.message ||
          'Unable to reach backend health endpoint.'
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchHealth();
  }, [fetchHealth]);

  const backendStatus = error ? 'DOWN' : health?.status || 'CHECKING';
  const dbStatus = error ? 'UNKNOWN' : health?.database?.status || 'DOWN';

  return (
    <div className="min-h-screen bg-gradient-to-br from-slate-50 via-white to-indigo-50/40">
      <header className="border-b border-slate-200 bg-white/80 backdrop-blur">
        <div className="mx-auto flex max-w-5xl items-center justify-between px-6 py-4">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-600 text-white shadow-sm">
              <ShoppingBag className="h-5 w-5" />
            </div>
            <div>
              <h1 className="text-lg font-bold tracking-tight text-slate-900">
                ShopSphere
              </h1>
              <p className="text-xs text-slate-500">
                Phase 1 Foundation &amp; Connectivity Check (Currency: INR ₹)
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={fetchHealth}
            disabled={loading}
            className="inline-flex items-center gap-2 rounded-lg bg-brand-600 px-4 py-2 text-sm font-medium text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
          >
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            {loading ? 'Checking...' : 'Re-check Health'}
          </button>
        </div>
      </header>

      <main className="mx-auto max-w-5xl px-6 py-10">
        <div className="mb-8 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div>
              <span className="inline-block rounded-md bg-brand-50 px-2.5 py-1 text-xs font-semibold text-brand-700">
                PHASE 1 INITIALIZED
              </span>
              <h2 className="mt-2 text-2xl font-bold text-slate-900">
                Full-Stack E-Commerce Environment Status
              </h2>
              <p className="mt-1 text-sm text-slate-600">
                React + Vite + Tailwind CSS connected to Spring Boot REST API and PostgreSQL.
              </p>
            </div>
            <div className="text-right text-xs text-slate-500">
              <div>API Endpoint</div>
              <code className="mt-0.5 inline-block rounded bg-slate-100 px-2 py-1 font-mono text-slate-700">
                {import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api'}/health
              </code>
            </div>
          </div>
        </div>

        {error && (
          <div className="mb-6 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
            <strong className="font-semibold">Backend Connection Error:</strong> {error}
          </div>
        )}

        <div className="grid gap-6 md:grid-cols-3">
          <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <div className="flex items-center justify-between">
              <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-brand-600">
                <Layers className="h-5 w-5" />
              </div>
              <StatusBadge status="UP" />
            </div>
            <h3 className="mt-4 text-base font-semibold text-slate-900">
              React Frontend
            </h3>
            <p className="mt-1 text-sm text-slate-600">
              Vite, JavaScript, Tailwind CSS, Axios, and Lucide icons are active.
            </p>
            <div className="mt-4 border-t border-slate-100 pt-3 text-xs text-slate-500">
              Origin: <span className="font-mono text-slate-700">{window.location.origin}</span>
            </div>
          </section>

          <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <div className="flex items-center justify-between">
              <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-brand-600">
                <Server className="h-5 w-5" />
              </div>
              <StatusBadge status={loading ? 'CHECKING' : backendStatus} />
            </div>
            <h3 className="mt-4 text-base font-semibold text-slate-900">
              Spring Boot Backend
            </h3>
            <p className="mt-1 text-sm text-slate-600">
              {health?.message || (loading ? 'Probing /api/health...' : 'Backend unreachable')}
            </p>
            <div className="mt-4 border-t border-slate-100 pt-3 text-xs text-slate-500">
              Service:{' '}
              <span className="font-mono text-slate-700">
                {health?.service || 'ecommerce-backend'}
              </span>
            </div>
          </section>

          <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <div className="flex items-center justify-between">
              <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-brand-600">
                <Database className="h-5 w-5" />
              </div>
              <StatusBadge status={loading ? 'CHECKING' : dbStatus} />
            </div>
            <h3 className="mt-4 text-base font-semibold text-slate-900">
              PostgreSQL Database
            </h3>
            <p className="mt-1 text-sm text-slate-600">
              {health?.database?.status === 'UP'
                ? `${health.database.databaseProduct} (${health.database.databaseVersion}) connected`
                : health?.database?.error ||
                  (loading ? 'Checking database connectivity...' : 'Status unavailable')}
            </p>
            <div className="mt-4 border-t border-slate-100 pt-3 text-xs text-slate-500">
              JDBC Target:{' '}
              <span className="break-all font-mono text-slate-700">
                {health?.database?.url || 'Configured via backend env'}
              </span>
            </div>
          </section>
        </div>
      </main>
    </div>
  );
}

export default App;
