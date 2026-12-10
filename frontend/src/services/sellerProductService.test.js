import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  SELLER_STORE_STATUS_META,
  createSellerProduct,
  deleteSellerProductImage,
  fetchSellerCategories,
  fetchSellerDashboardStats,
  fetchSellerProducts,
  formatProductApprovalLabel,
  getProductApprovalBadgeClass,
  permanentlyDeleteSellerProduct,
  reorderSellerProductImages,
  replaceSellerProductImage,
  resolveSellerStoreStatusKey,
  setPrimarySellerProductImage,
  updateSellerProduct,
  updateSellerProductInventory,
  updateSellerProductStatus,
  uploadSellerProductImages,
  validateQuickInventoryForm,
} from './sellerProductService.js';
import {
  approveAdminProduct,
  fetchAdminModerationProducts,
  rejectAdminProduct,
} from './adminService.js';
import { syncProductGallery } from '../utils/productGallerySync.js';

test('sellerProductService formats approval badges and calls seller product and inventory endpoints cleanly', async () => {
  assert.equal(formatProductApprovalLabel('PENDING_REVIEW'), 'Pending Review');
  assert.equal(formatProductApprovalLabel('APPROVED'), 'Approved');
  assert.equal(formatProductApprovalLabel('REJECTED'), 'Rejected');
  assert.match(getProductApprovalBadgeClass('APPROVED'), /emerald/);
  assert.match(getProductApprovalBadgeClass('PENDING_REVIEW'), /amber/);
  assert.match(getProductApprovalBadgeClass('REJECTED'), /rose/);

  const originalGet = api.get;
  const originalPost = api.post;
  const originalPut = api.put;
  const originalPatch = api.patch;
  const originalDelete = api.delete;
  const calls = [];

  try {
    api.get = async (url, config) => {
      calls.push({ method: 'GET', url, params: config?.params });
      if (url === '/seller/products/categories') {
        return { data: ['Grocery', 'Oil'] };
      }
      if (url === '/seller/dashboard/stats') {
        return { data: { totalProducts: 4, liveProducts: 2, pendingReviewProducts: 2 } };
      }
      return { data: { content: [], page: 0, totalElements: 0 } };
    };
    api.post = async (url, body, config) => {
      calls.push({ method: 'POST', url, body, params: config?.params });
      return { data: { id: 88, approvalStatus: 'PENDING_REVIEW', images: [{ id: 5, primary: true }] } };
    };
    api.put = async (url, body) => {
      calls.push({ method: 'PUT', url, body });
      return { data: { id: 88, approvalStatus: 'PENDING_REVIEW' } };
    };
    api.patch = async (url, body) => {
      calls.push({ method: 'PATCH', url, body });
      return { data: { id: 88, approvalStatus: 'APPROVED', active: body?.active ?? true } };
    };
    api.delete = async (url) => {
      calls.push({ method: 'DELETE', url });
      return { data: { deleted: true, id: 88 } };
    };

    const stats = await fetchSellerDashboardStats();
    assert.equal(stats.liveProducts, 2);

    const cats = await fetchSellerCategories();
    assert.deepEqual(cats, ['Grocery', 'Oil']);

    await fetchSellerProducts({
      search: ' oil ',
      category: 'Grocery',
      active: true,
      approvalStatus: 'APPROVED',
      stockStatus: 'LOW_STOCK',
      sortBy: 'price',
      sortDir: 'asc',
      page: 1,
      size: 10,
    });

    await createSellerProduct({ name: 'Oil', sku: 'OIL-1' });
    await updateSellerProduct(88, { name: 'Oil Updated', sku: 'OIL-1' });
    await updateSellerProductInventory(88, { price: 499.5, stockQuantity: 12 });
    await updateSellerProductStatus(88, false);
    await permanentlyDeleteSellerProduct(88);

    const fakeFile = { name: 'front.jpg', type: 'image/jpeg', size: 100 };
    await uploadSellerProductImages(88, [fakeFile], 0);
    await replaceSellerProductImage(88, 5, fakeFile);
    await setPrimarySellerProductImage(88, 5);
    await reorderSellerProductImages(88, [5, 6]);
    await deleteSellerProductImage(88, 5);

    assert.equal(calls[2].url, '/seller/products');
    assert.deepEqual(calls[2].params, {
      sortBy: 'price',
      sortDir: 'asc',
      page: 1,
      size: 10,
      search: 'oil',
      category: 'Grocery',
      active: true,
      approvalStatus: 'APPROVED',
      stockStatus: 'LOW_STOCK',
    });
    assert.equal(calls[3].url, '/seller/products');
    assert.equal(calls[4].url, '/seller/products/88');
    assert.deepEqual(calls[5], {
      method: 'PATCH',
      url: '/seller/products/88/inventory',
      body: { price: 499.5, stockQuantity: 12 },
    });
    assert.deepEqual(calls[6], {
      method: 'PATCH',
      url: '/seller/products/88/status',
      body: { active: false },
    });
    assert.equal(calls[7].url, '/seller/products/88/permanent');
    assert.equal(calls[8].url, '/seller/products/88/images');
    assert.deepEqual(calls[8].params, { primaryIndex: 0 });
    assert.equal(calls[9].url, '/seller/products/88/images/5');
    assert.equal(calls[10].url, '/seller/products/88/images/5/primary');
    assert.deepEqual(calls[11], {
      method: 'PUT',
      url: '/seller/products/88/images/order',
      body: { imageIds: [5, 6] },
    });
    assert.equal(calls[12].url, '/seller/products/88/images/5');
  } finally {
    api.get = originalGet;
    api.post = originalPost;
    api.put = originalPut;
    api.patch = originalPatch;
    api.delete = originalDelete;
  }
});

