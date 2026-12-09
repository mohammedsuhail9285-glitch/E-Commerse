import { useEffect, useState } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, Loader2, ShieldCheck, Store } from 'lucide-react';
import { useAuth } from '../hooks/useAuth';
import { fetchCsrfToken } from '../services/api';
import {
  BUSINESS_TYPE_OPTIONS,
  extractApiError,
  validateSellerRegisterForm,
} from '../services/sellerService';
import AlertBanner from '../components/common/AlertBanner';

const INITIAL_VALUES = {
  ownerName: '',
  email: '',
  phone: '',
  password: '',
  confirmPassword: '',
  shopName: '',
  businessName: '',
  businessType: 'PROPRIETORSHIP',
  description: '',
  supportEmail: '',
  supportPhone: '',
  addressLine1: '',
  addressLine2: '',
  city: 'Coimbatore',
  state: 'Tamil Nadu',
  postalCode: '641001',
  serviceCities: 'Pollachi, Coimbatore',
  panNumber: '',
  hasGst: false,
  gstin: '',
};

export function SellerRegisterView({
  values = INITIAL_VALUES,
  fieldErrors = {},
  submitError = '',
  submitting = false,
  authLoading = false,
  showPassword = false,
  onTogglePassword,
  onFieldChange,
  onToggleGst,
  onSubmit,
}) {
  const inputClass = (hasError) =>
    `mt-1.5 w-full rounded-lg border px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 transition focus:outline-none focus:ring-2 ${
      hasError
        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
        : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20'
    }`;

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="text-center">
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-brand-600 text-white shadow-sm">
          <Store className="h-6 w-6" />
        </div>
        <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
          Sell on ShopSphere Marketplace
        </h1>
        <p className="mt-1.5 text-sm text-slate-600">
          Register your store to onboard with ShopSphere (starting across Pollachi & Coimbatore). Default platform commission starts at 0.00% pending admin approval.
        </p>
        {authLoading && !submitting && (
          <p className="mt-2 inline-flex items-center gap-1.5 text-xs font-medium text-slate-500">
            <Loader2 className="h-3.5 w-3.5 animate-spin text-brand-600" />
            Checking existing session in background...
          </p>
        )}
      </div>

      {submitError && (
        <AlertBanner variant="error" message={submitError} />
      )}

      <form
        onSubmit={onSubmit}
        noValidate
        autoComplete="off"
        className="space-y-6 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8"
      >
        <section className="space-y-4">
          <h2 className="border-b border-slate-100 pb-2 text-base font-bold text-slate-900">
            1. Owner & Account Credentials
          </h2>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="seller-owner-name" className="block text-sm font-medium text-slate-700">
                Owner Full Name <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-owner-name"
                type="text"
                value={values.ownerName}
                onChange={onFieldChange('ownerName')}
                placeholder="Karthik Subramanian"
                className={inputClass(Boolean(fieldErrors.ownerName))}
              />
              {fieldErrors.ownerName && <p className="mt-1 text-xs text-rose-600">{fieldErrors.ownerName}</p>}
            </div>

            <div>
              <label htmlFor="seller-phone" className="block text-sm font-medium text-slate-700">
                Contact Phone <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-phone"
                type="tel"
                value={values.phone}
                onChange={onFieldChange('phone')}
                placeholder="+91 98765 43210"
                className={inputClass(Boolean(fieldErrors.phone))}
              />
              {fieldErrors.phone && <p className="mt-1 text-xs text-rose-600">{fieldErrors.phone}</p>}
            </div>

            <div className="sm:col-span-2">
              <label htmlFor="seller-email" className="block text-sm font-medium text-slate-700">
                Business Account Email <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-email"
                type="email"
                value={values.email}
                onChange={onFieldChange('email')}
                placeholder="owner@storeexample.in"
                className={inputClass(Boolean(fieldErrors.email))}
              />
              {fieldErrors.email && <p className="mt-1 text-xs text-rose-600">{fieldErrors.email}</p>}
            </div>

            <div>
              <label htmlFor="seller-password" className="block text-sm font-medium text-slate-700">
                Password <span className="text-rose-500">*</span>
              </label>
              <div className="relative">
                <input
                  id="seller-password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="new-password"
                  value={values.password}
                  onChange={onFieldChange('password')}
                  placeholder="At least 8 characters"
                  className={`${inputClass(Boolean(fieldErrors.password))} pr-10`}
                />
                <button
                  type="button"
                  onClick={onTogglePassword}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute right-3 top-1/2 -translate-y-1/2 pt-1 text-slate-400 hover:text-slate-600"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
              {fieldErrors.password && <p className="mt-1 text-xs text-rose-600">{fieldErrors.password}</p>}
            </div>

            <div>
              <label htmlFor="seller-confirm-password" className="block text-sm font-medium text-slate-700">
                Confirm Password <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-confirm-password"
                type={showPassword ? 'text' : 'password'}
                autoComplete="new-password"
                value={values.confirmPassword}
                onChange={onFieldChange('confirmPassword')}
                placeholder="Re-enter password"
                className={inputClass(Boolean(fieldErrors.confirmPassword))}
              />
              {fieldErrors.confirmPassword && (
                <p className="mt-1 text-xs text-rose-600">{fieldErrors.confirmPassword}</p>
              )}
            </div>
          </div>
        </section>

        <section className="space-y-4">
          <h2 className="border-b border-slate-100 pb-2 text-base font-bold text-slate-900">
            2. Shop Profile & Service Locations
          </h2>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="seller-shop-name" className="block text-sm font-medium text-slate-700">
                Storefront Display Name <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-shop-name"
                type="text"
                value={values.shopName}
                onChange={onFieldChange('shopName')}
                placeholder="Kovai Naturals"
                className={inputClass(Boolean(fieldErrors.shopName))}
              />
              {fieldErrors.shopName && <p className="mt-1 text-xs text-rose-600">{fieldErrors.shopName}</p>}
            </div>

            <div>
              <label htmlFor="seller-business-name" className="block text-sm font-medium text-slate-700">
                Registered Legal Business Name <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-business-name"
                type="text"
                value={values.businessName}
                onChange={onFieldChange('businessName')}
                placeholder="Kovai Naturals Traders"
                className={inputClass(Boolean(fieldErrors.businessName))}
              />
              {fieldErrors.businessName && <p className="mt-1 text-xs text-rose-600">{fieldErrors.businessName}</p>}
            </div>

            <div>
              <label htmlFor="seller-business-type" className="block text-sm font-medium text-slate-700">
                Business Type <span className="text-rose-500">*</span>
              </label>
              <select
                id="seller-business-type"
                value={values.businessType}
                onChange={onFieldChange('businessType')}
                className={inputClass(Boolean(fieldErrors.businessType))}
              >
                {BUSINESS_TYPE_OPTIONS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </select>
              {fieldErrors.businessType && <p className="mt-1 text-xs text-rose-600">{fieldErrors.businessType}</p>}
            </div>

            <div>
              <label htmlFor="seller-service-cities" className="block text-sm font-medium text-slate-700">
                Service Cities <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-service-cities"
                type="text"
                value={values.serviceCities}
                onChange={onFieldChange('serviceCities')}
                placeholder="Pollachi, Coimbatore"
                className={inputClass(Boolean(fieldErrors.serviceCities))}
              />
              {fieldErrors.serviceCities ? (
                <p className="mt-1 text-xs text-rose-600">{fieldErrors.serviceCities}</p>
              ) : (
                <p className="mt-1 text-xs text-slate-400">Comma-separated cities you can fulfill.</p>
              )}
            </div>

            <div className="sm:col-span-2">
              <label htmlFor="seller-description" className="block text-sm font-medium text-slate-700">
                Store Description
              </label>
              <textarea
                id="seller-description"
                rows={2}
                value={values.description}
                onChange={onFieldChange('description')}
                placeholder="Briefly describe the products your business supplies..."
                className={inputClass(Boolean(fieldErrors.description))}
              />
            </div>

            <div>
              <label htmlFor="seller-address-1" className="block text-sm font-medium text-slate-700">
                Business Address Line 1 <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-address-1"
                type="text"
                value={values.addressLine1}
                onChange={onFieldChange('addressLine1')}
                placeholder="42 Avinashi Road, Peelamedu"
                className={inputClass(Boolean(fieldErrors.addressLine1))}
              />
              {fieldErrors.addressLine1 && <p className="mt-1 text-xs text-rose-600">{fieldErrors.addressLine1}</p>}
            </div>

            <div>
              <label htmlFor="seller-address-2" className="block text-sm font-medium text-slate-700">
                Address Line 2
              </label>
              <input
                id="seller-address-2"
                type="text"
                value={values.addressLine2}
                onChange={onFieldChange('addressLine2')}
                placeholder="Landmark / industrial estate (optional)"
                className={inputClass(false)}
              />
            </div>

            <div>
              <label htmlFor="seller-city" className="block text-sm font-medium text-slate-700">
                City <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-city"
                type="text"
                value={values.city}
                onChange={onFieldChange('city')}
                className={inputClass(Boolean(fieldErrors.city))}
              />
              {fieldErrors.city && <p className="mt-1 text-xs text-rose-600">{fieldErrors.city}</p>}
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label htmlFor="seller-state" className="block text-sm font-medium text-slate-700">
                  State <span className="text-rose-500">*</span>
                </label>
                <input
                  id="seller-state"
                  type="text"
                  value={values.state}
                  onChange={onFieldChange('state')}
                  className={inputClass(Boolean(fieldErrors.state))}
                />
                {fieldErrors.state && <p className="mt-1 text-xs text-rose-600">{fieldErrors.state}</p>}
              </div>
              <div>
                <label htmlFor="seller-postal" className="block text-sm font-medium text-slate-700">
                  PIN Code <span className="text-rose-500">*</span>
                </label>
                <input
                  id="seller-postal"
                  type="text"
                  value={values.postalCode}
                  onChange={onFieldChange('postalCode')}
                  className={inputClass(Boolean(fieldErrors.postalCode))}
                />
                {fieldErrors.postalCode && <p className="mt-1 text-xs text-rose-600">{fieldErrors.postalCode}</p>}
              </div>
            </div>
          </div>
        </section>

        <section className="space-y-4">
          <h2 className="border-b border-slate-100 pb-2 text-base font-bold text-slate-900">
            3. Tax & Compliance Details
          </h2>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="seller-pan" className="block text-sm font-medium text-slate-700">
                PAN Number <span className="text-rose-500">*</span>
              </label>
              <input
                id="seller-pan"
                type="text"
                maxLength={10}
                value={values.panNumber}
                onChange={onFieldChange('panNumber')}
                placeholder="ABCDE1234F"
                className={`${inputClass(Boolean(fieldErrors.panNumber))} uppercase`}
              />
              {fieldErrors.panNumber ? (
                <p className="mt-1 text-xs text-rose-600">{fieldErrors.panNumber}</p>
              ) : (
                <p className="mt-1 text-xs text-slate-400">Stored masked on server for verification safety.</p>
              )}
            </div>

            <div>
              <div className="flex items-center justify-between">
                <label htmlFor="seller-gstin" className="block text-sm font-medium text-slate-700">
                  GSTIN {values.hasGst ? '(15 characters)' : '(Optional)'}
                </label>
                <label className="inline-flex cursor-pointer items-center gap-1.5 text-xs font-medium text-slate-600">
                  <input
                    id="seller-has-gst"
                    type="checkbox"
                    checked={Boolean(values.hasGst)}
                    onChange={onToggleGst}
                    className="rounded border-slate-300 text-brand-600 focus:ring-brand-500"
                  />
                  GST Registered
                </label>
              </div>
              <input
                id="seller-gstin"
                type="text"
                maxLength={15}
                disabled={!values.hasGst}
                value={values.gstin}
                onChange={onFieldChange('gstin')}
                placeholder={values.hasGst ? '33ABCDE1234F1Z5' : 'Not applicable / exempt'}
                className={`${inputClass(Boolean(fieldErrors.gstin))} uppercase disabled:bg-slate-100 disabled:text-slate-400`}
              />
              {fieldErrors.gstin ? (
                <p className="mt-1 text-xs text-rose-600">{fieldErrors.gstin}</p>
              ) : (
                <p className="mt-1 text-xs text-slate-400">
                  GST certificate KYC upload is required only when a GSTIN is provided.
                </p>
              )}
            </div>
          </div>
        </section>

        <div className="rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-xs text-slate-600">
          <div className="flex items-center gap-2 font-semibold text-slate-800">
            <ShieldCheck className="h-4 w-4 text-brand-600" />
            Verification Workflow
          </div>
          <p className="mt-1">
            After registering, you will upload private PAN, bank proof, and shop proof documents (plus GST certificate if applicable) before an administrator approves your store.
          </p>
        </div>

        <button
          type="submit"
          disabled={submitting}
          className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
        >
          {submitting ? (
            <>
              <Loader2 className="h-4 w-4 animate-spin" />
              Creating Seller Store...
            </>
          ) : (
            <>
              <Store className="h-4 w-4" />
              Register Seller Account
            </>
          )}
        </button>

        <p className="border-t border-slate-100 pt-4 text-center text-sm text-slate-600">
          Already have a ShopSphere seller account?{' '}
          <Link to="/login" className="font-semibold text-brand-600 hover:text-brand-700">
            Sign in
          </Link>
        </p>
      </form>
    </div>
  );
}

