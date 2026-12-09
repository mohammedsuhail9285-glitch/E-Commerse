import api from './api.js';
import { extractApiError } from './productService.js';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_ALLOWED_PATTERN = /^[0-9+\-()\s]{7,20}$/;
const MIN_ADMIN_PASSWORD_LENGTH = 12;
const MAX_BCRYPT_BYTES = 72;
const UTF8_ENCODER = new TextEncoder();

/**
 * Evaluates strong password criteria for administrator password rotation.
 */
export function evaluateAdminPasswordPolicy(password = '') {
  const value = typeof password === 'string' ? password : '';
  const byteLength = UTF8_ENCODER.encode(value).length;
  const minLength = value.length >= MIN_ADMIN_PASSWORD_LENGTH;
  const maxBytes = byteLength <= MAX_BCRYPT_BYTES;
  const noEdgeSpaces = value.length > 0 && value.trim() === value;
  const hasUppercase = /[A-Z]/.test(value);
  const hasLowercase = /[a-z]/.test(value);
  const hasDigit = /\d/.test(value);
  const hasSpecial = /[^A-Za-z0-9\s]/.test(value);

  return {
    minLength,
    maxBytes,
    noEdgeSpaces,
    hasUppercase,
    hasLowercase,
    hasDigit,
    hasSpecial,
    isValid:
      minLength && maxBytes && noEdgeSpaces && hasUppercase && hasLowercase && hasDigit && hasSpecial,
  };
}

/**
 * Validates administrator password rotation inputs on the client.
 */
export function validateChangePasswordForm(values = {}) {
  const errors = {};
  const currentPassword = typeof values.currentPassword === 'string' ? values.currentPassword : '';
  const newPassword = typeof values.newPassword === 'string' ? values.newPassword : '';
  const confirmPassword = typeof values.confirmPassword === 'string' ? values.confirmPassword : '';

  if (!currentPassword.trim()) {
    errors.currentPassword = 'Current password is required.';
  } else if (UTF8_ENCODER.encode(currentPassword).length > MAX_BCRYPT_BYTES) {
    errors.currentPassword = 'Current password must not exceed 72 characters.';
  }

  const policy = evaluateAdminPasswordPolicy(newPassword);
  if (!newPassword) {
    errors.newPassword = 'New password is required.';
  } else if (!policy.minLength) {
    errors.newPassword = 'New password must be at least 12 characters long.';
  } else if (!policy.maxBytes) {
    errors.newPassword = 'New password must not exceed 72 UTF-8 bytes.';
  } else if (!policy.noEdgeSpaces) {
    errors.newPassword = 'New password must not start or end with spaces.';
  } else if (!policy.hasUppercase || !policy.hasLowercase || !policy.hasDigit || !policy.hasSpecial) {
    errors.newPassword =
      'New password must include uppercase, lowercase, number, and special characters.';
  } else if (currentPassword && newPassword === currentPassword) {
    errors.newPassword = 'New password must be different from your current password.';
  }

  if (!confirmPassword) {
    errors.confirmPassword = 'Please confirm your new password.';
  } else if (confirmPassword !== newPassword) {
    errors.confirmPassword = 'Passwords do not match.';
  }

  return errors;
}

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
  } else if (UTF8_ENCODER.encode(password).length > MAX_BCRYPT_BYTES) {
    errors.password = 'Password must not exceed 72 UTF-8 bytes.';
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

export async function changeAdminPassword({ currentPassword, newPassword, confirmPassword }) {
  const response = await api.post('/admin/account/change-password', {
    currentPassword,
    newPassword,
    confirmPassword,
  });
  return response.data;
}

export { extractApiError };
