import api from './api.js';
import { extractApiError, invalidateCategoriesCache } from './productService.js';

export { extractApiError };

export const PRODUCT_APPROVAL_LABELS = {
  PENDING_REVIEW: 'Pending Review',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
};

export const PRODUCT_APPROVAL_BADGE_CLASSES = {
  PENDING_REVIEW: 'bg-amber-50 text-amber-800 ring-amber-600/20',
  APPROVED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  REJECTED: 'bg-rose-50 text-rose-700 ring-rose-600/20',
};

export function formatProductApprovalLabel(status) {
  return PRODUCT_APPROVAL_LABELS[status] || status || 'Unknown';
}

export function getProductApprovalBadgeClass(status) {
  return (
    PRODUCT_APPROVAL_BADGE_CLASSES[status] ||
    'bg-slate-100 text-slate-700 ring-slate-500/20'
  );
}

export async function fetchSellerDashboardStats() {
  const response = await api.get('/seller/dashboard/stats');
  return response.data;
}

export async function fetchSellerCategories() {
  const response = await api.get('/seller/products/categories');
  return Array.isArray(response.data) ? response.data : [];
}

export async function fetchSellerProducts({
  search = '',
  category = 'ALL',
  active,
  approvalStatus = 'ALL',
  stockStatus = 'ALL',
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
  if (search && search.trim()) {
    params.search = search.trim();
  }
  if (category && category !== 'ALL') {
    params.category = category;
  }
  if (typeof active === 'boolean') {
    params.active = active;
  }
  if (approvalStatus && approvalStatus !== 'ALL') {
    params.approvalStatus = approvalStatus;
  }
  if (stockStatus && stockStatus !== 'ALL') {
    params.stockStatus = stockStatus;
  }
  const response = await api.get('/seller/products', { params });
  return response.data;
}

export async function createSellerProduct(payload) {
  const response = await api.post('/seller/products', payload);
  invalidateCategoriesCache();
  return response.data;
}

export async function updateSellerProduct(id, payload) {
  const response = await api.put(`/seller/products/${encodeURIComponent(id)}`, payload);
  invalidateCategoriesCache();
  return response.data;
}

export async function updateSellerProductInventory(id, { price, stockQuantity }) {
  const response = await api.patch(`/seller/products/${encodeURIComponent(id)}/inventory`, {
    price: Number(price),
    stockQuantity: Number.parseInt(stockQuantity, 10),
  });
  return response.data;
}

export async function updateSellerProductStatus(id, active) {
  const response = await api.patch(`/seller/products/${encodeURIComponent(id)}/status`, {
    active: Boolean(active),
  });
  invalidateCategoriesCache();
  return response.data;
}

export async function permanentlyDeleteSellerProduct(id) {
  const response = await api.delete(`/seller/products/${encodeURIComponent(id)}/permanent`);
  invalidateCategoriesCache();
  return response.data;
}

export async function uploadSellerProductImages(productId, files = [], primaryIndex = null) {
  const formData = new FormData();
  for (const file of files) {
    formData.append('files', file);
  }
  const response = await api.post(
    `/seller/products/${encodeURIComponent(productId)}/images`,
    formData,
    {
      params: Number.isInteger(primaryIndex) ? { primaryIndex } : undefined,
    }
  );
  return response.data;
}

export async function replaceSellerProductImage(productId, imageId, file) {
  const formData = new FormData();
  formData.append('file', file);
  const response = await api.put(
    `/seller/products/${encodeURIComponent(productId)}/images/${encodeURIComponent(imageId)}`,
    formData
  );
  return response.data;
}

export async function setPrimarySellerProductImage(productId, imageId) {
  const response = await api.patch(
    `/seller/products/${encodeURIComponent(productId)}/images/${encodeURIComponent(imageId)}/primary`
  );
  return response.data;
}

export async function reorderSellerProductImages(productId, imageIds = []) {
  const response = await api.put(
    `/seller/products/${encodeURIComponent(productId)}/images/order`,
    { imageIds }
  );
  return response.data;
}

export async function deleteSellerProductImage(productId, imageId) {
  const response = await api.delete(
    `/seller/products/${encodeURIComponent(productId)}/images/${encodeURIComponent(imageId)}`
  );
  return response.data;
}

export const SELLER_STORE_STATUS_META = {
  SUSPENDED: {
    label: 'Seller Suspended',
    className: 'bg-rose-50 text-rose-700 ring-1 ring-inset ring-rose-600/20',
    title: 'Seller account is suspended; products are hidden from storefront.',
  },
  REJECTED: {
    label: 'Seller Rejected',
    className: 'bg-rose-50 text-rose-700 ring-1 ring-inset ring-rose-600/20',
    title: 'Seller account was rejected; products are hidden from storefront.',
  },
  PENDING_APPROVAL: {
    label: 'Seller Pending',
    className: 'bg-amber-50 text-amber-800 ring-1 ring-inset ring-amber-600/20',
    title: 'Seller account is awaiting admin approval.',
  },
  INACTIVE: {
    label: 'Seller Inactive',
    className: 'bg-amber-50 text-amber-800 ring-1 ring-inset ring-amber-600/20',
    title: 'Seller account is inactive; products are hidden from storefront.',
  },
  ACTIVE: {
    label: 'Approved & Active',
    className: 'bg-emerald-50 text-emerald-700 ring-1 ring-inset ring-emerald-600/20',
    title: 'Seller account is approved and active.',
  },
};

export function resolveSellerStoreStatusKey(approvalStatus, active) {
  if (!approvalStatus && active == null) {
    return null;
  }
  if (
    approvalStatus === 'SUSPENDED' ||
    approvalStatus === 'REJECTED' ||
    approvalStatus === 'PENDING_APPROVAL'
  ) {
    return approvalStatus;
  }
  if (active === false) {
    return 'INACTIVE';
  }
  if (approvalStatus === 'APPROVED' || active === true) {
    return 'ACTIVE';
  }
  return null;
}

export function validateQuickInventoryForm(values = {}) {
  const fieldErrors = {};
  const trimmedPrice = String(values.price ?? '').trim();
  const trimmedStock = String(values.stockQuantity ?? '').trim();

  if (!trimmedPrice) {
    fieldErrors.price = 'Selling price is required.';
  } else {
    const priceNum = Number(trimmedPrice);
    if (!Number.isFinite(priceNum) || priceNum <= 0) {
      fieldErrors.price = 'Selling price must be greater than ₹0.';
    } else if (!/^(?:\d+|\d*\.\d+)$/.test(trimmedPrice)) {
      fieldErrors.price = 'Enter a valid selling price.';
    } else {
      const [wholePart = '', decimalPart = ''] = trimmedPrice.split('.');
      if (decimalPart.length > 2) {
        fieldErrors.price = 'Selling price can have at most 2 decimal places.';
      } else if (wholePart.replace(/^0+/, '').length > 10) {
        fieldErrors.price = 'Selling price cannot exceed 10 whole digits.';
      } else if (priceNum < 0.01) {
        fieldErrors.price = 'Selling price must be at least ₹0.01.';
      }
    }
  }

  if (!trimmedStock) {
    fieldErrors.stockQuantity = 'Stock quantity is required.';
  } else {
    const stockNum = Number(trimmedStock);
    if (!/^\d+$/.test(trimmedStock) || !Number.isInteger(stockNum) || stockNum < 0) {
      fieldErrors.stockQuantity = 'Stock quantity must be a whole number (0 or more).';
    }
  }

  return fieldErrors;
}
