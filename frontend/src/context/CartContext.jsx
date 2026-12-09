import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { CartContext } from './cartContextInstance';
import {
  calculateCartTotals,
  clearStoredCart,
  evaluateCartItem,
  loadStoredCart,
  refreshCartItems,
  saveStoredCart,
} from '../services/cartService';

export function CartProvider({ children }) {
  const [storedItems, setStoredItems] = useState(() => loadStoredCart());
  const [productCache, setProductCache] = useState({});
  const [availabilityMap, setAvailabilityMap] = useState({});
  const [loading, setLoading] = useState(false);
  const [syncError, setSyncError] = useState('');
  const [notification, setNotification] = useState(null);

  const productCacheRef = useRef(productCache);
  productCacheRef.current = productCache;

  const storedItemsRef = useRef(storedItems);
  storedItemsRef.current = storedItems;

  const notifyTimerRef = useRef(null);
  const refreshPromiseRef = useRef(null);
  const lastRefreshAtRef = useRef(0);

  const showNotification = useCallback((variant, message, showViewCart = false) => {
    if (notifyTimerRef.current) {
      clearTimeout(notifyTimerRef.current);
    }
    const id = Date.now();
    setNotification({ id, variant, message, showViewCart });
    notifyTimerRef.current = setTimeout(() => {
      setNotification((current) => (current?.id === id ? null : current));
    }, 3500);
  }, []);

  const dismissNotification = useCallback(() => {
    if (notifyTimerRef.current) {
      clearTimeout(notifyTimerRef.current);
    }
    setNotification(null);
  }, []);

  useEffect(() => {
    return () => {
      if (notifyTimerRef.current) {
        clearTimeout(notifyTimerRef.current);
      }
    };
  }, []);

  // Persist essential productId + quantity pairs on every change
  useEffect(() => {
    saveStoredCart(storedItems);
  }, [storedItems]);

  const refreshCart = useCallback(async (itemsOverride, { force = false } = {}) => {
    const targetItems = itemsOverride ?? storedItemsRef.current;
    if (targetItems.length === 0) {
      setSyncError('');
      setAvailabilityMap({});
      setLoading(false);
      lastRefreshAtRef.current = Date.now();
      return;
    }

    if (!force && refreshPromiseRef.current) {
      return refreshPromiseRef.current;
    }

    const hasFreshCache =
      !force &&
      !itemsOverride &&
      lastRefreshAtRef.current > 0 &&
      Date.now() - lastRefreshAtRef.current < 5000 &&
      targetItems.every((entry) => Boolean(productCacheRef.current[entry.productId]));

    if (hasFreshCache) {
      setLoading(false);
      return;
    }

    setLoading(true);
    setSyncError('');

    let pending;
    pending = (async () => {
      const { items: evaluated, syncError: nextSyncError } = await refreshCartItems(
        targetItems,
        productCacheRef.current
      );

      const nextCache = { ...productCacheRef.current };
      const nextAvailability = {};
      for (const item of evaluated) {
        if (item.product) {
          nextCache[item.productId] = item.product;
        }
        nextAvailability[item.productId] = {
          status: item.status,
          issue: item.issue,
        };
      }

      setProductCache(nextCache);
      setAvailabilityMap(nextAvailability);
      setSyncError(nextSyncError);
      if (!nextSyncError) {
        lastRefreshAtRef.current = Date.now();
      }
      setLoading(false);
    })().finally(() => {
      if (refreshPromiseRef.current === pending) {
        refreshPromiseRef.current = null;
      }
    });

    refreshPromiseRef.current = pending;
    return pending;
  }, []);

  const addToCart = useCallback(
    (product, quantityToAdd = 1) => {
      if (!product || !product.id) {
        showNotification('error', 'Unable to add invalid product to cart.');
        return { ok: false, reason: 'INVALID_PRODUCT' };
      }
      if (product.active === false) {
        showNotification('error', `"${product.name}" is currently unavailable.`);
        return { ok: false, reason: 'INACTIVE' };
      }
      const stock = Number.isInteger(product.stockQuantity) ? product.stockQuantity : 0;
      if (stock <= 0) {
        showNotification('error', `"${product.name}" is currently out of stock.`);
        return { ok: false, reason: 'OUT_OF_STOCK' };
      }

      const qty = Number.isInteger(quantityToAdd) && quantityToAdd > 0 ? quantityToAdd : 1;
      const existing = storedItemsRef.current.find((entry) => entry.productId === product.id);
      const existingQty = existing ? existing.quantity : 0;

      if (existingQty >= stock) {
        showNotification(
          'error',
          `Maximum available stock (${stock}) is already in your cart for "${product.name}".`
        );
        return { ok: false, reason: 'STOCK_LIMIT' };
      }

      if (existingQty + qty > stock) {
        const remaining = stock - existingQty;
        showNotification(
          'error',
          `Only ${remaining} more ${remaining === 1 ? 'unit' : 'units'} of "${product.name}" can be added (${stock} in stock, ${existingQty} in cart).`
        );
        return { ok: false, reason: 'INSUFFICIENT_STOCK' };
      }

      setProductCache((prev) => ({ ...prev, [product.id]: product }));
      setAvailabilityMap((prev) => ({
        ...prev,
        [product.id]: { status: 'AVAILABLE', issue: null },
      }));
      setStoredItems((prev) => {
        const found = prev.find((entry) => entry.productId === product.id);
        if (found) {
          return prev.map((entry) =>
            entry.productId === product.id
              ? { ...entry, quantity: entry.quantity + qty }
              : entry
          );
        }
        return [...prev, { productId: product.id, quantity: qty }];
      });

      showNotification(
        'success',
        `Added ${qty > 1 ? `${qty} × ` : ''}"${product.name}" to your cart.`,
        true
      );
      return { ok: true };
    },
    [showNotification]
  );

  const updateQuantity = useCallback(
    (productId, nextQuantity) => {
      if (!Number.isInteger(nextQuantity) || nextQuantity < 1) {
        return { ok: false, reason: 'MIN_QUANTITY' };
      }

      const cachedProduct = productCacheRef.current[productId];
      if (!cachedProduct || cachedProduct.active === false) {
        showNotification('error', 'Cannot change quantity for an unavailable product.');
        return { ok: false, reason: 'UNAVAILABLE' };
      }

      const stock = Number.isInteger(cachedProduct.stockQuantity)
        ? cachedProduct.stockQuantity
        : 0;
      if (stock <= 0) {
        showNotification('error', `"${cachedProduct.name}" is out of stock.`);
        return { ok: false, reason: 'OUT_OF_STOCK' };
      }

      if (nextQuantity > stock) {
        showNotification(
          'error',
          `Only ${stock} ${stock === 1 ? 'unit' : 'units'} available for "${cachedProduct.name}".`
        );
        return { ok: false, reason: 'STOCK_LIMIT' };
      }

      setStoredItems((prev) =>
        prev.map((entry) =>
          entry.productId === productId ? { ...entry, quantity: nextQuantity } : entry
        )
      );
      setAvailabilityMap((prev) => ({
        ...prev,
        [productId]: { status: 'AVAILABLE', issue: null },
      }));
      return { ok: true };
    },
    [showNotification]
  );

  const incrementQuantity = useCallback(
    (productId) => {
      const current = storedItemsRef.current.find((entry) => entry.productId === productId);
      if (!current) return { ok: false };
      return updateQuantity(productId, current.quantity + 1);
    },
    [updateQuantity]
  );

  const decrementQuantity = useCallback(
    (productId) => {
      const current = storedItemsRef.current.find((entry) => entry.productId === productId);
      if (!current || current.quantity <= 1) return { ok: false };
      return updateQuantity(productId, current.quantity - 1);
    },
    [updateQuantity]
  );

  const removeItem = useCallback(
    (productId) => {
      const removedProduct = productCacheRef.current[productId];
      setStoredItems((prev) => prev.filter((entry) => entry.productId !== productId));
      setAvailabilityMap((prev) => {
        const next = { ...prev };
        delete next[productId];
        return next;
      });
      showNotification(
        'info',
        removedProduct
          ? `Removed "${removedProduct.name}" from your cart.`
          : 'Removed item from your cart.'
      );
    },
    [showNotification]
  );

  const clearCart = useCallback(() => {
    setStoredItems([]);
    setAvailabilityMap({});
    setSyncError('');
    clearStoredCart();
    showNotification('info', 'Your shopping cart has been cleared.');
  }, [showNotification]);

  const items = useMemo(() => {
    return storedItems.map((entry) => {
      const product = productCache[entry.productId] || null;
      const statusMeta = availabilityMap[entry.productId];
      if (statusMeta?.status === 'UNAVAILABLE') {
        return evaluateCartItem(entry, null, { notFound: true });
      }
      if (statusMeta?.status === 'UNVERIFIED') {
        return evaluateCartItem(entry, product, {
          notFound: false,
          message: statusMeta.issue,
        });
      }
      if (!product && (loading || !statusMeta)) {
        return {
          productId: entry.productId,
          quantity: entry.quantity,
          product: null,
          status: 'LOADING',
          available: false,
          subtotal: 0,
          issue: null,
        };
      }
      return evaluateCartItem(entry, product, null);
    });
  }, [storedItems, productCache, availabilityMap, loading]);

  const totals = useMemo(() => calculateCartTotals(items), [items]);

  const getItemQuantity = useCallback(
    (productId) => {
      const found = storedItems.find((entry) => entry.productId === productId);
      return found ? found.quantity : 0;
    },
    [storedItems]
  );

  const value = useMemo(
    () => ({
      items,
      totalItems: totals.totalUnits,
      availableUnits: totals.availableUnits,
      subtotal: totals.subtotal,
      total: totals.total,
      hasStockIssues: totals.hasStockIssues,
      loading,
      syncError,
      notification,
      dismissNotification,
      refreshCart,
      addToCart,
      updateQuantity,
      incrementQuantity,
      decrementQuantity,
      removeItem,
      clearCart,
      getItemQuantity,
    }),
    [
      items,
      totals,
      loading,
      syncError,
      notification,
      dismissNotification,
      refreshCart,
      addToCart,
      updateQuantity,
      incrementQuantity,
      decrementQuantity,
      removeItem,
      clearCart,
      getItemQuantity,
    ]
  );

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}
