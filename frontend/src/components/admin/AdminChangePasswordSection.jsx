import { useState } from 'react';
import { Check, Eye, EyeOff, KeyRound, Loader2, ShieldCheck } from 'lucide-react';
import {
  changeAdminPassword,
  evaluateAdminPasswordPolicy,
  extractApiError,
  validateChangePasswordForm,
} from '../../services/authService';
import AlertBanner from '../common/AlertBanner';

const INITIAL_VALUES = {
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
};

const INITIAL_VISIBILITY = {
  currentPassword: false,
  newPassword: false,
  confirmPassword: false,
};

function PasswordInput({
  id,
  label,
  value,
  error,
  visible,
  autoComplete,
  placeholder,
  onChange,
  onToggleVisibility,
}) {
  const borderClass = error
    ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
    : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20';

  return (
    <div>
      <label htmlFor={id} className="block text-sm font-medium text-slate-700">
        {label} <span className="text-rose-500">*</span>
      </label>
      <div className="relative mt-1.5">
        <input
          id={id}
          type={visible ? 'text' : 'password'}
          autoComplete={autoComplete}
          value={value}
          onChange={onChange}
          placeholder={placeholder}
          className={`w-full rounded-lg border px-3.5 py-2.5 pr-10 text-sm text-slate-900 placeholder:text-slate-400 transition focus:outline-none focus:ring-2 ${borderClass}`}
        />
        <button
          type="button"
          onClick={onToggleVisibility}
          aria-label={visible ? `Hide ${label.toLowerCase()}` : `Show ${label.toLowerCase()}`}
          className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 transition hover:text-slate-600"
        >
          {visible ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
        </button>
      </div>
      {error && <p className="mt-1 text-xs text-rose-600">{error}</p>}
    </div>
  );
}

export function AdminChangePasswordSection({
  onSubmitPasswordChange = changeAdminPassword,
  onPasswordChanged,
}) {
  const [values, setValues] = useState(INITIAL_VALUES);
  const [visibility, setVisibility] = useState(INITIAL_VISIBILITY);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [successMessage, setSuccessMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const policy = evaluateAdminPasswordPolicy(values.newPassword);
  const isDifferentFromCurrent =
    Boolean(values.newPassword) && values.newPassword !== values.currentPassword;
  const matchesConfirmation =
    Boolean(values.confirmPassword) && values.confirmPassword === values.newPassword;

  const requirements = [
    { key: 'length', label: 'At least 12 characters (max 72 bytes)', met: policy.minLength && policy.maxBytes },
    { key: 'upper', label: 'One uppercase letter (A-Z)', met: policy.hasUppercase },
    { key: 'lower', label: 'One lowercase letter (a-z)', met: policy.hasLowercase },
    { key: 'digit', label: 'One number (0-9)', met: policy.hasDigit },
    { key: 'special', label: 'One special character', met: policy.hasSpecial },
    { key: 'spaces', label: 'No leading or trailing spaces', met: policy.noEdgeSpaces },
    { key: 'distinct', label: 'Different from current password', met: isDifferentFromCurrent },
    { key: 'confirm', label: 'Confirmation matches new password', met: matchesConfirmation },
  ];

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
    if (successMessage) {
      setSuccessMessage('');
    }
  };

  const toggleVisibility = (field) => () => {
    setVisibility((prev) => ({ ...prev, [field]: !prev[field] }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) {
      return;
    }

    const errors = validateChangePasswordForm(values);
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      setSubmitError('Please review the highlighted password requirements.');
      return;
    }

    setSubmitting(true);
    setFieldErrors({});
    setSubmitError('');
    setSuccessMessage('');

    try {
      const result = await onSubmitPasswordChange(values);
      setValues(INITIAL_VALUES);
      setVisibility(INITIAL_VISIBILITY);
      const message =
        result?.message ||
        'Password changed successfully. Please sign in again with your new password.';
      setSuccessMessage(message);
      if (typeof onPasswordChanged === 'function') {
        onPasswordChanged(result);
      }
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to update your password. Please try again.');
      setSubmitError(parsed.message);
      if (Object.keys(parsed.validationErrors || {}).length > 0) {
        setFieldErrors(parsed.validationErrors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section
      aria-label="Administrator security and password settings"
      className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
    >
      <div className="flex flex-col gap-3 border-b border-slate-100 pb-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-start gap-3">
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-brand-600">
            <KeyRound className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-base font-bold text-slate-900">Change Administrator Password</h2>
            <p className="mt-0.5 text-xs text-slate-500">
              Rotating your password immediately revokes existing sessions and requires signing in again.
            </p>
          </div>
        </div>
        <span className="inline-flex w-fit items-center gap-1.5 rounded-full bg-indigo-50 px-3 py-1 text-xs font-semibold text-indigo-700 ring-1 ring-inset ring-indigo-600/20">
          <ShieldCheck className="h-3.5 w-3.5" />
          Session Rotation Enforced
        </span>
      </div>

      <div className="mt-5 grid grid-cols-1 gap-6 lg:grid-cols-12">
        <form onSubmit={handleSubmit} noValidate autoComplete="off" className="space-y-4 lg:col-span-7">
          {submitError && (
            <AlertBanner
              variant="error"
              message={submitError}
              onDismiss={() => setSubmitError('')}
            />
          )}

          {successMessage && (
            <AlertBanner
              variant="success"
              message={successMessage}
              onDismiss={() => setSuccessMessage('')}
            />
          )}

          <PasswordInput
            id="admin-current-password"
            label="Current Password"
            value={values.currentPassword}
            error={fieldErrors.currentPassword}
            visible={visibility.currentPassword}
            autoComplete="current-password"
            placeholder="Enter your current password"
            onChange={handleFieldChange('currentPassword')}
            onToggleVisibility={toggleVisibility('currentPassword')}
          />

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <PasswordInput
              id="admin-new-password"
              label="New Password"
              value={values.newPassword}
              error={fieldErrors.newPassword}
              visible={visibility.newPassword}
              autoComplete="new-password"
              placeholder="Minimum 12 characters"
              onChange={handleFieldChange('newPassword')}
              onToggleVisibility={toggleVisibility('newPassword')}
            />

            <PasswordInput
              id="admin-confirm-password"
              label="Confirm New Password"
              value={values.confirmPassword}
              error={fieldErrors.confirmPassword}
              visible={visibility.confirmPassword}
              autoComplete="new-password"
              placeholder="Re-enter new password"
              onChange={handleFieldChange('confirmPassword')}
              onToggleVisibility={toggleVisibility('confirmPassword')}
            />
          </div>

          <div className="flex flex-wrap items-center gap-3 pt-1">
            <button
              type="submit"
              disabled={submitting}
              className="inline-flex items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
            >
              {submitting ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  <span>Updating Password...</span>
                </>
              ) : (
                <>
                  <KeyRound className="h-4 w-4" />
                  <span>Update Password</span>
                </>
              )}
            </button>
          </div>
        </form>

        <aside className="rounded-xl border border-slate-200 bg-slate-50/70 p-4 lg:col-span-5">
          <h3 className="text-xs font-bold uppercase tracking-wide text-slate-600">
            Password Security Policy
          </h3>
          <ul className="mt-3 grid grid-cols-1 gap-2 text-xs sm:grid-cols-2 lg:grid-cols-1">
            {requirements.map((item) => (
              <li
                key={item.key}
                className={`flex items-center gap-2 ${
                  item.met ? 'font-medium text-emerald-700' : 'text-slate-500'
                }`}
              >
                <span
                  className={`flex h-4 w-4 shrink-0 items-center justify-center rounded-full ${
                    item.met ? 'bg-emerald-100 text-emerald-700' : 'bg-slate-200/80 text-slate-400'
                  }`}
                >
                  <Check className="h-3 w-3" />
                </span>
                <span>{item.label}</span>
              </li>
            ))}
          </ul>
        </aside>
      </div>
    </section>
  );
}

export default AdminChangePasswordSection;
