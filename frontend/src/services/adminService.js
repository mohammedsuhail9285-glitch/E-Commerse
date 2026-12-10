import api from './api.js';
import { extractApiError } from './productService.js';

export { extractApiError };

export const ORDER_STATUS_OPTIONS = [
  'PENDING_PAYMENT',
  'PLACED',
  'CONFIRMED',
  'PROCESSING',
  'SHIPPED',
  'DELIVERED',
  'CANCELLED',
];

export const PAYMENT_METHOD_OPTIONS = ['COD', 'RAZORPAY'];

export const PAYMENT_STATUS_OPTIONS = [
  'PENDING',
  'UNPAID',
  'PARTIALLY_PAID',
  'PAID',
  'FAILED',
  'CANCELLED',
];

const ORDER_STATUS_LABELS = {
  PENDING_PAYMENT: 'Pending Payment',
  PLACED: 'Placed',
  CONFIRMED: 'Confirmed',
  PROCESSING: 'Processing',
  SHIPPED: 'Shipped',
  DELIVERED: 'Delivered',
  CANCELLED: 'Cancelled',
};

const ORDER_STATUS_BADGE_CLASSES = {
  PENDING_PAYMENT: 'bg-amber-50 text-amber-800 ring-amber-600/20',
  PLACED: 'bg-sky-50 text-sky-800 ring-sky-600/20',
  CONFIRMED: 'bg-indigo-50 text-indigo-800 ring-indigo-600/20',
  PROCESSING: 'bg-violet-50 text-violet-800 ring-violet-600/20',
  SHIPPED: 'bg-blue-50 text-blue-800 ring-blue-600/20',
  DELIVERED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  CANCELLED: 'bg-slate-100 text-slate-700 ring-slate-500/20',
};

const PAYMENT_STATUS_BADGE_CLASSES = {
  PAID: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  PARTIALLY_PAID: 'bg-violet-50 text-violet-700 ring-violet-600/20',
  UNPAID: 'bg-amber-50 text-amber-800 ring-amber-600/20',
  PENDING: 'bg-slate-100 text-slate-700 ring-slate-500/20',
  FAILED: 'bg-rose-50 text-rose-700 ring-rose-600/20',
  CANCELLED: 'bg-slate-100 text-slate-600 ring-slate-400/20',
};

const PAYMENT_STATUS_LABELS = {
  PENDING: 'Pending',
  UNPAID: 'Unpaid',
  PARTIALLY_PAID: 'Partially Paid',
  PAID: 'Paid',
  FAILED: 'Failed',
  CANCELLED: 'Cancelled',
};

const STATUS_ACTION_META = {
  CONFIRMED: {
    label: 'Confirm Order',
    variant: 'primary',
    requiresConfirm: false,
  },
  PROCESSING: {
    label: 'Mark as Processing',
    variant: 'secondary',
    requiresConfirm: false,
  },
  SHIPPED: {
    label: 'Mark as Shipped',
    variant: 'primary',
    requiresConfirm: false,
  },
  DELIVERED: {
    label: 'Mark as Delivered',
    variant: 'success',
    requiresConfirm: true,
    confirmTitle: 'Mark Order as Delivered',
    confirmMessage: (order) =>
      `Mark order ${order.orderNumber} as DELIVERED? This completes fulfillment${
        order.paymentMethod === 'COD'
          ? ' and keeps payment status as UNPAID for Cash on Delivery.'
          : '.'
      }`,
  },
  CANCELLED: {
    label: 'Cancel Order',
    variant: 'danger',
    requiresConfirm: true,
    confirmTitle: 'Cancel Order & Restore Stock',
    confirmMessage: (order) =>
      `Cancel order ${order.orderNumber}? Reserved item stock will be restored back to inventory${
        order.paymentStatus === 'PAID'
          ? ', while preserving its PAID Razorpay payment record.'
          : '.'
      }`,
  },
};

const DATE_TIME_FORMATTER = new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium',
  timeStyle: 'short',
});

export function formatOrderStatusLabel(status) {
  return ORDER_STATUS_LABELS[status] || status || 'Unknown';
}

export function getOrderStatusBadgeClass(status) {
  return ORDER_STATUS_BADGE_CLASSES[status] || 'bg-slate-100 text-slate-700 ring-slate-500/20';
}

export function getPaymentStatusBadgeClass(paymentStatus) {
  return PAYMENT_STATUS_BADGE_CLASSES[paymentStatus] || 'bg-slate-100 text-slate-700 ring-slate-500/20';
}

