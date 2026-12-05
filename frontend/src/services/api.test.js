import test from 'node:test';
import assert from 'node:assert/strict';
import api, { DEFAULT_API_TIMEOUT_MS, resolveApiTimeoutMs } from './api.js';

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
