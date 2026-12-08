import api from './api.js';

/**
 * Retrieves paginated products with optional search, category, price bounds, status, and sorting filters.
 */
export async function getProducts({
  search = '',
  category = '',
  minPrice,
  maxPrice,
  active,
  includeInactive = false,
  sortBy = 'createdAt',
  sortDir = 'desc',
  page = 0,
  size = 12,
} = {}) {
  const params = {
    includeInactive,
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
  if (minPrice !== undefined && minPrice !== null && String(minPrice).trim() !== '') {
    params.minPrice = minPrice;
  }
  if (maxPrice !== undefined && maxPrice !== null && String(maxPrice).trim() !== '') {
    params.maxPrice = maxPrice;
  }
  if (typeof active === 'boolean') {
    params.active = active;
  }

  const response = await api.get('/products', { params });
  return response.data;
}

/**
 * Retrieves a single product by ID.
 */
export async function getProductById(id, includeInactive = false) {
  const response = await api.get(`/products/${id}`, {
    params: includeInactive ? { includeInactive: true } : undefined,
  });
  return response.data;
}

/**
 * Retrieves distinct product categories.
 */
export async function getCategories(includeInactive = false) {
  const response = await api.get('/products/categories', {
    params: includeInactive ? { includeInactive: true } : undefined,
  });
  return response.data;
}

/**
 * Creates a new product record.
 */
export async function createProduct(payload) {
  const response = await api.post('/products', payload);
  return response.data;
}

/**
 * Updates an existing product record.
 */
export async function updateProduct(id, payload) {
  const response = await api.put(`/products/${id}`, payload);
  return response.data;
}

/**
 * Soft-deletes (deactivates) a product record.
 */
export async function deactivateProduct(id) {
  const response = await api.delete(`/products/${id}`);
  return response.data;
}

/**
 * Permanently deletes an unreferenced product record from PostgreSQL.
 */
export async function permanentlyDeleteProduct(id) {
  const response = await api.delete(`/products/${encodeURIComponent(id)}/permanent`);
  return response.data;
}

/**
 * Uploads one or more product gallery images via authenticated multipart request.
 */
export async function uploadProductImages(productId, files = [], primaryIndex = null) {
  const formData = new FormData();
  for (const file of files) {
    formData.append('files', file);
  }
  const response = await api.post(`/products/${encodeURIComponent(productId)}/images`, formData, {
    params: Number.isInteger(primaryIndex) ? { primaryIndex } : undefined,
  });
  return response.data;
}

/**
 * Replaces an existing gallery image with a new uploaded file.
 */
export async function replaceProductImage(productId, imageId, file) {
  const formData = new FormData();
  formData.append('file', file);
  const response = await api.put(
    `/products/${encodeURIComponent(productId)}/images/${encodeURIComponent(imageId)}`,
    formData
  );
  return response.data;
}

/**
 * Marks a specific gallery image as the product primary image.
 */
export async function setPrimaryProductImage(productId, imageId) {
  const response = await api.patch(
    `/products/${encodeURIComponent(productId)}/images/${encodeURIComponent(imageId)}/primary`
  );
  return response.data;
}

/**
 * Updates the display order of a product's gallery images.
 */
export async function reorderProductImages(productId, imageIds = []) {
  const response = await api.put(`/products/${encodeURIComponent(productId)}/images/order`, {
    imageIds,
  });
  return response.data;
}

/**
 * Removes an individual image from a product gallery without deleting the product.
 */
export async function deleteProductImage(productId, imageId) {
  const response = await api.delete(
    `/products/${encodeURIComponent(productId)}/images/${encodeURIComponent(imageId)}`
  );
  return response.data;
}

/**
 * Extracts a clean user-facing error message and field errors from Axios failures.
 */
export function extractApiError(error, fallbackMessage = 'Something went wrong. Please try again.') {
  const data = error?.response?.data;
  if (data && typeof data === 'object') {
    return {
      message: data.message || fallbackMessage,
      validationErrors: data.validationErrors || {},
    };
  }
  return {
    message: error?.message || fallbackMessage,
    validationErrors: {},
  };
}
