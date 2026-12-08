import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { CartContext } from '../context/cartContextInstance.js';
import { ProductsView } from './Products.jsx';
import {
  buildPaginationItems,
  parsePageParam,
  resolveSortOption,
  SORT_OPTIONS,
  validatePriceRange,
} from '../utils/productDiscovery.js';

function renderProducts(props) {
  return renderToStaticMarkup(
    React.createElement(
      MemoryRouter,
      null,
      React.createElement(
        CartContext.Provider,
        {
          value: {
            addToCart: () => ({ ok: true }),
            getItemQuantity: () => 0,
          },
        },
        React.createElement(ProductsView, props)
      )
    )
  );
}

test('productDiscovery helpers validate price ranges, sort options, and pagination bounds', () => {
  assert.equal(SORT_OPTIONS.map((o) => o.label).join('|'), 'Featured|Price: Low to High|Price: High to Low|Newest First|Name: A to Z');
  assert.equal(resolveSortOption('unknown').value, 'featured');
  assert.equal(resolveSortOption('price-desc').sortBy, 'price');

  assert.deepEqual(validatePriceRange('', ''), {
    valid: true,
    minPrice: null,
    maxPrice: null,
    error: '',
  });
  assert.deepEqual(validatePriceRange('499.50', '2999'), {
    valid: true,
    minPrice: 499.5,
    maxPrice: 2999,
    error: '',
  });
  assert.equal(validatePriceRange('-5', '100').valid, false);
  assert.equal(validatePriceRange('100', '50').valid, false);
  assert.equal(validatePriceRange('abc', '').valid, false);

  assert.deepEqual(parsePageParam(null), { valid: true, page: 0, error: '' });
  assert.deepEqual(parsePageParam('2'), { valid: true, page: 2, error: '' });
  assert.equal(parsePageParam('-1').valid, false);
  assert.equal(parsePageParam('abc').valid, false);

  assert.deepEqual(buildPaginationItems(0, 1), [0]);
  assert.deepEqual(buildPaginationItems(0, 5), [0, 1, 2, 3, 4]);
  assert.deepEqual(buildPaginationItems(5, 12), [0, 'ellipsis-left', 4, 5, 6, 'ellipsis-right', 11]);
});

test('ProductsView renders search, category/price filters, sort options, count, and pagination controls', () => {
  const html = renderProducts({
    categories: ['Audio', 'Electronics'],
    searchInput: 'headphone',
    urlSearch: 'headphone',
    urlCategory: 'Audio',
    minPriceInput: '2000',
    maxPriceInput: '25000',
    urlMinPrice: '2000',
    urlMaxPrice: '25000',
    selectedSort: 'price-asc',
    productPage: {
      content: [
        {
          id: 1,
          name: 'Sony WH-1000XM5',
          brand: 'Sony',
          category: 'Audio',
          sku: 'AUD-SONY-XM5',
          price: 22990,
          stockQuantity: 10,
          active: true,
          imageUrl: null,
        },
      ],
      page: 1,
      size: 12,
      totalElements: 13,
      totalPages: 2,
      first: false,
      last: true,
    },
  });

  assert.match(html, /Product Catalogue/);
  assert.match(html, /Search by name, description, brand, category, or SKU/);
  assert.match(html, /Min Price \(INR\)/);
  assert.match(html, /Max Price \(INR\)/);
  assert.match(html, /Featured/);
  assert.match(html, /Price: Low to High/);
  assert.match(html, /Price: High to Low/);
  assert.match(html, /Newest First/);
  assert.match(html, /All Products/);
  assert.match(html, /Audio/);
  assert.match(html, /Clear All Filters/);
  assert.match(html, /13 products found/);
  assert.match(html, /Page 2 of 2/);
  assert.match(html, /Showing .*13.*13.* of .*13/);
  assert.match(html, /Previous/);
  assert.match(html, /Next/);
});

test('ProductsView displays Page 1 of 1 on single-page results and handles empty, out-of-range, invalid-page, and error states', () => {
  const singlePageHtml = renderProducts({
    categories: ['Audio'],
    productPage: {
      content: [
        {
          id: 2,
          name: 'Studio Monitor',
          brand: 'AudioTech',
          category: 'Audio',
          sku: 'AUD-02',
          price: 9999,
          stockQuantity: 5,
          active: true,
          imageUrl: null,
        },
      ],
      page: 0,
      size: 12,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    },
  });
  assert.match(singlePageHtml, /1 product found/);
  assert.match(singlePageHtml, /Page .*1.* of .*1/);

  const emptyHtml = renderProducts({
    categories: ['Audio'],
    urlSearch: 'no-such-item',
    productPage: {
      content: [],
      page: 0,
      size: 12,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    },
  });
  assert.match(emptyHtml, /No matching products found/);
  assert.match(emptyHtml, /Clear All Filters/);

  const outOfRangeHtml = renderProducts({
    categories: ['Audio'],
    currentPage: 5,
    productPage: {
      content: [],
      page: 5,
      size: 12,
      totalElements: 14,
      totalPages: 2,
      first: false,
      last: true,
    },
  });
  assert.match(outOfRangeHtml, /Page out of range/);
  assert.match(outOfRangeHtml, /Go to Page 1/);

  const invalidPageHtml = renderProducts({
    invalidPageError: 'The requested page number is invalid.',
  });
  assert.match(invalidPageHtml, /Invalid page requested/);
  assert.match(invalidPageHtml, /Go to Page 1/);

  const priceErrorHtml = renderProducts({
    priceError: 'Minimum price cannot exceed maximum price.',
  });
  assert.match(priceErrorHtml, /Minimum price cannot exceed maximum price/);
});
