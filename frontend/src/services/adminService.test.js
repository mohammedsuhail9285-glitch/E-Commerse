import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  extractApiError,
  fetchAdminDashboardStats,
  fetchAdminOrderDetails,
  fetchAdminOrders,
  formatAdminDate,
  formatOrderStatusLabel,
  getOrderStatusBadgeClass,
  getPaymentStatusBadgeClass,
  getStatusActionMeta,
  updateAdminOrderStatus,
  updateAdminSellerOrderStatus,
  recordAdminCodCollection,
} from './adminService.js';

test('adminService fetches dashboard stats, filtered paginated orders, details, and status updates', async () => {
  const originalGet = api.get;
  const originalPatch = api.patch;
  const originalPost = api.post;
  const calls = [];

  try {
    api.get = async (url, config) => {
      calls.push({ method: 'GET', url, params: config?.params });
      if (url === '/admin/dashboard/stats') {
        return { data: { totalOrders: 12, totalRevenue: 54000 } };
      }
      if (url === '/admin/orders') {
        return { data: { content: [], page: 1, size: 10, totalElements: 15, totalPages: 2 } };
      }
      return { data: { orderNumber: 'SHOP-2026-000001', status: 'PLACED' } };
    };

    api.patch = async (url, body) => {
      calls.push({ method: 'PATCH', url, body });
      return { data: { orderNumber: 'SHOP-2026-000001', status: body.status } };
    };
    api.post = async (url, body) => {
      calls.push({ method: 'POST', url, body });
      return { data: { orderNumber: 'SHOP-2026-000001', paymentStatus: 'PARTIALLY_PAID' } };
    };

    const stats = await fetchAdminDashboardStats();
    assert.equal(stats.totalOrders, 12);

    const ordersPage = await fetchAdminOrders({
      search: '  ananya@example.com  ',
      status: 'PLACED',
      paymentMethod: 'COD',
      paymentStatus: 'UNPAID',
      sortDir: 'asc',
      page: 1,
      size: 10,
    });
    assert.equal(ordersPage.page, 1);

    await fetchAdminOrders({
      search: '',
      status: 'ALL',
      paymentMethod: 'ALL',
      paymentStatus: 'ALL',
      sortDir: 'desc',
      page: 0,
      size: 5,
    });

    await fetchAdminOrderDetails(' SHOP-2026-000001 ');
    const updated = await updateAdminOrderStatus(' SHOP-2026-000001 ', 'CONFIRMED');
    assert.equal(updated.status, 'CONFIRMED');
    const updatedShipment = await updateAdminSellerOrderStatus(
      ' SHOP-2026-000001 ',
      ' SHOP-2026-000001-S15 ',
      { status: 'SHIPPED', carrierName: ' BlueDart ', trackingNumber: ' BD-998877 ' }
    );
    assert.equal(updatedShipment.status, 'SHIPPED');
    const collectionUpdate = await recordAdminCodCollection(
      ' SHOP-2026-000001 ', ' SHOP-2026-000001-S15 ', 149.99
    );
    assert.equal(collectionUpdate.paymentStatus, 'PARTIALLY_PAID');

    assert.deepEqual(calls[0], { method: 'GET', url: '/admin/dashboard/stats', params: undefined });
    assert.deepEqual(calls[1], {
      method: 'GET',
      url: '/admin/orders',
      params: {
        search: 'ananya@example.com',
        status: 'PLACED',
        paymentMethod: 'COD',
        paymentStatus: 'UNPAID',
        sortDir: 'asc',
        page: 1,
        size: 10,
      },
    });
    assert.deepEqual(calls[2], {
      method: 'GET',
      url: '/admin/orders',
      params: {
        sortDir: 'desc',
        page: 0,
        size: 5,
      },
    });
    assert.equal(calls[3].url, '/admin/orders/SHOP-2026-000001');
    assert.deepEqual(calls[4], {
      method: 'PATCH',
      url: '/admin/orders/SHOP-2026-000001/status',
      body: { status: 'CONFIRMED' },
    });
    assert.deepEqual(calls[5], {
      method: 'PATCH',
      url: '/admin/orders/SHOP-2026-000001/seller-orders/SHOP-2026-000001-S15/status',
      body: {
        status: 'SHIPPED',
        trackingNumber: 'BD-998877',
        carrierName: 'BlueDart',
        cancellationReason: null,
      },
    });
    assert.deepEqual(calls[6], {
      method: 'POST',
      url: '/admin/orders/SHOP-2026-000001/seller-orders/SHOP-2026-000001-S15/cod-collection',
      body: { amount: 149.99 },
    });
  } finally {
    api.get = originalGet;
    api.patch = originalPatch;
    api.post = originalPost;
  }
});

test('adminService formats labels, badges, confirmation metadata, and error responses cleanly', async () => {
  assert.equal(formatOrderStatusLabel('PENDING_PAYMENT'), 'Pending Payment');
  assert.equal(formatOrderStatusLabel('PLACED'), 'Placed');
  assert.equal(formatOrderStatusLabel('DELIVERED'), 'Delivered');
  assert.match(getOrderStatusBadgeClass('DELIVERED'), /emerald/);
  assert.match(getPaymentStatusBadgeClass('UNPAID'), /amber/);
  assert.match(getPaymentStatusBadgeClass('PARTIALLY_PAID'), /violet/);
  assert.equal(formatAdminDate(null), '—');
  assert.notEqual(formatAdminDate('2026-12-04T10:00:00Z'), '—');

  const cancelMeta = getStatusActionMeta('CANCELLED');
  assert.equal(cancelMeta.requiresConfirm, true);
  assert.match(
    cancelMeta.confirmMessage({ orderNumber: 'SHOP-1', paymentStatus: 'PAID' }),
    /PAID Razorpay payment record/
  );

  const deliveredMeta = getStatusActionMeta('DELIVERED');
  assert.equal(deliveredMeta.requiresConfirm, true);
  assert.match(
    deliveredMeta.confirmMessage({ orderNumber: 'SHOP-2', paymentMethod: 'COD' }),
    /UNPAID for Cash on Delivery/
  );

  const originalPatch = api.patch;
  try {
    api.patch = async () => {
      const err = new Error('Bad Request');
      err.response = {
        status: 400,
        data: { message: 'Invalid order status transition from DELIVERED to CANCELLED.' },
      };
      throw err;
    };

    await assert.rejects(() => updateAdminOrderStatus('SHOP-2', 'CANCELLED'), (err) => {
      const parsed = extractApiError(err, 'Fallback error');
      assert.equal(parsed.message, 'Invalid order status transition from DELIVERED to CANCELLED.');
      return true;
    });
  } finally {
    api.patch = originalPatch;
  }
});
