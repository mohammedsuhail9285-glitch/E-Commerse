import api from './api.js';
import { extractApiError } from './productService.js';

export const LAST_ORDER_SESSION_KEY = 'shopsphere_last_order_v1';

export const PAYMENT_METHODS = {
  COD: 'COD',
  RAZORPAY: 'RAZORPAY',
};

export function formatPaymentMethodLabel(paymentMethod) {
  if (paymentMethod === PAYMENT_METHODS.RAZORPAY) {
    return 'Online Payment (Razorpay)';
  }
  return 'Cash on Delivery (COD)';
}

/**
 * Payment completion is independent of fulfilment status, especially for COD orders.
 */
export function isOrderPaid(order) {
  return order?.paymentStatus === 'PAID';
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_ALLOWED_PATTERN = /^[0-9+\-()\s]{7,20}$/;
const POSTAL_PATTERN = /^[A-Za-z0-9\s-]{4,12}$/;

/**
 * Validates guest checkout customer and shipping fields on the client.
 */
export function validateCheckoutForm(values) {
  const errors = {};

  const name = (values.customerName || '').trim();
  if (!name) {
    errors.customerName = 'Full name is required.';
  } else if (name.length > 120) {
    errors.customerName = 'Full name must not exceed 120 characters.';
  }

  const email = (values.customerEmail || '').trim();
  if (!email) {
    errors.customerEmail = 'Email address is required.';
  } else if (!EMAIL_PATTERN.test(email)) {
    errors.customerEmail = 'Please enter a valid email address.';
  }

  const phone = (values.customerPhone || '').trim();
  const digitCount = phone.replace(/\D/g, '').length;
  if (!phone) {
    errors.customerPhone = 'Phone number is required.';
  } else if (!PHONE_ALLOWED_PATTERN.test(phone) || digitCount < 7) {
    errors.customerPhone = 'Please enter a valid phone number (at least 7 digits).';
  }

  const line1 = (values.addressLine1 || '').trim();
  if (!line1) {
    errors.addressLine1 = 'Address line 1 is required.';
  } else if (line1.length > 200) {
    errors.addressLine1 = 'Address line 1 must not exceed 200 characters.';
  }

  if ((values.addressLine2 || '').trim().length > 200) {
    errors.addressLine2 = 'Address line 2 must not exceed 200 characters.';
  }

  const city = (values.city || '').trim();
  if (!city) {
    errors.city = 'City is required.';
  } else if (city.length > 100) {
    errors.city = 'City must not exceed 100 characters.';
  }

  const state = (values.state || '').trim();
  if (!state) {
    errors.state = 'State is required.';
  } else if (state.length > 100) {
    errors.state = 'State must not exceed 100 characters.';
  }

  const postalCode = (values.postalCode || '').trim();
  if (!postalCode) {
    errors.postalCode = 'Postal code is required.';
  } else if (!POSTAL_PATTERN.test(postalCode)) {
    errors.postalCode = 'Postal code must be 4 to 12 alphanumeric characters.';
  }

  const country = (values.country || '').trim();
  if (!country) {
    errors.country = 'Country is required.';
  } else if (country.length > 80) {
    errors.country = 'Country must not exceed 80 characters.';
  }

  return errors;
}

/**
 * Maps Spring Boot nested validation keys (e.g. "shippingAddress.postalCode") to flat form field keys.
 */
export function mapBackendOrderValidationErrors(validationErrors = {}) {
  const mapped = {};
  Object.entries(validationErrors).forEach(([key, msg]) => {
    const normalizedKey = key.startsWith('shippingAddress.')
      ? key.slice('shippingAddress.'.length)
      : key;
    mapped[normalizedKey] = msg;
  });
  return mapped;
}

/**
 * Constructs a CreateOrderRequest payload containing product IDs, quantities, and paymentMethod
 * so prices and totals remain strictly server-authoritative.
 */
export function buildCreateOrderPayload(
  values,
  cartItems,
  idempotencyKey,
  paymentMethod = PAYMENT_METHODS.COD
) {
  return {
    idempotencyKey,
    paymentMethod,
    customerName: values.customerName.trim(),
    customerEmail: values.customerEmail.trim(),
    customerPhone: values.customerPhone.trim(),
    shippingAddress: {
      addressLine1: values.addressLine1.trim(),
      addressLine2: (values.addressLine2 || '').trim() || null,
      city: values.city.trim(),
      state: values.state.trim(),
      postalCode: values.postalCode.trim(),
      country: values.country.trim(),
    },
    items: cartItems.map((item) => ({
      productId: item.productId,
      quantity: item.quantity,
    })),
  };
}

/**
 * Submits a guest order to POST /api/orders.
 */
export async function placeOrder(payload) {
  const response = await api.post('/orders', payload);
  return response.data;
}

/**
 * Retrieves an order securely via POST /api/orders/lookup requiring orderNumber + customerEmail.
 */
export async function lookupGuestOrder({ orderNumber, customerEmail }) {
  const response = await api.post('/orders/lookup', {
    orderNumber: orderNumber.trim(),
    customerEmail: customerEmail.trim(),
  });
  return response.data;
}

/**
 * Stores the active tab's last placed order reference in sessionStorage (not localStorage)
 * so refreshing the confirmation page in the same tab keeps lookup seamless.
 */
export function saveLastOrderReference(orderNumber, customerEmail) {
  if (typeof window === 'undefined' || !window.sessionStorage) {
    return;
  }
  try {
    window.sessionStorage.setItem(
      LAST_ORDER_SESSION_KEY,
      JSON.stringify({ orderNumber, customerEmail })
    );
  } catch {
    // Ignore sessionStorage errors cleanly
  }
}

export function getLastOrderReference(orderNumber) {
  if (typeof window === 'undefined' || !window.sessionStorage || !orderNumber) {
    return '';
  }
  try {
    const raw = window.sessionStorage.getItem(LAST_ORDER_SESSION_KEY);
    if (!raw) return '';
    const parsed = JSON.parse(raw);
    if (
      parsed &&
      typeof parsed.orderNumber === 'string' &&
      parsed.orderNumber.toUpperCase() === orderNumber.trim().toUpperCase() &&
      typeof parsed.customerEmail === 'string'
    ) {
      return parsed.customerEmail;
    }
    return '';
  } catch {
    return '';
  }
}

export { extractApiError };
