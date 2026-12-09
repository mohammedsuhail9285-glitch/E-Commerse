import { extractApiError, getProductById, getProductsBatch } from './productService.js';

export const CART_STORAGE_KEY = 'shopsphere_cart_v1';
export const CART_SCHEMA_VERSION = 1;

/**
 * Converts a rupee amount into integer paise to avoid IEEE-754 floating-point drift.
 */
export function toPaise(amount) {
  const numeric = Number(amount);
  if (!Number.isFinite(numeric) || numeric < 0) {
    return 0;
  }
  return Math.round(numeric * 100);
}

/**
 * Calculates unitPrice * quantity using integer paise arithmetic.
 */
export function calculateItemSubtotal(unitPrice, quantity) {
  const qty = Number.isInteger(quantity) && quantity > 0 ? quantity : 0;
  return (toPaise(unitPrice) * qty) / 100;
}

/**
 * Calculates aggregate cart unit count and total INR payable amount for available items.
 */
export function calculateCartTotals(enrichedItems = []) {
  let totalUnits = 0;
  let availableUnits = 0;
  let totalPaise = 0;
  let hasStockIssues = false;

  for (const item of enrichedItems) {
    const qty = Number.isInteger(item.quantity) && item.quantity > 0 ? item.quantity : 0;
    totalUnits += qty;

    if (item.status === 'AVAILABLE') {
      availableUnits += qty;
      totalPaise += toPaise(item.product?.price) * qty;
    } else if (item.status === 'INSUFFICIENT_STOCK') {
      const purchasable = Math.max(0, item.product?.stockQuantity || 0);
      availableUnits += purchasable;
      totalPaise += toPaise(item.product?.price) * purchasable;
      hasStockIssues = true;
    } else if (item.status === 'OUT_OF_STOCK' || item.status === 'UNAVAILABLE') {
      hasStockIssues = true;
    }
  }

  return {
    totalUnits,
    availableUnits,
    subtotal: totalPaise / 100,
    total: totalPaise / 100,
    hasStockIssues,
  };
}

/**
 * Validates and normalizes parsed cart items array, merging duplicate productIds safely.
 */
export function normalizeStoredItems(rawItems) {
  if (!Array.isArray(rawItems)) {
    return [];
  }

  const merged = new Map();
  for (const entry of rawItems) {
    if (!entry || typeof entry !== 'object') {
      continue;
    }
    const productId = Number(entry.productId);
    const quantity = Number(entry.quantity);
    if (!Number.isInteger(productId) || productId <= 0) {
      continue;
    }
    if (!Number.isInteger(quantity) || quantity <= 0) {
      continue;
    }
    merged.set(productId, (merged.get(productId) || 0) + quantity);
  }

  return Array.from(merged.entries()).map(([productId, quantity]) => ({
    productId,
    quantity,
  }));
}

/**
 * Safely reads guest cart items from localStorage, recovering cleanly from malformed JSON.
 */
export function loadStoredCart(storage = typeof window !== 'undefined' ? window.localStorage : null) {
  if (!storage) {
    return [];
  }
  try {
    const raw = storage.getItem(CART_STORAGE_KEY);
    if (!raw) {
      return [];
    }
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== 'object' || parsed.version !== CART_SCHEMA_VERSION) {
      storage.removeItem(CART_STORAGE_KEY);
      return [];
    }
    return normalizeStoredItems(parsed.items);
  } catch {
    try {
      storage.removeItem(CART_STORAGE_KEY);
    } catch {
      // Ignore storage cleanup errors
    }
    return [];
  }
}

/**
 * Saves essential non-sensitive cart items (productId and quantity) under a versioned key.
 */
export function saveStoredCart(
  items,
  storage = typeof window !== 'undefined' ? window.localStorage : null
) {
  if (!storage) {
    return;
  }
  try {
    const normalized = normalizeStoredItems(items);
    if (normalized.length === 0) {
      storage.removeItem(CART_STORAGE_KEY);
      return;
    }
    storage.setItem(
      CART_STORAGE_KEY,
      JSON.stringify({
        version: CART_SCHEMA_VERSION,
        items: normalized,
        updatedAt: new Date().toISOString(),
      })
    );
  } catch {
    // Ignore storage quota or private-browsing write errors cleanly
  }
}

/**
 * Removes persisted cart data from localStorage.
 */
export function clearStoredCart(storage = typeof window !== 'undefined' ? window.localStorage : null) {
  if (!storage) {
    return;
  }
  try {
    storage.removeItem(CART_STORAGE_KEY);
  } catch {
    // Ignore storage cleanup errors
  }
}

