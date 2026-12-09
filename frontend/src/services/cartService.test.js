import test from 'node:test';
import assert from 'node:assert/strict';
import {
  CART_SCHEMA_VERSION,
  CART_STORAGE_KEY,
  calculateCartTotals,
  calculateItemSubtotal,
  clearStoredCart,
  evaluateCartItem,
  loadStoredCart,
  refreshCartItems,
  saveStoredCart,
} from './cartService.js';

function createMemoryStorage() {
  const store = new Map();
  return {
    getItem(key) {
      return store.has(key) ? store.get(key) : null;
    },
    setItem(key, value) {
      store.set(key, String(value));
    },
    removeItem(key) {
      store.delete(key);
    },
  };
}

test('saveStoredCart and loadStoredCart persist and merge product quantities safely', () => {
  const storage = createMemoryStorage();
  saveStoredCart(
    [
      { productId: 1, quantity: 2 },
      { productId: 1, quantity: 1 },
      { productId: 4, quantity: 3 },
      { productId: -5, quantity: 2 },
      { productId: 2, quantity: 0 },
    ],
    storage
  );

  const loaded = loadStoredCart(storage);
  assert.deepEqual(loaded, [
    { productId: 1, quantity: 3 },
    { productId: 4, quantity: 3 },
  ]);

  clearStoredCart(storage);
  assert.deepEqual(loadStoredCart(storage), []);
});

test('loadStoredCart recovers cleanly from malformed JSON and mismatched schema versions', () => {
  const storage = createMemoryStorage();
  storage.setItem(CART_STORAGE_KEY, '{not-valid-json');
  assert.deepEqual(loadStoredCart(storage), []);
  assert.equal(storage.getItem(CART_STORAGE_KEY), null);

  storage.setItem(
    CART_STORAGE_KEY,
    JSON.stringify({ version: CART_SCHEMA_VERSION + 99, items: [{ productId: 1, quantity: 2 }] })
  );
  assert.deepEqual(loadStoredCart(storage), []);
  assert.equal(storage.getItem(CART_STORAGE_KEY), null);
});

test('paise-based subtotal and total calculations avoid floating-point drift', () => {
  assert.equal(calculateItemSubtotal(0.1, 3), 0.3);
  assert.equal(calculateItemSubtotal(14999.5, 2), 29999);

  const totals = calculateCartTotals([
    {
      productId: 1,
      quantity: 2,
      status: 'AVAILABLE',
      product: { price: 0.1, stockQuantity: 10 },
    },
    {
      productId: 2,
      quantity: 1,
      status: 'AVAILABLE',
      product: { price: 0.2, stockQuantity: 5 },
    },
    {
      productId: 3,
      quantity: 4,
      status: 'UNAVAILABLE',
      product: null,
    },
  ]);

  assert.equal(totals.totalUnits, 7);
  assert.equal(totals.availableUnits, 3);
  assert.equal(totals.subtotal, 0.4);
  assert.equal(totals.total, 0.4);
  assert.equal(totals.hasStockIssues, true);
});

test('evaluateCartItem handles active, inactive, out-of-stock, and insufficient stock', () => {
  const activeItem = evaluateCartItem(
    { productId: 1, quantity: 2 },
    { id: 1, name: 'Headphones', price: 2499, stockQuantity: 5, active: true }
  );
  assert.equal(activeItem.status, 'AVAILABLE');
  assert.equal(activeItem.subtotal, 4998);

  const inactiveItem = evaluateCartItem(
    { productId: 2, quantity: 1 },
    { id: 2, name: 'Old Speaker', price: 999, stockQuantity: 5, active: false }
  );
  assert.equal(inactiveItem.status, 'UNAVAILABLE');
  assert.equal(inactiveItem.subtotal, 0);

  const outOfStockItem = evaluateCartItem(
    { productId: 3, quantity: 1 },
    { id: 3, name: 'Watch', price: 5000, stockQuantity: 0, active: true }
  );
  assert.equal(outOfStockItem.status, 'OUT_OF_STOCK');
  assert.equal(outOfStockItem.subtotal, 0);

  const insufficientItem = evaluateCartItem(
    { productId: 4, quantity: 4 },
    { id: 4, name: 'Keyboard', price: 3000, stockQuantity: 2, active: true }
  );
  assert.equal(insufficientItem.status, 'INSUFFICIENT_STOCK');
  assert.equal(insufficientItem.quantity, 4);
  assert.match(insufficientItem.issue, /Only 2 units/);
});

test('refreshCartItems validates against backend responses and handles 404 or outage', async () => {
  const stored = [
    { productId: 10, quantity: 2 },
    { productId: 11, quantity: 1 },
    { productId: 12, quantity: 1 },
  ];

  const fakeFetch = async (id) => {
    if (id === 10) {
      return { id: 10, name: 'Mouse', price: 1500, stockQuantity: 10, active: true };
    }
    if (id === 11) {
      const notFoundErr = new Error('Not found');
      notFoundErr.response = { status: 404 };
      throw notFoundErr;
    }
    throw new Error('Network Error');
  };

  const result = await refreshCartItems(stored, {}, fakeFetch);
  assert.equal(result.items[0].status, 'AVAILABLE');
  assert.equal(result.items[0].subtotal, 3000);
  assert.equal(result.items[1].status, 'UNAVAILABLE');
  assert.equal(result.items[2].status, 'UNVERIFIED');
  assert.match(result.syncError, /Network Error/);
});

test('refreshCartItems uses single batch call cleanly and marks missing products unavailable', async () => {
  const stored = [
    { productId: 10, quantity: 2 },
    { productId: 11, quantity: 1 },
  ];
  const batchCalls = [];
  const result = await refreshCartItems(
    stored,
    {},
    null,
    async (ids) => {
      batchCalls.push(ids);
      return [{ id: 10, name: 'Mouse', price: 1500, stockQuantity: 10, active: true }];
    }
  );

  assert.equal(batchCalls.length, 1);
  assert.deepEqual(batchCalls[0], [10, 11]);
  assert.equal(result.syncError, '');
  assert.equal(result.items[0].status, 'AVAILABLE');
  assert.equal(result.items[0].subtotal, 3000);
  assert.equal(result.items[1].status, 'UNAVAILABLE');
});
