import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { AuthContext } from '../context/authContextInstance.js';
import { CartContext } from '../context/cartContextInstance.js';
import { calculateCartTotals } from '../services/cartService.js';
import { Login } from './Login.jsx';
import { Register } from './Register.jsx';
import { Navbar } from '../components/navbar/Navbar.jsx';

function renderWithAuthAndCart(element, authValue, cartValue = { totalItems: 0 }, initialPath = '/login') {
  return renderToStaticMarkup(
    React.createElement(
      AuthContext.Provider,
      { value: authValue },
      React.createElement(
        CartContext.Provider,
        { value: cartValue },
        React.createElement(MemoryRouter, { initialEntries: [initialPath] }, element)
      )
    )
  );
}

test('Login and Register render forms immediately while session check runs in background and redirect when authenticated', () => {
  const checkingAuthState = {
    user: null,
    loading: true,
    isAuthenticated: false,
    isAdmin: false,
    isCustomer: false,
    login: async () => null,
    register: async () => null,
    logout: async () => {},
  };

  const loginHtml = renderWithAuthAndCart(React.createElement(Login), checkingAuthState);
  assert.match(loginHtml, /Sign in to ShopSphere/);
  assert.match(loginHtml, /id="login-email"/);
  assert.match(loginHtml, /id="login-password"/);
  assert.match(loginHtml, /Checking existing session in background\.\.\./);

  const registerHtml = renderWithAuthAndCart(React.createElement(Register), checkingAuthState, { totalItems: 0 }, '/register');
  assert.match(registerHtml, /Create your ShopSphere account/);
  assert.match(registerHtml, /id="reg-name"/);
  assert.match(registerHtml, /id="reg-email"/);
  assert.match(registerHtml, /id="reg-password"/);
  assert.match(registerHtml, /id="reg-confirm-password"/);
  assert.match(registerHtml, /Checking existing session in background\.\.\./);

  const authenticatedState = {
    ...checkingAuthState,
    loading: false,
    isAuthenticated: true,
    user: { id: 10, fullName: 'Ananya Iyer', email: 'ananya@example.com', role: 'CUSTOMER' },
  };
  assert.equal(renderWithAuthAndCart(React.createElement(Login), authenticatedState), '');
  assert.equal(
    renderWithAuthAndCart(React.createElement(Register), authenticatedState, { totalItems: 0 }, '/register'),
    ''
  );
});

test('Cart totals and Navbar badge reflect stored quantities immediately even while cart items remain unverified', () => {
  const storedUnverifiedItems = [
    { productId: 4, quantity: 2, product: null, status: 'LOADING', available: false, subtotal: 0, issue: null },
    { productId: 7, quantity: 1, product: null, status: 'LOADING', available: false, subtotal: 0, issue: null },
  ];
  const totals = calculateCartTotals(storedUnverifiedItems);
  assert.equal(totals.totalUnits, 3);

  const navHtml = renderWithAuthAndCart(
    React.createElement(Navbar),
    { user: null, loading: true, isAuthenticated: false, isAdmin: false, logout: async () => {} },
    { totalItems: totals.totalUnits },
    '/login'
  );
  assert.match(navHtml, /data-testid="navbar-cart-count"[^>]*>3</);
});
