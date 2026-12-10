import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  LAST_ORDER_SESSION_KEY,
  PAYMENT_METHODS,
  buildCreateOrderPayload,
  extractApiError,
  formatPaymentMethodLabel,
  getLastOrderReference,
  isOrderPaid,
  lookupGuestOrder,
  mapBackendOrderValidationErrors,
  placeOrder,
  saveLastOrderReference,
  validateCheckoutForm,
} from './orderService.js';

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

function validFormValues() {
  return {
    customerName: '  Aarav Sharma ',
    customerEmail: ' aarav.sharma@example.com ',
    customerPhone: ' +91 98765 43210 ',
    addressLine1: ' 42 MG Road, Indiranagar ',
    addressLine2: ' ',
    city: ' Bengaluru ',
    state: ' Karnataka ',
    postalCode: ' 560038 ',
    country: ' India ',
  };
}

test('validateCheckoutForm rejects empty or invalid fields and accepts valid customer/shipping details', () => {
  const emptyErrors = validateCheckoutForm({});
  assert.equal(emptyErrors.customerName, 'Full name is required.');
  assert.equal(emptyErrors.customerEmail, 'Email address is required.');
  assert.equal(emptyErrors.customerPhone, 'Phone number is required.');
  assert.equal(emptyErrors.addressLine1, 'Address line 1 is required.');
  assert.equal(emptyErrors.city, 'City is required.');
  assert.equal(emptyErrors.state, 'State is required.');
  assert.equal(emptyErrors.postalCode, 'Postal code is required.');
  assert.equal(emptyErrors.country, 'Country is required.');

  const invalidErrors = validateCheckoutForm({
    customerName: 'A',
    customerEmail: 'not-an-email',
    customerPhone: '123',
    addressLine1: '123 Main',
    addressLine2: 'x'.repeat(201),
    city: 'Pune',
    state: 'Maharashtra',
    postalCode: '12',
    country: 'India',
  });
  assert.equal(invalidErrors.customerEmail, 'Please enter a valid email address.');
  assert.equal(invalidErrors.customerPhone, 'Please enter a valid phone number (at least 7 digits).');
  assert.equal(invalidErrors.addressLine2, 'Address line 2 must not exceed 200 characters.');
  assert.equal(invalidErrors.postalCode, 'Postal code must be 4 to 12 alphanumeric characters.');

  assert.deepEqual(validateCheckoutForm(validFormValues()), {});
});

test('mapBackendOrderValidationErrors flattens shippingAddress.* keys to checkout form keys', () => {
  const mapped = mapBackendOrderValidationErrors({
    customerEmail: 'Customer email must be a valid email address',
    'shippingAddress.postalCode': 'Postal code is invalid',
    'shippingAddress.city': 'City is required',
  });

  assert.deepEqual(mapped, {
    customerEmail: 'Customer email must be a valid email address',
    postalCode: 'Postal code is invalid',
    city: 'City is required',
  });
});

test('buildCreateOrderPayload trims inputs and sends productId and quantity only (never client prices)', () => {
  const payload = buildCreateOrderPayload(
    validFormValues(),
    [
      {
        productId: 7,
        quantity: 2,
        subtotal: 99999,
        product: { id: 7, price: 1, name: 'Test Product' },
      },
    ],
    'idem-key-123'
  );

  assert.equal(payload.idempotencyKey, 'idem-key-123');
  assert.equal(payload.paymentMethod, PAYMENT_METHODS.COD);
  assert.equal(payload.customerName, 'Aarav Sharma');
  assert.equal(payload.customerEmail, 'aarav.sharma@example.com');
  assert.equal(payload.customerPhone, '+91 98765 43210');
  assert.deepEqual(payload.shippingAddress, {
    addressLine1: '42 MG Road, Indiranagar',
    addressLine2: null,
    city: 'Bengaluru',
    state: 'Karnataka',
    postalCode: '560038',
    country: 'India',
  });
  assert.deepEqual(payload.items, [{ productId: 7, quantity: 2 }]);
  assert.equal('price' in payload.items[0], false);
  assert.equal('unitPrice' in payload.items[0], false);
  assert.equal('subtotal' in payload, false);
  assert.equal('totalAmount' in payload, false);
});

