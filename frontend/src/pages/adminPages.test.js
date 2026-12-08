import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { AdminDashboardView } from './AdminDashboard.jsx';
import { AdminOrdersView } from './AdminOrders.jsx';
import { AdminOrderDetailsView } from './AdminOrderDetails.jsx';
import { AdminProductsView } from './AdminProducts.jsx';

function renderWithRouter(element, initialPath = '/admin/dashboard') {
  return renderToStaticMarkup(
    React.createElement(MemoryRouter, { initialEntries: [initialPath] }, element)
  );
}

test('AdminDashboardView renders KPI statistics cards, status breakdown, and recent orders', () => {
  const html = renderWithRouter(
    React.createElement(AdminDashboardView, {
      stats: {
        totalOrders: 15,
        totalRevenue: 124500,
        totalCustomers: 9,
        totalProducts: 12,
        activeProducts: 10,
        pendingOrders: 4,
        pendingPaymentOrders: 1,
        placedOrders: 3,
        confirmedOrders: 4,
        processingOrders: 1,
        shippedOrders: 2,
        deliveredOrders: 3,
        cancelledOrders: 1,
        codOrders: 9,
        razorpayOrders: 6,
        paidOrders: 6,
        unpaidOrders: 7,
      },
      recentOrders: [
        {
          id: 101,
          orderNumber: 'SHOP-2026-000101',
          customerName: 'Ananya Iyer',
          customerEmail: 'ananya@example.com',
          status: 'PLACED',
          paymentMethod: 'COD',
          paymentStatus: 'UNPAID',
          totalUnits: 2,
          totalAmount: 29998,
          createdAt: '2026-12-04T09:30:00Z',
        },
      ],
      onRefresh: () => {},
    })
  );

  assert.match(html, /Admin Dashboard/);
  assert.match(html, /Total Orders/);
  assert.match(html, /Total Revenue/);
  assert.match(html, /1,24,500/);
  assert.match(html, /unpaid COD excluded/);
  assert.match(html, /Total Customers/);
  assert.match(html, /Total Products/);
  assert.match(html, /Pending Orders/);
  assert.match(html, /Delivered Orders/);
  assert.match(html, /Order Status Summary/);
  assert.match(html, /COD Orders/);
  assert.match(html, /Razorpay Orders/);
  assert.match(html, /SHOP-2026-000101/);
  assert.match(html, /ananya@example\.com/);
  assert.match(html, /View Details/);
  assert.match(html, /Change Administrator Password/);
  assert.match(html, /Current Password/);
  assert.match(html, /New Password/);
  assert.match(html, /Confirm New Password/);
  assert.match(html, /Update Password/);
  assert.match(html, /Password Security Policy/);
});

test('AdminDashboardView renders loading and error states cleanly', () => {
  const loadingHtml = renderWithRouter(
    React.createElement(AdminDashboardView, {
      stats: null,
      recentOrders: [],
      loading: true,
    })
  );
  assert.match(loadingHtml, /Loading store statistics and recent orders/);

  const errorHtml = renderWithRouter(
    React.createElement(AdminDashboardView, {
      stats: null,
      recentOrders: [],
      loading: false,
      error: 'You do not have permission to access admin dashboard.',
      onRetry: () => {},
      onRefresh: () => {},
    })
  );
  assert.match(errorHtml, /You do not have permission to access admin dashboard/);
  assert.match(errorHtml, /Retry/);
});

test('AdminOrdersView renders filters, paginated table rows, pagination buttons, empty, loading, and error states', () => {
  const populatedHtml = renderWithRouter(
    React.createElement(AdminOrdersView, {
      ordersPage: {
        content: [
          {
            id: 21,
            orderNumber: 'SHOP-2026-000021',
            customerName: 'Rohan Mehta',
            customerEmail: 'rohan@example.com',
            status: 'SHIPPED',
            paymentMethod: 'RAZORPAY',
            paymentStatus: 'PAID',
            totalUnits: 1,
            totalAmount: 14999,
            createdAt: '2026-12-04T10:15:00Z',
          },
        ],
        page: 1,
        size: 10,
        totalElements: 24,
        totalPages: 3,
        first: false,
        last: false,
      },
      searchInput: 'rohan',
      statusFilter: 'SHIPPED',
      paymentMethodFilter: 'RAZORPAY',
      paymentStatusFilter: 'PAID',
      sortDir: 'asc',
      onClearFilters: () => {},
      onPageChange: () => {},
    }),
    '/admin/orders'
  );

  assert.match(populatedHtml, /Search order number or customer email/);
  assert.match(populatedHtml, /All Order Statuses/);
  assert.match(populatedHtml, /All Payment Methods/);
  assert.match(populatedHtml, /All Payment Statuses/);
  assert.match(populatedHtml, /Oldest First/);
  assert.match(populatedHtml, /SHOP-2026-000021/);
  assert.match(populatedHtml, /rohan@example\.com/);
  assert.match(populatedHtml, /14,999/);
  assert.match(populatedHtml, /Page .*2.* of .*3.*24 orders/);
  assert.match(populatedHtml, /Previous/);
  assert.match(populatedHtml, /Next/);

  const emptyHtml = renderWithRouter(
    React.createElement(AdminOrdersView, {
      ordersPage: { content: [], page: 0, size: 10, totalElements: 0, totalPages: 0, first: true, last: true },
      statusFilter: 'CANCELLED',
      onClearFilters: () => {},
    }),
    '/admin/orders'
  );
  assert.match(emptyHtml, /No orders match your criteria/);
  assert.match(emptyHtml, /Reset Filters/);

  const loadingHtml = renderWithRouter(
    React.createElement(AdminOrdersView, { loading: true }),
    '/admin/orders'
  );
  assert.match(loadingHtml, /Loading orders\.\.\./);

  const errorHtml = renderWithRouter(
    React.createElement(AdminOrdersView, {
      error: 'Failed to load orders from server.',
      onRetry: () => {},
    }),
    '/admin/orders'
  );
  assert.match(errorHtml, /Failed to load orders from server/);
});

