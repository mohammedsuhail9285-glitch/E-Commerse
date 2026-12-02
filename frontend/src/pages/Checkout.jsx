import { useEffect, useRef, useState } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, Loader2, Lock, RefreshCw, ShieldCheck } from 'lucide-react';
import { useCart } from '../hooks/useCart';
import { formatINR } from '../utils/formatCurrency';
import {
  buildCreateOrderPayload,
  extractApiError,
  mapBackendOrderValidationErrors,
  placeOrder,
  saveLastOrderReference,
  validateCheckoutForm,
} from '../services/orderService';
import ProductImage from '../components/product/ProductImage';
import Loading from '../components/common/Loading';
import AlertBanner from '../components/common/AlertBanner';

const INITIAL_VALUES = {
  customerName: '',
  customerEmail: '',
  customerPhone: '',
  addressLine1: '',
  addressLine2: '',
  city: '',
  state: '',
  postalCode: '',
  country: 'India',
};

function generateIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `ord-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export function Checkout() {
  const navigate = useNavigate();
  const {
    items,
    totalItems,
    subtotal,
    total,
    hasStockIssues,
    loading,
    syncError,
    refreshCart,
    clearCart,
  } = useCart();

  const [values, setValues] = useState(INITIAL_VALUES);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [idempotencyKey, setIdempotencyKey] = useState(() => generateIdempotencyKey());
  const orderCompletedRef = useRef(false);

  useEffect(() => {
    refreshCart();
  }, [refreshCart]);

  if (orderCompletedRef.current) {
    return <Loading label="Loading your order confirmation..." />;
  }

  if (loading && items.length > 0 && items.every((item) => item.status === 'LOADING')) {
    return <Loading label="Verifying cart availability and current prices..." />;
  }

  if (!loading && items.length === 0) {
    return (
      <Navigate
        to="/cart"
        replace
        state={{ notice: 'Your cart is empty. Add products before proceeding to checkout.' }}
      />
    );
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

    const validation = validateCheckoutForm(values);
    if (Object.keys(validation).length > 0) {
      setFieldErrors(validation);
      setSubmitError('Please fix the highlighted fields before placing your order.');
      return;
    }

    if (hasStockIssues || syncError) {
      setSubmitError('Please resolve cart stock or server availability issues before placing your order.');
      return;
    }

    setSubmitting(true);
    setSubmitError('');
    setFieldErrors({});

    try {
      const payload = buildCreateOrderPayload(values, items, idempotencyKey);
      const savedOrder = await placeOrder(payload);

      orderCompletedRef.current = true;
      saveLastOrderReference(savedOrder.orderNumber, savedOrder.customerEmail);
      clearCart();
      navigate(`/order-confirmation/${encodeURIComponent(savedOrder.orderNumber)}`, {
        replace: true,
        state: { customerEmail: savedOrder.customerEmail },
      });
    } catch (err) {
      const parsed = extractApiError(
        err,
        'Unable to place your order. Please review your cart and try again.'
      );
      setSubmitError(parsed.message);
      const backendFields = mapBackendOrderValidationErrors(parsed.validationErrors);
      if (Object.keys(backendFields).length > 0) {
        setFieldErrors(backendFields);
      }
      // Refresh cart stock/prices in case an item sold out or changed price concurrently
      if (err?.response?.status === 409 || err?.response?.status === 400 || err?.response?.status === 404) {
        setIdempotencyKey(generateIdempotencyKey());
        refreshCart();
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

  const canPlaceOrder =
    !submitting &&
    !loading &&
    !hasStockIssues &&
    !syncError &&
    items.length > 0 &&
    items.every((item) => item.status === 'AVAILABLE');

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <Link
            to="/cart"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 transition hover:text-slate-900"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to Shopping Cart
          </Link>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            Guest Checkout
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Enter your contact details and shipping address to place your order.
          </p>
        </div>

        <button
          type="button"
          onClick={() => refreshCart()}
          disabled={loading || submitting}
          className="inline-flex items-center gap-1.5 self-start rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:opacity-60 sm:self-auto"
        >
          <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
          Verify Latest Prices &amp; Stock
        </button>
      </div>

      {syncError && (
        <AlertBanner
          variant="error"
          message={syncError}
          action={
            <button
              type="button"
              onClick={() => refreshCart()}
              className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
            >
              Retry
            </button>
          }
        />
      )}

      {hasStockIssues && (
        <AlertBanner
          variant="error"
          message="One or more items in your cart are unavailable or exceed available stock. Please adjust them in your cart before placing this order."
          action={
            <Link
              to="/cart"
              className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
            >
              Update Cart
            </Link>
          }
        />
      )}

      {submitError && (
        <AlertBanner
          variant="error"
          message={submitError}
          onDismiss={() => setSubmitError('')}
        />
      )}

      <form onSubmit={handleSubmit} noValidate className="grid grid-cols-1 gap-8 lg:grid-cols-12">
        <div className="space-y-6 lg:col-span-7">
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-lg font-bold text-slate-900">1. Customer Information</h2>
            <p className="mt-1 text-xs text-slate-500">
              Your email is used together with your order number to verify guest order lookup.
            </p>

            <div className="mt-5 grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <label htmlFor="checkout-name" className="block text-sm font-medium text-slate-700">
                  Full Name <span className="text-rose-500">*</span>
                </label>
                <input
                  id="checkout-name"
                  type="text"
                  autoComplete="name"
                  value={values.customerName}
                  onChange={handleFieldChange('customerName')}
                  placeholder="e.g., Aarav Sharma"
                  className={inputClass(Boolean(fieldErrors.customerName))}
                />
                {fieldErrors.customerName && (
                  <p className="mt-1 text-xs text-rose-600">{fieldErrors.customerName}</p>
                )}
              </div>

              <div>
                <label htmlFor="checkout-email" className="block text-sm font-medium text-slate-700">
                  Email Address <span className="text-rose-500">*</span>
                </label>
                <input
                  id="checkout-email"
                  type="email"
                  autoComplete="email"
                  value={values.customerEmail}
                  onChange={handleFieldChange('customerEmail')}
                  placeholder="you@example.com"
                  className={inputClass(Boolean(fieldErrors.customerEmail))}
                />
                {fieldErrors.customerEmail && (
                  <p className="mt-1 text-xs text-rose-600">{fieldErrors.customerEmail}</p>
                )}
              </div>

              <div>
                <label htmlFor="checkout-phone" className="block text-sm font-medium text-slate-700">
                  Phone Number <span className="text-rose-500">*</span>
                </label>
                <input
                  id="checkout-phone"
                  type="tel"
                  autoComplete="tel"
                  value={values.customerPhone}
                  onChange={handleFieldChange('customerPhone')}
                  placeholder="+91 9876543210"
                  className={inputClass(Boolean(fieldErrors.customerPhone))}
                />
                {fieldErrors.customerPhone && (
                  <p className="mt-1 text-xs text-rose-600">{fieldErrors.customerPhone}</p>
                )}
              </div>
            </div>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-lg font-bold text-slate-900">2. Shipping Address</h2>
            <p className="mt-1 text-xs text-slate-500">
              Where should we deliver your order?
            </p>

            <div className="mt-5 grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <label htmlFor="addr-line1" className="block text-sm font-medium text-slate-700">
                  Address Line 1 <span className="text-rose-500">*</span>
                </label>
                <input
                  id="addr-line1"
                  type="text"
                  autoComplete="address-line1"
                  value={values.addressLine1}
                  onChange={handleFieldChange('addressLine1')}
                  placeholder="House / Flat No., Building, Street"
                  className={inputClass(Boolean(fieldErrors.addressLine1))}
                />
                {fieldErrors.addressLine1 && (
                  <p className="mt-1 text-xs text-rose-600">{fieldErrors.addressLine1}</p>
                )}
              </div>

              <div className="sm:col-span-2">
                <label htmlFor="addr-line2" className="block text-sm font-medium text-slate-700">
                  Address Line 2 <span className="text-xs font-normal text-slate-400">(Optional)</span>
                </label>
                <input
                  id="addr-line2"
                  type="text"
                  autoComplete="address-line2"
                  value={values.addressLine2}
                  onChange={handleFieldChange('addressLine2')}
                  placeholder="Landmark, Apartment, Area"
                  className={inputClass(Boolean(fieldErrors.addressLine2))}
                />
                {fieldErrors.addressLine2 && (
                  <p className="mt-1 text-xs text-rose-600">{fieldErrors.addressLine2}</p>
                )}
              </div>

              <div>
                <label htmlFor="addr-city" className="block text-sm font-medium text-slate-700">
                  City <span className="text-rose-500">*</span>
                </label>
                <input
                  id="addr-city"
                  type="text"
                  autoComplete="address-level2"
                  value={values.city}
                  onChange={handleFieldChange('city')}
                  placeholder="Bengaluru"
                  className={inputClass(Boolean(fieldErrors.city))}
                />
                {fieldErrors.city && (
                  <p className="mt-1 text-xs text-rose-600">{fieldErrors.city}</p>
                )}
              </div>

              <div>
                <label htmlFor="addr-state" className="block text-sm font-medium text-slate-700">
                  State <span className="text-rose-500">*</span>
                </label>
                <input
                  id="addr-state"
                  type="text"
                  autoComplete="address-level1"
                  value={values.state}
                  onChange={handleFieldChange('state')}
                  placeholder="Karnataka"
                  className={inputClass(Boolean(fieldErrors.state))}
                />
                {fieldErrors.state && (
                  <p className="mt-1 text-xs text-rose-600">{fieldErrors.state}</p>
                )}
              </div>

              <div>
                <label htmlFor="addr-postal" className="block text-sm font-medium text-slate-700">
                  Postal Code <span className="text-rose-500">*</span>
                </label>
                <input
                  id="addr-postal"
                  type="text"
                  autoComplete="postal-code"
                  value={values.postalCode}
                  onChange={handleFieldChange('postalCode')}
                  placeholder="560001"
                  className={inputClass(Boolean(fieldErrors.postalCode))}
                />
                {fieldErrors.postalCode && (
                  <p className="mt-1 text-xs text-rose-600">{fieldErrors.postalCode}</p>
                )}
              </div>

              <div>
                <label htmlFor="addr-country" className="block text-sm font-medium text-slate-700">
                  Country <span className="text-rose-500">*</span>
                </label>
                <input
                  id="addr-country"
                  type="text"
                  autoComplete="country-name"
                  value={values.country}
                  onChange={handleFieldChange('country')}
                  placeholder="India"
                  className={inputClass(Boolean(fieldErrors.country))}
                />
                {fieldErrors.country && (
                  <p className="mt-1 text-xs text-rose-600">{fieldErrors.country}</p>
                )}
              </div>
            </div>
          </section>
        </div>

        <aside className="lg:col-span-5" aria-label="Checkout order summary">
          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:sticky lg:top-24">
            <h2 className="text-lg font-bold text-slate-900">Order Summary</h2>

            <ul className="mt-4 max-h-80 divide-y divide-slate-100 overflow-y-auto pr-1">
              {items.map((item) => {
                const product = item.product;
                const name = product?.name || `Product #${item.productId}`;
                return (
                  <li key={item.productId} className="flex items-start gap-3 py-3">
                    <div className="h-14 w-14 shrink-0 overflow-hidden rounded-lg border border-slate-200 bg-slate-100">
                      <ProductImage
                        src={product?.imageUrl}
                        alt={name}
                        iconSize="h-5 w-5"
                      />
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-semibold text-slate-900">{name}</p>
                      <p className="mt-0.5 text-xs text-slate-500">
                        {product ? formatINR(product.price) : '—'} &times; {item.quantity}
                      </p>
                      {item.issue && (
                        <p className="mt-1 text-xs font-medium text-rose-600">{item.issue}</p>
                      )}
                    </div>
                    <div className="text-right text-sm font-semibold text-slate-900">
                      {item.available ? formatINR(item.subtotal) : '—'}
                    </div>
                  </li>
                );
              })}
            </ul>

            <dl className="mt-4 space-y-2.5 border-t border-slate-200 pt-4 text-sm">
              <div className="flex items-center justify-between text-slate-600">
                <dt>Total Units</dt>
                <dd className="font-medium text-slate-900">{totalItems}</dd>
              </div>
              <div className="flex items-center justify-between text-slate-600">
                <dt>Order Subtotal</dt>
                <dd className="font-medium text-slate-900">{formatINR(subtotal)}</dd>
              </div>
            </dl>

            <div className="mt-4 flex items-baseline justify-between border-t border-slate-200 pt-4">
              <span className="text-base font-bold text-slate-900">Order Total</span>
              <span className="text-2xl font-bold tracking-tight text-slate-900">
                {formatINR(total)}
              </span>
            </div>

            <div className="mt-4 space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs text-slate-600">
              <div className="flex items-center gap-2 font-medium text-slate-700">
                <ShieldCheck className="h-4 w-4 text-emerald-600" />
                <span>Server-verified INR pricing &amp; atomic stock check</span>
              </div>
              <p>
                Payment processing is not enabled in Phase 4; orders are recorded directly with status <span className="font-semibold text-slate-800">PLACED</span>.
              </p>
            </div>

            <button
              type="submit"
              disabled={!canPlaceOrder}
              className="mt-5 inline-flex w-full items-center justify-center gap-2 rounded-lg bg-brand-600 px-5 py-3 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:bg-slate-200 disabled:text-slate-500 disabled:shadow-none"
            >
              {submitting ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  Placing Order...
                </>
              ) : (
                <>
                  <CheckCircle2 className="h-4 w-4" />
                  Place Order ({formatINR(total)})
                </>
              )}
            </button>

            <p className="mt-3 flex items-center justify-center gap-1.5 text-[11px] text-slate-400">
              <Lock className="h-3 w-3" />
              Protected against duplicate order submission
            </p>
          </div>
        </aside>
      </form>
    </div>
  );
}

export default Checkout;
