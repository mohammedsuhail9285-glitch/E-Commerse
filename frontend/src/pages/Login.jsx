import { useEffect, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, Loader2, Lock, LogIn } from 'lucide-react';
import { useAuth } from '../hooks/useAuth';
import { fetchCsrfToken } from '../services/api';
import { extractApiError, validateLoginForm } from '../services/authService';
import AlertBanner from '../components/common/AlertBanner';

function resolvePostAuthRoute(role) {
  if (role === 'ADMIN') {
    return '/admin/products';
  }
  if (role === 'SELLER') {
    return '/seller/dashboard';
  }
  return '/account';
}

export function Login() {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, loading: authLoading, isAuthenticated, login } = useAuth();

  const [values, setValues] = useState({ email: '', password: '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [dismissedNotice, setDismissedNotice] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [showPassword, setShowPassword] = useState(false);

  const rawNotice = location.state?.notice || '';
  const noticeVariant = location.state?.noticeVariant || 'info';
  const notice = rawNotice && rawNotice !== dismissedNotice ? rawNotice : '';
  const redirectFrom = location.state?.from;

  useEffect(() => {
    fetchCsrfToken().catch(() => null);
  }, []);

  if (isAuthenticated && user) {
    const target = redirectFrom || resolvePostAuthRoute(user.role);
    return <Navigate to={target} replace />;
  }

  const handleFieldChange = (field) => (event) => {
    const nextValue = event.target.value;
    setValues((prev) => ({ ...prev, [field]: nextValue }));
    if (fieldErrors[field]) {
      setFieldErrors((prev) => {
        const next = { ...prev };
        delete next[field];
        return next;
      });
    }
    if (submitError) {
      setSubmitError('');
    }
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) {
      return;
    }

    const errors = validateLoginForm(values);
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setSubmitting(true);
    setSubmitError('');
    setFieldErrors({});

    try {
      const authenticatedUser = await login(values);
      const destination =
        redirectFrom || resolvePostAuthRoute(authenticatedUser.role);
      navigate(destination, { replace: true });
    } catch (err) {
      const parsed = extractApiError(err, 'Invalid email or password.');
      setSubmitError(parsed.message);
      if (Object.keys(parsed.validationErrors || {}).length > 0) {
        setFieldErrors(parsed.validationErrors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const inputClass = (hasError) =>
    `mt-1.5 w-full rounded-lg border px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 transition focus:outline-none focus:ring-2 ${hasError
      ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
      : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20'
    }`;

  return (
    <div className="mx-auto max-w-md space-y-6">
      <div className="text-center">
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-brand-600 text-white shadow-sm">
          <Lock className="h-6 w-6" />
        </div>
        <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">
          Sign in to ShopSphere
        </h1>
        <p className="mt-1 text-sm text-slate-600">
          Access your account profile, order history, and faster checkout.
        </p>
        {authLoading && !submitting && (
          <p className="mt-2 inline-flex items-center gap-1.5 text-xs font-medium text-slate-500">
            <Loader2 className="h-3.5 w-3.5 animate-spin text-brand-600" />
            Checking existing session in background...
          </p>
        )}
      </div>

      {notice && (
        <AlertBanner
          variant={noticeVariant}
          message={notice}
          onDismiss={() => setDismissedNotice(rawNotice)}
        />
      )}

      {submitError && (
        <AlertBanner
          variant="error"
          message={submitError}
          onDismiss={() => setSubmitError('')}
        />
      )}

      <form
        onSubmit={handleSubmit}
        noValidate
        autoComplete="off"
        className="space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-7"
      >
        <div>
          <label htmlFor="login-email" className="block text-sm font-medium text-slate-700">
            Email Address
          </label>
          <input
            id="login-email"
            type="email"
            autoComplete="off"
            value={values.email}
            onChange={handleFieldChange('email')}
            placeholder="you@example.com"
            className={inputClass(Boolean(fieldErrors.email))}
          />
          {fieldErrors.email && (
            <p className="mt-1 text-xs text-rose-600">{fieldErrors.email}</p>
          )}
        </div>

        <div>
          <label htmlFor="login-password" className="block text-sm font-medium text-slate-700">
            Password
          </label>
          <div className="relative">
            <input
              id="login-password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="new-password"
              value={values.password}
              onChange={handleFieldChange('password')}
              placeholder="Enter your password"
              className={`${inputClass(Boolean(fieldErrors.password))} pr-10`}
            />
            <button
              type="button"
              onClick={() => setShowPassword((prev) => !prev)}
              aria-label={showPassword ? 'Hide password' : 'Show password'}
              className="absolute right-3 top-1/2 -translate-y-1/2 pt-1 text-slate-400 transition hover:text-slate-600"
            >
              {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
            </button>
          </div>
          {fieldErrors.password && (
            <p className="mt-1 text-xs text-rose-600">{fieldErrors.password}</p>
          )}
        </div>

        <button
          type="submit"
          disabled={submitting}
          className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
        >
          {submitting ? (
            <>
              <Loader2 className="h-4 w-4 animate-spin" />
              Signing In...
            </>
          ) : (
            <>
              <LogIn className="h-4 w-4" />
              Sign In
            </>
          )}
        </button>

        <div className="space-y-1.5 border-t border-slate-100 pt-4 text-center text-sm text-slate-600">
          <p>
            New to ShopSphere?{' '}
            <Link
              to="/register"
              state={redirectFrom ? { from: redirectFrom } : undefined}
              className="font-semibold text-brand-600 transition hover:text-brand-700"
            >
              Create an account
            </Link>
          </p>
          <p className="text-xs text-slate-500">
            Want to sell on ShopSphere?{' '}
            <Link
              to="/sell/register"
              className="font-semibold text-brand-600 transition hover:text-brand-700"
            >
              Register a Seller Store
            </Link>
          </p>
        </div>
      </form>

      <p className="text-center text-xs text-slate-500">
        Shopping as a guest? You can also{' '}
        <Link to="/products" className="font-medium text-slate-700 underline hover:text-slate-900">
          browse products
        </Link>{' '}
        or{' '}
        <Link to="/orders/lookup" className="font-medium text-slate-700 underline hover:text-slate-900">
          track a guest order
        </Link>
        .
      </p>
    </div>
  );
}

export default Login;
