import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import {
  QuickInventoryModal,
  SellerProductsView,
} from './SellerProducts.jsx';
import { attachEscapeKeyListener } from '../utils/useEscapeKey.js';
import { SellerDashboardView } from './SellerDashboard.jsx';
import ProductCard from '../components/product/ProductCard.jsx';
import { CartContext } from '../context/cartContextInstance.js';

function renderWithRouter(element, initialPath = '/seller/products') {
  return renderToStaticMarkup(
    React.createElement(MemoryRouter, { initialEntries: [initialPath] }, element)
  );
}

const APPROVED_SELLER = {
  id: 15,
  shopName: 'Pollachi Organics',
  slug: 'pollachi-organics',
  ownerName: 'Meera Sundaram',
  businessName: 'Pollachi Organics Prop',
  businessType: 'PROPRIETORSHIP',
  city: 'Pollachi',
  state: 'Tamil Nadu',
  serviceCities: 'Pollachi, Coimbatore',
  panMasked: 'AB*****34F',
  gstin: null,
  approvalStatus: 'APPROVED',
  active: true,
  operational: true,
  commissionRate: 0,
  gstRequired: false,
  missingRequiredDocuments: [],
  kycDocuments: [],
};

const SAMPLE_PRODUCTS_PAGE = {
  content: [
    {
      id: 71,
      name: 'Wood Pressed Coconut Oil',
      brand: 'Pollachi Organics',
      category: 'Grocery',
      sku: 'POL-OIL-71',
      price: 499,
      stockQuantity: 4,
      active: true,
      approvalStatus: 'APPROVED',
      moderationReason: null,
      imageUrl: 'https://res.cloudinary.com/demo/image/upload/v1/oil.jpg',
    },
    {
      id: 72,
      name: 'Raw Forest Honey',
      brand: 'Pollachi Organics',
      category: 'Grocery',
      sku: 'POL-HON-72',
      price: 399,
      stockQuantity: 0,
      active: false,
      approvalStatus: 'REJECTED',
      moderationReason: 'Package nutrition label is cut off.',
      imageUrl: null,
    },
  ],
  page: 0,
  size: 15,
  totalElements: 2,
  totalPages: 1,
  first: true,
  last: true,
};

test('QuickInventoryModal renders 2-decimal guidance and backend field-level validation errors cleanly', () => {
  const hintHtml = renderToStaticMarkup(
    React.createElement(QuickInventoryModal, {
      target: { id: 10, name: 'Cold Pressed Coconut Oil', sku: 'OIL-01' },
      values: { price: '299.00', stockQuantity: '18' },
      saving: false,
      error: '',
      fieldErrors: {},
      onChange: () => {},
      onClose: () => {},
      onSubmit: () => {},
    })
  );

  assert.match(hintHtml, /Maximum 2 decimal places \(minimum ₹0\.01\)\./);
  assert.doesNotMatch(hintHtml, /quick-inv-price-error/);

  const errorHtml = renderToStaticMarkup(
    React.createElement(QuickInventoryModal, {
      target: { id: 10, name: 'Cold Pressed Coconut Oil', sku: 'OIL-01' },
      values: { price: '299.999', stockQuantity: '-2' },
      saving: false,
      error: 'Validation failed for one or more fields.',
      fieldErrors: {
        price: 'Selling price can have at most 2 decimal places.',
        stockQuantity: 'Stock quantity must be 0 or greater.',
      },
      onChange: () => {},
      onClose: () => {},
      onSubmit: () => {},
    })
  );

  assert.match(errorHtml, /Validation failed for one or more fields\./);
  assert.match(errorHtml, /id="quick-inv-price-error"/);
  assert.match(errorHtml, /Selling price can have at most 2 decimal places\./);
  assert.match(errorHtml, /id="quick-inv-stock-error"/);
  assert.match(errorHtml, /Stock quantity must be 0 or greater\./);
  assert.match(errorHtml, /aria-invalid="true"/);
});

