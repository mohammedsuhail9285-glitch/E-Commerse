import test from 'node:test';
import assert from 'node:assert/strict';
import api, {
  clearCsrfToken,
  DEFAULT_API_TIMEOUT_MS,
  fetchCsrfToken,
  resolveApiTimeoutMs,
} from './api.js';

test('resolveApiTimeoutMs defaults to 10000 ms and supports VITE_API_TIMEOUT_MS overrides', () => {
  assert.equal(DEFAULT_API_TIMEOUT_MS, 10000);
  assert.equal(resolveApiTimeoutMs(undefined), 10000);
  assert.equal(resolveApiTimeoutMs(null), 10000);
  assert.equal(resolveApiTimeoutMs(''), 10000);
  assert.equal(resolveApiTimeoutMs('   '), 10000);
  assert.equal(resolveApiTimeoutMs('not-a-number'), 10000);
  assert.equal(resolveApiTimeoutMs('0'), 10000);
  assert.equal(resolveApiTimeoutMs('-500'), 10000);
  assert.equal(resolveApiTimeoutMs('60000'), 60000);
  assert.equal(resolveApiTimeoutMs(' 45000.7 '), 45000);
});

test('api client preserves credentials and default 10000 ms timeout when VITE_API_TIMEOUT_MS is unset', () => {
  assert.equal(api.defaults.withCredentials, true);
  assert.equal(api.defaults.timeout, 10000);
});

test('api client fetches CSRF token lazily, attaches header on mutations, and skips GET', async () => {
  clearCsrfToken();
  const originalAdapter = api.defaults.adapter;
  const requests = [];
  let csrfCalls = 0;

  try {
    api.defaults.adapter = async (config) => {
      requests.push({
        method: String(config.method || '').toLowerCase(),
        url: config.url,
        csrfHeader: config.headers?.get
          ? config.headers.get('X-XSRF-TOKEN')
          : config.headers?.['X-XSRF-TOKEN'],
      });

      if (config.url === '/auth/csrf') {
        csrfCalls += 1;
        return {
          status: 200,
          statusText: 'OK',
          headers: {},
          config,
          data: { token: 'csrf-masked-1', headerName: 'X-XSRF-TOKEN', parameterName: '_csrf' },
        };
      }

      return {
        status: 200,
        statusText: 'OK',
        headers: {},
        config,
        data: { ok: true },
      };
    };

    await api.get('/products');
    assert.equal(csrfCalls, 0);
    assert.equal(requests[0].csrfHeader, undefined);

    // Concurrent mutations trigger only one /auth/csrf call
    await Promise.all([
      api.post('/orders', { customerEmail: 'buyer@example.com' }),
      api.patch('/admin/orders/SHOP-2026-000001/status', { status: 'CONFIRMED' }),
    ]);

    assert.equal(csrfCalls, 1);
    const postReq = requests.find((req) => req.url === '/orders');
    const patchReq = requests.find((req) => req.url === '/admin/orders/SHOP-2026-000001/status');
    assert.equal(postReq.csrfHeader, 'csrf-masked-1');
    assert.equal(patchReq.csrfHeader, 'csrf-masked-1');
  } finally {
    clearCsrfToken();
    api.defaults.adapter = originalAdapter;
  }
});

