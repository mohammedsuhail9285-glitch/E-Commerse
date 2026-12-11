import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  approveReview,
  createReview,
  getAdminReviews,
  getEligibleReviewPurchases,
  getMyReviews,
  getProductReviews,
  getSellerReviews,
  rejectReview,
  updateReview,
  deleteReview,
} from './reviewService.js';
import {
  getNotifications,
  getUnreadNotificationCount,
  markAllNotificationsRead,
  markNotificationRead,
} from './notificationService.js';

test('reviewService uses the customer, product, seller, and moderation API contracts', async () => {
  const original = { get: api.get, post: api.post, put: api.put, delete: api.delete };
  const calls = [];
  try {
    api.get = async (url, config) => { calls.push({ method: 'GET', url, params: config?.params }); return { data: { content: [] } }; };
    api.post = async (url, body) => { calls.push({ method: 'POST', url, body }); return { data: { id: 8 } }; };
    api.put = async (url, body) => { calls.push({ method: 'PUT', url, body }); return { data: { id: 8 } }; };
    api.delete = async (url) => { calls.push({ method: 'DELETE', url }); return { data: undefined }; };

    await getProductReviews(5, 1, 10);
    await getEligibleReviewPurchases();
    await getMyReviews(0, 20);
    await createReview({ orderItemId: 7, rating: 5, title: 'Excellent', body: 'Works well.' });
    await updateReview(8, { rating: 4, title: 'Updated', body: 'Still good.' });
    await deleteReview(8);
    await getSellerReviews(2, 20);
    await getAdminReviews({ status: 'PENDING' });
    await approveReview(8);
    await rejectReview(9, 'Contains prohibited content');

    assert.deepEqual(calls, [
      { method: 'GET', url: '/products/5/reviews', params: { page: 1, size: 10 } },
      { method: 'GET', url: '/reviews/eligible', params: undefined },
      { method: 'GET', url: '/reviews/mine', params: { page: 0, size: 20 } },
      { method: 'POST', url: '/reviews', body: { orderItemId: 7, rating: 5, title: 'Excellent', body: 'Works well.' } },
      { method: 'PUT', url: '/reviews/8', body: { rating: 4, title: 'Updated', body: 'Still good.' } },
      { method: 'DELETE', url: '/reviews/8' },
      { method: 'GET', url: '/seller/reviews', params: { page: 2, size: 20 } },
      { method: 'GET', url: '/admin/reviews', params: { status: 'PENDING' } },
      { method: 'POST', url: '/admin/reviews/8/approve', body: undefined },
      { method: 'POST', url: '/admin/reviews/9/reject', body: { note: 'Contains prohibited content' } },
    ]);
  } finally {
    api.get = original.get;
    api.post = original.post;
    api.put = original.put;
    api.delete = original.delete;
  }
});

test('notificationService exposes recipient-scoped list, unread count, and read actions', async () => {
  const original = { get: api.get, patch: api.patch };
  const calls = [];
  try {
    api.get = async (url, config) => { calls.push({ method: 'GET', url, params: config?.params }); return { data: { content: [], unreadCount: 2 } }; };
    api.patch = async (url) => { calls.push({ method: 'PATCH', url }); return { data: { unread: false } }; };

    await getNotifications(1, 15);
    await getUnreadNotificationCount();
    await markNotificationRead(3);
    await markAllNotificationsRead();

    assert.deepEqual(calls, [
      { method: 'GET', url: '/notifications', params: { page: 1, size: 15 } },
      { method: 'GET', url: '/notifications/unread-count', params: undefined },
      { method: 'PATCH', url: '/notifications/3/read' },
      { method: 'PATCH', url: '/notifications/read-all' },
    ]);
  } finally {
    api.get = original.get;
    api.patch = original.patch;
  }
});