test('attachEscapeKeyListener closes modals on Escape when enabled and cleans up listeners', () => {
  const listeners = new Set();
  const fakeWindow = {
    addEventListener: (type, fn) => {
      if (type === 'keydown') listeners.add(fn);
    },
    removeEventListener: (type, fn) => {
      if (type === 'keydown') listeners.delete(fn);
    },
    dispatch: (key) => {
      for (const fn of [...listeners]) {
        fn({ key });
      }
    },
  };

  let closedCount = 0;
  const noopCleanup = attachEscapeKeyListener({
    active: false,
    disabled: false,
    onEscape: () => {
      closedCount += 1;
    },
    targetWindow: fakeWindow,
  });
  assert.equal(listeners.size, 0);
  noopCleanup();

  const cleanupActive = attachEscapeKeyListener({
    active: true,
    disabled: false,
    onEscape: () => {
      closedCount += 1;
    },
    targetWindow: fakeWindow,
  });
  assert.equal(listeners.size, 1);

  fakeWindow.dispatch('Enter');
  assert.equal(closedCount, 0);

  fakeWindow.dispatch('Escape');
  assert.equal(closedCount, 1);

  cleanupActive();
  assert.equal(listeners.size, 0);

  const cleanupDisabled = attachEscapeKeyListener({
    active: true,
    disabled: true,
    onEscape: () => {
      closedCount += 1;
    },
    targetWindow: fakeWindow,
  });
  fakeWindow.dispatch('Escape');
  assert.equal(closedCount, 1);
  cleanupDisabled();
  assert.equal(listeners.size, 0);
});

test('SellerProductsView renders operational KPIs, product review states, quick inventory modal, and delete guard', () => {
  const html = renderWithRouter(
    React.createElement(SellerProductsView, {
      seller: APPROVED_SELLER,
      stats: {
        totalProducts: 2,
        liveProducts: 1,
        pendingReviewProducts: 0,
        rejectedProducts: 1,
        inactiveProducts: 1,
        outOfStockProducts: 1,
        lowStockProducts: 1,
      },
      productsPage: SAMPLE_PRODUCTS_PAGE,
      categories: ['Grocery'],
      inventoryTarget: SAMPLE_PRODUCTS_PAGE.content[0],
      inventoryForm: { price: '499', stockQuantity: '4' },
      permanentDeleteTarget: SAMPLE_PRODUCTS_PAGE.content[1],
      feedback: { variant: 'success', message: 'Product updated cleanly.' },
    })
  );

  assert.match(html, /Seller Product Catalogue/);
  assert.match(html, /Wood Pressed Coconut Oil/);
  assert.match(html, /Raw Forest Honey/);
  assert.match(html, /Package nutrition label is cut off/);
  assert.match(html, /Approved &amp; Live/);
  assert.match(html, /Price \/ Stock/);
  assert.match(html, /Update Price &amp; Stock/);
  assert.match(html, /without requiring admin re-approval/);
  assert.match(html, /Permanently Delete Product/);
  assert.match(html, /Permanent deletion cannot be undone/);
  assert.match(html, /Product updated cleanly/);
  assert.match(html, /href="\/seller\/products"/);
});

test('SellerProductsView locks mutations when seller is pending approval and SellerDashboardView shows stats', () => {
  const pendingHtml = renderWithRouter(
    React.createElement(SellerProductsView, {
      seller: { ...APPROVED_SELLER, approvalStatus: 'PENDING_APPROVAL', active: false, operational: false },
      productsPage: { content: [], page: 0, size: 15, totalElements: 0, totalPages: 0, first: true, last: true },
    })
  );

  assert.match(pendingHtml, /Storefront Status: Pending Approval/);
  assert.match(pendingHtml, /unlocks only when your store is approved and active/);

  const dashHtml = renderWithRouter(
    React.createElement(SellerDashboardView, {
      seller: APPROVED_SELLER,
      productStats: {
        totalProducts: 6,
        liveProducts: 4,
        pendingReviewProducts: 1,
        rejectedProducts: 1,
        inactiveProducts: 0,
        outOfStockProducts: 1,
        lowStockProducts: 2,
      },
      orderStats: { paidNetEarnings: 22500 },
    }),
    '/seller/dashboard'
  );

  assert.match(dashHtml, /Product Catalogue Overview/);
  assert.match(dashHtml, /Manage Products/);
  assert.match(dashHtml, /Total Listed/);
  assert.match(dashHtml, /Live on Store/);
  assert.match(dashHtml, /Collected Sales After Commission/);
  assert.match(dashHtml, /view earnings and payout status separately/i);
  assert.doesNotMatch(dashHtml, /Paid Net Earnings/);
});

test('ProductCard safely displays seller attribution when present without breaking legacy cards', () => {
  const html = renderToStaticMarkup(
    React.createElement(
      CartContext.Provider,
      { value: { addToCart: () => {}, getItemQuantity: () => 0 } },
      React.createElement(
        MemoryRouter,
        null,
        React.createElement(ProductCard, {
          product: {
            id: 90,
            name: 'Palm Jaggery Blocks',
            category: 'Grocery',
            brand: 'Pollachi Naturals',
            sellerName: 'Pollachi Organics',
            price: 220,
            stockQuantity: 18,
            active: true,
            imageUrl: null,
          },
        })
      )
    )
  );

  assert.match(html, /Palm Jaggery Blocks/);
  assert.match(html, /Pollachi Organics/);
});
