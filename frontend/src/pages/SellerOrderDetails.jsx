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
  Truck,
  User,
  X,
} from 'lucide-react';
import { fetchMySellerProfile } from '../services/sellerService';
import {
  extractApiError,
  fetchSellerOrderDetails,
  formatAdminDate,
  formatOrderStatusLabel,
  getStatusActionMeta,
  updateSellerOrderStatus,
} from '../services/sellerOrderService';
import { formatPaymentMethodLabel } from '../services/orderService';
import { formatINR } from '../utils/formatCurrency';
import useEscapeKey from '../utils/useEscapeKey';
import SellerNav from '../components/seller/SellerNav';
import { SellerStatusBadge } from '../components/seller/SellerStatusBadge';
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

export function ShipmentTransitionModal({
  modalState = null,
  submitting = false,
  onChange,
  onCancel,
  onSubmit,
}) {
  useEscapeKey(Boolean(modalState), onCancel, submitting);

  if (!modalState) {
    return null;
  }

  const isCancel = modalState.status === 'CANCELLED';

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="shipment-transition-title"
    >
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-xl">
        <div className="flex items-start justify-between gap-3">
          <div>
            <h2 id="shipment-transition-title" className="text-lg font-bold text-slate-900">
              {isCancel ? 'Cancel Unpaid Shipment' : 'Mark Shipment as Shipped'}
            </h2>
            <p className="mt-0.5 font-mono text-xs text-slate-500">
              {modalState.subOrderNumber}
            </p>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onCancel}
            aria-label="Close dialog"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600 disabled:opacity-50"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <form onSubmit={onSubmit} className="mt-4 space-y-4">
          {isCancel ? (
            <>
              <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
                Cancelling restores reserved stock exclusively for items in this shipment without affecting sibling sellers.
              </p>
              <div>
                <label
                  htmlFor="shipment-cancel-reason"
                  className="block text-sm font-medium text-slate-700"
                >
                  Cancellation Reason (Optional)
                </label>
                <textarea
                  id="shipment-cancel-reason"
                  rows={3}
                  maxLength={500}
                  value={modalState.cancellationReason || ''}
                  onChange={(event) =>
                    onChange({ ...modalState, cancellationReason: event.target.value })
                  }
                  placeholder="e.g., Batch out of stock or unable to fulfill locally"
                  className="mt-1.5 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
                />
              </div>
            </>
          ) : (
            <>
              <div>
                <label
                  htmlFor="shipment-carrier"
                  className="block text-sm font-medium text-slate-700"
                >
                  Courier / Carrier (Optional)
                </label>
                <input
                  id="shipment-carrier"
                  type="text"
                  maxLength={80}
                  value={modalState.carrierName || ''}
                  onChange={(event) => onChange({ ...modalState, carrierName: event.target.value })}
                  placeholder="e.g., DTDC, BlueDart, ST Courier"
                  className="mt-1.5 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
                />
              </div>
              <div>
                <label
                  htmlFor="shipment-tracking"
                  className="block text-sm font-medium text-slate-700"
                >
                  Tracking Number / AWB (Optional)
                </label>
                <input
                  id="shipment-tracking"
                  type="text"
                  maxLength={100}
                  value={modalState.trackingNumber || ''}
                  onChange={(event) =>
                    onChange({ ...modalState, trackingNumber: event.target.value })
                  }
                  placeholder="e.g., AWB-2026-998811"
                  className="mt-1.5 w-full rounded-lg border border-slate-300 font-mono text-sm text-slate-900 focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
                />
              </div>
            </>
          )}

          <div className="flex items-center justify-end gap-3 border-t border-slate-200 pt-4">
            <button
              type="button"
              onClick={onCancel}
              disabled={submitting}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-60"
            >
              Close
            </button>
            <button
              type="submit"
              disabled={submitting}
              className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold text-white shadow-sm disabled:opacity-60 ${
                isCancel ? 'bg-rose-600 hover:bg-rose-700' : 'bg-brand-600 hover:bg-brand-700'
              }`}
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
              <span>{isCancel ? 'Cancel Shipment' : 'Confirm Shipped'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

export function SellerOrderDetailsView({
  seller = null,
  order = null,
  loading = false,
  error = '',
  feedback = null,
  updatingStatus = '',
  confirmTarget = null,
  transitionModal = null,
  onDismissFeedback,
  onRetry,
  onRequestStatusChange,
  onConfirmStatusChange,
  onCancelDialog,
  onTransitionModalChange,
  onSubmitTransitionModal,
  onCloseTransitionModal,
}) {
  const allowedNext = Array.isArray(order?.allowedNextStatuses) ? order.allowedNextStatuses : [];
  const isOperational = seller ? Boolean(seller.operational) : true;

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <Link
            to="/seller/orders"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 transition hover:text-slate-900"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to Seller Orders
          </Link>
          <div className="mt-2 flex flex-wrap items-center gap-2.5">
            <h1 className="font-mono text-2xl font-bold tracking-tight text-slate-900">
              {order?.subOrderNumber || 'Shipment Details'}
            </h1>
            {seller && <SellerStatusBadge status={seller.approvalStatus} />}
          </div>
          {order && (
            <p className="mt-1 text-xs text-slate-500">
              Parent Order:{' '}
              <span className="font-mono font-semibold text-slate-700">
                {order.parentOrderNumber}
              </span>{' '}
              &bull; Placed {formatAdminDate(order.createdAt)} &bull; Updated{' '}
              {formatAdminDate(order.updatedAt)}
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

      <SellerNav />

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
                className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 hover:bg-rose-200"
              >
                Retry
              </button>
            )
          }
        />
      )}

      {loading && !order ? (
        <Loading label="Loading seller shipment details..." />
      ) : !order ? null : (
        <>
          <section
            aria-label="Shipment fulfilment actions"
            className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
          >
            <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
              <div>
                <div className="flex flex-wrap items-center gap-2.5">
                  <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Shipment Status:
                  </span>
                  <OrderStatusBadge status={order.status} />
                  <PaymentStatusBadge paymentStatus={order.paymentStatus} />
                </div>
                {order.paymentMethod === 'COD' && (
                  <div className="mt-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs">
                    {order.codCollected ? (
                      <p className="font-medium text-emerald-800">
                        COD collected: {formatINR(order.codCollectedAmount)}
                        {order.codCollectedAt ? ` • ${formatAdminDate(order.codCollectedAt)}` : ''}
                      </p>
                    ) : (
                      <p className="text-slate-600">
                        COD cash collection is recorded by an administrator after collection.
                      </p>
                    )}
                  </div>
                )}
                <p className="mt-2 flex items-start gap-1.5 text-xs text-slate-500">
                  <ShieldCheck className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
                  <span>
                    {order.paymentMethod === 'COD'
                      ? (order.codCollected
                          ? 'COD was collected and recorded by an administrator. Shipment delivery does not record payment.'
                          : 'COD is unpaid for this shipment. Marking it delivered will not record cash collection.')
                      : order.paymentStatus === 'PAID'
                      ? 'Online payment verified. Shipments marked PAID cannot be cancelled directly by sellers; escalate refund cancellations to an administrator.'
                      : 'You may advance fulfilment or cancel eligible unshipped items before dispatch.'}
                  </span>
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-2.5">
                {!isOperational ? (
                  <span className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs font-medium text-amber-800">
                    Storefront is currently non-operational; status changes are paused.
                  </span>
                ) : allowedNext.length === 0 ? (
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
                Delivery Contact
              </h2>
              <dl className="mt-4 space-y-2.5 text-sm">
                <div>
                  <dt className="text-xs text-slate-400">Recipient Name</dt>
                  <dd className="font-medium text-slate-900">{order.customerName}</dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-400">Delivery Phone</dt>
                  <dd className="font-medium text-slate-900">{order.customerPhone}</dd>
                </div>
                <p className="pt-1 text-xs text-slate-500">
                  Buyer email is hidden for marketplace privacy.
                </p>
              </dl>
            </section>

            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h2 className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-slate-700">
                <MapPin className="h-4 w-4 text-brand-600" />
                Shipping Destination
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
                <p className="mt-4 text-sm text-slate-500">No shipping address recorded.</p>
              )}
            </section>

            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h2 className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-slate-700">
                <CreditCard className="h-4 w-4 text-brand-600" />
                Payment &amp; Commission
              </h2>
              <dl className="mt-4 space-y-2 text-sm">
                <div className="flex items-center justify-between">
                  <dt className="text-xs text-slate-400">Method</dt>
                  <dd className="font-medium text-slate-900">
                    {formatPaymentMethodLabel(order.paymentMethod)}
                  </dd>
                </div>
                <div className="flex items-center justify-between">
                  <dt className="text-xs text-slate-400">Shipment Subtotal</dt>
                  <dd className="font-semibold text-slate-900">
                    {formatINR(order.subtotalAmount)}
                  </dd>
                </div>
                <div className="flex items-center justify-between">
                  <dt className="text-xs text-slate-400">
                    Platform Commission ({Number(order.commissionRate ?? 0).toFixed(2)}%)
                  </dt>
                  <dd className="font-medium text-slate-700">
                    &minus; {formatINR(order.commissionAmount ?? 0)}
                  </dd>
                </div>
                <div className="flex items-center justify-between border-t border-slate-100 pt-2">
                  <dt className="text-xs font-semibold text-slate-600">Net Seller Amount</dt>
                  <dd className="text-lg font-bold text-slate-900">
                    {formatINR(order.netSellerAmount)}
                  </dd>
                </div>
              </dl>
            </section>
          </div>

          {(order.trackingNumber || order.carrierName || order.cancellationReason) && (
            <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex flex-wrap items-center gap-4 text-xs text-slate-600">
                {(order.carrierName || order.trackingNumber) && (
                  <div className="flex items-center gap-2">
                    <Truck className="h-4 w-4 text-brand-600" />
                    <span>
                      Tracking:{' '}
                      <strong className="font-mono text-slate-900">
                        {[order.carrierName, order.trackingNumber].filter(Boolean).join(' • ')}
                      </strong>
                    </span>
                  </div>
                )}
                {order.cancellationReason && (
                  <div className="text-rose-700">
                    Cancellation Reason: <strong>{order.cancellationReason}</strong>
                  </div>
                )}
              </div>
            </section>
          )}

          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <div className="flex items-center justify-between border-b border-slate-200 pb-4">
              <h2 className="flex items-center gap-2 text-base font-bold text-slate-900">
                <Package className="h-4 w-4 text-brand-600" />
                Shipment Items ({order.totalUnits} {order.totalUnits === 1 ? 'unit' : 'units'})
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
          </section>
        </>
      )}

      <ShipmentTransitionModal
        modalState={transitionModal}
        submitting={Boolean(updatingStatus)}
        onChange={onTransitionModalChange}
        onCancel={onCloseTransitionModal}
        onSubmit={onSubmitTransitionModal}
      />

      {confirmTarget && order && (
        <ConfirmDialog
          open={Boolean(confirmTarget)}
          title={getStatusActionMeta(confirmTarget).confirmTitle || 'Confirm Status Update'}
          message={`Mark shipment ${order.subOrderNumber} as ${formatOrderStatusLabel(confirmTarget)}?`}
          confirmLabel={getStatusActionMeta(confirmTarget).label}
          variant="primary"
          loadingLabel="Updating..."
          loading={Boolean(updatingStatus)}
          onConfirm={() => onConfirmStatusChange && onConfirmStatusChange(confirmTarget)}
          onCancel={onCancelDialog}
        />
      )}
    </div>
  );
}

export function SellerOrderDetails() {
  const { subOrderNumber } = useParams();

  const [seller, setSeller] = useState(null);
  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [feedback, setFeedback] = useState(null);
  const [updatingStatus, setUpdatingStatus] = useState('');
  const [confirmTarget, setConfirmTarget] = useState(null);
  const [transitionModal, setTransitionModal] = useState(null);

  const loadOrder = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [profileData, orderData] = await Promise.all([
        fetchMySellerProfile().catch(() => null),
        fetchSellerOrderDetails(subOrderNumber),
      ]);
      setSeller(profileData);
      setOrder(orderData);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load shipment details.');
      setError(parsed.message);
      setOrder(null);
    } finally {
      setLoading(false);
    }
  }, [subOrderNumber]);

  useEffect(() => {
    loadOrder();
  }, [loadOrder]);

  const executeTransition = async (payload) => {
    if (!order) return;
    setUpdatingStatus(payload.status);
    setFeedback(null);
    setError('');
    try {
      const updated = await updateSellerOrderStatus(order.subOrderNumber, payload);
      setOrder(updated);
      setConfirmTarget(null);
      setTransitionModal(null);
      setFeedback({
        variant: 'success',
        message: `Shipment ${updated.subOrderNumber} status updated to ${formatOrderStatusLabel(
          updated.status
        )}.`,
      });
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to update shipment status.');
      setConfirmTarget(null);
      setTransitionModal(null);
      setFeedback({ variant: 'error', message: parsed.message });
    } finally {
      setUpdatingStatus('');
    }
  };

  const handleRequestStatusChange = (targetStatus) => {
    if (!order) return;
    if (targetStatus === 'SHIPPED' || targetStatus === 'CANCELLED') {
      setTransitionModal({
        subOrderNumber: order.subOrderNumber,
        status: targetStatus,
        carrierName: order.carrierName || '',
        trackingNumber: order.trackingNumber || '',
        cancellationReason: '',
      });
      return;
    }
    if (targetStatus === 'DELIVERED') {
      setConfirmTarget(targetStatus);
      return;
    }
    executeTransition({ status: targetStatus });
  };

  const handleSubmitTransitionModal = (event) => {
    event.preventDefault();
    if (!transitionModal) return;
    executeTransition({
      status: transitionModal.status,
      carrierName: transitionModal.carrierName,
      trackingNumber: transitionModal.trackingNumber,
      cancellationReason: transitionModal.cancellationReason,
    });
  };

  return (
    <SellerOrderDetailsView
      seller={seller}
      order={order}
      loading={loading}
      error={error}
      feedback={feedback}
      updatingStatus={updatingStatus}
      confirmTarget={confirmTarget}
      transitionModal={transitionModal}
      onDismissFeedback={() => setFeedback(null)}
      onRetry={loadOrder}
      onRequestStatusChange={handleRequestStatusChange}
      onConfirmStatusChange={(status) => executeTransition({ status })}
      onCancelDialog={() => !updatingStatus && setConfirmTarget(null)}
      onTransitionModalChange={setTransitionModal}
      onSubmitTransitionModal={handleSubmitTransitionModal}
      onCloseTransitionModal={() => !updatingStatus && setTransitionModal(null)}
    />
  );
}

export default SellerOrderDetails;
