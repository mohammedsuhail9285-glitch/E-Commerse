import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { AuthContext } from '../context/authContextInstance.js';
import ProductReviews from '../components/product/ProductReviews.jsx';
import MyReviews from './MyReviews.jsx';
import SellerReviews from './SellerReviews.jsx';
import AdminReviews from './AdminReviews.jsx';
import Notifications from './Notifications.jsx';

const renderPage = (element, path = '/') =>
  renderToStaticMarkup(React.createElement(MemoryRouter, { initialEntries: [path] }, element));

test('product review panel displays the aggregate rating and verified-purchase restriction', () => {
  const html = renderPage(
    React.createElement(
      AuthContext.Provider,
      { value: { isAuthenticated: false, isAdmin: false, isSeller: false } },
      React.createElement(ProductReviews, {
        productId: 7,
        productName: 'Wireless Headphones',
        averageRating: 4.25,
        reviewCount: 12,
      })
    ),
    '/products/7'
  );
  assert.match(html, /Reviews for Wireless Headphones/);
  assert.match(html, /4\.3/);
  assert.match(html, /Sign in/);
});

test('customer, seller, admin, and shared notification pages render their role-specific interfaces', () => {
  assert.match(renderPage(React.createElement(MyReviews)), /My product reviews/);
  assert.match(renderPage(React.createElement(SellerReviews)), /Product reviews/);
  assert.match(renderPage(React.createElement(AdminReviews)), /Review moderation/);
  assert.match(renderPage(React.createElement(Notifications)), /Notifications/);
});