test('AdminOrderDetailsView renders customer details, delivery address, items, payment info, allowed status actions, and confirmation modal', () => {
  const codOrder = {
    id: 44,
    orderNumber: 'SHOP-2026-000044',
    status: 'PLACED',
    paymentMethod: 'COD',
    paymentStatus: 'UNPAID',
    customerName: 'Kavya Menon',
    customerEmail: 'kavya@example.com',
    customerPhone: '+91 9876543210',
    guestOrder: true,
    shippingAddress: {
      addressLine1: '18 Church Street',
      addressLine2: 'Floor 2',
      city: 'Bengaluru',
      state: 'Karnataka',
      postalCode: '560001',
      country: 'India',
    },
    totalUnits: 2,
    subtotalAmount: 18990,
    totalAmount: 18990,
    items: [
      {
        id: 1,
        productId: 4,
        productName: 'Logitech MX Master 3S',
        productSku: 'ACC-LOG-MX3S',
        productBrand: 'Logitech',
        productImageUrl: null,
        unitPrice: 9495,
        quantity: 2,
        lineSubtotal: 18990,
      },
    ],
    paidAt: null,
    createdAt: '2026-12-04T10:00:00Z',
    updatedAt: '2026-12-04T10:05:00Z',
    allowedNextStatuses: ['CONFIRMED', 'CANCELLED'],
  };

  const detailHtml = renderWithRouter(
    React.createElement(AdminOrderDetailsView, {
      order: codOrder,
      feedback: { variant: 'success', message: 'Status updated cleanly.' },
      confirmTarget: 'CANCELLED',
    }),
    '/admin/orders/SHOP-2026-000044'
  );

  assert.match(detailHtml, /SHOP-2026-000044/);
  assert.match(detailHtml, /Kavya Menon/);
  assert.match(detailHtml, /kavya@example\.com/);
  assert.match(detailHtml, /18 Church Street/);
  assert.match(detailHtml, /560001/);
  assert.match(detailHtml, /Logitech MX Master 3S/);
  assert.match(detailHtml, /ACC-LOG-MX3S/);
  assert.match(detailHtml, /18,990/);
  assert.match(detailHtml, /Cash on Delivery \(COD\)/);
  assert.match(detailHtml, /UNPAID/);
  assert.match(detailHtml, /Confirm Order/);
  assert.match(detailHtml, /Cancel Order &amp; Restore Stock/);
  assert.match(detailHtml, /Status updated cleanly/);

  const terminalHtml = renderWithRouter(
    React.createElement(AdminOrderDetailsView, {
      order: { ...codOrder, status: 'DELIVERED', shippingAddress: null, allowedNextStatuses: [] },
    }),
    '/admin/orders/SHOP-2026-000044'
  );
  assert.match(terminalHtml, /No delivery address recorded/);
  assert.match(terminalHtml, /No further status transitions available/);
});

test('AdminProductsView renders Deactivate and Delete Permanently actions, confirmation dialog, success, and blocked error states', () => {
  const sampleProduct = {
    id: 14,
    name: 'Travel Adapter Pro',
    sku: 'ACC-TRV-14',
    brand: 'Belkin',
    category: 'Accessories',
    price: 2499,
    stockQuantity: 10,
    active: true,
    imageUrl: null,
  };

  const confirmHtml = renderWithRouter(
    React.createElement(AdminProductsView, {
      productsPage: {
        content: [sampleProduct],
        page: 0,
        size: 15,
        totalElements: 1,
        totalPages: 1,
        first: true,
        last: true,
      },
      categories: ['Accessories'],
      permanentDeleteTarget: sampleProduct,
      feedback: {
        variant: 'success',
        message: 'Product "Old Mouse" (ELC-OLD-01) was permanently deleted.',
      },
    }),
    '/admin/products'
  );

  assert.match(confirmHtml, /Travel Adapter Pro/);
  assert.match(confirmHtml, /Deactivate/);
  assert.match(confirmHtml, /Delete Permanently/);
  assert.match(confirmHtml, /Permanently Delete Product/);
  assert.match(confirmHtml, /Permanent deletion cannot be undone/);
  assert.match(confirmHtml, /Old Mouse.*was permanently deleted/);
  assert.doesNotMatch(confirmHtml, /Local Development Notice|Phase 2/i);

  const blockedHtml = renderWithRouter(
    React.createElement(AdminProductsView, {
      productsPage: {
        content: [sampleProduct],
        page: 0,
        size: 15,
        totalElements: 1,
        totalPages: 1,
        first: true,
        last: true,
      },
      feedback: {
        variant: 'error',
        message:
          'Cannot permanently delete "Travel Adapter Pro" (ACC-TRV-14) because it is referenced by existing customer orders. Deactivate the product instead.',
      },
    }),
    '/admin/products'
  );

  assert.match(blockedHtml, /referenced by existing customer orders/);
  assert.match(blockedHtml, /Deactivate the product instead/);
});
