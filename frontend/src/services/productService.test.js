import test from 'node:test';
import assert from 'node:assert/strict';
import api from './api.js';
import {
  deactivateProduct,
  extractApiError,
  permanentlyDeleteProduct,
} from './productService.js';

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
