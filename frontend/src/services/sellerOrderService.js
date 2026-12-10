import api from './api.js';
import { extractApiError } from './productService.js';
import {
  formatAdminDate,
  formatOrderStatusLabel,
  getOrderStatusBadgeClass,
  getPaymentStatusBadgeClass,
  getStatusActionMeta,
} from './adminService.js';

export {
  extractApiError,
  formatAdminDate,
  formatOrderStatusLabel,
  getOrderStatusBadgeClass,
  getPaymentStatusBadgeClass,
  getStatusActionMeta,
};

export const SELLER_ORDER_STATUS_OPTIONS = [
  'PLACED',
  'CONFIRMED',
  'PROCESSING',
  'SHIPPED',
  'DELIVERED',
  'CANCELLED',
];

/**
 * Fetches seller order KPI counters and paid revenue figures for the authenticated storefront.
 */
export async function fetchSellerOrderStats() {
  const response = await api.get('/seller/orders/stats');
  return response.data;
}

/**
 * Fetches paginated, seller-scoped order shipments with search and filter options.
 */
export async function fetchSellerOrders({
  search = '',
  status = 'ALL',
  paymentMethod = 'ALL',
  paymentStatus = 'ALL',
  sortDir = 'desc',
  page = 0,
  size = 15,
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

  const response = await api.get('/seller/orders', { params });
  return response.data;
}

/**
 * Fetches full fulfilment detail for one sub-order belonging to the authenticated seller.
 */
export async function fetchSellerOrderDetails(subOrderNumber) {
  const normalized = (subOrderNumber || '').trim();
  const response = await api.get(`/seller/orders/${encodeURIComponent(normalized)}`);
  return response.data;
}

/**
 * Advances or cancels an eligible seller shipment via PATCH /api/seller/orders/{subOrderNumber}/status.
 */
export async function updateSellerOrderStatus(
  subOrderNumber,
  { status, trackingNumber = null, carrierName = null, cancellationReason = null }
) {
  const normalized = (subOrderNumber || '').trim();
  const response = await api.patch(`/seller/orders/${encodeURIComponent(normalized)}/status`, {
    status,
    trackingNumber: trackingNumber ? trackingNumber.trim() : null,
    carrierName: carrierName ? carrierName.trim() : null,
    cancellationReason: cancellationReason ? cancellationReason.trim() : null,
  });
  return response.data;
}

/**
 * Groups evaluated cart or summary items deterministically by seller for multi-seller previews.
 */
export function groupItemsBySeller(items = []) {
  const groups = new Map();
  for (const item of items) {
    const product = item.product || item;
    const sellerId = product?.sellerId ?? item.sellerId ?? 'default';
    const sellerName = product?.sellerName || item.sellerName || 'ShopSphere Direct';
    const key = String(sellerId);

    if (!groups.has(key)) {
      groups.set(key, {
        sellerKey: key,
        sellerId: product?.sellerId ?? item.sellerId ?? null,
        sellerName,
        items: [],
        totalUnits: 0,
        subtotal: 0,
      });
    }

    const group = groups.get(key);
    group.items.push(item);
    const qty = Number(item.quantity) || 0;
    const isCountable = item.available === undefined || item.available;
    if (isCountable) {
      group.totalUnits += qty;
      group.subtotal += Number(item.subtotal ?? item.lineSubtotal ?? 0) || 0;
    }
  }
  return Array.from(groups.values());
}
