import { useState } from 'react';
import { optimizeCloudinaryUrl, resolveProductGallery } from '../../utils/productImages';
import ProductImage from './ProductImage';

/**
 * Interactive product image gallery supporting single legacy URLs and multi-image thumbnail switching.
 */
export function ProductGallery({ product }) {
  const gallery = resolveProductGallery(product);
  const initialIndex = Math.max(
    0,
    gallery.findIndex((item) => item.primary)
  );
  const [selectionState, setSelectionState] = useState({
    productId: product?.id ?? null,
    index: initialIndex,
  });

  const activeIndex =
    selectionState.productId === (product?.id ?? null)
      ? Math.min(selectionState.index, Math.max(0, gallery.length - 1))
      : initialIndex;

  const activeItem = gallery[activeIndex] || null;
  const altText = activeItem?.altText || product?.name || 'Product image';

  return (
    <div className="space-y-3">
      <div className="aspect-[4/3] w-full overflow-hidden rounded-xl border border-slate-200 bg-slate-100">
        <ProductImage
          src={optimizeCloudinaryUrl(activeItem?.imageUrl || null, 1200)}
          alt={altText}
          iconSize="h-14 w-14"
          loading="eager"
          fetchPriority="high"
          className="h-full w-full object-cover"
        />
      </div>

      {gallery.length > 1 && (
        <div
          className="flex flex-wrap gap-2.5"
          role="group"
          aria-label="Product image thumbnails"
        >
          {gallery.map((item, idx) => {
            const isSelected = idx === activeIndex;
            return (
              <button
                key={item.id ?? `${item.imageUrl}-${idx}`}
                type="button"
                onClick={() =>
                  setSelectionState({
                    productId: product?.id ?? null,
                    index: idx,
                  })
                }
                aria-label={`View image ${idx + 1} of ${gallery.length} for ${product?.name || 'product'}`}
                aria-pressed={isSelected}
                className={`relative h-16 w-16 overflow-hidden rounded-lg border bg-slate-100 transition sm:h-20 sm:w-20 ${
                  isSelected
                    ? 'border-brand-600 ring-2 ring-brand-600/30'
                    : 'border-slate-200 opacity-80 hover:border-slate-300 hover:opacity-100'
                }`}
              >
                <ProductImage
                  src={optimizeCloudinaryUrl(item.imageUrl, 200)}
                  alt={item.altText}
                  iconSize="h-5 w-5"
                  className="h-full w-full object-cover"
                />
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
}

export default ProductGallery;
