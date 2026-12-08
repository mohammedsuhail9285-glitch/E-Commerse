import api from './api.js';

/**
 * Retrieves paginated products with optional search, category, status, and sorting filters.
 */
export async function getProducts({
  search = '',
  category = '',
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
