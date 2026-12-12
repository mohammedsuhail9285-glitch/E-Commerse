import { test, expect } from '@playwright/test';

const product = {
  id: 7,
  name: 'Phase 7 Test Headphones',
  description: 'Deterministic browser-test headphones',
  price: 2499,
  category: 'Audio',
  brand: 'ShopSphere Test',
  sku: 'P7-TEST-007',
  imageUrl: null,
  images: [],
  stockQuantity: 5,
  active: true,
  approvalStatus: 'APPROVED',
  sellerId: 1,
  sellerName: 'ShopSphere Direct',
};

async function mockApi(page, role = null) {
  await page.route('**/api/**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());

    if (url.pathname.endsWith('/auth/me')) {
      if (!role) {
        await route.fulfill({ status: 401, contentType: 'application/json', body: JSON.stringify({ message: 'Unauthorized' }) });
        return;
      }
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          id: role === 'ADMIN' ? 1 : role === 'SELLER' ? 22 : 10,
          fullName: role === 'ADMIN' ? 'Phase 7 Admin' : role === 'SELLER' ? 'Phase 7 Seller' : 'Phase 7 Customer',
          email: `${role.toLowerCase()}@phase7.test`,
          phone: '+919999999999',
          role,
          active: true,
          createdAt: '2026-01-01T00:00:00Z',
        }),
      });
      return;
    }

    if (url.pathname.endsWith('/notifications/unread-count')) {
      await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ count: 0 }) });
      return;
    }

    if (url.pathname.endsWith('/products/categories')) {
      await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(['Audio']) });
      return;
    }

    if (url.pathname.endsWith('/products')) {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          content: [product],
          page: 0,
          size: 12,
          totalElements: 1,
          totalPages: 1,
          first: true,
          last: true,
        }),
      });
      return;
    }

    if (url.pathname.endsWith('/seller/me')) {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          id: 22,
          shopName: 'Phase 7 Seller Store',
          approvalStatus: 'APPROVED',
          active: true,
          operational: true,
          ownerName: 'Phase 7 Seller',
          businessName: 'Phase 7 Test Business',
          businessType: 'PROPRIETORSHIP',
          panMasked: 'AB***',
          gstin: null,
          gstRequired: false,
          commissionRate: 10,
          city: 'Coimbatore',
          state: 'Tamil Nadu',
          serviceCities: 'Coimbatore',
          kycDocuments: [],
          missingRequiredDocuments: [],
        }),
      });
      return;
    }

    if (url.pathname.endsWith('/seller/products/dashboard/stats')) {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          totalProducts: 1,
          liveProducts: 1,
          pendingReviewProducts: 0,
          rejectedProducts: 0,
          inactiveProducts: 0,
          lowStockProducts: 0,
          outOfStockProducts: 0,
        }),
      });
      return;
    }

    if (url.pathname.endsWith('/seller/orders/stats')) {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          actionableOrders: 1,
          shippedOrders: 1,
          deliveredOrders: 2,
          cancelledOrders: 0,
          paidGrossRevenue: 5000,
          paidNetEarnings: 4500,
        }),
      });
      return;
    }

    if (url.pathname.endsWith('/admin/dashboard/stats')) {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          totalOrders: 5,
          totalRevenue: 12500,
          totalCustomers: 3,
          totalProducts: 4,
          activeProducts: 4,
          pendingOrders: 1,
          pendingPaymentOrders: 1,
          placedOrders: 1,
          confirmedOrders: 1,
          processingOrders: 1,
          shippedOrders: 1,
          deliveredOrders: 2,
          cancelledOrders: 0,
          codOrders: 3,
          razorpayOrders: 2,
          paidOrders: 3,
          unpaidOrders: 2,
          partiallyPaidOrders: 0,
        }),
      });
      return;
    }

    if (url.pathname.endsWith('/admin/orders')) {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          content: [],
          page: 0,
          size: 10,
          totalElements: 0,
          totalPages: 0,
          first: true,
          last: true,
        }),
      });
      return;
    }

    await route.fulfill({ status: 404, contentType: 'application/json', body: JSON.stringify({ message: 'Mock endpoint not configured' }) });
  });
}

test('guest can browse the mocked product catalogue', async ({ page }) => {
  await mockApi(page);
  await page.goto('/products', { waitUntil: 'domcontentloaded', timeout: 60_000 });
  await expect(page.getByRole('heading', { name: 'Product Catalogue' })).toBeVisible();
  await expect(page.getByText('Phase 7 Test Headphones')).toBeVisible();
});

test('customer cannot open the admin dashboard', async ({ page }) => {
  await mockApi(page, 'CUSTOMER');
  await page.goto('/admin/dashboard');
  await expect(page.getByRole('heading', { name: 'Access Restricted' })).toBeVisible();
});

test('seller can open the seller dashboard', async ({ page }) => {
  await mockApi(page, 'SELLER');
  await page.goto('/seller/dashboard');
  await expect(page.getByRole('heading', { name: 'Phase 7 Seller Store' })).toBeVisible();
  await expect(page.getByText('Store Verified & Active')).toBeVisible();
});

test('admin can open the admin dashboard', async ({ page }) => {
  await mockApi(page, 'ADMIN');
  await page.goto('/admin/dashboard');
  await expect(page.getByRole('heading', { name: 'Admin Dashboard' })).toBeVisible();
  await expect(page.getByText('Total Orders')).toBeVisible();
});
