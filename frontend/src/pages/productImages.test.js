import test from 'node:test';
import assert from 'node:assert/strict';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { CartContext } from '../context/cartContextInstance.js';
import { ProductCard } from '../components/product/ProductCard.jsx';
import { ProductGallery } from '../components/product/ProductGallery.jsx';
import { ProductImageManager } from '../components/admin/ProductImageManager.jsx';
import { ProductFormModal } from '../components/admin/ProductFormModal.jsx';
import {
  MAX_IMAGE_FILE_SIZE_BYTES,
  optimizeCloudinaryUrl,
  resolvePrimaryImageUrl,
  resolveProductGallery,
  validateImageFile,
} from '../utils/productImages.js';

function renderWithCart(element) {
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
        element
      )
    )
  );
}

test('validateImageFile enforces format, emptiness, and 5 MB max size limits', () => {
  assert.equal(validateImageFile({ name: 'pic.jpg', type: 'image/jpeg', size: 1024 }).valid, true);
  assert.equal(validateImageFile({ name: 'pic.png', type: 'image/png', size: 2048 }).valid, true);
  assert.equal(validateImageFile({ name: 'pic.webp', type: 'image/webp', size: 4096 }).valid, true);

  assert.equal(validateImageFile({ name: 'empty.jpg', type: 'image/jpeg', size: 0 }).valid, false);
  assert.equal(
    validateImageFile({ name: 'huge.png', type: 'image/png', size: MAX_IMAGE_FILE_SIZE_BYTES + 1 }).valid,
    false
  );
  assert.equal(validateImageFile({ name: 'bad.svg', type: 'image/svg+xml', size: 512 }).valid, false);
  assert.equal(validateImageFile({ name: 'trick.exe', type: 'image/jpeg', size: 512 }).valid, false);
});

test('resolveProductGallery and resolvePrimaryImageUrl support multi-image galleries and legacy imageUrl', () => {
  const cloudProduct = {
    id: 1,
    name: 'Cloud Camera',
    imageUrl: 'https://res.cloudinary.com/demo/legacy.jpg',
    images: [
      { id: 12, imageUrl: 'https://res.cloudinary.com/demo/side.webp', altText: 'Side', displayOrder: 1, primary: true },
      { id: 11, imageUrl: 'https://res.cloudinary.com/demo/front.jpg', altText: 'Front', displayOrder: 0, primary: false },
    ],
  };

  const gallery = resolveProductGallery(cloudProduct);
  assert.equal(gallery.length, 2);
  assert.equal(gallery[0].imageUrl, 'https://res.cloudinary.com/demo/front.jpg');
  assert.equal(resolvePrimaryImageUrl(cloudProduct), 'https://res.cloudinary.com/demo/side.webp');

  const legacyOnly = { id: 2, name: 'Old Lamp', imageUrl: 'https://example.com/lamp.jpg' };
  assert.equal(resolveProductGallery(legacyOnly).length, 1);
  assert.equal(resolvePrimaryImageUrl(legacyOnly), 'https://example.com/lamp.jpg');

  const emptyProduct = { id: 3, name: 'No Image Item', imageUrl: null, images: [] };
  assert.deepEqual(resolveProductGallery(emptyProduct), []);
  assert.equal(resolvePrimaryImageUrl(emptyProduct), null);
});

