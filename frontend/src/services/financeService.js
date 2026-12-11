import api from './api.js';

export async function fetchSellerFinanceSummary() {
  return (await api.get('/seller/finance/summary')).data;
}

export async function fetchSellerLedger({ page = 0, size = 20 } = {}) {
  return (await api.get('/seller/finance/ledger', { params: { page, size } })).data;
}

export async function fetchSellerLedgerEntry(id) {
  return (await api.get(`/seller/finance/ledger/${encodeURIComponent(id)}`)).data;
}

export async function fetchSellerPayouts({ page = 0, size = 20 } = {}) {
  return (await api.get('/seller/payouts', { params: { page, size } })).data;
}

export async function fetchSellerPayout(id) {
  return (await api.get(`/seller/payouts/${encodeURIComponent(id)}`)).data;
}

export async function fetchAdminFinanceSummary() {
  return (await api.get('/admin/finance/summary')).data;
}

export async function fetchAdminPayouts({ sellerId = '', status = '', from = '', to = '', page = 0, size = 20 } = {}) {
  const params = { page, size };
  if (sellerId) params.sellerId = sellerId;
  if (status) params.status = status;
  if (from) params.from = from;
  if (to) params.to = to;
  return (await api.get('/admin/payouts', { params })).data;
}

export async function fetchAdminPayout(id) {
  return (await api.get(`/admin/payouts/${encodeURIComponent(id)}`)).data;
}

export async function createAdminPayout({ sellerId, amount, requestReference }) {
  return (await api.post('/admin/payouts', { sellerId: Number(sellerId), amount: Number(amount), requestReference })).data;
}

export async function approveAdminPayout(id) {
  return (await api.post(`/admin/payouts/${encodeURIComponent(id)}/approve`)).data;
}

export async function rejectAdminPayout(id, reason) {
  return (await api.post(`/admin/payouts/${encodeURIComponent(id)}/reject`, { reason })).data;
}

export async function recordAdminPayoutPayment(id, { transactionReference, paymentDate }) {
  return (await api.post(`/admin/payouts/${encodeURIComponent(id)}/record-payment`, {
    transactionReference,
    paymentDate,
  })).data;
}

export async function resolveAdminPaymentReview(paymentId, note) {
  return (await api.post(`/admin/finance/payments/${encodeURIComponent(paymentId)}/resolve-review`, { note })).data;
}
