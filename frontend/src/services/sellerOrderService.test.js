import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  SELLER_ORDER_STATUS_OPTIONS,
  extractApiError,
  fetchSellerOrderDetails,
  fetchSellerOrderStats,
  fetchSellerOrders,
  groupItemsBySeller,
  updateSellerOrderStatus,
} from './sellerOrderService.js';

test('sellerOrderService fetches stats, paginated shipments, details, and status updates', async () => {
  const originalGet = api.get;
  const originalPatch = api.patch;
  const calls = [];

  try {
    api.get = async (url, config) => {
      calls.push({ method: 'GET', url, params: config?.params });
      if (url === '/seller/orders/stats') {
        return {
          data: {
            totalOrders: 9,
            actionableOrders: 4,
            shippedOrders: 2,
            deliveredOrders: 3,
            cancelledOrders: 0,
            paidGrossRevenue: 14500,
            paidNetEarnings: 13050,
          },
        };
      }
      if (url === '/seller/orders') {
        return {
          data: {
            content: [
              {
                subOrderNumber: 'SHOP-2026-000010-S15',
                parentOrderNumber: 'SHOP-2026-000010',
                customerName: 'Divya Krishnan',
                status: 'PLACED',
              },
            ],
            page: 0,
            size: 15,
            totalElements: 1,
            totalPages: 1,
            first: true,
            last: true,
          },
        };
      }
      return {
        data: {
          subOrderNumber: 'SHOP-2026-000010-S15',
          parentOrderNumber: 'SHOP-2026-000010',
          status: 'CONFIRMED',
        },
      };
    };

    api.patch = async (url, body) => {
      calls.push({ method: 'PATCH', url, body });
      return {
        data: {
          subOrderNumber: 'SHOP-2026-000010-S15',
          status: body.status,
          carrierName: body.carrierName,
          trackingNumber: body.trackingNumber,
        },
      };
    };

    const stats = await fetchSellerOrderStats();
    assert.equal(stats.actionableOrders, 4);
    assert.equal(stats.paidNetEarnings, 13050);

    const filteredPage = await fetchSellerOrders({
      search: '  SHOP-2026-000010  ',
      status: 'PLACED',
      paymentMethod: 'COD',
      paymentStatus: 'UNPAID',
      sortDir: 'asc',
      page: 1,
      size: 20,
    });
    assert.equal(filteredPage.content.length, 1);
    assert.equal('customerEmail' in filteredPage.content[0], false);

    await fetchSellerOrders();
    const detail = await fetchSellerOrderDetails(' SHOP-2026-000010-S15 ');
    assert.equal(detail.status, 'CONFIRMED');

    const shipped = await updateSellerOrderStatus(' SHOP-2026-000010-S15 ', {
      status: 'SHIPPED',
      carrierName: ' BlueDart ',
      trackingNumber: ' BD-998877 ',
    });
    assert.equal(shipped.status, 'SHIPPED');
    assert.equal(shipped.carrierName, 'BlueDart');
    assert.equal(shipped.trackingNumber, 'BD-998877');

    assert.deepEqual(calls[0], { method: 'GET', url: '/seller/orders/stats', params: undefined });
    assert.deepEqual(calls[1], {
      method: 'GET',
      url: '/seller/orders',
      params: {
        search: 'SHOP-2026-000010',
        status: 'PLACED',
        paymentMethod: 'COD',
        paymentStatus: 'UNPAID',
        sortDir: 'asc',
        page: 1,
        size: 20,
      },
    });
    assert.deepEqual(calls[2], {
      method: 'GET',
      url: '/seller/orders',
      params: { sortDir: 'desc', page: 0, size: 15 },
    });
    assert.equal(calls[3].url, '/seller/orders/SHOP-2026-000010-S15');
    assert.deepEqual(calls[4], {
      method: 'PATCH',
      url: '/seller/orders/SHOP-2026-000010-S15/status',
      body: {
        status: 'SHIPPED',
        trackingNumber: 'BD-998877',
        carrierName: 'BlueDart',
        cancellationReason: null,
      },
    });
    assert.deepEqual(SELLER_ORDER_STATUS_OPTIONS, [
      'PLACED',
      'CONFIRMED',
      'PROCESSING',
      'SHIPPED',
      'DELIVERED',
      'CANCELLED',
    ]);
  } finally {
    api.get = originalGet;
    api.patch = originalPatch;
  }
});

test('groupItemsBySeller separates multi-vendor items, totals countable items, and handles API errors', () => {
  const groups = groupItemsBySeller([
    {
      product: { id: 1, sellerId: 1, sellerName: 'ShopSphere Direct' },
      quantity: 2,
      subtotal: 1200,
      available: true,
    },
    {
      product: { id: 2, sellerId: 15, sellerName: 'Kovai Naturals' },
      quantity: 1,
      subtotal: 450,
      available: true,
    },
    {
      product: { id: 3, sellerId: 15, sellerName: 'Kovai Naturals' },
      quantity: 3,
      subtotal: 900,
      available: false,
    },
  ]);

  assert.equal(groups.length, 2);
  assert.equal(groups[0].sellerName, 'ShopSphere Direct');
  assert.equal(groups[0].totalUnits, 2);
  assert.equal(groups[0].subtotal, 1200);
  assert.equal(groups[1].sellerName, 'Kovai Naturals');
  assert.equal(groups[1].items.length, 2);
  assert.equal(groups[1].totalUnits, 1);
  assert.equal(groups[1].subtotal, 450);

  const err = new Error('Forbidden');
  err.response = {
    status: 403,
    data: { message: 'Sellers cannot cancel already-paid Razorpay shipments directly.' },
  };
  const parsed = extractApiError(err, 'Fallback error');
  assert.match(parsed.message, /PAID|already-paid/i);
});
