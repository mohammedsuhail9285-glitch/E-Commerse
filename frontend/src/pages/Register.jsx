import { useEffect, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, Loader2, UserPlus } from 'lucide-react';
import { useAuth } from '../hooks/useAuth';
import { fetchCsrfToken } from '../services/api';
import { extractApiError, validateRegisterForm } from '../services/authService';
import AlertBanner from '../components/common/AlertBanner';

export function Register() {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, loading: authLoading, isAuthenticated, register } = useAuth();

  const [values, setValues] = useState({
    fullName: '',
    email: '',
    phone: '',
    password: '',
    confirmPassword: '',
  });
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [showPassword, setShowPassword] = useState(false);

  const redirectFrom = location.state?.from;

  useEffect(() => {
    fetchCsrfToken().catch(() => null);
  }, []);

  if (isAuthenticated) {
    const defaultTarget =
      user?.role === 'ADMIN'
        ? '/admin/products'
        : user?.role === 'SELLER'
        ? '/seller/dashboard'
        : '/account';
    return <Navigate to={redirectFrom || defaultTarget} replace />;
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

    const errors = validateRegisterForm(values);
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setSubmitting(true);
    setSubmitError('');
    setFieldErrors({});

    try {
      await register(values);
      navigate(redirectFrom || '/account', { replace: true });
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to create your account right now.');
      setSubmitError(parsed.message);
      if (Object.keys(parsed.validationErrors || {}).length > 0) {
        setFieldErrors(parsed.validationErrors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const inputClass = (hasError) =>
    `mt-1.5 w-full rounded-lg border px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 transition focus:outline-none focus:ring-2 ${
      hasError
        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
        : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20'
    }`;

  return (
    <div className="mx-auto max-w-md space-y-6">
      <div className="text-center">
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-brand-600 text-white shadow-sm">
          <UserPlus className="h-6 w-6" />
        </div>
        <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">
          Create your ShopSphere account
        </h1>
        <p className="mt-1 text-sm text-slate-600">
          Save orders to your personal order history and speed up checkout.
        </p>
        {authLoading && !submitting && (
          <p className="mt-2 inline-flex items-center gap-1.5 text-xs font-medium text-slate-500">
            <Loader2 className="h-3.5 w-3.5 animate-spin text-brand-600" />
            Checking existing session in background...
          </p>
        )}
      </div>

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
        className="space-y-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-7"
      >
        <div>
          <label htmlFor="reg-name" className="block text-sm font-medium text-slate-700">
            Full Name <span className="text-rose-500">*</span>
          </label>
          <input
            id="reg-name"
            type="text"
            autoComplete="name"
            value={values.fullName}
            onChange={handleFieldChange('fullName')}
            placeholder="e.g., Aarav Sharma"
            className={inputClass(Boolean(fieldErrors.fullName))}
          />
          {fieldErrors.fullName && (
            <p className="mt-1 text-xs text-rose-600">{fieldErrors.fullName}</p>
          )}
        </div>

        <div>
          <label htmlFor="reg-email" className="block text-sm font-medium text-slate-700">
            Email Address <span className="text-rose-500">*</span>
          </label>
          <input
            id="reg-email"
            type="email"
            autoComplete="email"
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
          <label htmlFor="reg-phone" className="block text-sm font-medium text-slate-700">
            Phone Number <span className="text-xs font-normal text-slate-400">(Optional)</span>
          </label>
          <input
            id="reg-phone"
            type="tel"
            autoComplete="tel"
            value={values.phone}
            onChange={handleFieldChange('phone')}
            placeholder="+91 9876543210"
            className={inputClass(Boolean(fieldErrors.phone))}
          />
          {fieldErrors.phone && (
            <p className="mt-1 text-xs text-rose-600">{fieldErrors.phone}</p>
          )}
        </div>

        <div>
          <label htmlFor="reg-password" className="block text-sm font-medium text-slate-700">
            Password <span className="text-rose-500">*</span>
          </label>
          <div className="relative">
            <input
              id="reg-password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="new-password"
              value={values.password}
              onChange={handleFieldChange('password')}
              placeholder="At least 8 characters"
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
          {fieldErrors.password ? (
            <p className="mt-1 text-xs text-rose-600">{fieldErrors.password}</p>
          ) : (
            <p className="mt-1 text-xs text-slate-400">Minimum 8 characters.</p>
          )}
        </div>

        <div>
          <label htmlFor="reg-confirm-password" className="block text-sm font-medium text-slate-700">
            Confirm Password <span className="text-rose-500">*</span>
          </label>
          <input
            id="reg-confirm-password"
            type={showPassword ? 'text' : 'password'}
            autoComplete="new-password"
            value={values.confirmPassword}
            onChange={handleFieldChange('confirmPassword')}
            placeholder="Re-enter your password"
            className={inputClass(Boolean(fieldErrors.confirmPassword))}
          />
          {fieldErrors.confirmPassword && (
            <p className="mt-1 text-xs text-rose-600">{fieldErrors.confirmPassword}</p>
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
              Creating Account...
            </>
          ) : (
            <>
              <UserPlus className="h-4 w-4" />
              Create Account
            </>
          )}
        </button>

        <div className="space-y-1.5 border-t border-slate-100 pt-4 text-center text-sm text-slate-600">
          <p>
            Already registered?{' '}
            <Link
              to="/login"
              state={redirectFrom ? { from: redirectFrom } : undefined}
              className="font-semibold text-brand-600 transition hover:text-brand-700"
            >
              Sign in
            </Link>
          </p>
          <p className="text-xs text-slate-500">
            Want to sell products?{' '}
            <Link
              to="/sell/register"
              className="font-semibold text-brand-600 transition hover:text-brand-700"
            >
              Register as a Seller
            </Link>
          </p>
        </div>
      </form>
    </div>
  );
}

export default Register;
