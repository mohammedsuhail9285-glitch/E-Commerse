import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  deactivateProduct,
  deleteProductImage,
  extractApiError,
  getCategories,
  getProducts,
  getProductsBatch,
  invalidateCategoriesCache,
  permanentlyDeleteProduct,
  reorderProductImages,
  replaceProductImage,
  setPrimaryProductImage,
  uploadProductImages,
} from './productService.js';

test('getProducts forwards combined discovery filters and omits empty optional values', async () => {
  const originalGet = api.get;
  const recordedRequests = [];

  try {
    api.get = async (url, config) => {
      recordedRequests.push({ url, params: config?.params });
      return {
        data: {
          content: [],
          page: config?.params?.page ?? 0,
          size: config?.params?.size ?? 12,
          totalElements: 0,
          totalPages: 0,
          first: true,
          last: true,
        },
      };
    };

    await getProducts({
      search: '  noise cancelling  ',
      category: 'Audio',
      minPrice: '1500',
      maxPrice: '15000',
      sortBy: 'price',
      sortDir: 'asc',
      page: 2,
      size: 12,
    });

    await getProducts({
      search: '   ',
      category: 'ALL',
      minPrice: '',
      maxPrice: null,
      sortBy: 'featured',
      sortDir: 'desc',
      page: 0,
      size: 12,
    });

    assert.equal(recordedRequests.length, 2);
    assert.deepEqual(recordedRequests[0], {
      url: '/products',
      params: {
        includeInactive: false,
        sortBy: 'price',
        sortDir: 'asc',
        page: 2,
        size: 12,
        search: 'noise cancelling',
        category: 'Audio',
        minPrice: '1500',
        maxPrice: '15000',
      },
    });
    assert.deepEqual(recordedRequests[1], {
      url: '/products',
      params: {
        includeInactive: false,
        sortBy: 'featured',
        sortDir: 'desc',
        page: 0,
        size: 12,
      },
    });
  } finally {
    api.get = originalGet;
  }
});

test('deactivateProduct and permanentlyDeleteProduct call distinct DELETE endpoints', async () => {
  const originalDelete = api.delete;
  const calls = [];

  try {
    api.delete = async (url) => {
      calls.push(url);
      if (url.endsWith('/permanent')) {
        return {
          data: {
            deleted: true,
            id: 14,
            name: 'Travel Adapter',
            sku: 'ACC-TRV-14',
            message: 'Product "Travel Adapter" (ACC-TRV-14) was permanently deleted.',
          },
        };
      }
      return { data: { id: 14, active: false } };
    };

    const deactivated = await deactivateProduct(14);
    assert.equal(deactivated.active, false);

    const deleted = await permanentlyDeleteProduct(14);
    assert.equal(deleted.deleted, true);
    assert.equal(deleted.id, 14);
    assert.deepEqual(calls, ['/products/14', '/products/14/permanent']);
  } finally {
    api.delete = originalDelete;
  }
});

test('permanentlyDeleteProduct surfaces blocked order-reference conflicts cleanly', async () => {
  const originalDelete = api.delete;
  try {
    api.delete = async () => {
      const error = new Error('Conflict');
      error.response = {
        status: 409,
        data: {
          message:
            'Cannot permanently delete "Sony WH-1000XM5" (AUD-SONY-XM5) because it is referenced by existing customer orders. Deactivate the product instead to hide it from the catalogue while preserving order history.',
        },
      };
      throw error;
    };

    await assert.rejects(() => permanentlyDeleteProduct(1), (err) => {
      const parsed = extractApiError(err, 'Unable to permanently delete product.');
      assert.match(parsed.message, /referenced by existing customer orders/);
      assert.match(parsed.message, /Deactivate the product instead/);
      return true;
    });
  } finally {
    api.delete = originalDelete;
  }
});

test('product image management APIs call upload, replace, primary, reorder, and delete endpoints', async () => {
  const originalPost = api.post;
  const originalPut = api.put;
  const originalPatch = api.patch;
  const originalDelete = api.delete;
  const calls = [];

  try {
    api.post = async (url, body, config) => {
      calls.push({ method: 'POST', url, isFormData: body instanceof FormData, params: config?.params });
      return { data: { id: 5, images: [] } };
    };
    api.put = async (url, body) => {
      calls.push({ method: 'PUT', url, isFormData: body instanceof FormData, body });
      return { data: { id: 5, images: [] } };
    };
    api.patch = async (url) => {
      calls.push({ method: 'PATCH', url });
      return { data: { id: 5, images: [] } };
    };
    api.delete = async (url) => {
      calls.push({ method: 'DELETE', url });
      return { data: { id: 5, images: [] } };
    };

    const f1 = new Blob(['a'], { type: 'image/jpeg' });
    const f2 = new Blob(['b'], { type: 'image/png' });
    await uploadProductImages(5, [f1, f2], 1);
    await replaceProductImage(5, 11, f1);
    await setPrimaryProductImage(5, 12);
    await reorderProductImages(5, [12, 11]);
    await deleteProductImage(5, 11);

    assert.equal(calls.length, 5);
    assert.deepEqual(calls[0], { method: 'POST', url: '/products/5/images', isFormData: true, params: { primaryIndex: 1 } });
    assert.equal(calls[1].method, 'PUT');
    assert.equal(calls[1].url, '/products/5/images/11');
    assert.equal(calls[1].isFormData, true);
    assert.deepEqual(calls[2], { method: 'PATCH', url: '/products/5/images/12/primary' });
    assert.deepEqual(calls[3], { method: 'PUT', url: '/products/5/images/order', isFormData: false, body: { imageIds: [12, 11] } });
    assert.deepEqual(calls[4], { method: 'DELETE', url: '/products/5/images/11' });
  } finally {
    api.post = originalPost;
    api.put = originalPut;
    api.patch = originalPatch;
    api.delete = originalDelete;
  }
});

test('getProductsBatch deduplicates IDs and getCategories caches public categories with mutation invalidation', async () => {
  const originalGet = api.get;
  const originalPost = api.post;
  const getCalls = [];

  invalidateCategoriesCache();
  try {
    api.get = async (url, config) => {
      getCalls.push({ url, params: config?.params });
      if (url === '/products/batch') {
        return { data: [{ id: 1 }, { id: 3 }] };
      }
      return { data: ['Audio', 'Electronics'] };
    };
    api.post = async () => ({ data: { id: 99 } });

    const batch = await getProductsBatch([3, 1, 3, -2, 'abc']);
    assert.equal(batch.length, 2);
    assert.deepEqual(getCalls[0], { url: '/products/batch', params: { ids: '3,1' } });

    const firstCategories = await getCategories(false);
    const secondCategories = await getCategories(false);
    assert.deepEqual(firstCategories, ['Audio', 'Electronics']);
    assert.deepEqual(secondCategories, ['Audio', 'Electronics']);
    assert.equal(getCalls.filter((c) => c.url === '/products/categories').length, 1);

    await getCategories(true);
    assert.equal(getCalls.filter((c) => c.url === '/products/categories').length, 2);
  } finally {
    invalidateCategoriesCache();
    api.get = originalGet;
    api.post = originalPost;
  }
});