export function SellerRegister() {
  const navigate = useNavigate();
  const { user, loading: authLoading, isAuthenticated, registerSeller } = useAuth();
  const [values, setValues] = useState(INITIAL_VALUES);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [showPassword, setShowPassword] = useState(false);

  useEffect(() => {
    fetchCsrfToken().catch(() => null);
  }, []);

  if (isAuthenticated && user) {
    const target =
      user.role === 'SELLER'
        ? '/seller/dashboard'
        : user.role === 'ADMIN'
        ? '/admin/sellers'
        : '/account';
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

  const handleToggleGst = (event) => {
    const checked = Boolean(event.target.checked);
    setValues((prev) => ({
      ...prev,
      hasGst: checked,
      gstin: checked ? prev.gstin : '',
    }));
    if (!checked && fieldErrors.gstin) {
      setFieldErrors((prev) => {
        const next = { ...prev };
        delete next.gstin;
        return next;
      });
    }
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) {
      return;
    }

    const candidate = {
      ...values,
      gstin: values.hasGst ? values.gstin : '',
    };
    const errors = validateSellerRegisterForm(candidate);
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setSubmitting(true);
    setSubmitError('');
    setFieldErrors({});
    try {
      await registerSeller(candidate);
      navigate('/seller/kyc', {
        replace: true,
        state: { notice: 'Seller store registered! Upload your KYC documents to complete verification.' },
      });
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to complete seller registration right now.');
      setSubmitError(parsed.message);
      if (Object.keys(parsed.validationErrors || {}).length > 0) {
        setFieldErrors(parsed.validationErrors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <SellerRegisterView
      values={values}
      fieldErrors={fieldErrors}
      submitError={submitError}
      submitting={submitting}
      authLoading={authLoading}
      showPassword={showPassword}
      onTogglePassword={() => setShowPassword((prev) => !prev)}
      onFieldChange={handleFieldChange}
      onToggleGst={handleToggleGst}
      onSubmit={handleSubmit}
    />
  );
}

export default SellerRegister;
