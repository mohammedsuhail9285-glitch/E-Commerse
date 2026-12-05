import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  CreditCard,
  Loader2,
  MapPin,
  Package,
  RefreshCw,
  ShieldCheck,
  User,
} from 'lucide-react';
import {
  extractApiError,
  fetchAdminOrderDetails,
  formatAdminDate,
  formatOrderStatusLabel,
  getStatusActionMeta,
  updateAdminOrderStatus,
} from '../services/adminService';
import { formatPaymentMethodLabel } from '../services/orderService';
import { formatINR } from '../utils/formatCurrency';
import AdminNav from '../components/admin/AdminNav';
import { OrderStatusBadge, PaymentStatusBadge } from '../components/admin/OrderStatusBadge';
import ProductImage from '../components/product/ProductImage';
import Loading from '../components/common/Loading';
import AlertBanner from '../components/common/AlertBanner';
import ConfirmDialog from '../components/common/ConfirmDialog';

const ACTION_BUTTON_CLASSES = {
  primary: 'bg-brand-600 text-white hover:bg-brand-700',
  secondary: 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-50',
  success: 'bg-emerald-600 text-white hover:bg-emerald-700',
  danger: 'bg-rose-600 text-white hover:bg-rose-700',
};

export function AdminOrderDetailsView({
  order,
  loading = false,
  error = '',
  feedback = null,
  updatingStatus = '',
  confirmTarget = null,
  onDismissFeedback,
  onRetry,
  onRequestStatusChange,
  onConfirmStatusChange,
  onCancelDialog,
}) {
  const allowedNext = Array.isArray(order?.allowedNextStatuses)
    ? order.allowedNextStatuses
    : [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <Link
            to="/admin/orders"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 transition hover:text-slate-900"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to All Orders
          </Link>
          <h1 className="mt-2 font-mono text-2xl font-bold tracking-tight text-slate-900">
            {order?.orderNumber || 'Order Details'}
          </h1>
          {order && (
            <p className="mt-1 text-xs text-slate-500">
              Placed {formatAdminDate(order.createdAt)} &bull; Last updated{' '}
              {formatAdminDate(order.updatedAt)} &bull;{' '}
              {order.guestOrder ? 'Guest Checkout' : 'Registered Customer'}
            </p>
          )}
        </div>

        {onRetry && (
          <button
            type="button"
            onClick={onRetry}
            disabled={loading || Boolean(updatingStatus)}
            className="inline-flex items-center gap-2 self-start rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 shadow-sm transition hover:bg-slate-50 disabled:opacity-60 sm:self-auto"
          >
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            <span>Refresh</span>
          </button>
        )}
      </div>

      <AdminNav />

      {feedback?.message && (
        <AlertBanner
          variant={feedback.variant || 'success'}
          message={feedback.message}
          onDismiss={onDismissFeedback}
        />
      )}

      {error && (
        <AlertBanner
          variant="error"
          message={error}
          action={
            onRetry && (
              <button
                type="button"
                onClick={onRetry}
                className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
              >
                Retry
              </button>
            )
          }
        />
      )}

      {loading && !order ? (
        <Loading label="Loading order details..." />
      ) : !order ? null : (
        <>
          <section
            aria-label="Order status management"
            className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
          >
            <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
              <div>
                <div className="flex flex-wrap items-center gap-2.5">
                  <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Current Status:
                  </span>
                  <OrderStatusBadge status={order.status} />
                  <PaymentStatusBadge paymentStatus={order.paymentStatus} />
                </div>
                <p className="mt-2 flex items-start gap-1.5 text-xs text-slate-500">
                  <ShieldCheck className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                  <span>
                    {order.paymentMethod === 'COD'
                      ? 'Cash on Delivery fulfillment updates preserve UNPAID payment status. Cancelling an unshipped order restores stock once.'
                      : 'Online Razorpay payment verification is preserved separately; cancelling restores unshipped stock without altering historical payment records.'}
                  </span>
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-2.5">
                {allowedNext.length === 0 ? (
                  <span className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-medium text-slate-600">
                    No further status transitions available ({formatOrderStatusLabel(order.status)})
                  </span>
                ) : (
                  allowedNext.map((targetStatus) => {
                    const meta = getStatusActionMeta(targetStatus);
                    const isBusy = updatingStatus === targetStatus;
                    const buttonClass =
                      ACTION_BUTTON_CLASSES[meta.variant] || ACTION_BUTTON_CLASSES.secondary;
                    return (
                      <button
                        key={targetStatus}
                        type="button"
                        disabled={Boolean(updatingStatus)}
                        onClick={() => onRequestStatusChange && onRequestStatusChange(targetStatus)}
                        className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-xs font-semibold shadow-sm transition disabled:cursor-not-allowed disabled:opacity-60 ${buttonClass}`}
                      >
                        {isBusy && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
                        <span>{isBusy ? 'Updating...' : meta.label}</span>
                      </button>
                    );
                  })
                )}
              </div>
            </div>
          </section>

          <div className="grid grid-cols-1 gap-6 md:grid-cols-3">
            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h2 className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-slate-700">
                <User className="h-4 w-4 text-brand-600" />
                Customer Information
              </h2>
              <dl className="mt-4 space-y-2.5 text-sm">
                <div>
                  <dt className="text-xs text-slate-400">Name</dt>
                  <dd className="font-medium text-slate-900">{order.customerName}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Email</dt>
                  <dd className="break-all font-medium text-slate-900">{order.customerEmail}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Phone</dt>
                  <dd className="font-medium text-slate-900">{order.customerPhone}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Checkout Type</dt>
                  <dd className="font-medium text-slate-900">
                    {order.guestOrder ? 'Guest Order' : 'Registered Customer'}
                  </dd>
                </div>
              </dl>
            </section>

            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h2 className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-slate-700">
                <MapPin className="h-4 w-4 text-brand-600" />
                Delivery Address
              </h2>
              {order.shippingAddress ? (
                <address className="mt-4 space-y-1 text-sm not-italic leading-relaxed text-slate-700">
                  <p className="font-medium text-slate-900">
                    {order.shippingAddress.addressLine1}
                  </p>
                  {order.shippingAddress.addressLine2 && (
                    <p>{order.shippingAddress.addressLine2}</p>
                  )}
                  <p>
                    {order.shippingAddress.city}, {order.shippingAddress.state} &mdash;{' '}
                    {order.shippingAddress.postalCode}
                  </p>
                  <p>{order.shippingAddress.country}</p>
                </address>
              ) : (
                <p className="mt-4 text-sm text-slate-500">No delivery address recorded.</p>
              )}
            </section>

            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h2 className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-slate-700">
                <CreditCard className="h-4 w-4 text-brand-600" />
                Payment &amp; Totals
              </h2>
              <dl className="mt-4 space-y-2.5 text-sm">
                <div>
                  <dt className="text-xs text-slate-400">Payment Method</dt>
                  <dd className="font-medium text-slate-900">
                    {formatPaymentMethodLabel(order.paymentMethod)}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Payment Status</dt>
                  <dd className="mt-0.5">
                    <PaymentStatusBadge paymentStatus={order.paymentStatus} />
                  </dd>
                </div>
                {order.paidAt && (
                  <div>
                    <dt className="text-xs text-slate-400">Paid At</dt>
                    <dd className="font-medium text-emerald-700">
                      {formatAdminDate(order.paidAt)}
                    </dd>
                  </div>
                )}
                <div className="border-t border-slate-100 pt-2">
                  <dt className="text-xs text-slate-400">Final Total</dt>
                  <dd className="text-lg font-bold text-slate-900">
                    {formatINR(order.totalAmount)}
                  </dd>
                </div>
              </dl>
            </section>
          </div>

          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <div className="flex items-center justify-between border-b border-slate-200 pb-4">
              <h2 className="flex items-center gap-2 text-base font-bold text-slate-900">
                <Package className="h-4 w-4 text-brand-600" />
                Ordered Products ({order.totalUnits} {order.totalUnits === 1 ? 'unit' : 'units'})
              </h2>
            </div>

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
                        {item.productBrand} &bull; SKU:{' '}
                        <span className="font-mono">{item.productSku}</span>
                      </p>
                      <p className="mt-1 text-xs text-slate-600">
                        Unit price: {formatINR(item.unitPrice)} &times; {item.quantity}
                      </p>
                    </div>
                  </div>

                  <div className="text-left sm:text-right">
                    <p className="text-xs text-slate-400">Line Subtotal</p>
                    <p className="text-base font-bold text-slate-900">
                      {formatINR(item.lineSubtotal)}
                    </p>
                  </div>
                </li>
              ))}
            </ul>

            <div className="mt-4 space-y-2 border-t border-slate-200 pt-4 text-sm">
              <div className="flex items-center justify-between text-slate-600">
                <span>Subtotal</span>
                <span className="font-medium text-slate-900">{formatINR(order.subtotalAmount)}</span>
              </div>
              <div className="flex items-baseline justify-between border-t border-slate-100 pt-3">
                <span className="text-base font-bold text-slate-900">Final Order Total</span>
                <span className="text-2xl font-bold tracking-tight text-slate-900">
                  {formatINR(order.totalAmount)}
                </span>
              </div>
            </div>
          </section>
        </>
      )}

      {confirmTarget && order && (
        <ConfirmDialog
          open={Boolean(confirmTarget)}
          title={getStatusActionMeta(confirmTarget).confirmTitle || 'Confirm Status Update'}
          message={
            typeof getStatusActionMeta(confirmTarget).confirmMessage === 'function'
              ? getStatusActionMeta(confirmTarget).confirmMessage(order)
              : `Update order ${order.orderNumber} to ${formatOrderStatusLabel(confirmTarget)}?`
          }
          confirmLabel={getStatusActionMeta(confirmTarget).label}
          variant={confirmTarget === 'CANCELLED' ? 'danger' : 'primary'}
          loadingLabel="Updating..."
          loading={Boolean(updatingStatus)}
          onConfirm={() => onConfirmStatusChange && onConfirmStatusChange(confirmTarget)}
          onCancel={onCancelDialog}
        />
      )}
    </div>
  );
}

export function AdminOrderDetails() {
  const { orderNumber } = useParams();

  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState(null);
  const [updatingStatus, setUpdatingStatus] = useState('');
  const [confirmTarget, setConfirmTarget] = useState(null);

  const loadOrder = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchAdminOrderDetails(orderNumber);
      setOrder(data);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load order details.');
      setError(parsed.message);
      setOrder(null);
    } finally {
      setLoading(false);
    }
  }, [orderNumber]);

  useEffect(() => {
    loadOrder();
  }, [loadOrder]);

  const executeStatusUpdate = async (targetStatus) => {
    if (!order) return;
    setUpdatingStatus(targetStatus);
    setFeedback(null);
    setError('');
    try {
      const updated = await updateAdminOrderStatus(order.orderNumber, targetStatus);
      setOrder(updated);
      setConfirmTarget(null);
      setFeedback({
        variant: 'success',
        message: `Order ${updated.orderNumber} status updated to ${formatOrderStatusLabel(
          updated.status
        )}.`,
      });
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to update order status.');
      setConfirmTarget(null);
      setFeedback({ variant: 'error', message: parsed.message });
    } finally {
      setUpdatingStatus('');
    }
  };

  const handleRequestStatusChange = (targetStatus) => {
    const meta = getStatusActionMeta(targetStatus);
    if (meta.requiresConfirm) {
      setConfirmTarget(targetStatus);
      return;
    }
    executeStatusUpdate(targetStatus);
  };

  return (
    <AdminOrderDetailsView
      order={order}
      loading={loading}
      error={error}
      feedback={feedback}
      updatingStatus={updatingStatus}
      confirmTarget={confirmTarget}
      onDismissFeedback={() => setFeedback(null)}
      onRetry={loadOrder}
      onRequestStatusChange={handleRequestStatusChange}
      onConfirmStatusChange={executeStatusUpdate}
      onCancelDialog={() => !updatingStatus && setConfirmTarget(null)}
    />
  );
}

export default AdminOrderDetails;
