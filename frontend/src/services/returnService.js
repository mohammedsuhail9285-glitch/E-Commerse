import api from './api';

export const getEligibleReturnShipments = () => api.get('/returns/eligible-shipments');
export const createReturnRequest = (payload) => api.post('/returns', payload);
export const getMyReturns = (page = 0, size = 20) => api.get('/returns', { params: { page, size } });
export const getReturnDetails = (id) => api.get(`/returns/${id}`);
export const cancelReturn = (id) => api.post(`/returns/${id}/cancel`);
export const getReturnRefund = (id) => api.get(`/returns/${id}/refund`);
export const getSellerReturns = (page = 0, size = 20) => api.get('/seller/returns', { params: { page, size } });
export const respondToReturn = (id, reason) => api.post(`/seller/returns/${id}/response`, { reason });
export const getAdminReturns = (params = {}) => api.get('/admin/returns', { params });
export const getReturnPolicies = () => api.get('/admin/returns/policies');
export const saveReturnPolicy = (payload) => api.put('/admin/returns/policies', payload);
export const decideReturn = (id, action, reason) => api.post(`/admin/returns/${id}/${action}`, { reason });
export const initiateRefund = (id, amount) => api.post(`/admin/returns/${id}/refund`, { amount });
export const getAdminReturnRefund = (id) => api.get(`/admin/returns/${id}/refund`);
export const reconcileRefund = (id) => api.post(`/admin/returns/refunds/${id}/reconcile`);
export const confirmCodRefund = (id, evidence) => api.post(`/admin/returns/refunds/${id}/confirm-cod`, { reason: evidence });
