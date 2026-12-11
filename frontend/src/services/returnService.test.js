import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  cancelReturn,
  confirmCodRefund,
  createReturnRequest,
  decideReturn,
  getAdminReturnRefund,
  getAdminReturns,
  getEligibleReturnShipments,
  getMyReturns,
  getReturnRefund,
  getReturnPolicies,
  getSellerReturns,
  initiateRefund,
  reconcileRefund,
  respondToReturn,
  saveReturnPolicy,
} from './returnService.js';

test('returnService covers customer, seller, admin, policy and refund workflows', async () => {
  const original = { get: api.get, post: api.post, put: api.put };
  const calls = [];
  try {
    api.get = async (url, config) => {
      calls.push({ method: 'GET', url, params: config?.params });
      return { data: { ok: true } };
    };
    api.post = async (url, body) => {
      calls.push({ method: 'POST', url, body });
      return { data: { ok: true } };
    };
    api.put = async (url, body) => {
      calls.push({ method: 'PUT', url, body });
      return { data: { ok: true } };
    };

    await getEligibleReturnShipments();
    await createReturnRequest({ sellerOrderId: 25, reason: 'DAMAGED', description: 'Broken' });
    await getMyReturns(1, 10);
    await cancelReturn(8);
    await getReturnRefund(8);
    await getSellerReturns(2, 15);
    await respondToReturn(8, 'Packaging was intact');
    await getAdminReturns({ status: 'INSPECTED' });
    await getReturnPolicies();
    await saveReturnPolicy({ scope: 'GLOBAL', eligible: true });
    await decideReturn(8, 'approve', 'Eligible');
    await initiateRefund(8, '45.25');
    await getAdminReturnRefund(8);
    await reconcileRefund(9);
    await confirmCodRefund(9, 'bank-proof-9');

    assert.deepEqual(calls, [
      { method: 'GET', url: '/returns/eligible-shipments', params: undefined },
      { method: 'POST', url: '/returns', body: { sellerOrderId: 25, reason: 'DAMAGED', description: 'Broken' } },
      { method: 'GET', url: '/returns', params: { page: 1, size: 10 } },
      { method: 'POST', url: '/returns/8/cancel', body: undefined },
      { method: 'GET', url: '/returns/8/refund', params: undefined },
      { method: 'GET', url: '/seller/returns', params: { page: 2, size: 15 } },
      { method: 'POST', url: '/seller/returns/8/response', body: { reason: 'Packaging was intact' } },
      { method: 'GET', url: '/admin/returns', params: { status: 'INSPECTED' } },
      { method: 'GET', url: '/admin/returns/policies', params: undefined },
      { method: 'PUT', url: '/admin/returns/policies', body: { scope: 'GLOBAL', eligible: true } },
      { method: 'POST', url: '/admin/returns/8/approve', body: { reason: 'Eligible' } },
      { method: 'POST', url: '/admin/returns/8/refund', body: { amount: '45.25' } },
      { method: 'GET', url: '/admin/returns/8/refund', params: undefined },
      { method: 'POST', url: '/admin/returns/refunds/9/reconcile', body: undefined },
      { method: 'POST', url: '/admin/returns/refunds/9/confirm-cod', body: { reason: 'bank-proof-9' } },
    ]);
  } finally {
    api.get = original.get;
    api.post = original.post;
    api.put = original.put;
  }
});
