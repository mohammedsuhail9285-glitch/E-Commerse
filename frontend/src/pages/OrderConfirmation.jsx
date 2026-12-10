import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowLeft,
  Banknote,
  CheckCircle2,
  Clock,
  CreditCard,
  Lock,
  MapPin,
  Package,
  Search,
  User,
  XCircle,
} from 'lucide-react';
import { formatINR } from '../utils/formatCurrency';
import { getRemainingCodPayable } from '../utils/orderAmounts';
import {
  extractApiError,
  formatPaymentMethodLabel,
  getLastOrderReference,
  isOrderPaid,
  lookupGuestOrder,
  PAYMENT_METHODS,
  saveLastOrderReference,
} from '../services/orderService';
import { fetchMyOrderDetails } from '../services/authService';
import { useAuth } from '../hooks/useAuth';
import { OrderStatusBadge, PaymentStatusBadge } from '../components/admin/OrderStatusBadge';
import ProductImage from '../components/product/ProductImage';
import Loading from '../components/common/Loading';
import AlertBanner from '../components/common/AlertBanner';

const DATE_FORMATTER = new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium',
  timeStyle: 'short',
});

export function OrderConfirmation() {
  const { orderNumber: paramOrderNumber } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const { loading: authLoading, isAuthenticated } = useAuth();

  const initialEmail =
    location.state?.customerEmail || getLastOrderReference(paramOrderNumber);

  const [lookupOrderNumber, setLookupOrderNumber] = useState(paramOrderNumber || '');
  const [lookupEmail, setLookupEmail] = useState(initialEmail || '');
  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(Boolean(paramOrderNumber));
  const [error, setError] = useState('');

  const fetchOrder = useCallback(async (orderNo, email) => {
    setLoading(true);
    setError('');
    try {
      const data = await lookupGuestOrder({
        orderNumber: orderNo,
        customerEmail: email,
      });
      setOrder(data);
      saveLastOrderReference(data.orderNumber, data.customerEmail);
    } catch (err) {
      const parsed = extractApiError(
        err,
        'Unable to locate an order with that order number and email.'
      );
      setError(parsed.message);
      setOrder(null);
    } finally {
      setLoading(false);
    }
  }, []);

  const fetchAuthenticatedOrder = useCallback(async (orderNo) => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchMyOrderDetails(orderNo);
      setOrder(data);
    } catch (err) {
      const parsed = extractApiError(
        err,
        'Unable to load this order. Please verify your permissions or use guest lookup.'
      );
      setError(parsed.message);
      setOrder(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (authLoading) {
      return;
    }
    if (paramOrderNumber) {
      setLookupOrderNumber(paramOrderNumber);
      if (isAuthenticated && !location.state?.forceGuestLookup) {
        fetchAuthenticatedOrder(paramOrderNumber);
        return;
      }
      const emailToUse =
        location.state?.customerEmail || getLastOrderReference(paramOrderNumber);
      if (emailToUse) {
        setLookupEmail(emailToUse);
        fetchOrder(paramOrderNumber, emailToUse);
      } else {
        setOrder(null);
        setLoading(false);
      }
    } else {
      setOrder(null);
      setLoading(false);
    }
  }, [paramOrderNumber, location.state, authLoading, isAuthenticated, fetchOrder, fetchAuthenticatedOrder]);

  const handleLookupSubmit = (event) => {
    event.preventDefault();
    if (!lookupOrderNumber.trim() || !lookupEmail.trim()) {
      setError('Both order number and customer email are required.');
      return;
    }
    fetchOrder(lookupOrderNumber, lookupEmail);
  };

  if (loading) {
    return <Loading label="Retrieving your saved order details..." />;
  }

  if (!order) {
    return (
      <div className="mx-auto max-w-xl space-y-6">
        <div>
          <Link
            to="/products"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 transition hover:text-slate-900"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to Catalogue
          </Link>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-slate-900">
            {paramOrderNumber ? 'Verify Email to View Order' : 'Guest Order Lookup'}
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Enter your order number and the email address used at checkout to retrieve order details.
          </p>
        </div>

        {error && <AlertBanner variant="error" message={error} />}

        <form
          onSubmit={handleLookupSubmit}
          className="space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
        >
          <div>
            <label htmlFor="lookup-order-no" className="block text-sm font-medium text-slate-700">
              Order Number <span className="text-rose-500">*</span>
            </label>
            <input
              id="lookup-order-no"
              type="text"
              value={lookupOrderNumber}
              onChange={(event) => setLookupOrderNumber(event.target.value)}
              placeholder="e.g., SHOP-2026-000001"
              className="mt-1.5 w-full rounded-lg border border-slate-300 px-3.5 py-2.5 font-mono text-sm text-slate-900 focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
            />
          </div>

          <div>
            <label htmlFor="lookup-email" className="block text-sm font-medium text-slate-700">
              Customer Email <span className="text-rose-500">*</span>
            </label>
            <input
              id="lookup-email"
              type="email"
              value={lookupEmail}
              onChange={(event) => setLookupEmail(event.target.value)}
              placeholder="you@example.com"
              className="mt-1.5 w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm text-slate-900 focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
            />
          </div>

          <button
            type="submit"
            className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700"
          >
            <Search className="h-4 w-4" />
            Find Order Details
          </button>

          <p className="flex items-center gap-1.5 text-xs text-slate-500">
            <Lock className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            {isAuthenticated
              ? 'View your personal orders anytime in My Account, or look up a previous guest order here.'
              : 'Guest order details require both matching order number and email. Sign in to view your full Order History.'}
          </p>
        </form>
      </div>
    );
  }

  const address = order.shippingAddress;
  const formattedDate = order.createdAt
    ? DATE_FORMATTER.format(new Date(order.createdAt))
    : 'Just now';

  const isCod = order.paymentMethod === PAYMENT_METHODS.COD;
  const remainingCodPayable = getRemainingCodPayable(order);
  const isPaid = isOrderPaid(order);
  const isCancelled = order.status === 'CANCELLED' || order.paymentStatus === 'CANCELLED';
  const isFailed = order.paymentStatus === 'FAILED';
  const isPendingPayment = !isPaid && !isCancelled && order.status === 'PENDING_PAYMENT';
  const isCodPlaced = isCod && !isPaid && !isCancelled && !isFailed && order.status === 'PLACED';

  const bannerConfig = isPaid
    ? {
        border: 'border-emerald-200',
        iconBg: 'bg-emerald-50 text-emerald-600',
        Icon: CheckCircle2,
        badge: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
        badgeText: `${formatPaymentMethodLabel(order.paymentMethod)} • Payment: PAID • Status: ${order.status}`,
        title: 'Order Confirmed',
        subtitle: `Thank you, ${order.customerName}. Your payment has been verified and your order is confirmed.`,
      }
    : isCodPlaced
      ? {
          border: 'border-emerald-200',
          iconBg: 'bg-emerald-50 text-emerald-600',
          Icon: Banknote,
          badge: 'bg-amber-50 text-amber-800 ring-amber-600/20',
          badgeText: `Cash on Delivery • Payment: ${order.paymentStatus || 'UNPAID'} • Status: ${order.status}`,
          title: 'Order Placed — Cash on Delivery',
          subtitle: `Thank you, ${order.customerName}. Your Cash on Delivery order is placed. Remaining COD payable: ${formatINR(remainingCodPayable ?? order.totalAmount)} (currently ${order.paymentStatus || 'UNPAID'}).`,
        }
    : isCancelled
      ? {
          border: 'border-slate-300',
          iconBg: 'bg-slate-100 text-slate-600',
          Icon: XCircle,
          badge: 'bg-slate-100 text-slate-700 ring-slate-500/20',
          badgeText: `${formatPaymentMethodLabel(order.paymentMethod)} • Payment: ${order.paymentStatus || 'CANCELLED'} • Status: ${order.status}`,
          title: 'Order Cancelled',
          subtitle: 'This order was cancelled and any reserved inventory has been released. No payment was captured.',
        }
      : isFailed || isPendingPayment
        ? {
            border: isFailed ? 'border-rose-200' : 'border-amber-200',
            iconBg: isFailed ? 'bg-rose-50 text-rose-600' : 'bg-amber-50 text-amber-600',
            Icon: isFailed ? AlertTriangle : Clock,
            badge: isFailed
              ? 'bg-rose-50 text-rose-700 ring-rose-600/20'
              : 'bg-amber-50 text-amber-800 ring-amber-600/20',
            badgeText: `${formatPaymentMethodLabel(order.paymentMethod)} • Payment: ${order.paymentStatus || 'PENDING'} • Status: ${order.status}`,
            title: isFailed ? 'Payment Failed — Order Unpaid' : 'Awaiting Payment',
            subtitle: isFailed
              ? 'The last payment attempt failed. Your order is not paid — complete payment to confirm this order.'
              : 'This order is awaiting verified Razorpay payment and has not been marked as paid.',
          }
        : {
            border: 'border-slate-200',
            iconBg: 'bg-indigo-50 text-indigo-600',
            Icon: Clock,
            badge: 'bg-slate-100 text-slate-700 ring-slate-500/20',
            badgeText: `${formatPaymentMethodLabel(order.paymentMethod)} • Payment: ${order.paymentStatus || 'UNPAID'} • Status: ${order.status}`,
            title: 'Order Recorded',
            subtitle: `Order summary for ${order.customerName}.`,
          };

  const StatusIcon = bannerConfig.Icon;

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <section className={`rounded-2xl border bg-white p-6 shadow-sm sm:p-8 ${bannerConfig.border}`}>
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div className="flex items-start gap-4">
            <div className={`flex h-12 w-12 shrink-0 items-center justify-center rounded-full ${bannerConfig.iconBg}`}>
              <StatusIcon className="h-7 w-7" />
            </div>
            <div>
              <span className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${bannerConfig.badge}`}>
                {bannerConfig.badgeText}
              </span>
              <h1 className="mt-2 text-2xl font-bold tracking-tight text-slate-900">
                {bannerConfig.title}
              </h1>
              <p className="mt-1 text-sm text-slate-600">
                {bannerConfig.subtitle}
              </p>
              {(isPendingPayment || isFailed) && !isCancelled && (
                <div className="mt-4">
                  <button
                    type="button"
                    onClick={() => navigate('/checkout', { state: { resumeOrder: order } })}
                    className="inline-flex items-center gap-2 rounded-lg bg-brand-600 px-4 py-2 text-xs font-semibold text-white transition hover:bg-brand-700"
                  >
                    <CreditCard className="h-3.5 w-3.5" />
                    {isFailed ? 'Retry Razorpay Payment' : 'Complete Payment Now'}
                  </button>
                </div>
              )}
            </div>
          </div>

          <div className="rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-left sm:text-right">
            <p className="text-xs font-medium uppercase tracking-wide text-slate-500">
              Order Number
            </p>
            <p className="mt-0.5 font-mono text-base font-bold text-slate-900">
              {order.orderNumber}
            </p>
            <p className="mt-1 text-xs text-slate-500">{formattedDate}</p>
            {order.paidAt && (
              <p className="mt-1 text-xs font-medium text-emerald-700">
                Paid {DATE_FORMATTER.format(new Date(order.paidAt))}
              </p>
            )}
          </div>
        </div>
      </section>

      <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h2 className="flex items-center gap-2 text-sm font-bold uppercase tracking-wide text-slate-700">
            <User className="h-4 w-4 text-brand-600" />
            Customer Details
          </h2>
          <dl className="mt-4 space-y-2 text-sm text-slate-600">
            <div>
              <dt className="text-xs text-slate-400">Name</dt>
              <dd className="font-medium text-slate-900">{order.customerName}</dd>
            </div>
            <div>
              <dt className="text-xs text-slate-400">Email</dt>
              <dd className="font-medium text-slate-900">{order.customerEmail}</dd>
            </div>
            <div>
              <dt className="text-xs text-slate-400">Phone</dt>
              <dd className="font-medium text-slate-900">{order.customerPhone}</dd>
            </div>
            <div className="grid grid-cols-2 gap-3 border-t border-slate-100 pt-3">
              <div>
                <dt className="text-xs text-slate-400">Payment Method</dt>
                <dd className="font-medium text-slate-900">
                  {formatPaymentMethodLabel(order.paymentMethod)}
                </dd>
              </div>
              <div>
                <dt className="text-xs text-slate-400">Payment Status</dt>
                <dd className="font-semibold text-slate-900">
                  {order.paymentStatus || (isCod ? 'UNPAID' : 'PENDING')}
                </dd>
              </div>
            </div>
          </dl>
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h2 className="flex items-center gap-2 text-sm font-bold uppercase tracking-wide text-slate-700">
            <MapPin className="h-4 w-4 text-brand-600" />
            Shipping Address
          </h2>
          {address && (
            <address className="mt-4 space-y-1 text-sm not-italic leading-relaxed text-slate-700">
              <p className="font-medium text-slate-900">{address.addressLine1}</p>
              {address.addressLine2 && <p>{address.addressLine2}</p>}
              <p>
                {address.city}, {address.state} &mdash; {address.postalCode}
              </p>
              <p>{address.country}</p>
            </address>
          )}
        </section>
      </div>

      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 pb-4">
          <h2 className="flex items-center gap-2 text-base font-bold text-slate-900">
            <Package className="h-4 w-4 text-brand-600" />
            Ordered Items ({order.totalUnits} {order.totalUnits === 1 ? 'unit' : 'units'})
          </h2>
          {order.fulfillmentSummary && (
            <span className="inline-flex items-center rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-700 ring-1 ring-inset ring-indigo-600/20">
              {order.fulfillmentSummary}
            </span>
          )}
        </div>

        {Array.isArray(order.sellerOrders) && order.sellerOrders.length > 0 ? (
          <div className="mt-4 space-y-4">
            {order.sellerOrders.map((subOrder) => (
              <div
                key={subOrder.id || subOrder.subOrderNumber}
                className="rounded-xl border border-slate-200 bg-slate-50/40 p-4"
              >
                <div className="flex flex-col gap-2 border-b border-slate-200 pb-3 sm:flex-row sm:items-center sm:justify-between">
                  <div>
                    <p className="text-sm font-semibold text-slate-900">
                      Sold by {subOrder.sellerName}
                    </p>
                    <p className="mt-0.5 font-mono text-xs text-slate-500">
                      Shipment: {subOrder.subOrderNumber}
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <OrderStatusBadge status={subOrder.status} />
                    {isCod && <PaymentStatusBadge paymentStatus={subOrder.paymentStatus || 'UNPAID'} />}
                    <span className="text-sm font-bold text-slate-900">
                      {formatINR(subOrder.subtotalAmount)}
                    </span>
                  </div>
                </div>

                {isCod && (
                  <p className={`mt-2 text-xs ${subOrder.codCollection ? 'text-emerald-800' : 'text-slate-600'}`}>
                    {subOrder.codCollection
                      ? `COD collected: ${formatINR(subOrder.codCollection.amount)}${subOrder.codCollection.collectedAt ? ` • ${DATE_FORMATTER.format(new Date(subOrder.codCollection.collectedAt))}` : ''}`
                      : 'COD collection has not been recorded for this shipment.'}
                  </p>
                )}

                {(subOrder.trackingNumber || subOrder.carrierName) && (
                  <p className="mt-2 text-xs text-slate-600">
                    Tracking:{' '}
                    <span className="font-semibold text-slate-800">
                      {[subOrder.carrierName, subOrder.trackingNumber].filter(Boolean).join(' • ')}
                    </span>
                  </p>
                )}

                {subOrder.status === 'CANCELLED' && subOrder.cancellationReason && (
                  <p className="mt-2 rounded-md border border-rose-200 bg-rose-50 px-2.5 py-1.5 text-xs text-rose-700">
                    Cancellation note: {subOrder.cancellationReason}
                  </p>
                )}

                <ul className="mt-2 divide-y divide-slate-200/70">
                  {(subOrder.items || []).map((item) => (
                    <li
                      key={item.id || `${item.productId}-${item.productSku}`}
                      className="flex flex-col gap-3 py-3 sm:flex-row sm:items-center sm:justify-between"
                    >
                      <div className="flex items-center gap-4">
                        <div className="h-14 w-14 shrink-0 overflow-hidden rounded-lg border border-slate-200 bg-white">
                          <ProductImage
                            src={item.productImageUrl}
                            alt={item.productName}
                            iconSize="h-5 w-5"
                          />
                        </div>
                        <div>
                          <p className="font-semibold text-slate-900">{item.productName}</p>
                          <p className="mt-0.5 text-xs text-slate-500">
                            {item.productBrand} &bull; SKU:{' '}
                            <span className="font-mono">{item.productSku}</span>
                          </p>
                          <p className="mt-1 text-xs text-slate-600">
                            Unit price: {formatINR(item.unitPrice)} &times; {item.quantity}
                          </p>
                        </div>
                      </div>

                      <div className="text-left sm:text-right">
                        <p className="text-xs text-slate-400">Item Subtotal</p>
                        <p className="text-sm font-bold text-slate-900">
                          {formatINR(item.lineSubtotal)}
                        </p>
                      </div>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        ) : (
          <ul className="divide-y divide-slate-100">
            {(order.items || []).map((item) => (
              <li
                key={item.id || `${item.productId}-${item.productSku}`}
                className="flex flex-col gap-3 py-4 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="flex items-center gap-4">
                  <div className="h-16 w-16 shrink-0 overflow-hidden rounded-lg border border-slate-200 bg-slate-100">
                    <ProductImage
                      src={item.productImageUrl}
                      alt={item.productName}
                      iconSize="h-5 w-5"
                    />
                  </div>
                  <div>
                    <p className="font-semibold text-slate-900">{item.productName}</p>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {item.productBrand} &bull; SKU: <span className="font-mono">{item.productSku}</span>
                    </p>
                    <p className="mt-1 text-xs text-slate-600">
                      Unit price: {formatINR(item.unitPrice)} &times; {item.quantity}
                    </p>
                  </div>
                </div>

                <div className="text-left sm:text-right">
                  <p className="text-xs text-slate-400">Subtotal</p>
                  <p className="text-base font-bold text-slate-900">
                    {formatINR(item.lineSubtotal)}
                  </p>
                </div>
              </li>
            ))}
          </ul>
        )}

        <div className="mt-4 space-y-2 border-t border-slate-200 pt-4 text-sm">
          <div className="flex items-center justify-between text-slate-600">
            <span>Order Subtotal</span>
            <span className="font-medium text-slate-900">{formatINR(order.subtotalAmount)}</span>
          </div>
          <div className="flex items-baseline justify-between border-t border-slate-100 pt-3">
            <span className="text-base font-bold text-slate-900">Original checkout total</span>
            <span className="text-2xl font-bold tracking-tight text-slate-900">
              {formatINR(order.totalAmount)}
            </span>
          </div>
          {remainingCodPayable !== null && (
            <div className="flex items-center justify-between text-slate-600">
              <span>Remaining COD payable</span>
              <span className="font-semibold text-slate-900">{formatINR(remainingCodPayable)}</span>
            </div>
          )}
        </div>
      </section>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link
          to="/products"
          className="inline-flex items-center justify-center gap-2 rounded-lg bg-brand-600 px-5 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700"
        >
          Continue Shopping
        </Link>

        <button
          type="button"
          onClick={() => {
            setOrder(null);
            setLookupOrderNumber('');
            setLookupEmail('');
            navigate('/orders/lookup');
          }}
          className="inline-flex items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50"
        >
          <Search className="h-4 w-4" />
          Look Up Another Order
        </button>
      </div>
    </div>
  );
}

export default OrderConfirmation;