test('api client refreshes CSRF token and retries once on CSRF 403, without retrying RBAC 403', async () => {
  clearCsrfToken();
  const originalAdapter = api.defaults.adapter;
  let csrfFetchCount = 0;
  let productPostCount = 0;
  let adminPatchCount = 0;

  try {
    api.defaults.adapter = async (config) => {
      const sentHeader = config.headers?.get
        ? config.headers.get('X-XSRF-TOKEN')
        : config.headers?.['X-XSRF-TOKEN'];

      if (config.url === '/auth/csrf') {
        csrfFetchCount += 1;
        return {
          status: 200,
          statusText: 'OK',
          headers: {},
          config,
          data: {
            token: csrfFetchCount === 1 ? 'stale-csrf' : 'fresh-csrf',
            headerName: 'X-XSRF-TOKEN',
          },
        };
      }

      if (config.url === '/products') {
        productPostCount += 1;
        if (sentHeader === 'stale-csrf') {
          const error = new Error('Forbidden');
          error.config = config;
          error.response = {
            status: 403,
            data: { message: 'Invalid or missing security token. Please refresh the page and try again.' },
            headers: {},
            config,
          };
          throw error;
        }
        return {
          status: 201,
          statusText: 'Created',
          headers: {},
          config,
          data: { id: 9, csrfSeen: sentHeader },
        };
      }

      if (config.url === '/admin/orders/SHOP-2026-000001/status') {
        adminPatchCount += 1;
        const error = new Error('Forbidden');
        error.config = config;
        error.response = {
          status: 403,
          data: { message: 'You do not have permission to access this resource.' },
          headers: {},
          config,
        };
        throw error;
      }

      throw new Error(`Unexpected URL: ${config.url}`);
    };

    await fetchCsrfToken();
    const res = await api.post('/products', { name: 'Laptop' });
    assert.equal(res.status, 201);
    assert.equal(res.data.csrfSeen, 'fresh-csrf');
    assert.equal(productPostCount, 2);
    assert.equal(csrfFetchCount, 2);

    await assert.rejects(
      () => api.patch('/admin/orders/SHOP-2026-000001/status', { status: 'CONFIRMED' }),
      (err) => err?.response?.status === 403
    );
    assert.equal(adminPatchCount, 1);
  } finally {
    clearCsrfToken();
    api.defaults.adapter = originalAdapter;
  }
});

test('api client obtains and attaches X-XSRF-TOKEN before login and register requests', async () => {
  clearCsrfToken();
  const originalAdapter = api.defaults.adapter;
  const callOrder = [];

  try {
    api.defaults.adapter = async (config) => {
      const csrfHeader = config.headers?.get
        ? config.headers.get('X-XSRF-TOKEN')
        : config.headers?.['X-XSRF-TOKEN'];
      callOrder.push({ url: config.url, csrfHeader });

      if (config.url === '/auth/csrf') {
        return {
          status: 200,
          statusText: 'OK',
          headers: {},
          config,
          data: { token: 'auth-csrf-token', headerName: 'X-XSRF-TOKEN' },
        };
      }

      return {
        status: config.url === '/auth/register' ? 201 : 200,
        statusText: 'OK',
        headers: {},
        config,
        data: { authenticated: true, user: { id: 1, email: 'user@example.com' } },
      };
    };

    await api.post('/auth/login', { email: 'user@example.com', password: 'Password123' });
    await api.post('/auth/register', {
      fullName: 'Test Buyer',
      email: 'user@example.com',
      password: 'Password123',
    });

    assert.deepEqual(callOrder, [
      { url: '/auth/csrf', csrfHeader: undefined },
      { url: '/auth/login', csrfHeader: 'auth-csrf-token' },
      { url: '/auth/register', csrfHeader: 'auth-csrf-token' },
    ]);
  } finally {
    clearCsrfToken();
    api.defaults.adapter = originalAdapter;
  }
});

test('api client removes JSON Content-Type header for FormData uploads while preserving CSRF token', async () => {
  clearCsrfToken();
  const originalAdapter = api.defaults.adapter;
  const seen = [];

  try {
    api.defaults.adapter = async (config) => {
      const contentType = config.headers?.get
        ? config.headers.get('Content-Type')
        : config.headers?.['Content-Type'];
      const csrfHeader = config.headers?.get
        ? config.headers.get('X-XSRF-TOKEN')
        : config.headers?.['X-XSRF-TOKEN'];

      if (config.url === '/auth/csrf') {
        return {
          status: 200,
          statusText: 'OK',
          headers: {},
          config,
          data: { token: 'upload-csrf-token', headerName: 'X-XSRF-TOKEN' },
        };
      }

      seen.push({ url: config.url, contentType, csrfHeader });
      return {
        status: 201,
        statusText: 'Created',
        headers: {},
        config,
        data: { id: 10 },
      };
    };

    const formData = new FormData();
    formData.append('files', new Blob(['img'], { type: 'image/png' }), 'demo.png');

    await api.post('/products/10/images', formData);

    assert.equal(seen.length, 1);
    assert.equal(seen[0].url, '/products/10/images');
    assert.equal(seen[0].csrfHeader, 'upload-csrf-token');
    assert.notEqual(seen[0].contentType, 'application/json');
  } finally {
    clearCsrfToken();
    api.defaults.adapter = originalAdapter;
  }
});
