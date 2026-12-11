import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { SellerEarningsView } from './SellerEarnings.jsx';
import { AdminPayoutsView } from './AdminPayouts.jsx';

const render = (view, path) => renderToStaticMarkup(React.createElement(MemoryRouter, { initialEntries: [path] }, view));

test('Seller earnings view explains non-overlapping balances, commission snapshots, and payout history', () => {
  const html = render(React.createElement(SellerEarningsView, {
    summary: { totalCollectedEarnings: 100, pendingEarnings: 10, heldEarnings: 5, availableBalance: 70, reservedPayoutAmount: 10, totalPaidAmount: 20 },
    ledgerPage: { content: [{ id: 1, type: 'EARNING_CREDIT', amount: 100, sourceEvent: 'SELLER_ORDER_DELIVERED', createdAt: '2026-12-10T00:00:00Z', sellerOrderNumber: 'SHOP-S1', commissionRate: 10, commissionAmount: 10 }], page: 0, totalPages: 1 },
    payoutPage: { content: [{ id: 2, requestReference: 'admin-2', amount: 20, status: 'PAID', createdAt: '2026-12-10T00:00:00Z', transactionReference: 'TX-2' }] },
  }), '/seller/earnings');
  assert.match(html, /Held for review/);
  assert.match(html, /not mean a payout has been sent/);
  assert.match(html, /SHOP-S1/);
  assert.match(html, /10%/);
  assert.match(html, /TX-2/);
  assert.doesNotMatch(html, /Create payout/);
});

test('Admin payout view exposes overview, filters, creation, and state-safe actions', () => {
  const html = render(React.createElement(AdminPayoutsView, {
    summary: { availableLiabilities: 300, reservedPayouts: 50, paidPayouts: 100, createdPayoutCount: 1, approvedPayoutCount: 1, paidPayoutCount: 2 },
    payoutsPage: { content: [
      { id: 1, sellerId: 5, sellerName: 'North Shop', requestReference: 'p-1', status: 'CREATED', amount: 50 },
      { id: 2, sellerId: 6, sellerName: 'South Shop', requestReference: 'p-2', status: 'APPROVED', amount: 25 },
    ] },
  }), '/admin/payouts');
  assert.match(html, /Available seller liabilities/);
  assert.match(html, /Seller ID filter/);
  assert.match(html, /Create payout/);
  assert.match(html, /Approve/);
  assert.match(html, /Record transfer/);
  assert.match(html, /North Shop/);
});
