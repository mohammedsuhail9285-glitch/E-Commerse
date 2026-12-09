import { useCallback, useEffect, useState } from 'react';
import { Loader2, Save } from 'lucide-react';
import {
  BUSINESS_TYPE_OPTIONS,
  extractApiError,
  fetchMySellerProfile,
  updateMySellerProfile,
  validateSellerProfileForm,
} from '../services/sellerService';
import SellerNav from '../components/seller/SellerNav';
import { SellerStatusBadge } from '../components/seller/SellerStatusBadge';
import AlertBanner from '../components/common/AlertBanner';
import Loading from '../components/common/Loading';

function toFormValues(seller) {
  return {
    ownerName: seller?.ownerName || '',
    shopName: seller?.shopName || '',
    businessName: seller?.businessName || '',
    businessType: seller?.businessType || 'PROPRIETORSHIP',
    description: seller?.description || '',
    supportEmail: seller?.supportEmail || seller?.accountEmail || '',
    supportPhone: seller?.supportPhone || '',
    addressLine1: seller?.addressLine1 || '',
    addressLine2: seller?.addressLine2 || '',
    city: seller?.city || '',
    state: seller?.state || '',
    postalCode: seller?.postalCode || '',
    serviceCities: seller?.serviceCities || '',
    panNumber: '',
    gstin: seller?.gstin || '',
  };
}

