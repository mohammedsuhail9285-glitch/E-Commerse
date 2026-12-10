import { useCallback, useEffect, useRef, useState } from 'react';
import { X } from 'lucide-react';
import {
  MAX_GALLERY_IMAGES,
  resolveProductGallery,
  validateImageFile,
} from '../../utils/productImages';
import ProductImage from '../product/ProductImage';
import AlertBanner from '../common/AlertBanner';
import ProductImageManager from './ProductImageManager';

const INITIAL_FORM = {
  name: '',
  description: '',
  price: '',
  category: '',
  brand: '',
  sku: '',
  imageUrl: '',
  stockQuantity: '',
  active: true,
};

function validateForm(values) {
  const errors = {};
  if (!values.name.trim()) {
    errors.name = 'Product name is required.';
  } else if (values.name.trim().length > 150) {
    errors.name = 'Product name must not exceed 150 characters.';
  }

  if (!values.description.trim()) {
    errors.description = 'Description is required.';
  } else if (values.description.trim().length > 2000) {
    errors.description = 'Description must not exceed 2000 characters.';
  }

  const priceNum = Number(values.price);
  if (values.price === '' || !Number.isFinite(priceNum) || priceNum <= 0) {
    errors.price = 'Price must be greater than ₹0.';
  }

  if (!values.category.trim()) {
    errors.category = 'Category is required.';
  }

  if (!values.brand.trim()) {
    errors.brand = 'Brand is required.';
  }

  if (!values.sku.trim()) {
    errors.sku = 'SKU is required.';
  }

  const stockNum = Number(values.stockQuantity);
  if (
    values.stockQuantity === '' ||
    !Number.isInteger(stockNum) ||
    stockNum < 0
  ) {
    errors.stockQuantity = 'Stock quantity must be a whole number (0 or more).';
  }

  const url = values.imageUrl.trim();
  if (url && !/^https?:\/\/.+$/i.test(url)) {
    errors.imageUrl = 'Image URL must start with http:// or https://';
  }

  return errors;
}

function buildInitialGalleryItems(product) {
  if (!product) {
    return [];
  }
  const gallery = resolveProductGallery(product);
  const hasPrimary = gallery.some((img) => img.primary);
  return gallery.map((img, idx) => ({
    clientKey: img.id != null ? `existing-${img.id}` : `legacy-${idx}`,
    kind: img.id != null ? 'existing' : 'legacy',
    id: img.id ?? null,
    previewUrl: img.imageUrl,
    file: null,
    replacementFile: null,
    replacementPreviewUrl: '',
    isPrimary: hasPrimary ? Boolean(img.primary) : idx === 0,
  }));
}

function createPreviewUrl(file, blobRegistry) {
  if (typeof URL !== 'undefined' && typeof URL.createObjectURL === 'function') {
    const url = URL.createObjectURL(file);
    blobRegistry.add(url);
    return url;
  }
  return '';
}

function revokePreviewUrl(url, blobRegistry) {
  if (!url || !blobRegistry.has(url)) {
    return;
  }
  if (typeof URL !== 'undefined' && typeof URL.revokeObjectURL === 'function') {
    URL.revokeObjectURL(url);
  }
  blobRegistry.delete(url);
}

