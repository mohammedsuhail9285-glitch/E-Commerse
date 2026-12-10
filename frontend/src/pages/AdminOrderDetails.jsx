import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  Banknote,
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
  recordAdminCodCollection,
  updateAdminOrderStatus,
  updateAdminSellerOrderStatus,
} from '../services/adminService';
import { formatPaymentMethodLabel } from '../services/orderService';
import { formatINR } from '../utils/formatCurrency';
import { getRemainingCodPayable } from '../utils/orderAmounts';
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
  updatingSubOrderKey = '',
  recordingCodCollectionKey = '',
  codCollectionAmounts = {},
  confirmTarget = null,
  confirmSubTarget = null,
  onDismissFeedback,
  onRetry,
  onRequestStatusChange,
  onConfirmStatusChange,
  onRequestSubOrderStatusChange,
  onCodCollectionAmountChange,
  onRecordCodCollection,
  onConfirmSubOrderStatusChange,
  onCancelDialog,
}) {
  const remainingCodPayable = getRemainingCodPayable(order);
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
          {order.manualReviewRequired && (
            <AlertBanner
              variant="warning"
              message={`Manual Payment / Refund Review Required: ${
                order.manualReviewReason ||
                'Paid cancellation or late capture requires manual Razorpay dashboard verification (not settled).'
              }`}
            />
          )}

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
                  {order.fulfillmentSummary && (
                    <span className="inline-flex items-center rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-700 ring-1 ring-inset ring-indigo-600/20">
                      {order.fulfillmentSummary}
                    </span>
                  )}
                </div>
                <p className="mt-2 flex items-start gap-1.5 text-xs text-slate-500">
                  <ShieldCheck className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                  <span>
                    {order.paymentMethod === 'COD'
                      ? 'Delivery does not record COD collection. Record the amount received for each shipped seller shipment; the parent payment status updates from those records.'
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
                  <dt className="text-xs text-slate-400">Original checkout total</dt>
                  <dd className="text-lg font-bold text-slate-900">
                    {formatINR(order.totalAmount)}
                  </dd>
                </div>
                {remainingCodPayable !== null && (
                  <div className="border-t border-slate-100 pt-2">
                    <dt className="text-xs text-slate-400">Remaining COD payable</dt>
                    <dd className="text-lg font-bold text-slate-900">
                      {formatINR(remainingCodPayable)}
                    </dd>
                  </div>
                )}
              </dl>
            </section>
          </div>

          {Array.isArray(order.sellerOrders) && order.sellerOrders.length > 0 && (
            <section
              aria-label="Seller shipments management"
              className="space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
            >
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 pb-4">
                <div>
                  <h2 className="text-base font-bold text-slate-900">
                    Seller Shipments ({order.sellerOrders.length})
                  </h2>
                  <p className="text-xs text-slate-500">
                    Manage individual seller or ShopSphere Direct sub-orders independently. Paid cancellations flag refund review without marking settled.
                  </p>
                </div>
              </div>

              <div className="space-y-4">
                {order.sellerOrders.map((subOrder) => {
                  const subAllowed = Array.isArray(subOrder.allowedNextStatuses)
                    ? subOrder.allowedNextStatuses
                    : [];
                  const subBusyKey = updatingSubOrderKey || '';
                  const collectionKey = `COD:${subOrder.subOrderNumber}`;
                  const isRecordingCollection = recordingCodCollectionKey === collectionKey;
                  const isCollectibleShipment = ['SHIPPED', 'DELIVERED'].includes(subOrder.status);
                  const codAmount = codCollectionAmounts[subOrder.subOrderNumber]
                    ?? Number(subOrder.subtotalAmount || 0).toFixed(2);
                  return (
                    <div
                      key={subOrder.id || subOrder.subOrderNumber}
                      className="rounded-xl border border-slate-200 bg-slate-50/50 p-4"
                    >
                      <div className="flex flex-col gap-3 border-b border-slate-200 pb-3 lg:flex-row lg:items-center lg:justify-between">
                        <div>
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-mono text-sm font-bold text-slate-900">
                              {subOrder.subOrderNumber}
                            </span>
                            <OrderStatusBadge status={subOrder.status} />
                            {order.paymentMethod === 'COD' && (
                              <PaymentStatusBadge paymentStatus={subOrder.codCollection ? 'PAID' : 'UNPAID'} />
                            )}
                            {subOrder.houseSeller && (
                              <span className="rounded-full bg-indigo-50 px-2 py-0.5 text-[11px] font-semibold text-indigo-700 ring-1 ring-inset ring-indigo-600/20">
                                House Seller
                              </span>
                            )}
                          </div>
                          <p className="mt-1 text-xs text-slate-600">
                            Seller: <span className="font-semibold text-slate-800">{subOrder.sellerName}</span> &bull;{' '}
                            Subtotal: <span className="font-semibold text-slate-900">{formatINR(subOrder.subtotalAmount)}</span> &bull;{' '}
                            Commission ({Number(subOrder.commissionRate ?? 0).toFixed(2)}%): {formatINR(subOrder.commissionAmount ?? 0)} &bull;{' '}
                            Net Seller: <span className="font-semibold text-slate-900">{formatINR(subOrder.netSellerAmount)}</span>
                          </p>
                          {(subOrder.carrierName || subOrder.trackingNumber) && (
                            <p className="mt-1 text-xs text-slate-600">
                              Tracking:{' '}
                              <span className="font-mono font-semibold text-slate-800">
                                {[subOrder.carrierName, subOrder.trackingNumber].filter(Boolean).join(' • ')}
                              </span>
                            </p>
                          )}
                          {order.paymentMethod === 'COD' && subOrder.codCollection && (
                            <p className="mt-2 rounded-md border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800">
                              COD received: <span className="font-semibold">{formatINR(subOrder.codCollection.amount)}</span>
                              {' • '}{formatAdminDate(subOrder.codCollection.collectedAt)}
                              {subOrder.collectedByAdmin && <> • Recorded by {subOrder.collectedByAdmin}</>}
                            </p>
                          )}
                          {subOrder.cancellationReason && (
                            <p className="mt-1 text-xs text-rose-700">
                              Reason: {subOrder.cancellationReason}
                            </p>
                          )}
                        </div>

                        <div className="flex flex-wrap items-center gap-2">
                          {order.paymentMethod === 'COD' && !subOrder.codCollection && isCollectibleShipment && (
                            <form
                              className="flex flex-wrap items-end gap-2 rounded-lg border border-amber-200 bg-amber-50 p-2"
                              onSubmit={(event) => {
                                event.preventDefault();
                                onRecordCodCollection?.(subOrder, codAmount);
                              }}
                            >
                              <label className="text-[11px] font-semibold text-amber-900">
                                COD amount received
                                <input
                                  aria-label={`COD amount received for ${subOrder.subOrderNumber}`}
                                  type="number"
                                  min="0.01"
                                  step="0.01"
                                  required
                                  value={codAmount}
                                  onChange={(event) => onCodCollectionAmountChange?.(subOrder.subOrderNumber, event.target.value)}
                                  className="mt-1 block w-32 rounded-md border border-amber-300 bg-white px-2.5 py-1.5 text-xs text-slate-900 focus:border-amber-500 focus:outline-none focus:ring-2 focus:ring-amber-500/20"
                                />
                              </label>
                              <button
                                type="submit"
                                disabled={Boolean(updatingStatus || subBusyKey || recordingCodCollectionKey)}
                                className="inline-flex items-center gap-1.5 rounded-lg bg-amber-700 px-3 py-1.5 text-xs font-semibold text-white transition hover:bg-amber-800 disabled:cursor-not-allowed disabled:opacity-60"
                              >
                                {isRecordingCollection ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Banknote className="h-3.5 w-3.5" />}
                                Record collection
                              </button>
                            </form>
                          )}
                          {subAllowed.map((targetStatus) => {
                            const meta = getStatusActionMeta(targetStatus);
                            const thisKey = `${subOrder.subOrderNumber}:${targetStatus}`;
                            const isBusy = subBusyKey === thisKey;
                            const buttonClass =
                              ACTION_BUTTON_CLASSES[meta.variant] || ACTION_BUTTON_CLASSES.secondary;
                            return (
                              <button
                                key={targetStatus}
                                type="button"
                                disabled={Boolean(updatingStatus || subBusyKey)}
                                onClick={() =>
                                  onRequestSubOrderStatusChange &&
                                  onRequestSubOrderStatusChange(subOrder, targetStatus)
                                }
                                className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-semibold shadow-sm transition disabled:cursor-not-allowed disabled:opacity-60 ${buttonClass}`}
                              >
                                {isBusy && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
                                <span>{isBusy ? 'Updating...' : meta.label}</span>
                              </button>
                            );
                          })}
                        </div>
                      </div>

                      <ul className="mt-2 divide-y divide-slate-200/70">
                        {(subOrder.items || []).map((item) => (
                          <li
                            key={item.id || `${item.productId}-${item.productSku}`}
                            className="flex items-center justify-between gap-3 py-2 text-xs"
                          >
                            <div className="min-w-0">
                              <span className="font-semibold text-slate-900">{item.productName}</span>{' '}
                              <span className="font-mono text-slate-500">({item.productSku})</span> &bull;{' '}
                              {formatINR(item.unitPrice)} &times; {item.quantity}
                            </div>
                            <span className="shrink-0 font-bold text-slate-900">
                              {formatINR(item.lineSubtotal)}
                            </span>
                          </li>
                        ))}
                      </ul>
                    </div>
                  );
                })}
              </div>
            </section>
          )}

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
      {confirmSubTarget && order && (
        <ConfirmDialog
          open={Boolean(confirmSubTarget)}
          title={getStatusActionMeta(confirmSubTarget.targetStatus).confirmTitle || 'Confirm Shipment Update'}
          message={`Update seller shipment ${confirmSubTarget.subOrder.subOrderNumber} (${confirmSubTarget.subOrder.sellerName}) to ${formatOrderStatusLabel(confirmSubTarget.targetStatus)}?${
            confirmSubTarget.targetStatus === 'CANCELLED' && order.paymentStatus === 'PAID'
              ? ' Stock will be restored for this shipment only, and the order will be flagged for manual refund review.'
              : ''
          }`}
          confirmLabel={getStatusActionMeta(confirmSubTarget.targetStatus).label}
          variant={confirmSubTarget.targetStatus === 'CANCELLED' ? 'danger' : 'primary'}
          loadingLabel="Updating..."
          loading={Boolean(updatingSubOrderKey)}
          onConfirm={() =>
            onConfirmSubOrderStatusChange &&
            onConfirmSubOrderStatusChange(confirmSubTarget.subOrder, confirmSubTarget.targetStatus)
          }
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
  const [updatingSubOrderKey, setUpdatingSubOrderKey] = useState('');
  const [recordingCodCollectionKey, setRecordingCodCollectionKey] = useState('');
  const [codCollectionAmounts, setCodCollectionAmounts] = useState({});
  const [confirmTarget, setConfirmTarget] = useState(null);
  const [confirmSubTarget, setConfirmSubTarget] = useState(null);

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

  const executeSubOrderStatusUpdate = async (subOrder, targetStatus) => {
    if (!order || !subOrder) return;
    setUpdatingSubOrderKey(`${subOrder.subOrderNumber}:${targetStatus}`);
    setFeedback(null);
    setError('');
    try {
      const updated = await updateAdminSellerOrderStatus(
        order.orderNumber,
        subOrder.subOrderNumber,
        { status: targetStatus }
      );
      setOrder(updated);
      setConfirmSubTarget(null);
      setFeedback({
        variant: 'success',
        message: `Shipment ${subOrder.subOrderNumber} (${subOrder.sellerName}) updated to ${formatOrderStatusLabel(
          targetStatus
        )}.`,
      });
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to update seller shipment status.');
      setConfirmSubTarget(null);
      setFeedback({ variant: 'error', message: parsed.message });
    } finally {
      setUpdatingSubOrderKey('');
    }
  };

  const executeCodCollection = async (subOrder, amount) => {
    if (!order || !subOrder) return;
    const key = `COD:${subOrder.subOrderNumber}`;
    setRecordingCodCollectionKey(key);
    setFeedback(null);
    setError('');
    try {
      const updated = await recordAdminCodCollection(order.orderNumber, subOrder.subOrderNumber, amount);
      setOrder(updated);
      setFeedback({
        variant: 'success',
        message: `COD collection recorded for shipment ${subOrder.subOrderNumber}.`,
      });
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to record COD collection.');
      setFeedback({ variant: 'error', message: parsed.message });
    } finally {
      setRecordingCodCollectionKey('');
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

  const handleRequestSubOrderStatusChange = (subOrder, targetStatus) => {
    const meta = getStatusActionMeta(targetStatus);
    if (meta.requiresConfirm) {
      setConfirmSubTarget({ subOrder, targetStatus });
      return;
    }
    executeSubOrderStatusUpdate(subOrder, targetStatus);
  };

  return (
    <AdminOrderDetailsView
      order={order}
      loading={loading}
      error={error}
      feedback={feedback}
      updatingStatus={updatingStatus}
      updatingSubOrderKey={updatingSubOrderKey}
      recordingCodCollectionKey={recordingCodCollectionKey}
      codCollectionAmounts={codCollectionAmounts}
      confirmTarget={confirmTarget}
      confirmSubTarget={confirmSubTarget}
      onDismissFeedback={() => setFeedback(null)}
      onRetry={loadOrder}
      onRequestStatusChange={handleRequestStatusChange}
      onConfirmStatusChange={executeStatusUpdate}
      onRequestSubOrderStatusChange={handleRequestSubOrderStatusChange}
      onCodCollectionAmountChange={(subOrderNumber, amount) => {
        setCodCollectionAmounts((previous) => ({ ...previous, [subOrderNumber]: amount }));
      }}
      onRecordCodCollection={executeCodCollection}
      onConfirmSubOrderStatusChange={executeSubOrderStatusUpdate}
      onCancelDialog={() => {
        if (!updatingStatus && !updatingSubOrderKey) {
          setConfirmTarget(null);
          setConfirmSubTarget(null);
        }
      }}
    />
  );
}

export default AdminOrderDetails;