test('adminService moderation functions call /admin/products endpoints and syncProductGallery orchestrates changes', async () => {
  const originalGet = api.get;
  const originalPatch = api.patch;
  const calls = [];

  try {
    api.get = async (url, config) => {
      calls.push({ method: 'GET', url, params: config?.params });
      return { data: { content: [], page: 0, totalElements: 0 } };
    };
    api.patch = async (url, body) => {
      calls.push({ method: 'PATCH', url, body });
      return { data: { id: 12, approvalStatus: url.endsWith('/approve') ? 'APPROVED' : 'REJECTED' } };
    };

    await fetchAdminModerationProducts({
      search: 'gingelly',
      category: 'Grocery',
      approvalStatus: 'PENDING_REVIEW',
      active: 'ACTIVE',
    });
    await approveAdminProduct(12);
    await rejectAdminProduct(12, '  Missing clear ingredient label.  ');

    assert.equal(calls[0].url, '/admin/products');
    assert.deepEqual(calls[0].params, {
      sortBy: 'updatedAt',
      sortDir: 'desc',
      page: 0,
      size: 15,
      search: 'gingelly',
      category: 'Grocery',
      approvalStatus: 'PENDING_REVIEW',
      active: true,
    });
    assert.equal(calls[1].url, '/admin/products/12/approve');
    assert.deepEqual(calls[2], {
      method: 'PATCH',
      url: '/admin/products/12/reject',
      body: { reason: 'Missing clear ingredient label.' },
    });
  } finally {
    api.get = originalGet;
    api.patch = originalPatch;
  }

  const gallerySteps = [];
  const handlers = {
    replaceImage: async (pid, imgId) => {
      gallerySteps.push(`replace:${pid}:${imgId}`);
      return { id: pid, images: [{ id: imgId, primary: true }, { id: 2, primary: false }] };
    },
    deleteImage: async (pid, imgId) => {
      gallerySteps.push(`delete:${pid}:${imgId}`);
      return { id: pid, images: [{ id: 1, primary: true }] };
    },
    uploadImages: async (pid, files) => {
      gallerySteps.push(`upload:${pid}:${files.length}`);
      return { id: pid, images: [{ id: 1, primary: true }, { id: 9, primary: false }] };
    },
    reorderImages: async (pid, ids) => {
      gallerySteps.push(`reorder:${pid}:${ids.join(',')}`);
      return { id: pid, images: [{ id: 9, primary: false }, { id: 1, primary: true }] };
    },
    setPrimaryImage: async (pid, imgId) => {
      gallerySteps.push(`primary:${pid}:${imgId}`);
      return { id: pid, images: [{ id: 9, primary: true }, { id: 1, primary: false }], approvalStatus: 'PENDING_REVIEW' };
    },
  };

  const result = await syncProductGallery(
    { id: 44, images: [{ id: 1, primary: true }, { id: 2, primary: false }] },
    {
      removedImageIds: [2],
      items: [
        { clientKey: 'staged-1', kind: 'staged', file: { name: 'new.jpg' }, isPrimary: true },
        { clientKey: 'existing-1', kind: 'existing', id: 1, replacementFile: { name: 'rep.jpg' }, isPrimary: false },
      ],
    },
    handlers
  );

  assert.equal(result.approvalStatus, 'PENDING_REVIEW');
  assert.deepEqual(gallerySteps, [
    'replace:44:1',
    'delete:44:2',
    'upload:44:1',
    'reorder:44:9,1',
    'primary:44:9',
  ]);
});

test('validateQuickInventoryForm enforces 2-decimal price and whole-number stock rules', () => {
  assert.deepEqual(validateQuickInventoryForm({ price: '199.99', stockQuantity: '15' }), {});
  assert.deepEqual(validateQuickInventoryForm({ price: '50', stockQuantity: '0' }), {});
  assert.deepEqual(validateQuickInventoryForm({ price: '.75', stockQuantity: '3' }), {});

  const threeDecimals = validateQuickInventoryForm({ price: '199.999', stockQuantity: '5' });
  assert.match(threeDecimals.price, /at most 2 decimal places/i);
  assert.equal(threeDecimals.stockQuantity, undefined);

  const nonPositive = validateQuickInventoryForm({ price: '0', stockQuantity: '-1' });
  assert.match(nonPositive.price, /greater than/i);
  assert.match(nonPositive.stockQuantity, /whole number/i);

  const fractionalStock = validateQuickInventoryForm({ price: '10.50', stockQuantity: '2.5' });
  assert.equal(fractionalStock.price, undefined);
  assert.match(fractionalStock.stockQuantity, /whole number/i);
});

test('resolveSellerStoreStatusKey classifies approved, pending, suspended, rejected, and inactive sellers', () => {
  assert.equal(resolveSellerStoreStatusKey('APPROVED', true), 'ACTIVE');
  assert.equal(resolveSellerStoreStatusKey('APPROVED', false), 'INACTIVE');
  assert.equal(resolveSellerStoreStatusKey('PENDING_APPROVAL', false), 'PENDING_APPROVAL');
  assert.equal(resolveSellerStoreStatusKey('SUSPENDED', false), 'SUSPENDED');
  assert.equal(resolveSellerStoreStatusKey('REJECTED', false), 'REJECTED');
  assert.equal(resolveSellerStoreStatusKey(undefined, undefined), null);

  assert.equal(SELLER_STORE_STATUS_META.ACTIVE.label, 'Approved & Active');
  assert.equal(SELLER_STORE_STATUS_META.PENDING_APPROVAL.label, 'Seller Pending');
  assert.equal(SELLER_STORE_STATUS_META.SUSPENDED.label, 'Seller Suspended');
  assert.equal(SELLER_STORE_STATUS_META.INACTIVE.label, 'Seller Inactive');
});
