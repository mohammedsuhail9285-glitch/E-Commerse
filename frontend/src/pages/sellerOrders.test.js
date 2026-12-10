import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { SellerOrdersView } from './SellerOrders.jsx';
import {
  SellerOrderDetailsView,
  ShipmentTransitionModal,
} from './SellerOrderDetails.jsx';

function renderWithRouter(element, initialPath = '/seller/orders') {
  return renderToStaticMarkup(
    React.createElement(MemoryRouter, { initialEntries: [initialPath] }, element)
  );
}

const OPERATIONAL_SELLER = {
  id: 15,
  shopName: 'Kovai Naturals',
  approvalStatus: 'APPROVED',
  active: true,
  operational: true,
  commissionRate: 10,
};

const SAMPLE_SUB_ORDER = {
  id: 91,
  subOrderNumber: 'SHOP-2026-000051-S15',
  parentOrderNumber: 'SHOP-2026-000051',
  sellerId: 15,
  sellerName: 'Kovai Naturals',
  houseSeller: false,
  status: 'PROCESSING',
  paymentMethod: 'COD',
  paymentStatus: 'UNPAID',
  customerName: 'Divya Krishnan',
  customerPhone: '+91 9842211100',
  shippingAddress: {
    addressLine1: '19 Avinashi Road',
    addressLine2: 'Peelamedu',
    city: 'Coimbatore',
    state: 'Tamil Nadu',
    postalCode: '641004',
    country: 'India',
  },
  totalUnits: 2,
  subtotalAmount: 1400,
  commissionRate: 10,
  commissionAmount: 140,
  netSellerAmount: 1260,
  carrierName: null,
  trackingNumber: null,
  cancellationReason: null,
  createdAt: '2026-12-10T08:00:00Z',
  updatedAt: '2026-12-10T08:15:00Z',
  allowedNextStatuses: ['SHIPPED', 'CANCELLED'],
  items: [
    {
      id: 301,
      productId: 22,
      productName: 'Cold-Pressed Groundnut Oil',
      productSku: 'OIL-POL-22',
      productImageUrl: null,
      unitPrice: 700,
      quantity: 2,
      lineSubtotal: 1400,
    },
  ],
};

test('SellerOrdersView renders stats, paginated seller shipments, non-operational notice, and hides buyer email', () => {
  const populatedHtml = renderWithRouter(
    React.createElement(SellerOrdersView, {
      seller: OPERATIONAL_SELLER,
      stats: {
        actionableOrders: 5,
        shippedOrders: 3,
        deliveredOrders: 12,
        cancelledOrders: 1,
        paidGrossRevenue: 25000,
        paidNetEarnings: 22500,
      },
      ordersPage: {
        content: [
          {
            ...SAMPLE_SUB_ORDER,
            customerEmail: 'secret-buyer@example.com',
          },
        ],
        page: 0,
        size: 15,
        totalElements: 1,
        totalPages: 1,
        first: true,
        last: true,
      },
      onRefresh: () => {},
    })
  );

  assert.match(populatedHtml, /Seller Orders &amp; Fulfilment/);
  assert.match(populatedHtml, /To Fulfill/);
  assert.match(populatedHtml, /Collected Sales After Commission/);
  assert.match(populatedHtml, /Not seller payouts/);
  assert.match(populatedHtml, /22,500/);
  assert.match(populatedHtml, /SHOP-2026-000051-S15/);
  assert.match(populatedHtml, /Divya Krishnan/);
  assert.match(populatedHtml, /1,260/);
  assert.doesNotMatch(populatedHtml, /secret-buyer@example\.com/);

  const pausedHtml = renderWithRouter(
    React.createElement(SellerOrdersView, {
      seller: { ...OPERATIONAL_SELLER, approvalStatus: 'PENDING_APPROVAL', operational: false },
      ordersPage: { content: [], page: 0, size: 15, totalElements: 0, totalPages: 0, first: true, last: true },
    })
  );
  assert.match(pausedHtml, /No shipments allocated yet/);
  assert.match(pausedHtml, /Pending Approval/);
});