export function formatPaymentStatusLabel(paymentStatus) {
  return PAYMENT_STATUS_LABELS[paymentStatus] || paymentStatus || 'Unknown';
}

export function formatAdminDate(isoString) {
  if (!isoString) {
    return '—';
  }
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }
  return DATE_TIME_FORMATTER.format(date);
}

export function getStatusActionMeta(status) {
  return (
    STATUS_ACTION_META[status] || {
      label: `Move to ${formatOrderStatusLabel(status)}`,
      variant: 'secondary',
      requiresConfirm: false,
    }
  );
}

/**
 * Fetches aggregate KPI metrics for the Admin Dashboard.
 */
export async function fetchAdminDashboardStats() {
  const response = await api.get('/admin/dashboard/stats');
  return response.data;
}

/**
 * Fetches paginated admin order summaries with search, filters, and creation-date sorting.
 */
export async function fetchAdminOrders({
  search = '',
  status = 'ALL',
  paymentMethod = 'ALL',
  paymentStatus = 'ALL',
  sellerId = null,
  sortDir = 'desc',
  page = 0,
  size = 10,
} = {}) {
  const params = {
    sortDir,
    page,
    size,
  };

  const trimmedSearch = search.trim();
  if (trimmedSearch) {
    params.search = trimmedSearch;
  }
  if (status && status !== 'ALL') {
    params.status = status;
  }
  if (paymentMethod && paymentMethod !== 'ALL') {
    params.paymentMethod = paymentMethod;
  }
  if (paymentStatus && paymentStatus !== 'ALL') {
    params.paymentStatus = paymentStatus;
  }
  if (sellerId != null && sellerId !== '') {
    params.sellerId = sellerId;
  }

  const response = await api.get('/admin/orders', { params });
  return response.data;
}

/**
 * Fetches complete order details and allowed status transitions for an order number.
 */
export async function fetchAdminOrderDetails(orderNumber) {
  const normalized = (orderNumber || '').trim();
  const response = await api.get(`/admin/orders/${encodeURIComponent(normalized)}`);
  return response.data;
}

/**
 * Updates an order's lifecycle status via PATCH /api/admin/orders/{orderNumber}/status.
 */
export async function updateAdminOrderStatus(orderNumber, status) {
  const normalized = (orderNumber || '').trim();
  const response = await api.patch(`/admin/orders/${encodeURIComponent(normalized)}/status`, {
    status,
  });
  return response.data;
}

/**
 * Updates a specific seller shipment inside a parent order via
 * PATCH /api/admin/orders/{orderNumber}/seller-orders/{subOrderNumber}/status.
 */
export async function updateAdminSellerOrderStatus(
  orderNumber,
  subOrderNumber,
  { status, trackingNumber = null, carrierName = null, cancellationReason = null }
) {
  const normalizedOrder = (orderNumber || '').trim();
  const normalizedSub = (subOrderNumber || '').trim();
  const response = await api.patch(
    `/admin/orders/${encodeURIComponent(normalizedOrder)}/seller-orders/${encodeURIComponent(normalizedSub)}/status`,
    {
      status,
      trackingNumber: trackingNumber ? trackingNumber.trim() : null,
      carrierName: carrierName ? carrierName.trim() : null,
      cancellationReason: cancellationReason ? cancellationReason.trim() : null,
    }
  );
  return response.data;
}

/** Records an admin-authenticated COD cash collection for one seller shipment. */
export async function recordAdminCodCollection(orderNumber, subOrderNumber, amount) {
  const normalizedOrder = (orderNumber || '').trim();
  const normalizedSub = (subOrderNumber || '').trim();
  const response = await api.post(
    `/admin/orders/${encodeURIComponent(normalizedOrder)}/seller-orders/${encodeURIComponent(normalizedSub)}/cod-collection`,
    { amount }
  );
  return response.data;
}

export const SELLER_APPROVAL_FILTER_OPTIONS = [
  'PENDING_APPROVAL',
  'APPROVED',
  'REJECTED',
  'SUSPENDED',
];

/**
 * Fetches paginated marketplace sellers with search, approval status, and active filtering.
 */
