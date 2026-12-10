import { useEffect, useRef, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import {
  ArrowLeft,
  Banknote,
  CheckCircle2,
  CreditCard,
  Loader2,
  Lock,
  RefreshCw,
  RotateCcw,
  ShieldCheck,
  UserCheck,
  XCircle,
} from 'lucide-react';
import { useAuth } from '../hooks/useAuth';
import { useCart } from '../hooks/useCart';
import { fetchCsrfToken } from '../services/api';
import { formatINR } from '../utils/formatCurrency';
import {
  buildCreateOrderPayload,
  extractApiError,
  mapBackendOrderValidationErrors,
  PAYMENT_METHODS,
  placeOrder,
  saveLastOrderReference,
  validateCheckoutForm,
} from '../services/orderService';
import {
  buildRazorpayCheckoutOptions,
  cancelPendingOrder,
  createPaymentOrder,
  loadRazorpayScript,
  recordRazorpayFailure,
  verifyRazorpayPayment,
} from '../services/paymentService';
import { groupItemsBySeller } from '../services/sellerOrderService';
import ProductImage from '../components/product/ProductImage';
import Loading from '../components/common/Loading';
import AlertBanner from '../components/common/AlertBanner';

const INITIAL_VALUES = {
  customerName: undefined,
  customerEmail: undefined,
  customerPhone: undefined,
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

function buildPendingStateFromOrder(order) {
  if (!order) return null;
  return {
    orderNumber: order.orderNumber,
    customerEmail: order.customerEmail,
    amountPaise: Math.round(Number(order.totalAmount || 0) * 100),
    currency: 'INR',
    paymentExpiresAt: order.paymentExpiresAt || null,
    order,
  };
}

export function Checkout() {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, isAuthenticated } = useAuth();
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

  const resumedOrder = location.state?.resumeOrder || null;

  const [values, setValues] = useState(() =>
    resumedOrder
      ? {
          customerName: resumedOrder.customerName || '',
          customerEmail: resumedOrder.customerEmail || '',
          customerPhone: resumedOrder.customerPhone || '',
          addressLine1: resumedOrder.shippingAddress?.addressLine1 || '',
          addressLine2: resumedOrder.shippingAddress?.addressLine2 || '',
          city: resumedOrder.shippingAddress?.city || '',
          state: resumedOrder.shippingAddress?.state || '',
          postalCode: resumedOrder.shippingAddress?.postalCode || '',
          country: resumedOrder.shippingAddress?.country || 'India',
        }
      : INITIAL_VALUES
  );
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [paymentNotice, setPaymentNotice] = useState('');
  const [paymentPhase, setPaymentPhase] = useState('IDLE');
  const [paymentMethod, setPaymentMethod] = useState(() =>
    resumedOrder ? PAYMENT_METHODS.RAZORPAY : PAYMENT_METHODS.COD
  );
  const [pendingPayment, setPendingPayment] = useState(() => buildPendingStateFromOrder(resumedOrder));
  const [unverifiedRzpResponse, setUnverifiedRzpResponse] = useState(null);
  const [idempotencyKey, setIdempotencyKey] = useState(() => generateIdempotencyKey());
  const orderCompletedRef = useRef(false);

  const selectedMethod = pendingPayment ? PAYMENT_METHODS.RAZORPAY : paymentMethod;

  const submitting =
    paymentPhase === 'CREATING_ORDER' ||
    paymentPhase === 'PLACING_COD_ORDER' ||
    paymentPhase === 'VERIFYING' ||
    paymentPhase === 'CANCELLING';

  useEffect(() => {
    fetchCsrfToken().catch(() => null);
  }, []);

  useEffect(() => {
    if (!pendingPayment) {
      refreshCart();
    }
  }, [refreshCart, pendingPayment]);

  if (orderCompletedRef.current) {
    return <Loading label="Confirming your order..." />;
  }

  if (!pendingPayment && items.length > 0 && items.every((item) => item.status === 'LOADING')) {
    return <Loading label="Verifying cart availability and current prices..." />;
  }

  if (!loading && !pendingPayment && items.length === 0) {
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

  const effectiveValues = {
    ...values,
    customerName: values.customerName ?? (user?.fullName || ''),
    customerEmail: values.customerEmail ?? (user?.email || ''),
    customerPhone: values.customerPhone ?? (user?.phone || ''),
  };

  const verifyCompletedPayment = async (rzpPayload, orderMeta) => {
    setPaymentPhase('VERIFYING');
    setSubmitError('');
    setPaymentNotice('');

    try {
      const verification = await verifyRazorpayPayment({
        orderNumber: orderMeta.orderNumber,
        razorpayOrderId: rzpPayload.razorpay_order_id,
        razorpayPaymentId: rzpPayload.razorpay_payment_id,
        razorpaySignature: rzpPayload.razorpay_signature,
        customerEmail: orderMeta.customerEmail,
      });

      if (!verification.verified) {
        setSubmitError(verification.message || 'Payment verification failed.');
        setPaymentPhase('FAILED');
        return;
      }

      orderCompletedRef.current = true;
      setUnverifiedRzpResponse(null);
      saveLastOrderReference(verification.order.orderNumber, verification.order.customerEmail);
      clearCart();
      navigate(`/order-confirmation/${encodeURIComponent(verification.order.orderNumber)}`, {
        replace: true,
        state: { customerEmail: verification.order.customerEmail },
      });
    } catch (err) {
      const parsed = extractApiError(
        err,
        'Unable to verify payment signature on the server. Your cart has been preserved.'
      );
      setUnverifiedRzpResponse({ rzpPayload, orderMeta });
      setSubmitError(parsed.message);
      setPaymentPhase('FAILED');
    }
  };

  const openRazorpayCheckout = async (paymentSession, contactValues) => {
    const RazorpayConstructor = await loadRazorpayScript();
    const orderMeta = {
      orderNumber: paymentSession.order.orderNumber,
      customerEmail: paymentSession.order.customerEmail,
      razorpayOrderId: paymentSession.razorpayOrderId,
      amountPaise: paymentSession.amountPaise,
      currency: paymentSession.currency,
      paymentExpiresAt: paymentSession.paymentExpiresAt,
      order: paymentSession.order,
    };

    let modalOutcomeHandled = false;

    const options = buildRazorpayCheckoutOptions({
      paymentSession,
      formValues: contactValues,
      onSuccess: (rzpResponse) => {
        modalOutcomeHandled = true;
        verifyCompletedPayment(rzpResponse, orderMeta);
      },
      onDismiss: async () => {
        if (modalOutcomeHandled) {
          return;
        }
        modalOutcomeHandled = true;
        setPaymentPhase('CANCELLED');
        setPaymentNotice(
          `Payment was cancelled before completion for ${orderMeta.orderNumber}. Your order is not paid — you can retry payment or cancel the reservation.`
        );
        try {
          await recordRazorpayFailure({
            orderNumber: orderMeta.orderNumber,
            razorpayOrderId: orderMeta.razorpayOrderId,
            cancelled: true,
            errorCode: 'CHECKOUT_DISMISSED',
            errorDescription: 'Customer closed the Razorpay Checkout window.',
            customerEmail: orderMeta.customerEmail,
          });
        } catch {
          // Non-fatal; order remains PENDING_PAYMENT
        }
      },
    });

    if (!options.key) {
      throw new Error('Razorpay public key ID is missing. Configure RAZORPAY_KEY_ID on the backend.');
    }

    const razorpayInstance = new RazorpayConstructor(options);
    razorpayInstance.on('payment.failed', async (failureEvent) => {
      if (modalOutcomeHandled) {
        return;
      }
      modalOutcomeHandled = true;
      const errMeta = failureEvent?.error || {};
      const reason = errMeta.description || errMeta.reason || 'Razorpay reported a payment failure.';
      setPaymentPhase('FAILED');
      setSubmitError(`Payment failed: ${reason} No amount was confirmed; you can safely retry.`);
      try {
        await recordRazorpayFailure({
          orderNumber: orderMeta.orderNumber,
          razorpayOrderId: errMeta?.metadata?.order_id || orderMeta.razorpayOrderId,
          razorpayPaymentId: errMeta?.metadata?.payment_id || null,
          errorCode: errMeta.code || 'RAZORPAY_PAYMENT_FAILED',
          errorDescription: reason,
          cancelled: false,
          customerEmail: orderMeta.customerEmail,
        });
      } catch {
        // Ignore secondary logging failure cleanly
      }
    });

    setPaymentPhase('AWAITING_CHECKOUT');
    razorpayInstance.open();
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (submitting) {
      return;
    }

    if (!pendingPayment) {
      const validation = validateCheckoutForm(effectiveValues);
      if (Object.keys(validation).length > 0) {
        setFieldErrors(validation);
        setSubmitError('Please fix the highlighted fields before placing your order.');
        return;
      }
      if (hasStockIssues || syncError) {
        setSubmitError('Please resolve cart stock or server availability issues before placing your order.');
        return;
      }
    }

    setSubmitError('');
    setPaymentNotice('');
    setFieldErrors({});
    setUnverifiedRzpResponse(null);

    if (!pendingPayment && selectedMethod === PAYMENT_METHODS.COD) {
      setPaymentPhase('PLACING_COD_ORDER');
      try {
        const result = await placeOrder(
          buildCreateOrderPayload(effectiveValues, items, idempotencyKey, PAYMENT_METHODS.COD)
        );
        orderCompletedRef.current = true;
        saveLastOrderReference(result.orderNumber, result.customerEmail);
        clearCart();
        navigate(`/order-confirmation/${encodeURIComponent(result.orderNumber)}`, {
          replace: true,
          state: { customerEmail: result.customerEmail },
        });
      } catch (err) {
        const parsed = extractApiError(
          err,
          'Unable to place Cash on Delivery order. Please review your details and try again.'
        );
        setSubmitError(parsed.message);
        const backendFields = mapBackendOrderValidationErrors(parsed.validationErrors);
        if (Object.keys(backendFields).length > 0) {
          setFieldErrors(backendFields);
        }
        setPaymentPhase('FAILED');
        if (
          err?.response?.status === 409 ||
          err?.response?.status === 400 ||
          err?.response?.status === 404
        ) {
          setIdempotencyKey(generateIdempotencyKey());
          refreshCart();
        }
      }
      return;
    }

    setPaymentPhase('CREATING_ORDER');

    try {
      const session = pendingPayment
        ? await createPaymentOrder({
            existingOrderNumber: pendingPayment.orderNumber,
            guestEmail: pendingPayment.customerEmail,
          })
        : await createPaymentOrder({
            orderPayload: buildCreateOrderPayload(
              effectiveValues,
              items,
              idempotencyKey,
              PAYMENT_METHODS.RAZORPAY
            ),
          });

      setPendingPayment({
        orderNumber: session.order.orderNumber,
        customerEmail: session.order.customerEmail,
        razorpayOrderId: session.razorpayOrderId,
        amountPaise: session.amountPaise,
        currency: session.currency,
        paymentExpiresAt: session.paymentExpiresAt,
        order: session.order,
      });

      await openRazorpayCheckout(session, effectiveValues);
    } catch (err) {
      const parsed = extractApiError(
        err,
        err?.message || 'Unable to start Razorpay Checkout. Please review your details and try again.'
      );
      setSubmitError(parsed.message);
      const backendFields = mapBackendOrderValidationErrors(parsed.validationErrors);
      if (Object.keys(backendFields).length > 0) {
        setFieldErrors(backendFields);
      }
      setPaymentPhase('FAILED');
      if (
        !pendingPayment &&
        (err?.response?.status === 409 || err?.response?.status === 400 || err?.response?.status === 404)
      ) {
        setIdempotencyKey(generateIdempotencyKey());
        refreshCart();
      }
    }
  };

  const handleCancelPendingOrder = async () => {
    if (!pendingPayment || submitting) {
      return;
    }
    setPaymentPhase('CANCELLING');
    setSubmitError('');
    setPaymentNotice('');

    try {
      await cancelPendingOrder({
        orderNumber: pendingPayment.orderNumber,
        customerEmail: pendingPayment.customerEmail,
      });
      setPendingPayment(null);
      setUnverifiedRzpResponse(null);
      setIdempotencyKey(generateIdempotencyKey());
      setPaymentPhase('IDLE');
      if (items.length === 0) {
        navigate('/cart', {
          replace: true,
          state: { notice: 'Pending unpaid order cancelled and reserved stock released.' },
        });
        return;
      }
      setPaymentNotice('Pending unpaid order cancelled and reserved inventory released. You can now edit your checkout details.');
      refreshCart();
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to cancel pending order right now.');
      setSubmitError(parsed.message);
      setPaymentPhase('FAILED');
    }
  };

  const summaryItems = pendingPayment?.order?.items
    ? pendingPayment.order.items.map((item) => ({
        productId: item.productId || item.id,
        name: item.productName,
        price: item.unitPrice,
        quantity: item.quantity,
        subtotal: item.lineSubtotal,
        imageUrl: item.productImageUrl,
        sellerId: item.sellerId,
        sellerName: item.sellerName,
        available: true,
        issue: null,
      }))
    : items.map((item) => ({
        productId: item.productId,
        name: item.product?.name || `Product #${item.productId}`,
        price: item.product?.price,
        quantity: item.quantity,
        subtotal: item.subtotal,
        imageUrl: item.product?.imageUrl,
        sellerId: item.product?.sellerId,
        sellerName: item.product?.sellerName,
        available: item.available,
        issue: item.issue,
      }));

  const sellerGroups = groupItemsBySeller(summaryItems);

  const displayUnits = pendingPayment?.order?.totalUnits ?? totalItems;
  const displaySubtotal = pendingPayment?.order?.subtotalAmount ?? subtotal;
  const displayTotal = pendingPayment?.order?.totalAmount ?? total;

  const inputDisabled = Boolean(pendingPayment) || submitting;
  const inputClass = (hasError) =>
    `mt-1.5 w-full rounded-lg border px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 transition focus:outline-none focus:ring-2 disabled:cursor-not-allowed disabled:bg-slate-100 disabled:text-slate-500 ${
      hasError
        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
        : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20'
    }`;

  const canPayNow =
    !submitting &&
    (Boolean(pendingPayment) ||
      (!loading &&
        !hasStockIssues &&
        !syncError &&
        items.length > 0 &&
        items.every((item) => item.status === 'AVAILABLE')));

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
            {isAuthenticated ? 'Checkout & Payment' : 'Guest Checkout & Payment'}
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Enter your contact details and shipping address, then choose Cash on Delivery or Razorpay Test Mode payment.
          </p>
        </div>

        {!pendingPayment && (
          <button
            type="button"
            onClick={() => refreshCart()}
            disabled={loading || submitting}
            className="inline-flex items-center gap-1.5 self-start rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:opacity-60 sm:self-auto"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Verify Latest Prices &amp; Stock
          </button>
        )}
      </div>

      {syncError && !pendingPayment && (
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

      {hasStockIssues && !pendingPayment && (
        <AlertBanner
          variant="error"
          message="One or more items in your cart are unavailable or exceed available stock. Please adjust them in your cart before paying."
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

      {pendingPayment && (
        <AlertBanner
          variant="info"
          message={`Order ${pendingPayment.orderNumber} (${formatINR(displayTotal)}) is reserved awaiting verified payment. Complete payment below or cancel this reservation to edit your cart.`}
        />
      )}

      {paymentNotice && (
        <AlertBanner
          variant="info"
          message={paymentNotice}
          onDismiss={() => setPaymentNotice('')}
        />
      )}

      {submitError && (
        <AlertBanner
          variant="error"
          message={submitError}
          onDismiss={() => setSubmitError('')}
          action={
            unverifiedRzpResponse ? (
              <button
                type="button"
                onClick={() =>
                  verifyCompletedPayment(
                    unverifiedRzpResponse.rzpPayload,
                    unverifiedRzpResponse.orderMeta
                  )
                }
                disabled={submitting}
                className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
              >
                Retry Verification
              </button>
            ) : null
          }
        />
      )}

      <form onSubmit={handleSubmit} noValidate className="grid grid-cols-1 gap-8 lg:grid-cols-12">
        <div className="space-y-6 lg:col-span-7">
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-lg font-bold text-slate-900">1. Customer Information</h2>
            {isAuthenticated ? (
              <p className="mt-2 flex items-center gap-1.5 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800">
                <UserCheck className="h-4 w-4 shrink-0 text-emerald-600" />
                Signed in as <span className="font-semibold">{user.email}</span> &mdash; this order will be saved to your Order History.
              </p>
            ) : (
              <p className="mt-1 text-xs text-slate-500">
                Checking out as guest (your email verifies guest lookup &amp; payment), or{' '}
                <Link
                  to="/login"
                  state={{ from: '/checkout' }}
                  className="font-semibold text-brand-600 hover:text-brand-700"
                >
                  sign in
                </Link>{' '}
                to save orders to your account.
              </p>
            )}

            <div className="mt-5 grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <label htmlFor="checkout-name" className="block text-sm font-medium text-slate-700">
                  Full Name <span className="text-rose-500">*</span>
                </label>
                <input
                  id="checkout-name"
                  type="text"
                  autoComplete="name"
                  disabled={inputDisabled}
                  value={effectiveValues.customerName}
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
                  disabled={inputDisabled}
                  value={effectiveValues.customerEmail}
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
                  disabled={inputDisabled}
                  value={effectiveValues.customerPhone}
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
                  disabled={inputDisabled}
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
                  disabled={inputDisabled}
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
                  disabled={inputDisabled}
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
                  disabled={inputDisabled}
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
                  disabled={inputDisabled}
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
                  disabled={inputDisabled}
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

          <section
            aria-label="Payment method"
            className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
          >
            <h2 className="text-base font-bold text-slate-900">3. Payment Method</h2>
            <p className="mt-1 text-xs text-slate-500">
              {pendingPayment
                ? 'This reserved order is configured for online Razorpay payment.'
                : 'Select how you would like to pay for your order.'}
            </p>

            <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2">
              <button
                type="button"
                disabled={submitting || Boolean(pendingPayment)}
                onClick={() => {
                  setPaymentMethod(PAYMENT_METHODS.COD);
                  setSubmitError('');
                }}
                aria-pressed={selectedMethod === PAYMENT_METHODS.COD}
                className={`flex items-start gap-3 rounded-xl border p-4 text-left transition ${
                  selectedMethod === PAYMENT_METHODS.COD
                    ? 'border-emerald-600 bg-emerald-50/70 ring-2 ring-emerald-500/20'
                    : 'border-slate-200 bg-white hover:border-slate-300 hover:bg-slate-50'
                } ${pendingPayment ? 'cursor-not-allowed opacity-50' : ''}`}
              >
                <Banknote
                  className={`mt-0.5 h-5 w-5 shrink-0 ${
                    selectedMethod === PAYMENT_METHODS.COD ? 'text-emerald-700' : 'text-slate-400'
                  }`}
                />
                <div className="min-w-0 flex-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-semibold text-slate-900">
                      Cash on Delivery (COD)
                    </span>
                    {selectedMethod === PAYMENT_METHODS.COD && (
                      <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
                    )}
                  </div>
                  <p className="mt-1 text-xs text-slate-600">
                    Pay in cash or UPI upon delivery. Order is placed immediately with payment status UNPAID.
                  </p>
                </div>
              </button>

              <button
                type="button"
                disabled={submitting}
                onClick={() => {
                  setPaymentMethod(PAYMENT_METHODS.RAZORPAY);
                  setSubmitError('');
                }}
                aria-pressed={selectedMethod === PAYMENT_METHODS.RAZORPAY}
                className={`flex items-start gap-3 rounded-xl border p-4 text-left transition ${
                  selectedMethod === PAYMENT_METHODS.RAZORPAY
                    ? 'border-brand-600 bg-brand-50/60 ring-2 ring-brand-500/20'
                    : 'border-slate-200 bg-white hover:border-slate-300 hover:bg-slate-50'
                }`}
              >
                <CreditCard
                  className={`mt-0.5 h-5 w-5 shrink-0 ${
                    selectedMethod === PAYMENT_METHODS.RAZORPAY ? 'text-brand-600' : 'text-slate-400'
                  }`}
                />
                <div className="min-w-0 flex-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-semibold text-slate-900">
                      Online Payment (Razorpay)
                    </span>
                    {selectedMethod === PAYMENT_METHODS.RAZORPAY && (
                      <CheckCircle2 className="h-4 w-4 shrink-0 text-brand-600" />
                    )}
                  </div>
                  <p className="mt-1 text-xs text-slate-600">
                    Cards, UPI, or NetBanking via Razorpay Test Mode (requires backend Razorpay keys).
                  </p>
                </div>
              </button>
            </div>
          </section>
        </div>

        <aside className="lg:col-span-5" aria-label="Checkout order summary">
          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:sticky lg:top-24">
            <h2 className="text-lg font-bold text-slate-900">Order Summary</h2>

            {sellerGroups.length > 1 && (
              <p className="mt-2 rounded-lg border border-indigo-200 bg-indigo-50/70 px-3 py-2 text-xs text-indigo-900">
                Single payment across <span className="font-semibold">{sellerGroups.length} seller shipments</span>. Each seller fulfills their own items independently.
              </p>
            )}

            <div className="mt-4 max-h-80 space-y-4 overflow-y-auto pr-1">
              {sellerGroups.map((group, idx) => (
                <div
                  key={group.sellerKey}
                  className={
                    sellerGroups.length > 1
                      ? 'rounded-lg border border-slate-200 bg-slate-50/50 p-3'
                      : ''
                  }
                >
                  <div className="flex items-center justify-between border-b border-slate-200/80 pb-2 text-xs">
                    <span className="font-semibold text-slate-800">
                      {sellerGroups.length > 1
                        ? `Shipment ${idx + 1} · ${group.sellerName}`
                        : `Sold by ${group.sellerName}`}
                    </span>
                    {sellerGroups.length > 1 && (
                      <span className="font-semibold text-slate-900">
                        {formatINR(group.subtotal)}
                      </span>
                    )}
                  </div>
                  <ul className="divide-y divide-slate-100">
                    {group.items.map((item) => (
                      <li key={item.productId} className="flex items-start gap-3 py-3">
                        <div className="h-14 w-14 shrink-0 overflow-hidden rounded-lg border border-slate-200 bg-slate-100">
                          <ProductImage
                            src={item.imageUrl}
                            alt={item.name}
                            iconSize="h-5 w-5"
                          />
                        </div>
                        <div className="min-w-0 flex-1">
                          <p className="truncate text-sm font-semibold text-slate-900">{item.name}</p>
                          <p className="mt-0.5 text-xs text-slate-500">
                            {item.price != null ? formatINR(item.price) : '—'} &times; {item.quantity}
                          </p>
                          {item.issue && (
                            <p className="mt-1 text-xs font-medium text-rose-600">{item.issue}</p>
                          )}
                        </div>
                        <div className="text-right text-sm font-semibold text-slate-900">
                          {item.available ? formatINR(item.subtotal) : '—'}
                        </div>
                      </li>
                    ))}
                  </ul>
                </div>
              ))}
            </div>

            <dl className="mt-4 space-y-2.5 border-t border-slate-200 pt-4 text-sm">
              <div className="flex items-center justify-between text-slate-600">
                <dt>Total Units</dt>
                <dd className="font-medium text-slate-900">{displayUnits}</dd>
              </div>
              <div className="flex items-center justify-between text-slate-600">
                <dt>Order Subtotal</dt>
                <dd className="font-medium text-slate-900">{formatINR(displaySubtotal)}</dd>
              </div>
            </dl>

            <div className="mt-4 flex items-baseline justify-between border-t border-slate-200 pt-4">
              <span className="text-base font-bold text-slate-900">Payable Total</span>
              <span className="text-2xl font-bold tracking-tight text-slate-900">
                {formatINR(displayTotal)}
              </span>
            </div>

            <div className="mt-4 space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs text-slate-600">
              <div className="flex items-center gap-2 font-medium text-slate-700">
                <ShieldCheck className="h-4 w-4 text-emerald-600" />
                <span>
                  {selectedMethod === PAYMENT_METHODS.COD
                    ? 'Cash on Delivery & server-verified INR total'
                    : 'Razorpay Test Mode & server-verified INR amount'}
                </span>
              </div>
              <p>
                {selectedMethod === PAYMENT_METHODS.COD
                  ? `Your total (${formatINR(displayTotal)}) is verified by the server from PostgreSQL prices. You will pay upon delivery.`
                  : `Payment amount (${formatINR(displayTotal)}) and cryptographic signature are validated by the backend before confirming your order.`}
              </p>
            </div>

            <div className="mt-5 space-y-3">
              <button
                type="submit"
                disabled={!canPayNow}
                className={`inline-flex w-full items-center justify-center gap-2 rounded-lg px-5 py-3 text-sm font-semibold text-white shadow-sm transition disabled:cursor-not-allowed disabled:bg-slate-200 disabled:text-slate-500 disabled:shadow-none ${
                  selectedMethod === PAYMENT_METHODS.COD
                    ? 'bg-emerald-600 hover:bg-emerald-700'
                    : 'bg-brand-600 hover:bg-brand-700'
                }`}
              >
                {paymentPhase === 'PLACING_COD_ORDER' ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" />
                    Placing Cash on Delivery Order...
                  </>
                ) : paymentPhase === 'CREATING_ORDER' ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" />
                    Preparing Razorpay Payment...
                  </>
                ) : paymentPhase === 'VERIFYING' ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" />
                    Verifying Payment Signature...
                  </>
                ) : paymentPhase === 'CANCELLING' ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" />
                    Cancelling Pending Order...
                  </>
                ) : pendingPayment ? (
                  <>
                    <RotateCcw className="h-4 w-4" />
                    Retry Payment with Razorpay ({formatINR(displayTotal)})
                  </>
                ) : selectedMethod === PAYMENT_METHODS.COD ? (
                  <>
                    <Banknote className="h-4 w-4" />
                    Place Order — Cash on Delivery ({formatINR(displayTotal)})
                  </>
                ) : (
                  <>
                    <CreditCard className="h-4 w-4" />
                    Pay with Razorpay ({formatINR(displayTotal)})
                  </>
                )}
              </button>

              {pendingPayment && (
                <button
                  type="button"
                  onClick={handleCancelPendingOrder}
                  disabled={submitting}
                  className="inline-flex w-full items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:opacity-60"
                >
                  <XCircle className="h-4 w-4 text-slate-500" />
                  Cancel Pending Order &amp; Edit Cart
                </button>
              )}
            </div>

            <p className="mt-3 flex items-center justify-center gap-1.5 text-[11px] text-slate-400">
              <Lock className="h-3 w-3" />
              {selectedMethod === PAYMENT_METHODS.COD
                ? 'Cart clears only after server confirms your COD order'
                : 'Cart clears only after server-side payment verification'}
            </p>
          </div>
        </aside>
      </form>
    </div>
  );
}

export default Checkout;
