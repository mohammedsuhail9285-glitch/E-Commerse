import { useState } from 'react';
import { Package } from 'lucide-react';

/**
 * Renders a product image with a consistent neutral fallback when missing or unreachable.
 */
export function ProductImage({
  src,
  alt,
  className = 'h-full w-full object-cover',
  iconSize = 'h-10 w-10',
  loading = 'lazy',
  decoding = 'async',
  fetchPriority,
}) {
  const [failedSrc, setFailedSrc] = useState(null);
  const trimmed = typeof src === 'string' ? src.trim() : '';
  const hasValidImage = Boolean(trimmed) && failedSrc !== trimmed;

  if (!hasValidImage) {
    return (
      <div className="flex h-full w-full flex-col items-center justify-center bg-slate-100 text-slate-400">
        <Package className={iconSize} />
        <span className="mt-1.5 text-xs font-medium text-slate-400">No Image</span>
      </div>
    );
  }

  return (
    <img
      src={trimmed}
      alt={alt}
      loading={loading}
      decoding={decoding}
      fetchPriority={fetchPriority}
      onError={() => setFailedSrc(trimmed)}
      className={className}
    />
  );
}

export default ProductImage;
