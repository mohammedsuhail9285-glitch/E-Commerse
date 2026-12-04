import api from './api.js';
import { extractApiError } from './productService.js';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_ALLOWED_PATTERN = /^[0-9+\-()\s]{7,20}$/;

/**
 * Validates customer login inputs on the client.
 */
export function validateLoginForm(values = {}) {
  const errors = {};
  const email = (values.email || '').trim();
  if (!email) {
    errors.email = 'Email address is required.';
  } else if (!EMAIL_PATTERN.test(email)) {
    errors.email = 'Please enter a valid email address.';
  }

  if (!values.password) {
    errors.password = 'Password is required.';
  }
  return errors;
}

/**
 * Validates customer registration inputs on the client.
 */
export function validateRegisterForm(values = {}) {
  const errors = {};
  const fullName = (values.fullName || '').trim();
  if (!fullName) {
    errors.fullName = 'Full name is required.';
  } else if (fullName.length < 2) {
    errors.fullName = 'Full name must be at least 2 characters.';
  } else if (fullName.length > 120) {
    errors.fullName = 'Full name must not exceed 120 characters.';
  }

  const email = (values.email || '').trim();
  if (!email) {
    errors.email = 'Email address is required.';
  } else if (!EMAIL_PATTERN.test(email)) {
    errors.email = 'Please enter a valid email address.';
  } else if (email.length > 180) {
    errors.email = 'Email address must not exceed 180 characters.';
  }

  const phone = (values.phone || '').trim();
  if (phone) {
    const digits = phone.replace(/\D/g, '').length;
    if (!PHONE_ALLOWED_PATTERN.test(phone) || digits < 7) {
      errors.phone = 'Please enter a valid phone number (at least 7 digits).';
    }
  }

  const password = values.password || '';
  if (!password) {
    errors.password = 'Password is required.';
  } else if (password.length < 8) {
    errors.password = 'Password must be at least 8 characters long.';
  } else if (password.length > 72) {
    errors.password = 'Password must not exceed 72 characters.';
  }

  if (values.confirmPassword !== undefined && values.confirmPassword !== password) {
    errors.confirmPassword = 'Passwords do not match.';
  }

  return errors;
}

export async function registerCustomer({ fullName, email, phone, password }) {
  const response = await api.post('/auth/register', {
    fullName: fullName.trim(),
    email: email.trim(),
    phone: (phone || '').trim() || null,
    password,
  });
  return response.data;
}

export async function loginUser({ email, password }) {
  const response = await api.post('/auth/login', {
    email: email.trim(),
    password,
  });
  return response.data;
}

export async function logoutUser() {
  const response = await api.post('/auth/logout');
  return response.data;
}

export async function fetchCurrentUser() {
  const response = await api.get('/auth/me');
  return response.data;
}

export async function fetchMyOrders() {
  const response = await api.get('/orders/my-orders');
  return response.data;
}

export async function fetchMyOrderDetails(orderNumber) {
  const response = await api.get(`/orders/my-orders/${encodeURIComponent(orderNumber.trim())}`);
  return response.data;
}

export { extractApiError };
