import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Database,
  Layers,
  RefreshCw,
  Server,
  XCircle,
} from 'lucide-react';
import api from '../services/api';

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

export function SystemStatusView({ health = null, loading = false, error = '', onRefresh }) {
  const backendStatus = error ? 'DOWN' : health?.status || 'CHECKING';
  const dbStatus = error ? 'UNKNOWN' : health?.database?.status || 'DOWN';
  const originLabel = typeof window !== 'undefined' ? window.location.origin : 'Browser origin';

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-200 pb-6">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">System Health &amp; Connectivity</h1>
          <p className="mt-1 text-sm text-slate-600">
            Live operational status of frontend, Spring Boot REST API, and database connectivity.
          </p>
        </div>

        <button
          type="button"
          onClick={onRefresh}
          disabled={loading}
          className="inline-flex items-center gap-2 rounded-lg bg-brand-600 px-4 py-2 text-sm font-medium text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
        >
          <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
          {loading ? 'Checking...' : 'Re-check Health'}
        </button>
      </div>

      {error && (
        <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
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
          <h2 className="mt-4 text-base font-semibold text-slate-900">React Frontend</h2>
          <p className="mt-1 text-sm text-slate-600">
            Vite, JavaScript, Tailwind CSS, Axios, and React Router are active.
          </p>
          <div className="mt-4 border-t border-slate-100 pt-3 text-xs text-slate-500">
            Origin: <span className="font-mono text-slate-700">{originLabel}</span>
          </div>
        </section>

        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center justify-between">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-brand-600">
              <Server className="h-5 w-5" />
            </div>
            <StatusBadge status={loading ? 'CHECKING' : backendStatus} />
          </div>
          <h2 className="mt-4 text-base font-semibold text-slate-900">Spring Boot Backend</h2>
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
          <h2 className="mt-4 text-base font-semibold text-slate-900">Database Service</h2>
          <p className="mt-1 text-sm text-slate-600">
            {loading
              ? 'Checking database connectivity...'
              : health?.database?.status === 'UP'
                ? 'Database connectivity probe succeeded.'
                : error
                  ? 'Unable to verify database connectivity while backend is unreachable.'
                  : 'Database is currently unreachable.'}
          </p>
          <div className="mt-4 border-t border-slate-100 pt-3 text-xs text-slate-500">
            Connection Details:{' '}
            <span className="font-medium text-slate-700">
              Protected on public endpoint
            </span>
          </div>
        </section>
      </div>
    </div>
  );
}

export function SystemStatus() {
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

  return (
    <SystemStatusView
      health={health}
      loading={loading}
      error={error}
      onRefresh={fetchHealth}
    />
  );
}

export default SystemStatus;