export function SellerProfileView({
  seller,
  values,
  fieldErrors = {},
  loading = false,
  saving = false,
  loadError = '',
  saveError = '',
  saveSuccess = '',
  onFieldChange,
  onSubmit,
}) {
  if (loading && !seller) {
    return (
      <div className="space-y-6">
        <SellerNav />
        <Loading label="Loading shop profile..." />
      </div>
    );
  }

  const inputClass = (hasError) =>
    `mt-1.5 w-full rounded-lg border px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 transition focus:outline-none focus:ring-2 ${
      hasError
        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
        : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20'
    }`;

  const safeValues = values || toFormValues(seller);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
              Shop & Business Profile
            </h1>
            {seller && <SellerStatusBadge status={seller.approvalStatus} />}
          </div>
          <p className="mt-1 text-sm text-slate-600">
            Update store contact details, business address, and serviceable cities.
          </p>
        </div>
        {seller && (
          <div className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-600">
            Store slug: <span className="font-mono font-semibold text-slate-900">{seller.slug}</span>
          </div>
        )}
      </div>

      <SellerNav />

      {loadError && <AlertBanner variant="error" message={loadError} />}
      {saveError && <AlertBanner variant="error" message={saveError} />}
      {saveSuccess && <AlertBanner variant="success" message={saveSuccess} />}
      {seller?.approvalStatus === 'APPROVED' && (
        <AlertBanner
          variant="info"
          message="Changes to legal business name, business type, PAN, or GSTIN will pause storefront operations and require admin re-verification."
        />
      )}

      {seller && (
        <form
          onSubmit={onSubmit}
          noValidate
          className="space-y-5 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:p-8"
        >
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="prof-owner-name" className="block text-sm font-medium text-slate-700">
                Owner Name <span className="text-rose-500">*</span>
              </label>
              <input
                id="prof-owner-name"
                type="text"
                value={safeValues.ownerName}
                onChange={onFieldChange('ownerName')}
                className={inputClass(Boolean(fieldErrors.ownerName))}
              />
              {fieldErrors.ownerName && <p className="mt-1 text-xs text-rose-600">{fieldErrors.ownerName}</p>}
            </div>

            <div>
              <label htmlFor="prof-shop-name" className="block text-sm font-medium text-slate-700">
                Shop Name <span className="text-rose-500">*</span>
              </label>
              <input
                id="prof-shop-name"
                type="text"
                value={safeValues.shopName}
                onChange={onFieldChange('shopName')}
                className={inputClass(Boolean(fieldErrors.shopName))}
              />
              {fieldErrors.shopName && <p className="mt-1 text-xs text-rose-600">{fieldErrors.shopName}</p>}
            </div>

            <div>
              <label htmlFor="prof-business-name" className="block text-sm font-medium text-slate-700">
                Registered Business Name <span className="text-rose-500">*</span>
              </label>
              <input
                id="prof-business-name"
                type="text"
                value={safeValues.businessName}
                onChange={onFieldChange('businessName')}
                className={inputClass(Boolean(fieldErrors.businessName))}
              />
              {fieldErrors.businessName && <p className="mt-1 text-xs text-rose-600">{fieldErrors.businessName}</p>}
            </div>

            <div>
              <label htmlFor="prof-business-type" className="block text-sm font-medium text-slate-700">
                Business Type <span className="text-rose-500">*</span>
              </label>
              <select
                id="prof-business-type"
                value={safeValues.businessType}
                onChange={onFieldChange('businessType')}
                className={inputClass(Boolean(fieldErrors.businessType))}
              >
                {BUSINESS_TYPE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
              {fieldErrors.businessType && <p className="mt-1 text-xs text-rose-600">{fieldErrors.businessType}</p>}
            </div>

            <div>
              <label htmlFor="prof-support-email" className="block text-sm font-medium text-slate-700">
                Support Email <span className="text-rose-500">*</span>
              </label>
              <input
                id="prof-support-email"
                type="email"
                value={safeValues.supportEmail}
                onChange={onFieldChange('supportEmail')}
                className={inputClass(Boolean(fieldErrors.supportEmail))}
              />
              {fieldErrors.supportEmail && <p className="mt-1 text-xs text-rose-600">{fieldErrors.supportEmail}</p>}
            </div>

            <div>
              <label htmlFor="prof-support-phone" className="block text-sm font-medium text-slate-700">
                Support Phone <span className="text-rose-500">*</span>
              </label>
              <input
                id="prof-support-phone"
                type="tel"
                value={safeValues.supportPhone}
                onChange={onFieldChange('supportPhone')}
                className={inputClass(Boolean(fieldErrors.supportPhone))}
              />
              {fieldErrors.supportPhone && <p className="mt-1 text-xs text-rose-600">{fieldErrors.supportPhone}</p>}
            </div>

            <div className="sm:col-span-2">
              <label htmlFor="prof-description" className="block text-sm font-medium text-slate-700">
                Storefront Description
              </label>
              <textarea
                id="prof-description"
                rows={3}
                value={safeValues.description}
                onChange={onFieldChange('description')}
                className={inputClass(false)}
              />
            </div>

            <div>
              <label htmlFor="prof-address-1" className="block text-sm font-medium text-slate-700">
                Address Line 1 <span className="text-rose-500">*</span>
              </label>
              <input
                id="prof-address-1"
                type="text"
                value={safeValues.addressLine1}
                onChange={onFieldChange('addressLine1')}
                className={inputClass(Boolean(fieldErrors.addressLine1))}
              />
              {fieldErrors.addressLine1 && <p className="mt-1 text-xs text-rose-600">{fieldErrors.addressLine1}</p>}
            </div>

            <div>
              <label htmlFor="prof-address-2" className="block text-sm font-medium text-slate-700">
                Address Line 2
              </label>
              <input
                id="prof-address-2"
                type="text"
                value={safeValues.addressLine2}
                onChange={onFieldChange('addressLine2')}
                className={inputClass(false)}
              />
            </div>

            <div>
              <label htmlFor="prof-city" className="block text-sm font-medium text-slate-700">
                City <span className="text-rose-500">*</span>
              </label>
              <input
                id="prof-city"
                type="text"
                value={safeValues.city}
                onChange={onFieldChange('city')}
                className={inputClass(Boolean(fieldErrors.city))}
              />
              {fieldErrors.city && <p className="mt-1 text-xs text-rose-600">{fieldErrors.city}</p>}
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label htmlFor="prof-state" className="block text-sm font-medium text-slate-700">
                  State <span className="text-rose-500">*</span>
                </label>
                <input
                  id="prof-state"
                  type="text"
                  value={safeValues.state}
                  onChange={onFieldChange('state')}
                  className={inputClass(Boolean(fieldErrors.state))}
                />
                {fieldErrors.state && <p className="mt-1 text-xs text-rose-600">{fieldErrors.state}</p>}
              </div>

              <div>
                <label htmlFor="prof-postal" className="block text-sm font-medium text-slate-700">
                  PIN Code <span className="text-rose-500">*</span>
                </label>
                <input
                  id="prof-postal"
                  type="text"
                  value={safeValues.postalCode}
                  onChange={onFieldChange('postalCode')}
                  className={inputClass(Boolean(fieldErrors.postalCode))}
                />
                {fieldErrors.postalCode && <p className="mt-1 text-xs text-rose-600">{fieldErrors.postalCode}</p>}
              </div>
            </div>

            <div className="sm:col-span-2">
              <label htmlFor="prof-service-cities" className="block text-sm font-medium text-slate-700">
                Service Cities <span className="text-rose-500">*</span>
              </label>
              <input
                id="prof-service-cities"
                type="text"
                value={safeValues.serviceCities}
                onChange={onFieldChange('serviceCities')}
                placeholder="Pollachi, Coimbatore"
                className={inputClass(Boolean(fieldErrors.serviceCities))}
              />
              {fieldErrors.serviceCities && (
                <p className="mt-1 text-xs text-rose-600">{fieldErrors.serviceCities}</p>
              )}
            </div>

            <div>
              <label htmlFor="prof-pan" className="block text-sm font-medium text-slate-700">
                Update PAN (Current: {seller.panMasked || 'Not set'})
              </label>
              <input
                id="prof-pan"
                type="text"
                maxLength={10}
                value={safeValues.panNumber}
                onChange={onFieldChange('panNumber')}
                placeholder="Leave blank to keep existing PAN"
                className={`${inputClass(Boolean(fieldErrors.panNumber))} uppercase`}
              />
              {fieldErrors.panNumber && <p className="mt-1 text-xs text-rose-600">{fieldErrors.panNumber}</p>}
            </div>

            <div>
              <label htmlFor="prof-gstin" className="block text-sm font-medium text-slate-700">
                GSTIN (Conditional / Optional)
              </label>
              <input
                id="prof-gstin"
                type="text"
                maxLength={15}
                value={safeValues.gstin}
                onChange={onFieldChange('gstin')}
                placeholder="Leave blank if GST unregistered"
                className={`${inputClass(Boolean(fieldErrors.gstin))} uppercase`}
              />
              {fieldErrors.gstin && <p className="mt-1 text-xs text-rose-600">{fieldErrors.gstin}</p>}
            </div>
          </div>

          <div className="flex justify-end pt-2">
            <button
              type="submit"
              disabled={saving}
              className="inline-flex items-center gap-2 rounded-lg bg-brand-600 px-5 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
            >
              {saving ? <Loader2 className="h-4 w-4 animate-spin" /> : <Save className="h-4 w-4" />}
              <span>{saving ? 'Saving Changes...' : 'Save Shop Profile'}</span>
            </button>
          </div>
        </form>
      )}
    </div>
  );
}

