import { Link } from 'react-router-dom';
import { ShoppingCart } from 'lucide-react';
import { Star } from 'lucide-react';
import { formatINR } from '../../utils/formatCurrency';
import { optimizeCloudinaryUrl, resolvePrimaryImageUrl } from '../../utils/productImages';
import { useCart } from '../../hooks/useCart';
import ProductImage from './ProductImage';

function getStockStatus(stockQuantity) {
  if (stockQuantity <= 0) {
    return {
      label: 'Out of Stock',
      classes: 'bg-rose-50 text-rose-700 ring-rose-600/20',
    };
  }
  if (stockQuantity <= 5) {
    return {
      label: `Only ${stockQuantity} left`,
      classes: 'bg-amber-50 text-amber-700 ring-amber-600/20',
    };
  }
  return {
    label: 'In Stock',
    classes: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  };
}

export function ProductCard({ product }) {
  const { addToCart, getItemQuantity } = useCart();
  const stock = getStockStatus(product.stockQuantity);
  const inCartQty = getItemQuantity(product.id);
  const isAvailable = product.active !== false && product.stockQuantity > 0;
  const reachedMaxStock = isAvailable && inCartQty >= product.stockQuantity;
  const disableAdd = !isAvailable || reachedMaxStock;

  let buttonLabel = 'Add to Cart';
  if (!isAvailable) {
    buttonLabel = 'Out of Stock';
  } else if (reachedMaxStock) {
    buttonLabel = 'Max in Cart';
  }

  return (
    <article className="group flex h-full flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm transition duration-200 hover:-translate-y-0.5 hover:border-slate-300 hover:shadow-md">
      <Link
        to={`/products/${product.id}`}
        className="block aspect-[4/3] w-full overflow-hidden bg-slate-100"
      >
        <ProductImage
          src={optimizeCloudinaryUrl(resolvePrimaryImageUrl(product), 600)}
          alt={product.name}
          className="h-full w-full object-cover transition duration-300 group-hover:scale-105"
        />
      </Link>

      <div className="flex flex-1 flex-col p-4">
        <div className="flex items-center justify-between gap-2">
          <span className="truncate text-xs font-semibold uppercase tracking-wider text-brand-600">
            {product.category}
          </span>
          <span
            className={`inline-flex shrink-0 items-center rounded-full px-2 py-0.5 text-[11px] font-medium ring-1 ring-inset ${stock.classes}`}
          >
            {stock.label}
          </span>
        </div>

        <Link to={`/products/${product.id}`} className="mt-2 block">
          <h3 className="line-clamp-2 min-h-[2.75rem] text-base font-semibold leading-snug text-slate-900 transition group-hover:text-brand-600">
            {product.name}
          </h3>
        </Link>

        <div className="mt-1 flex items-center justify-between gap-2 text-xs text-slate-500">
          <span className="truncate">
            {product.brand}
            {product.sellerName ? ` • ${product.sellerName}` : ''}
          </span>
          {inCartQty > 0 && (
            <span className="shrink-0 font-medium text-brand-600">
              In cart: {inCartQty}
            </span>
          )}
        </div>
        {Number(product.reviewCount) > 0 && (
          <div className="mt-2 inline-flex items-center gap-1 text-xs font-medium text-amber-600">
            <Star className="h-3.5 w-3.5 fill-current" />
            <span>{Number(product.averageRating).toFixed(1)}</span>
            <span className="text-slate-500">({product.reviewCount})</span>
          </div>
        )}

        <div className="mt-auto space-y-3 border-t border-slate-100 pt-4">
          <div className="flex items-baseline justify-between">
            <span className="text-lg font-bold tracking-tight text-slate-900">
              {formatINR(product.price)}
            </span>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={disableAdd}
              onClick={() => addToCart(product, 1)}
              aria-label={`Add ${product.name} to cart`}
              className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg bg-brand-600 px-3 py-2 text-xs font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:bg-slate-200 disabled:text-slate-500 disabled:shadow-none"
            >
              <ShoppingCart className="h-3.5 w-3.5" />
              {buttonLabel}
            </button>
            <Link
              to={`/products/${product.id}`}
              className="inline-flex items-center justify-center rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 transition hover:border-slate-300 hover:bg-slate-50"
            >
              View Details
            </Link>
          </div>
        </div>
      </div>
    </article>
  );
}

export default ProductCard;
