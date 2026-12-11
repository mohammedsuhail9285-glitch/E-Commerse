import api from './api';

const data = (request) => request.then((response) => response.data);

export const getProductReviews = (productId, page = 0, size = 10) =>
  data(api.get(`/products/${productId}/reviews`, { params: { page, size } }));
export const getEligibleReviewPurchases = () => data(api.get('/reviews/eligible'));
export const getMyReviews = (page = 0, size = 20) =>
  data(api.get('/reviews/mine', { params: { page, size } }));
export const createReview = (payload) => data(api.post('/reviews', payload));
export const updateReview = (id, payload) => data(api.put(`/reviews/${id}`, payload));
export const deleteReview = (id) => data(api.delete(`/reviews/${id}`));
export const getSellerReviews = (page = 0, size = 20) =>
  data(api.get('/seller/reviews', { params: { page, size } }));
export const getAdminReviews = (params = {}) => data(api.get('/admin/reviews', { params }));
export const approveReview = (id) => data(api.post(`/admin/reviews/${id}/approve`));
export const rejectReview = (id, note) => data(api.post(`/admin/reviews/${id}/reject`, { note }));
