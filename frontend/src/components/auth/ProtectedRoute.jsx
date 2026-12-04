import { Link, Navigate, Outlet, useLocation } from 'react-router-dom';
import { Lock, ShieldAlert } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import Loading from '../common/Loading';

export function ProtectedRoute({ allowedRoles, children }) {
  const location = useLocation();
  const { user, loading, isAuthenticated } = useAuth();

  if (loading) {
    return <Loading label="Verifying your session..." />;
  }

  if (!isAuthenticated) {
    const returnPath = `${location.pathname}${location.search}`;
    return (
      <Navigate
        to="/login"
        replace
        state={{
          from: returnPath,
          notice: 'Please sign in to access this page.',
        }}
      />
    );
  }

  if (Array.isArray(allowedRoles) && allowedRoles.length > 0 && !allowedRoles.includes(user.role)) {
    return (
      <div className="mx-auto max-w-lg rounded-2xl border border-rose-200 bg-white p-8 text-center shadow-sm">
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-rose-50 text-rose-600">
          <ShieldAlert className="h-6 w-6" />
        </div>
        <h1 className="mt-4 text-xl font-bold text-slate-900">Access Restricted</h1>
        <p className="mt-2 text-sm text-slate-600">
          Your account role (<span className="font-semibold text-slate-800">{user.role}</span>) does not have permission to open this page.
        </p>
        <p className="mt-1 flex items-center justify-center gap-1.5 text-xs text-slate-400">
          <Lock className="h-3.5 w-3.5" />
          Protected by ShopSphere role-based authorization
        </p>
        <div className="mt-6 flex flex-wrap justify-center gap-3">
          <Link
            to="/products"
            className="rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white transition hover:bg-brand-700"
          >
            Browse Products
          </Link>
          <Link
            to="/account"
            className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-50"
          >
            Go to My Account
          </Link>
        </div>
      </div>
    );
  }

  return children || <Outlet />;
}

export default ProtectedRoute;
