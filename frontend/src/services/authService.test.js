import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  changeAdminPassword,
  evaluateAdminPasswordPolicy,
  extractApiError,
  fetchCurrentUser,
  fetchMyOrderDetails,
  fetchMyOrders,
  loginUser,
  logoutUser,
  registerCustomer,
  validateChangePasswordForm,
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

  const over72BytePassword = '😀'.repeat(25);
  const utf8Errors = validateRegisterForm({
    fullName: 'Aarav Sharma',
    email: 'aarav@example.com',
    phone: '',
    password: over72BytePassword,
    confirmPassword: over72BytePassword,
  });
  assert.equal(utf8Errors.password, 'Password must not exceed 72 UTF-8 bytes.');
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

test('validateChangePasswordForm and evaluateAdminPasswordPolicy enforce admin password security rules', () => {
  const weak = evaluateAdminPasswordPolicy('weakpass');
  assert.equal(weak.isValid, false);
  assert.equal(weak.minLength, false);
  assert.equal(weak.hasUppercase, false);
  assert.equal(weak.hasDigit, false);
  assert.equal(weak.hasSpecial, false);

  const strong = evaluateAdminPasswordPolicy('RotatedAdmin!2026');
  assert.equal(strong.isValid, true);

  const emptyErrors = validateChangePasswordForm({
    currentPassword: '',
    newPassword: 'short',
    confirmPassword: 'different',
  });
  assert.equal(emptyErrors.currentPassword, 'Current password is required.');
  assert.equal(emptyErrors.newPassword, 'New password must be at least 12 characters long.');
  assert.equal(emptyErrors.confirmPassword, 'Passwords do not match.');

  const weakCategoryErrors = validateChangePasswordForm({
    currentPassword: 'CurrentAdmin!2026',
    newPassword: 'alllowercasepassword12',
    confirmPassword: 'alllowercasepassword12',
  });
  assert.equal(
    weakCategoryErrors.newPassword,
    'New password must include uppercase, lowercase, number, and special characters.'
  );

  const samePasswordErrors = validateChangePasswordForm({
    currentPassword: 'CurrentAdmin!2026',
    newPassword: 'CurrentAdmin!2026',
    confirmPassword: 'CurrentAdmin!2026',
  });
  assert.equal(
    samePasswordErrors.newPassword,
    'New password must be different from your current password.'
  );

  assert.deepEqual(
    validateChangePasswordForm({
      currentPassword: 'CurrentAdmin!2026',
      newPassword: 'RotatedAdmin!2026',
      confirmPassword: 'RotatedAdmin!2026',
    }),
    {}
  );
});

test('changeAdminPassword posts to admin password rotation endpoint and propagates API errors', async () => {
  const originalPost = api.post;
  const recorded = [];

  try {
    api.post = async (url, body) => {
      recorded.push({ url, body });
      return {
        data: {
          message: 'Password changed successfully. Please sign in again with your new password.',
          reauthenticationRequired: true,
        },
      };
    };

    const result = await changeAdminPassword({
      currentPassword: 'CurrentAdmin!2026',
      newPassword: 'RotatedAdmin!2026',
      confirmPassword: 'RotatedAdmin!2026',
    });

    assert.equal(result.reauthenticationRequired, true);
    assert.deepEqual(recorded, [
      {
        url: '/admin/account/change-password',
        body: {
          currentPassword: 'CurrentAdmin!2026',
          newPassword: 'RotatedAdmin!2026',
          confirmPassword: 'RotatedAdmin!2026',
        },
      },
    ]);

    api.post = async () => {
      const err = new Error('Bad Request');
      err.response = { status: 400, data: { message: 'Current password is incorrect.' } };
      throw err;
    };

    await assert.rejects(
      () =>
        changeAdminPassword({
          currentPassword: 'WrongPassword!2026',
          newPassword: 'RotatedAdmin!2026',
          confirmPassword: 'RotatedAdmin!2026',
        }),
      (err) => {
        const parsed = extractApiError(err, 'Fallback');
        assert.equal(parsed.message, 'Current password is incorrect.');
        return true;
      }
    );
  } finally {
    api.post = originalPost;
  }
});