test('ProductCard and ProductGallery render primary images, multi-image thumbnails, legacy URLs, and fallback cleanly', () => {
  const productWithGallery = {
    id: 10,
    name: 'Wireless Headphones',
    brand: 'Sony',
    category: 'Audio',
    price: 24990,
    stockQuantity: 8,
    active: true,
    imageUrl: 'https://res.cloudinary.com/demo/primary.webp',
    images: [
      { id: 1, imageUrl: 'https://res.cloudinary.com/demo/angle1.jpg', altText: 'Angle 1', displayOrder: 0, primary: false },
      { id: 2, imageUrl: 'https://res.cloudinary.com/demo/primary.webp', altText: 'Primary Shot', displayOrder: 1, primary: true },
    ],
  };

  const cardHtml = renderWithCart(React.createElement(ProductCard, { product: productWithGallery }));
  assert.match(cardHtml, /https:\/\/res\.cloudinary\.com\/demo\/primary\.webp/);

  const galleryHtml = renderWithCart(React.createElement(ProductGallery, { product: productWithGallery }));
  assert.match(galleryHtml, /https:\/\/res\.cloudinary\.com\/demo\/primary\.webp/);
  assert.match(galleryHtml, /Product image thumbnails/);
  assert.match(galleryHtml, /View image 1 of 2/);
  assert.match(galleryHtml, /View image 2 of 2/);

  const legacyHtml = renderWithCart(
    React.createElement(ProductGallery, {
      product: { id: 11, name: 'Legacy Mug', imageUrl: 'https://example.com/mug.jpg' },
    })
  );
  assert.match(legacyHtml, /https:\/\/example\.com\/mug\.jpg/);
  assert.doesNotMatch(legacyHtml, /Product image thumbnails/);

  const missingHtml = renderWithCart(
    React.createElement(ProductGallery, {
      product: { id: 12, name: 'Empty Product', imageUrl: null, images: [] },
    })
  );
  assert.match(missingHtml, /No Image/);
});

test('ProductImageManager and ProductFormModal render gallery controls, badges, and fallback URL input', () => {
  const managerHtml = renderToStaticMarkup(
    React.createElement(ProductImageManager, {
      items: [
        {
          clientKey: 'existing-1',
          kind: 'existing',
          id: 1,
          previewUrl: 'https://res.cloudinary.com/demo/one.jpg',
          isPrimary: true,
          replacementFile: null,
          replacementPreviewUrl: '',
        },
        {
          clientKey: 'staged-2',
          kind: 'staged',
          id: null,
          previewUrl: 'blob:http://localhost/preview-2',
          isPrimary: false,
          replacementFile: null,
          replacementPreviewUrl: '',
        },
      ],
      error: 'Unsupported format notice',
      onAddFiles: () => {},
      onReplaceFile: () => {},
      onSetPrimary: () => {},
      onMoveItem: () => {},
      onRemoveItem: () => {},
    })
  );

  assert.match(managerHtml, /Cloud Product Gallery \(2\/10\)/);
  assert.match(managerHtml, /Add Images/);
  assert.match(managerHtml, /Unsupported format notice/);
  assert.match(managerHtml, /Primary/);
  assert.match(managerHtml, /Set Primary/);
  assert.match(managerHtml, /New/);
  assert.match(managerHtml, /Replace/);
  assert.match(managerHtml, /Remove image 1/);
  assert.match(managerHtml, /Move image 1 right/);

  const modalHtml = renderToStaticMarkup(
    React.createElement(ProductFormModal, {
      open: true,
      product: {
        id: 22,
        name: 'Mechanical Keyboard',
        sku: 'ELC-KB-22',
        brand: 'Keychron',
        category: 'Electronics',
        price: 8999,
        stockQuantity: 10,
        description: 'Wireless tactile keyboard',
        imageUrl: 'https://example.com/kb.jpg',
        active: true,
      },
      onClose: () => {},
      onSubmit: () => {},
    })
  );

  assert.match(modalHtml, /Edit Product/);
  assert.match(modalHtml, /Cloud Product Gallery/);
  assert.match(modalHtml, /External \/ Fallback Image URL/);
  assert.match(modalHtml, /Product is active \(eligible for storefront listing\)/);
  assert.match(
    modalHtml,
    /Active products remain hidden from the public storefront while moderation status is pending review or rejected\./
  );

  assert.equal(
    optimizeCloudinaryUrl('https://res.cloudinary.com/demo/image/upload/v123/products/headphone.png', 600),
    'https://res.cloudinary.com/demo/image/upload/f_auto,q_auto,c_limit,w_600/v123/products/headphone.png'
  );
  assert.equal(
    optimizeCloudinaryUrl('https://example.com/photo.jpg', 600),
    'https://example.com/photo.jpg'
  );
});