export function SellerProfile() {
  const [seller, setSeller] = useState(null);
  const [values, setValues] = useState(toFormValues(null));
  const [fieldErrors, setFieldErrors] = useState({});
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [saveError, setSaveError] = useState('');
  const [saveSuccess, setSaveSuccess] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setLoadError('');
    try {
      const data = await fetchMySellerProfile();
      setSeller(data);
      setValues(toFormValues(data));
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load your seller profile.');
      setLoadError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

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
    setSaveError('');
    setSaveSuccess('');
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (saving) {
      return;
    }

    const errors = validateSellerProfileForm(values);
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setSaving(true);
    setSaveError('');
    setSaveSuccess('');
    try {
      const updated = await updateMySellerProfile(values);
      setSeller(updated);
      setValues(toFormValues(updated));
      setSaveSuccess('Shop profile updated successfully.');
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to update your seller profile.');
      setSaveError(parsed.message);
      if (Object.keys(parsed.validationErrors || {}).length > 0) {
        setFieldErrors(parsed.validationErrors);
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <SellerProfileView
      seller={seller}
      values={values}
      fieldErrors={fieldErrors}
      loading={loading}
      saving={saving}
      loadError={loadError}
      saveError={saveError}
      saveSuccess={saveSuccess}
      onFieldChange={handleFieldChange}
      onSubmit={handleSubmit}
    />
  );
}

export default SellerProfile;