/**
 * Evaluates a single stored cart entry against live product data from the backend.
 */
export function evaluateCartItem(storedItem, product, fetchError = null) {
  const quantity = storedItem.quantity;

  if (fetchError) {
    if (fetchError.notFound) {
      return {
        productId: storedItem.productId,
        quantity,
        product: null,
        status: 'UNAVAILABLE',
        available: false,
        subtotal: 0,
        issue: 'This product is no longer available or has been deactivated.',
      };
    }
    return {
      productId: storedItem.productId,
      quantity,
      product: product || null,
      status: 'UNVERIFIED',
      available: false,
      subtotal: product ? calculateItemSubtotal(product.price, quantity) : 0,
      issue: fetchError.message || 'Could not verify latest price and stock.',
    };
  }

  if (!product || product.active === false) {
    return {
      productId: storedItem.productId,
      quantity,
      product: product || null,
      status: 'UNAVAILABLE',
      available: false,
      subtotal: 0,
      issue: 'This product has been deactivated and cannot be purchased.',
    };
  }

  const stock = Number.isInteger(product.stockQuantity) ? product.stockQuantity : 0;
  if (stock <= 0) {
    return {
      productId: storedItem.productId,
      quantity,
      product,
      status: 'OUT_OF_STOCK',
      available: false,
      subtotal: 0,
      issue: 'Currently out of stock. Please remove this item or check back later.',
    };
  }

  if (quantity > stock) {
    return {
      productId: storedItem.productId,
      quantity,
      product,
      status: 'INSUFFICIENT_STOCK',
      available: false,
      subtotal: calculateItemSubtotal(product.price, stock),
      issue: `Only ${stock} ${stock === 1 ? 'unit is' : 'units are'} currently in stock (you selected ${quantity}).`,
    };
  }

  return {
    productId: storedItem.productId,
    quantity,
    product,
    status: 'AVAILABLE',
    available: true,
    subtotal: calculateItemSubtotal(product.price, quantity),
    issue: null,
  };
}

/**
 * Refreshes every stored cart item against the live backend product API, preferring single-call
 * batch retrieval while preserving per-item fallback and custom test fetchers.
 */
export async function refreshCartItems(
  storedItems,
  cachedProductsMap = {},
  fetchProductFn = null,
  fetchBatchFn = getProductsBatch
) {
  if (!storedItems || storedItems.length === 0) {
    return { items: [], syncError: '' };
  }

  if (typeof fetchProductFn === 'function') {
    return refreshCartItemsIndividually(storedItems, cachedProductsMap, fetchProductFn);
  }

  const uniqueIds = Array.from(new Set(storedItems.map((entry) => entry.productId)));
  try {
    const products = await fetchBatchFn(uniqueIds);
    const byId = new Map((Array.isArray(products) ? products : []).map((prod) => [prod.id, prod]));
    const evaluated = storedItems.map((entry) => {
      const matched = byId.get(entry.productId);
      if (!matched) {
        return evaluateCartItem(entry, null, { notFound: true });
      }
      return evaluateCartItem(entry, matched, null);
    });
    return { items: evaluated, syncError: '' };
  } catch (err) {
    const statusCode = err?.response?.status;
    if (statusCode === 400 || statusCode === 404) {
      return refreshCartItemsIndividually(storedItems, cachedProductsMap, getProductById);
    }
    const parsed = extractApiError(
      err,
      'Unable to reach the server to verify product prices and stock.'
    );
    return {
      items: storedItems.map((entry) =>
        evaluateCartItem(entry, cachedProductsMap[entry.productId] || null, {
          notFound: false,
          message: parsed.message,
        })
      ),
      syncError: parsed.message,
    };
  }
}

async function refreshCartItemsIndividually(storedItems, cachedProductsMap, fetchProductFn) {
  const results = await Promise.allSettled(
    storedItems.map((entry) => fetchProductFn(entry.productId, false))
  );

  let backendError = '';
  const evaluated = storedItems.map((entry, idx) => {
    const result = results[idx];
    if (result.status === 'fulfilled') {
      return evaluateCartItem(entry, result.value, null);
    }

    const err = result.reason;
    const statusCode = err?.response?.status;
    if (statusCode === 404) {
      return evaluateCartItem(entry, null, { notFound: true });
    }

    const parsed = extractApiError(
      err,
      'Unable to reach the server to verify product prices and stock.'
    );
    backendError = parsed.message;
    return evaluateCartItem(entry, cachedProductsMap[entry.productId] || null, {
      notFound: false,
      message: parsed.message,
    });
  });

  return {
    items: evaluated,
    syncError: backendError,
  };
}
