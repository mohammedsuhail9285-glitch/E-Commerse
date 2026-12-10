import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { AdminDashboardView } from './AdminDashboard.jsx';
import { AdminOrdersView } from './AdminOrders.jsx';
import { AdminOrderDetailsView } from './AdminOrderDetails.jsx';
import {
  AdminProductsView,
  ProductRejectModal,
} from './AdminProducts.jsx';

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
  assert.match(html, /collected COD included/);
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
  assert.match(detailHtml, /Unpaid/);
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

test('AdminOrderDetailsView records COD at shipment level and shows immutable collection facts', () => {
  const shipment = {
    id: 84,
    subOrderNumber: 'SHOP-2026-000044-S1',
    sellerName: 'Kovai Naturals',
    sellerSlug: 'kovai-naturals',
    status: 'SHIPPED',
    totalUnits: 2,
    subtotalAmount: 18990,
    commissionRate: 5,
    commissionAmount: 949.5,
    netSellerAmount: 18040.5,
    items: [],
    allowedNextStatuses: ['DELIVERED'],
  };
  const collectableHtml = renderWithRouter(
    React.createElement(AdminOrderDetailsView, {
      order: {
        id: 44,
        orderNumber: 'SHOP-2026-000044',
        status: 'SHIPPED',
        paymentMethod: 'COD',
        paymentStatus: 'UNPAID',
        customerName: 'Kavya Menon',
        totalUnits: 2,
        totalAmount: 18990,
        items: [],
        sellerOrders: [shipment],
        allowedNextStatuses: [],
      },
      codCollectionAmounts: { [shipment.subOrderNumber]: '18990.00' },
      onRecordCodCollection: () => {},
    }),
    '/admin/orders/SHOP-2026-000044'
  );
  assert.match(collectableHtml, /COD amount received/);
  assert.match(collectableHtml, /Record collection/);
  assert.match(collectableHtml, /18990\.00/);

  const collectedHtml = renderWithRouter(
    React.createElement(AdminOrderDetailsView, {
      order: {
        id: 44,
        orderNumber: 'SHOP-2026-000044',
        status: 'SHIPPED',
        paymentMethod: 'COD',
        paymentStatus: 'PAID',
        customerName: 'Kavya Menon',
        totalUnits: 2,
        totalAmount: 18990,
        items: [],
        sellerOrders: [{
          ...shipment,
          codCollection: { amount: 18990, collectedAt: '2026-12-10T09:00:00Z' },
          collectedByAdmin: 'ShopSphere Admin',
        }],
        allowedNextStatuses: [],
      },
    }),
    '/admin/orders/SHOP-2026-000044'
  );
  assert.match(collectedHtml, /COD received/);
  assert.match(collectedHtml, /Recorded by ShopSphere Admin/);
  assert.doesNotMatch(collectedHtml, /Record collection/);
});

test('AdminProductsView displays non-sensitive seller status indicators and ProductRejectModal renders cleanly', () => {
  const html = renderWithRouter(
    React.createElement(AdminProductsView, {
      productsPage: {
        content: [
          {
            id: 1,
            name: 'Live House Coffee',
            sku: 'COF-01',
            brand: 'ShopSphere',
            category: 'Beverages',
            price: 399,
            stockQuantity: 20,
            active: true,
            approvalStatus: 'APPROVED',
            sellerName: 'ShopSphere Direct',
            sellerApprovalStatus: 'APPROVED',
            sellerActive: true,
            sellerEmail: 'hidden-house@example.com',
            sellerPan: 'ABCDE1234F',
          },
          {
            id: 2,
            name: 'Pending Artisan Honey',
            sku: 'HON-02',
            brand: 'Pollachi Farms',
            category: 'Grocery',
            price: 499,
            stockQuantity: 10,
            active: true,
            approvalStatus: 'APPROVED',
            sellerName: 'Pollachi Naturals',
            sellerApprovalStatus: 'PENDING_APPROVAL',
            sellerActive: false,
          },
          {
            id: 3,
            name: 'Suspended Millet Mix',
            sku: 'MIL-03',
            brand: 'Kovai Grains',
            category: 'Grocery',
            price: 250,
            stockQuantity: 12,
            active: true,
            approvalStatus: 'APPROVED',
            sellerName: 'Kovai Stores',
            sellerApprovalStatus: 'SUSPENDED',
            sellerActive: false,
          },
          {
            id: 4,
            name: 'Inactive Cotton Towel',
            sku: 'TOW-04',
            brand: 'TexHub',
            category: 'Home',
            price: 599,
            stockQuantity: 5,
            active: true,
            approvalStatus: 'APPROVED',
            sellerName: 'Coimbatore Looms',
            sellerApprovalStatus: 'APPROVED',
            sellerActive: false,
          },
        ],
        page: 0,
        size: 15,
        totalElements: 4,
        totalPages: 1,
        first: true,
        last: true,
      },
      categories: ['Beverages', 'Grocery', 'Home'],
    }),
    '/admin/products'
  );

  assert.match(html, /Approved &amp; Active/);
  assert.match(html, /Seller Pending/);
  assert.match(html, /Seller Suspended/);
  assert.match(html, /Seller Inactive/);
  assert.doesNotMatch(html, /hidden-house@example\.com|ABCDE1234F/);
  assert.doesNotMatch(html, /Local Development Notice|Phase 2/i);

  const rejectHtml = renderToStaticMarkup(
    React.createElement(ProductRejectModal, {
      target: { id: 3, name: 'Suspended Millet Mix', sku: 'MIL-03' },
      reason: 'Bad label',
      submitting: false,
      error: 'Reason must be descriptive.',
      onReasonChange: () => {},
      onCancel: () => {},
      onConfirm: () => {},
    })
  );

  assert.match(rejectHtml, /Reject Product/);
  assert.match(rejectHtml, /Suspended Millet Mix/);
  assert.match(rejectHtml, /Reason must be descriptive\./);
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

test('AdminProductsView renders seller attribution, product moderation actions, and rejection dialog', () => {
  const pendingVendorProduct = {
    id: 81,
    name: 'Kovai Cotton Bedspread',
    sku: 'TEX-KOV-81',
    brand: 'Kovai Looms',
    category: 'Home Textiles',
    price: 1899,
    stockQuantity: 15,
    active: true,
    approvalStatus: 'PENDING_REVIEW',
    sellerId: 12,
    sellerName: 'Kovai Handlooms',
    imageUrl: null,
  };

  const moderationHtml = renderWithRouter(
    React.createElement(AdminProductsView, {
      productsPage: {
        content: [pendingVendorProduct],
        page: 0,
        size: 15,
        totalElements: 1,
        totalPages: 1,
        first: true,
        last: true,
      },
      categories: ['Home Textiles'],
      approvalFilter: 'PENDING_REVIEW',
      rejectTarget: pendingVendorProduct,
      rejectReason: 'Images need brighter natural lighting.',
    }),
    '/admin/products'
  );

  assert.match(moderationHtml, /Kovai Cotton Bedspread/);
  assert.match(moderationHtml, /Kovai Handlooms/);
  assert.match(moderationHtml, /Pending Review/);
  assert.match(moderationHtml, /Approve/);
  assert.match(moderationHtml, /Reject/);
  assert.match(moderationHtml, /Reject Product Listing/);
  assert.match(moderationHtml, /Confirm Rejection/);
  assert.doesNotMatch(moderationHtml, /Local Development Notice|Phase 2/i);
});
