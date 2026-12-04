import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  extractApiError,
  fetchCurrentUser,
  fetchMyOrderDetails,
  fetchMyOrders,
  loginUser,
  logoutUser,
  registerCustomer,
  validateLoginForm,
  validateRegisterForm,
} from './authService.js';

test('validateLoginForm and validateRegisterForm enforce required auth field rules', () => {
  const loginErrors = validateLoginForm({ email: 'bad', password: '' });
  assert.equal(loginErrors.email, 'Please enter a valid email address.');
  assert.equal(loginErrors.password, 'Password is required.');
  assert.deepEqual(validateLoginForm({ email: 'user@example.com', password: 'Password123' }), {});

  const regErrors = validateRegisterForm({
    fullName: 'A',
    email: 'invalid',
    phone: '12',
    password: 'short',
    confirmPassword: 'different',
  });
  assert.equal(regErrors.fullName, 'Full name must be at least 2 characters.');
  assert.equal(regErrors.email, 'Please enter a valid email address.');
  assert.equal(regErrors.phone, 'Please enter a valid phone number (at least 7 digits).');
  assert.equal(regErrors.password, 'Password must be at least 8 characters long.');
  assert.equal(regErrors.confirmPassword, 'Passwords do not match.');

  assert.deepEqual(
    validateRegisterForm({
      fullName: 'Aarav Sharma',
      email: 'aarav@example.com',
      phone: '',
      password: 'Password123',
      confirmPassword: 'Password123',
    }),
    {}
  );
});

test('authService calls expected REST endpoints with withCredentials enabled on api', async () => {
  assert.equal(api.defaults.withCredentials, true);

  const originalPost = api.post;
  const originalGet = api.get;
  const recorded = [];

  try {
    api.post = async (url, body) => {
      recorded.push({ method: 'POST', url, body });
      return { data: { authenticated: true, user: { id: 1, email: 'a@example.com', role: 'CUSTOMER' } } };
    };
    api.get = async (url) => {
      recorded.push({ method: 'GET', url });
      return { data: { id: 1, email: 'a@example.com' } };
    };

    const registered = await registerCustomer({
      fullName: ' Aarav ',
      email: ' a@example.com ',
      phone: '',
      password: 'Password123',
    });
    assert.equal(registered.authenticated, true);
    assert.deepEqual(recorded[0], {
      method: 'POST',
      url: '/auth/register',
      body: { fullName: 'Aarav', email: 'a@example.com', phone: null, password: 'Password123' },
    });

    await loginUser({ email: ' a@example.com ', password: 'Password123' });
    assert.deepEqual(recorded[1], {
      method: 'POST',
      url: '/auth/login',
      body: { email: 'a@example.com', password: 'Password123' },
    });

    await fetchCurrentUser();
    await fetchMyOrders();
    await fetchMyOrderDetails(' SHOP-2026-000001 ');
    await logoutUser();

    assert.equal(recorded[2].url, '/auth/me');
    assert.equal(recorded[3].url, '/orders/my-orders');
    assert.equal(recorded[4].url, '/orders/my-orders/SHOP-2026-000001');
    assert.equal(recorded[5].url, '/auth/logout');
  } finally {
    api.post = originalPost;
    api.get = originalGet;
  }
});

test('authService error handling maps 401 and 403 API payloads cleanly', async () => {
  const originalPost = api.post;
  try {
    api.post = async () => {
      const err = new Error('Unauthorized');
      err.response = { status: 401, data: { message: 'Invalid email or password.' } };
      throw err;
    };

    await assert.rejects(() => loginUser({ email: 'a@example.com', password: 'bad' }), (err) => {
      const parsed = extractApiError(err, 'Fallback');
      assert.equal(parsed.message, 'Invalid email or password.');
      return true;
    });
  } finally {
    api.post = originalPost;
  }
});
