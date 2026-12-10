import test from 'node:test';
import assert from 'node:assert/strict';
import { getRemainingCodPayable } from '../utils/orderAmounts.js';

test('remaining COD payable excludes cancelled and collected seller shipments', () => {
  const order = {
    paymentMethod: 'COD',
    sellerOrders: [
      { status: 'SHIPPED', subtotalAmount: 25.10 },
      { status: 'CANCELLED', subtotalAmount: 40.00 },
      { status: 'DELIVERED', subtotalAmount: 19.90, codCollection: { amount: 19.90 } },
    ],
  };

  assert.equal(getRemainingCodPayable(order), 25.1);
});

test('remaining COD payable is unavailable for non-COD or summary-only orders', () => {
  assert.equal(getRemainingCodPayable({ paymentMethod: 'RAZORPAY', sellerOrders: [] }), null);
  assert.equal(getRemainingCodPayable({ paymentMethod: 'COD' }), null);
});
