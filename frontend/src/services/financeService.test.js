import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import { createAdminPayout, fetchAdminPayouts, fetchSellerLedger, resolveAdminPaymentReview } from './financeService.js';

test('financeService scopes seller reads and serializes payout filters and admin mutations', async () => {
  const original = { get: api.get, post: api.post };
  const calls = [];
  try {
    api.get = async (url, config) => { calls.push({ method: 'GET', url, params: config?.params }); return { data: { ok: true } }; };
    api.post = async (url, body) => { calls.push({ method: 'POST', url, body }); return { data: { ok: true } }; };
    await fetchSellerLedger({ page: 2, size: 25 });
    await fetchAdminPayouts({ sellerId: '15', status: 'APPROVED', from: '2026-01-01', page: 1 });
    await createAdminPayout({ sellerId: '15', amount: '125.50', requestReference: 'admin-1' });
    await resolveAdminPaymentReview(22, 'Review complete; no refund recorded.');
    assert.deepEqual(calls, [
      { method: 'GET', url: '/seller/finance/ledger', params: { page: 2, size: 25 } },
      { method: 'GET', url: '/admin/payouts', params: { page: 1, size: 20, sellerId: '15', status: 'APPROVED', from: '2026-01-01' } },
      { method: 'POST', url: '/admin/payouts', body: { sellerId: 15, amount: 125.5, requestReference: 'admin-1' } },
      { method: 'POST', url: '/admin/finance/payments/22/resolve-review', body: { note: 'Review complete; no refund recorded.' } },
    ]);
  } finally { api.get = original.get; api.post = original.post; }
});