test('buildCreateOrderPayload supports explicit RAZORPAY method and formats method labels', () => {
  const razorpayPayload = buildCreateOrderPayload(
    validFormValues(),
    [{ productId: 7, quantity: 1 }],
    'idem-rzp-1',
    PAYMENT_METHODS.RAZORPAY
  );
  assert.equal(razorpayPayload.paymentMethod, 'RAZORPAY');
  assert.equal(formatPaymentMethodLabel('COD'), 'Cash on Delivery (COD)');
  assert.equal(formatPaymentMethodLabel(undefined), 'Cash on Delivery (COD)');
  assert.equal(formatPaymentMethodLabel('RAZORPAY'), 'Online Payment (Razorpay)');
});

test('isOrderPaid follows payment status and does not treat confirmed COD fulfilment as paid', () => {
  assert.equal(isOrderPaid({ paymentMethod: 'COD', paymentStatus: 'UNPAID', status: 'CONFIRMED' }), false);
  assert.equal(isOrderPaid({ paymentMethod: 'RAZORPAY', paymentStatus: 'PAID', status: 'CONFIRMED' }), true);
  assert.equal(isOrderPaid(null), false);
});

test('placeOrder and lookupGuestOrder post expected payloads and preserve API error details', async () => {
  const originalPost = api.post;
  const calls = [];

  try {
    api.post = async (url, body) => {
      calls.push({ url, body });
      return {
        data: {
          orderNumber: 'SHOP-2026-000001',
          status: 'PLACED',
          totalAmount: 4998,
        },
      };
    };

    const placed = await placeOrder({ idempotencyKey: 'k1', items: [{ productId: 1, quantity: 2 }] });
    assert.equal(placed.orderNumber, 'SHOP-2026-000001');
    assert.equal(calls[0].url, '/orders');

    const lookedUp = await lookupGuestOrder({
      orderNumber: ' shop-2026-000001 ',
      customerEmail: ' buyer@example.com ',
    });
    assert.equal(lookedUp.status, 'PLACED');
    assert.deepEqual(calls[1], {
      url: '/orders/lookup',
      body: {
        orderNumber: 'shop-2026-000001',
        customerEmail: 'buyer@example.com',
      },
    });

    api.post = async () => {
      const err = new Error('Conflict');
      err.response = {
        status: 409,
        data: {
          message: 'Only 1 unit left in stock.',
          validationErrors: { 'shippingAddress.postalCode': 'Invalid postal code' },
        },
      };
      throw err;
    };

    await assert.rejects(() => placeOrder({ items: [] }), (err) => {
      const parsed = extractApiError(err, 'Fallback error');
      assert.equal(err.response.status, 409);
      assert.equal(parsed.message, 'Only 1 unit left in stock.');
      assert.deepEqual(mapBackendOrderValidationErrors(parsed.validationErrors), {
        postalCode: 'Invalid postal code',
      });
      return true;
    });
  } finally {
    api.post = originalPost;
  }
});

test('saveLastOrderReference and getLastOrderReference store per-tab order email safely', () => {
  const previousWindow = globalThis.window;

  try {
    delete globalThis.window;
    assert.equal(getLastOrderReference('SHOP-2026-000001'), '');
    saveLastOrderReference('SHOP-2026-000001', 'buyer@example.com');

    const sessionStorage = createMemoryStorage();
    globalThis.window = { sessionStorage };

    saveLastOrderReference('SHOP-2026-000001', 'buyer@example.com');
    assert.equal(getLastOrderReference('shop-2026-000001'), 'buyer@example.com');
    assert.equal(getLastOrderReference('SHOP-2026-000999'), '');

    sessionStorage.setItem(LAST_ORDER_SESSION_KEY, '{corrupt');
    assert.equal(getLastOrderReference('SHOP-2026-000001'), '');
  } finally {
    if (previousWindow === undefined) {
      delete globalThis.window;
    } else {
      globalThis.window = previousWindow;
    }
  }
});
