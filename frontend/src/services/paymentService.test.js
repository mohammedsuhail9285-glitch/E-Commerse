import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  buildRazorpayCheckoutOptions,
  cancelPendingOrder,
  createPaymentOrder,
  extractApiError,
  recordRazorpayFailure,
  verifyRazorpayPayment,
} from './paymentService.js';

test('paymentService sends correct create-order, verify, failure, and cancel payloads', async () => {
  const originalPost = api.post;
  const calls = [];

  try {
    api.post = async (url, body) => {
      calls.push({ url, body });
      return { data: { ok: true, url, body } };
    };

    await createPaymentOrder({
      orderPayload: { customerEmail: 'buyer@example.com', items: [{ productId: 1, quantity: 2 }] },
    });
    assert.equal(calls[0].url, '/payments/create-order');
    assert.equal(calls[0].body.existingOrderNumber, null);
    assert.equal(calls[0].body.order.items[0].productId, 1);

    await createPaymentOrder({
      existingOrderNumber: ' SHOP-2026-000101 ',
      guestEmail: ' buyer@example.com ',
    });
    assert.deepEqual(calls[1], {
      url: '/payments/create-order',
      body: {
        existingOrderNumber: 'SHOP-2026-000101',
        guestEmail: 'buyer@example.com',
        order: null,
      },
    });

    await verifyRazorpayPayment({
      orderNumber: ' SHOP-2026-000101 ',
      razorpayOrderId: ' order_rzp_1 ',
      razorpayPaymentId: ' pay_rzp_1 ',
      razorpaySignature: ' sig_1 ',
      customerEmail: ' buyer@example.com ',
    });
    assert.deepEqual(calls[2], {
      url: '/payments/verify',
      body: {
        orderNumber: 'SHOP-2026-000101',
        razorpayOrderId: 'order_rzp_1',
        razorpayPaymentId: 'pay_rzp_1',
        razorpaySignature: 'sig_1',
        customerEmail: 'buyer@example.com',
      },
    });

    await recordRazorpayFailure({
      orderNumber: 'SHOP-2026-000101',
      razorpayOrderId: 'order_rzp_1',
      errorCode: 'BAD_REQUEST_ERROR',
      errorDescription: 'Card declined',
      cancelled: false,
      customerEmail: 'buyer@example.com',
    });
    assert.equal(calls[3].url, '/payments/failure');
    assert.equal(calls[3].body.cancelled, false);

    await cancelPendingOrder({
      orderNumber: 'SHOP-2026-000101',
      customerEmail: 'buyer@example.com',
    });
    assert.deepEqual(calls[4], {
      url: '/payments/orders/SHOP-2026-000101/cancel',
      body: { customerEmail: 'buyer@example.com' },
    });
  } finally {
    api.post = originalPost;
  }
});

test('buildRazorpayCheckoutOptions uses backend paise amount and public keyId without exposing secrets', () => {
  const onSuccess = () => {};
  const onDismiss = () => {};
  const options = buildRazorpayCheckoutOptions({
    paymentSession: {
      keyId: 'rzp_test_public_key',
      razorpayOrderId: 'order_rzp_xyz',
      amountPaise: 249950,
      currency: 'INR',
      order: { orderNumber: 'SHOP-2026-000042' },
    },
    formValues: {
      customerName: ' Aarav Sharma ',
      customerEmail: ' aarav@example.com ',
      customerPhone: ' +91 9876543210 ',
    },
    onSuccess,
    onDismiss,
  });

  assert.equal(options.key, 'rzp_test_public_key');
  assert.equal(options.amount, 249950);
  assert.equal(options.currency, 'INR');
  assert.equal(options.order_id, 'order_rzp_xyz');
  assert.equal(options.prefill.name, 'Aarav Sharma');
  assert.equal(options.prefill.email, 'aarav@example.com');
  assert.equal(options.notes.shopsphere_order_number, 'SHOP-2026-000042');
  assert.equal(options.handler, onSuccess);
  assert.equal(options.modal.ondismiss, onDismiss);
  assert.equal('key_secret' in options, false);
});

test('paymentService surfaces backend invalid signature and gateway errors cleanly', async () => {
  const originalPost = api.post;
  try {
    api.post = async () => {
      const err = new Error('Bad Request');
      err.response = {
        status: 400,
        data: { message: 'Invalid Razorpay payment signature. Payment was not verified.' },
      };
      throw err;
    };

    await assert.rejects(
      () =>
        verifyRazorpayPayment({
          orderNumber: 'SHOP-2026-000042',
          razorpayOrderId: 'order_1',
          razorpayPaymentId: 'pay_1',
          razorpaySignature: 'tampered',
        }),
      (err) => {
        const parsed = extractApiError(err, 'Verification failed');
        assert.equal(parsed.message, 'Invalid Razorpay payment signature. Payment was not verified.');
        return true;
      }
    );
  } finally {
    api.post = originalPost;
  }
});