test('SellerOrderDetailsView enforces privacy notice, paid cancellation lock, non-operational lock, and transition modals', () => {
  const codHtml = renderWithRouter(
    React.createElement(SellerOrderDetailsView, {
      seller: OPERATIONAL_SELLER,
      order: SAMPLE_SUB_ORDER,
      feedback: { variant: 'success', message: 'Shipment status updated cleanly.' },
      transitionModal: {
        subOrderNumber: 'SHOP-2026-000051-S15',
        status: 'SHIPPED',
        carrierName: 'BlueDart',
        trackingNumber: 'BD-5511',
        cancellationReason: '',
      },
      onRetry: () => {},
      onRequestStatusChange: () => {},
    }),
    '/seller/orders/SHOP-2026-000051-S15'
  );

  assert.match(codHtml, /SHOP-2026-000051-S15/);
  assert.match(codHtml, /SHOP-2026-000051/);
  assert.match(codHtml, /Divya Krishnan/);
  assert.match(codHtml, /\+91 9842211100/);
  assert.match(codHtml, /Buyer email is hidden for marketplace privacy/);
  assert.match(codHtml, /COD is unpaid for this shipment/);
  assert.match(codHtml, /Marking it delivered will not record cash collection/);
  assert.match(codHtml, /19 Avinashi Road/);
  assert.match(codHtml, /Coimbatore/);
  assert.match(codHtml, /Platform Commission \(10\.00%\)/);
  assert.match(codHtml, /1,260/);
  assert.match(codHtml, /Mark as Shipped/);
  assert.match(codHtml, /Cancel Order/);
  assert.match(codHtml, /Mark Shipment as Shipped/);
  assert.match(codHtml, /Confirm Shipped/);

  const paidHtml = renderWithRouter(
    React.createElement(SellerOrderDetailsView, {
      seller: OPERATIONAL_SELLER,
      order: {
        ...SAMPLE_SUB_ORDER,
        paymentMethod: 'RAZORPAY',
        paymentStatus: 'PAID',
        allowedNextStatuses: ['SHIPPED'],
      },
    }),
    '/seller/orders/SHOP-2026-000051-S15'
  );
  assert.match(paidHtml, /Shipments marked PAID cannot be cancelled directly by sellers/);
  assert.doesNotMatch(paidHtml, /Cancel Order/);

  const collectedHtml = renderWithRouter(
    React.createElement(SellerOrderDetailsView, {
      seller: OPERATIONAL_SELLER,
      order: {
        ...SAMPLE_SUB_ORDER,
        status: 'DELIVERED',
        codCollected: true,
        codCollectedAmount: 1400,
        codCollectedAt: '2026-12-10T09:00:00Z',
        allowedNextStatuses: [],
      },
    }),
    '/seller/orders/SHOP-2026-000051-S15'
  );
  assert.match(collectedHtml, /COD collected: ₹1,400/);
  assert.match(collectedHtml, /recorded by an administrator/);
  assert.doesNotMatch(collectedHtml, /Cancel Order/);

  const pausedHtml = renderWithRouter(
    React.createElement(SellerOrderDetailsView, {
      seller: { ...OPERATIONAL_SELLER, operational: false },
      order: SAMPLE_SUB_ORDER,
    }),
    '/seller/orders/SHOP-2026-000051-S15'
  );
  assert.match(pausedHtml, /Storefront is currently non-operational; status changes are paused/);

  const cancelModalHtml = renderWithRouter(
    React.createElement(ShipmentTransitionModal, {
      modalState: {
        subOrderNumber: 'SHOP-2026-000051-S15',
        status: 'CANCELLED',
        cancellationReason: 'Out of stock in local hub',
      },
      onChange: () => {},
      onCancel: () => {},
      onSubmit: () => {},
    })
  );
  assert.match(cancelModalHtml, /Cancel Unpaid Shipment/);
  assert.match(cancelModalHtml, /without affecting sibling sellers/);
  assert.match(cancelModalHtml, /Cancel Shipment/);
});
