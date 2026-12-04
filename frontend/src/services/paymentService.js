import api from './api.js';
import { extractApiError } from './productService.js';

export const RAZORPAY_CHECKOUT_SCRIPT_URL = 'https://checkout.razorpay.com/v1/checkout.js';

let scriptLoadPromise = null;

/**
 * Dynamically loads Razorpay Checkout.js once on demand cleanly.
 */
export function loadRazorpayScript() {
  if (typeof window === 'undefined' || typeof document === 'undefined') {
    return Promise.reject(new Error('Razorpay Checkout is only available in a browser environment.'));
  }

  if (typeof window.Razorpay === 'function') {
    return Promise.resolve(window.Razorpay);
  }

  if (scriptLoadPromise) {
    return scriptLoadPromise;
  }

  scriptLoadPromise = new Promise((resolve, reject) => {
    const existing = document.querySelector(`script[src="${RAZORPAY_CHECKOUT_SCRIPT_URL}"]`);
    if (existing) {
      existing.addEventListener('load', () => resolve(window.Razorpay));
      existing.addEventListener('error', () => {
        scriptLoadPromise = null;
        reject(new Error('Unable to load Razorpay Checkout. Please verify your internet connection.'));
      });
      return;
    }

    const script = document.createElement('script');
    script.src = RAZORPAY_CHECKOUT_SCRIPT_URL;
    script.async = true;
    script.onload = () => {
      if (typeof window.Razorpay === 'function') {
        resolve(window.Razorpay);
      } else {
        scriptLoadPromise = null;
        reject(new Error('Razorpay Checkout SDK did not initialize correctly.'));
      }
    };
    script.onerror = () => {
      scriptLoadPromise = null;
      reject(new Error('Unable to load Razorpay Checkout. Please verify your internet connection.'));
    };
    document.body.appendChild(script);
  });

  return scriptLoadPromise;
}

/**
 * Creates a ShopSphere PENDING_PAYMENT order + Razorpay order (or retries an existing unpaid order).
 * Payment amounts are always computed authoritatively on the backend in INR paise.
 */
export async function createPaymentOrder({
  orderPayload = null,
  existingOrderNumber = null,
  guestEmail = null,
}) {
  const response = await api.post('/payments/create-order', {
    existingOrderNumber: existingOrderNumber ? existingOrderNumber.trim() : null,
    guestEmail: guestEmail ? guestEmail.trim() : null,
    order: orderPayload,
  });
  return response.data;
}

/**
 * Sends Razorpay Checkout callback fields to the backend for server-side HMAC-SHA256 verification.
 */
export async function verifyRazorpayPayment({
  orderNumber,
  razorpayOrderId,
  razorpayPaymentId,
  razorpaySignature,
  customerEmail = null,
}) {
  const response = await api.post('/payments/verify', {
    orderNumber: orderNumber.trim(),
    razorpayOrderId: razorpayOrderId.trim(),
    razorpayPaymentId: razorpayPaymentId.trim(),
    razorpaySignature: razorpaySignature.trim(),
    customerEmail: customerEmail ? customerEmail.trim() : null,
  });
  return response.data;
}

/**
 * Records a failed or dismissed payment attempt without ever marking the order paid.
 */
export async function recordRazorpayFailure({
  orderNumber,
  razorpayOrderId = null,
  razorpayPaymentId = null,
  errorCode = null,
  errorDescription = null,
  cancelled = false,
  customerEmail = null,
}) {
  const response = await api.post('/payments/failure', {
    orderNumber: orderNumber.trim(),
    razorpayOrderId,
    razorpayPaymentId,
    errorCode,
    errorDescription,
    cancelled: Boolean(cancelled),
    customerEmail: customerEmail ? customerEmail.trim() : null,
  });
  return response.data;
}

/**
 * Explicitly cancels a PENDING_PAYMENT order and restores reserved inventory safely.
 */
export async function cancelPendingOrder({ orderNumber, customerEmail = null }) {
  const response = await api.post(
    `/payments/orders/${encodeURIComponent(orderNumber.trim())}/cancel`,
    { customerEmail: customerEmail ? customerEmail.trim() : null }
  );
  return response.data;
}

/**
 * Constructs safe Razorpay Checkout options using backend-supplied public keyId, paise amount, and order_id.
 */
export function buildRazorpayCheckoutOptions({
  paymentSession,
  formValues,
  onSuccess,
  onDismiss,
  fallbackPublicKey,
}) {
  const key =
    paymentSession?.keyId ||
    fallbackPublicKey ||
    (typeof import.meta !== 'undefined' ? import.meta.env?.VITE_RAZORPAY_KEY_ID : '') ||
    '';

  const orderNumber = paymentSession?.order?.orderNumber || '';

  return {
    key,
    amount: paymentSession.amountPaise,
    currency: paymentSession.currency || 'INR',
    name: 'ShopSphere',
    description: `Payment for Order ${orderNumber}`,
    order_id: paymentSession.razorpayOrderId,
    prefill: {
      name: (formValues?.customerName || paymentSession?.order?.customerName || '').trim(),
      email: (formValues?.customerEmail || paymentSession?.order?.customerEmail || '').trim(),
      contact: (formValues?.customerPhone || paymentSession?.order?.customerPhone || '').trim(),
    },
    notes: {
      shopsphere_order_number: orderNumber,
    },
    theme: {
      color: '#4f46e5',
    },
    handler: onSuccess,
    modal: {
      ondismiss: onDismiss,
      confirm_close: true,
      escape: true,
    },
  };
}

export { extractApiError };