export async function fetchAdminSellers({
  search = '',
  status = 'ALL',
  active = 'ALL',
  sortDir = 'desc',
  page = 0,
  size = 10,
} = {}) {
  const params = {
    sortDir,
    page,
    size,
  };
  const trimmedSearch = search.trim();
  if (trimmedSearch) {
    params.search = trimmedSearch;
  }
  if (status && status !== 'ALL') {
    params.status = status;
  }
  if (active === 'ACTIVE') {
    params.active = true;
  } else if (active === 'INACTIVE') {
    params.active = false;
  }

  const response = await api.get('/admin/sellers', { params });
  return response.data;
}

export async function fetchAdminSellerDetails(sellerId) {
  const response = await api.get(`/admin/sellers/${sellerId}`);
  return response.data;
}

export async function approveAdminSeller(sellerId, commissionRate = null) {
  const payload =
    commissionRate !== null && commissionRate !== '' && commissionRate !== undefined
      ? { commissionRate: Number(commissionRate) }
      : {};
  const response = await api.patch(`/admin/sellers/${sellerId}/approve`, payload);
  return response.data;
}

export async function rejectAdminSeller(sellerId, reason) {
  const response = await api.patch(`/admin/sellers/${sellerId}/reject`, {
    reason: reason.trim(),
  });
  return response.data;
}

export async function suspendAdminSeller(sellerId, reason) {
  const response = await api.patch(`/admin/sellers/${sellerId}/suspend`, {
    reason: reason.trim(),
  });
  return response.data;
}

export async function activateAdminSeller(sellerId) {
  const response = await api.patch(`/admin/sellers/${sellerId}/activate`);
  return response.data;
}

export async function deactivateAdminSeller(sellerId) {
  const response = await api.patch(`/admin/sellers/${sellerId}/deactivate`);
  return response.data;
}

export const COMMISSION_RATE_PATTERN = /^\d+(\.\d{1,2})?$/;

export function validateCommissionRateInput(rawValue) {
  const trimmed = String(rawValue ?? '').trim();
  if (!trimmed) {
    return 'Please enter a commission rate between 0.00% and 50.00%.';
  }
  if (!COMMISSION_RATE_PATTERN.test(trimmed)) {
    return 'Commission rate must be a non-negative number with at most 2 decimal places.';
  }
  const numeric = Number(trimmed);
  if (!Number.isFinite(numeric) || numeric < 0 || numeric > 50) {
    return 'Commission rate must be between 0.00% and 50.00%.';
  }
  return '';
}

export async function updateAdminSellerCommission(sellerId, commissionRate) {
  const response = await api.patch(`/admin/sellers/${sellerId}/commission`, {
    commissionRate: Number(commissionRate),
  });
  return response.data;
}

export async function verifyAdminSellerKyc(sellerId, docId, { status, reviewNotes = '' }) {
  const response = await api.patch(`/admin/sellers/${sellerId}/kyc/${docId}`, {
    status,
    reviewNotes: reviewNotes.trim() || null,
  });
  return response.data;
}

export const PRODUCT_APPROVAL_FILTER_OPTIONS = [
  'PENDING_REVIEW',
  'APPROVED',
  'REJECTED',
];

export async function fetchAdminModerationProducts({
  search = '',
  category = 'ALL',
  sellerId,
  approvalStatus = 'ALL',
  active = 'ALL',
  sortBy = 'updatedAt',
  sortDir = 'desc',
  page = 0,
  size = 15,
} = {}) {
  const params = {
    sortBy,
    sortDir,
    page,
    size,
  };
  const trimmedSearch = search.trim();
  if (trimmedSearch) {
    params.search = trimmedSearch;
  }
  if (category && category !== 'ALL') {
    params.category = category;
  }
  if (sellerId != null && sellerId !== '') {
    params.sellerId = sellerId;
  }
  if (approvalStatus && approvalStatus !== 'ALL') {
    params.approvalStatus = approvalStatus;
  }
  if (active === 'ACTIVE' || active === true) {
    params.active = true;
  } else if (active === 'INACTIVE' || active === false) {
    params.active = false;
  }
  const response = await api.get('/admin/products', { params });
  return response.data;
}

export async function approveAdminProduct(productId) {
  const response = await api.patch(`/admin/products/${encodeURIComponent(productId)}/approve`, {});
  return response.data;
}

export async function rejectAdminProduct(productId, reason) {
  const response = await api.patch(`/admin/products/${encodeURIComponent(productId)}/reject`, {
    reason: reason.trim(),
  });
  return response.data;
}

export async function fetchAdminSellerKycBlob(sellerId, docId) {
  const response = await api.get(`/admin/sellers/${sellerId}/kyc/${docId}/view`, {
    responseType: 'blob',
  });
  return response.data;
}