export function ProductFormModal({
  open,
  product,
  submitting = false,
  serverError = '',
  serverValidationErrors = {},
  moderationNotice = '',
  onClose,
  onSubmit,
}) {
  const isEditing = Boolean(product);
  const [values, setValues] = useState(INITIAL_FORM);
  const [fieldErrors, setFieldErrors] = useState({});
  const [galleryItems, setGalleryItems] = useState([]);
  const [removedImageIds, setRemovedImageIds] = useState([]);
  const [removedLegacyUrl, setRemovedLegacyUrl] = useState(false);
  const [galleryError, setGalleryError] = useState('');

  const stagedKeyCounterRef = useRef(0);
  const blobUrlsRef = useRef(new Set());
  const prevOpenRef = useRef(false);
  const prevProductRef = useRef(null);

  const revokeAllBlobs = useCallback(() => {
    const registry = blobUrlsRef.current;
    for (const url of Array.from(registry)) {
      if (typeof URL !== 'undefined' && typeof URL.revokeObjectURL === 'function') {
        URL.revokeObjectURL(url);
      }
      registry.delete(url);
    }
  }, []);

  useEffect(() => {
    return () => {
      revokeAllBlobs();
    };
  }, [revokeAllBlobs]);

  useEffect(() => {
    const wasOpen = prevOpenRef.current;
    const prevProduct = prevProductRef.current;
    prevOpenRef.current = open;
    prevProductRef.current = product;

    if (!open) {
      revokeAllBlobs();
      return;
    }

    const transitionedFromCreateToSavedRetry = wasOpen && prevProduct === null && product !== null;
    if (transitionedFromCreateToSavedRetry) {
      return;
    }

    revokeAllBlobs();
    if (product) {
      setValues({
        name: product.name || '',
        description: product.description || '',
        price: product.price != null ? String(product.price) : '',
        category: product.category || '',
        brand: product.brand || '',
        sku: product.sku || '',
        imageUrl: product.imageUrl || '',
        stockQuantity: product.stockQuantity != null ? String(product.stockQuantity) : '0',
        active: Boolean(product.active),
      });
      setGalleryItems(buildInitialGalleryItems(product));
    } else {
      setValues(INITIAL_FORM);
      setGalleryItems([]);
    }
    setRemovedImageIds([]);
    setRemovedLegacyUrl(false);
    setFieldErrors({});
    setGalleryError('');
  }, [open, product, revokeAllBlobs]);

  useEffect(() => {
    if (!open) return undefined;
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !submitting) {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open, submitting, onClose]);

  if (!open) {
    return null;
  }

  const mergedErrors = { ...fieldErrors, ...serverValidationErrors };

  const handleChange = (field) => (event) => {
    const nextValue =
      event.target.type === 'checkbox' ? event.target.checked : event.target.value;
    setValues((prev) => ({ ...prev, [field]: nextValue }));
    if (fieldErrors[field]) {
      setFieldErrors((prev) => {
        const next = { ...prev };
        delete next[field];
        return next;
      });
    }
  };

  const handleAddFiles = (files) => {
    setGalleryError('');
    if (galleryItems.length + files.length > MAX_GALLERY_IMAGES) {
      setGalleryError(`A product can have at most ${MAX_GALLERY_IMAGES} gallery images.`);
      return;
    }

    const validatedFiles = [];
    for (const file of files) {
      const check = validateImageFile(file);
      if (!check.valid) {
        setGalleryError(check.error);
        return;
      }
      validatedFiles.push(file);
    }

    const hasPrimary = galleryItems.some((item) => item.isPrimary);
    const additions = validatedFiles.map((file, idx) => {
      stagedKeyCounterRef.current += 1;
      const previewUrl = createPreviewUrl(file, blobUrlsRef.current);
      return {
        clientKey: `staged-${stagedKeyCounterRef.current}`,
        kind: 'staged',
        id: null,
        previewUrl,
        file,
        replacementFile: null,
        replacementPreviewUrl: '',
        isPrimary: !hasPrimary && idx === 0,
      };
    });

    setGalleryItems((prev) => [...prev, ...additions]);
  };

  const handleReplaceFile = (clientKey, file) => {
    const check = validateImageFile(file);
    if (!check.valid) {
      setGalleryError(check.error);
      return;
    }
    setGalleryError('');
    const nextPreview = createPreviewUrl(file, blobUrlsRef.current);

    setGalleryItems((prev) =>
      prev.map((item) => {
        if (item.clientKey !== clientKey) {
          return item;
        }
        if (item.kind === 'staged') {
          revokePreviewUrl(item.previewUrl, blobUrlsRef.current);
          return {
            ...item,
            file,
            previewUrl: nextPreview,
          };
        }
        revokePreviewUrl(item.replacementPreviewUrl, blobUrlsRef.current);
        return {
          ...item,
          replacementFile: file,
          replacementPreviewUrl: nextPreview,
        };
      })
    );
  };

  const handleSetPrimary = (clientKey) => {
    setGalleryItems((prev) =>
      prev.map((item) => ({
        ...item,
        isPrimary: item.clientKey === clientKey,
      }))
    );
  };

  const handleMoveItem = (fromIdx, toIdx) => {
    if (toIdx < 0 || toIdx >= galleryItems.length || fromIdx === toIdx) {
      return;
    }
    setGalleryItems((prev) => {
      const next = [...prev];
      const [moved] = next.splice(fromIdx, 1);
      next.splice(toIdx, 0, moved);
      return next;
    });
  };

  const handleRemoveItem = (clientKey) => {
    setGalleryError('');
    const target = galleryItems.find((item) => item.clientKey === clientKey);
    if (!target) {
      return;
    }

    if (target.kind === 'staged') {
      revokePreviewUrl(target.previewUrl, blobUrlsRef.current);
    } else if (target.replacementPreviewUrl) {
      revokePreviewUrl(target.replacementPreviewUrl, blobUrlsRef.current);
    }

    if (target.kind === 'existing' && target.id != null) {
      setRemovedImageIds((prev) => (prev.includes(target.id) ? prev : [...prev, target.id]));
    } else if (target.kind === 'legacy') {
      setRemovedLegacyUrl(true);
      setValues((prev) => ({ ...prev, imageUrl: '' }));
    }

    setGalleryItems((prev) => {
      const remaining = prev.filter((item) => item.clientKey !== clientKey);
      if (target.isPrimary && remaining.length > 0 && !remaining.some((item) => item.isPrimary)) {
        remaining[0] = { ...remaining[0], isPrimary: true };
      }
      return remaining;
    });
  };

  const handleSubmit = (event) => {
    event.preventDefault();
    const errors = validateForm(values);
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    const replacingLegacy = galleryItems.some(
      (item) => item.kind === 'legacy' && Boolean(item.replacementFile)
    );
    const clearLegacyForPayload = removedLegacyUrl || replacingLegacy;
    const effectiveImageUrl = clearLegacyForPayload ? '' : values.imageUrl.trim();

    onSubmit(
      {
        name: values.name.trim(),
        description: values.description.trim(),
        price: Number(values.price),
        category: values.category.trim(),
        brand: values.brand.trim(),
        sku: values.sku.trim(),
        imageUrl: effectiveImageUrl,
        stockQuantity: Number.parseInt(values.stockQuantity, 10),
        active: isEditing ? Boolean(values.active) : true,
      },
      {
        items: galleryItems,
        removedImageIds,
      }
    );
  };

  const inputClasses = (hasError) =>
    `mt-1.5 w-full rounded-lg border px-3.5 py-2 text-sm text-slate-900 placeholder:text-slate-400 transition focus:outline-none focus:ring-2 ${
      hasError
        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
        : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20'
    }`;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center overflow-y-auto bg-slate-900/50 p-4 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="product-form-modal-title"
    >
      <div className="my-4 max-h-[90vh] w-full max-w-3xl overflow-y-auto rounded-2xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
          <div>
            <h2 id="product-form-modal-title" className="text-lg font-bold text-slate-900">
              {isEditing ? 'Edit Product' : 'Add New Product'}
            </h2>
            <p className="text-xs text-slate-500">
              {isEditing
                ? 'Update product details, cloud image gallery, pricing in INR, or inventory status.'
                : 'Fill in product details and upload gallery images to publish to the catalogue.'}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            aria-label="Close product form"
            className="rounded-lg p-1.5 text-slate-400 transition hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} noValidate className="space-y-5 p-6">
          {moderationNotice && <AlertBanner variant="info" message={moderationNotice} />}
          {serverError && <AlertBanner variant="error" message={serverError} />}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <label htmlFor="prod-name" className="block text-sm font-medium text-slate-700">
                Product Name <span className="text-rose-500">*</span>
              </label>
              <input
                id="prod-name"
                type="text"
                value={values.name}
                onChange={handleChange('name')}
                placeholder="e.g., Sony WH-1000XM5 Wireless Headphones"
                className={inputClasses(Boolean(mergedErrors.name))}
              />
              {mergedErrors.name && (
                <p className="mt-1 text-xs text-rose-600">{mergedErrors.name}</p>
              )}
            </div>

            <div>
              <label htmlFor="prod-sku" className="block text-sm font-medium text-slate-700">
                SKU <span className="text-rose-500">*</span>
              </label>
              <input
                id="prod-sku"
                type="text"
                value={values.sku}
                onChange={handleChange('sku')}
                placeholder="e.g., AUD-SONY-XM5"
                className={inputClasses(Boolean(mergedErrors.sku))}
              />
              {mergedErrors.sku && (
                <p className="mt-1 text-xs text-rose-600">{mergedErrors.sku}</p>
              )}
            </div>

            <div>
              <label htmlFor="prod-brand" className="block text-sm font-medium text-slate-700">
                Brand <span className="text-rose-500">*</span>
              </label>
              <input
                id="prod-brand"
                type="text"
                value={values.brand}
                onChange={handleChange('brand')}
                placeholder="e.g., Sony"
                className={inputClasses(Boolean(mergedErrors.brand))}
              />
              {mergedErrors.brand && (
                <p className="mt-1 text-xs text-rose-600">{mergedErrors.brand}</p>
              )}
            </div>

            <div>
              <label htmlFor="prod-category" className="block text-sm font-medium text-slate-700">
                Category <span className="text-rose-500">*</span>
              </label>
              <input
                id="prod-category"
                type="text"
                value={values.category}
                onChange={handleChange('category')}
                placeholder="e.g., Audio, Electronics"
                className={inputClasses(Boolean(mergedErrors.category))}
              />
              {mergedErrors.category && (
                <p className="mt-1 text-xs text-rose-600">{mergedErrors.category}</p>
              )}
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label htmlFor="prod-price" className="block text-sm font-medium text-slate-700">
                  Price (INR ₹) <span className="text-rose-500">*</span>
                </label>
                <input
                  id="prod-price"
                  type="number"
                  min="0.01"
                  step="0.01"
                  value={values.price}
                  onChange={handleChange('price')}
                  placeholder="2499"
                  className={inputClasses(Boolean(mergedErrors.price))}
                />
                {mergedErrors.price && (
                  <p className="mt-1 text-xs text-rose-600">{mergedErrors.price}</p>
                )}
              </div>

              <div>
                <label htmlFor="prod-stock" className="block text-sm font-medium text-slate-700">
                  Stock Qty <span className="text-rose-500">*</span>
                </label>
                <input
                  id="prod-stock"
                  type="number"
                  min="0"
                  step="1"
                  value={values.stockQuantity}
                  onChange={handleChange('stockQuantity')}
                  placeholder="10"
                  className={inputClasses(Boolean(mergedErrors.stockQuantity))}
                />
                {mergedErrors.stockQuantity && (
                  <p className="mt-1 text-xs text-rose-600">{mergedErrors.stockQuantity}</p>
                )}
              </div>
            </div>

            <div className="sm:col-span-2">
              <ProductImageManager
                items={galleryItems}
                error={galleryError}
                disabled={submitting}
                onAddFiles={handleAddFiles}
                onReplaceFile={handleReplaceFile}
                onSetPrimary={handleSetPrimary}
                onMoveItem={handleMoveItem}
                onRemoveItem={handleRemoveItem}
              />
            </div>

            <div className="sm:col-span-2">
              <label htmlFor="prod-image" className="block text-sm font-medium text-slate-700">
                External / Fallback Image URL
              </label>
              <p className="text-xs text-slate-500">
                Optional external image URL for legacy records when no gallery files are uploaded.
              </p>
              <div className="mt-1.5 flex items-start gap-3">
                <div className="h-14 w-14 shrink-0 overflow-hidden rounded-lg border border-slate-200 bg-slate-50">
                  <ProductImage src={values.imageUrl} alt="Preview" iconSize="h-5 w-5" />
                </div>
                <div className="flex-1">
                  <input
                    id="prod-image"
                    type="url"
                    value={values.imageUrl}
                    onChange={handleChange('imageUrl')}
                    placeholder="https://example.com/product-image.jpg"
                    className={`w-full rounded-lg border px-3.5 py-2 text-sm text-slate-900 placeholder:text-slate-400 transition focus:outline-none focus:ring-2 ${
                      mergedErrors.imageUrl
                        ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
                        : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20'
                    }`}
                  />
                  {mergedErrors.imageUrl && (
                    <p className="mt-1 text-xs text-rose-600">{mergedErrors.imageUrl}</p>
                  )}
                </div>
              </div>
            </div>

            <div className="sm:col-span-2">
              <label htmlFor="prod-desc" className="block text-sm font-medium text-slate-700">
                Description <span className="text-rose-500">*</span>
              </label>
              <textarea
                id="prod-desc"
                rows={3}
                value={values.description}
                onChange={handleChange('description')}
                placeholder="Write a clear, concise product description..."
                className={inputClasses(Boolean(mergedErrors.description))}
              />
              {mergedErrors.description && (
                <p className="mt-1 text-xs text-rose-600">{mergedErrors.description}</p>
              )}
            </div>

            {isEditing && (
              <div className="sm:col-span-2">
                <label className="inline-flex cursor-pointer items-center gap-2.5 text-sm text-slate-700">
                  <input
                    type="checkbox"
                    checked={values.active}
                    onChange={handleChange('active')}
                    className="h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500"
                  />
                  <span className="font-medium">Product is active (eligible for storefront listing)</span>
                </label>
                <p className="mt-1 pl-6 text-xs text-slate-500">
                  Active products remain hidden from the public storefront while moderation status is pending review or rejected.
                </p>
              </div>
            )}
          </div>

          <div className="flex items-center justify-end gap-3 border-t border-slate-200 pt-4">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:opacity-60"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="rounded-lg bg-brand-600 px-5 py-2 text-sm font-medium text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:opacity-60"
            >
              {submitting
                ? isEditing
                  ? 'Saving Changes...'
                  : 'Creating...'
                : isEditing
                  ? 'Save Changes'
                  : 'Create Product'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

export default ProductFormModal;
