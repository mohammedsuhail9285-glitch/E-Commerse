import { Link } from 'react-router-dom';
import { AlertTriangle, Minus, Plus, Trash2 } from 'lucide-react';
import { formatINR } from '../../utils/formatCurrency';
import ProductImage from '../product/ProductImage';

export function CartItem({
  item,
  onIncrement,
  onDecrement,
  onAdjustToMax,
  onRemove,
}) {
  const product = item.product;
  const isUnavailable = item.status === 'UNAVAILABLE';
  const isOutOfStock = item.status === 'OUT_OF_STOCK';
  const isInsufficient = item.status === 'INSUFFICIENT_STOCK';
  const isUnverified = item.status === 'UNVERIFIED';

  const stock = product?.stockQuantity ?? 0;
  const productName = product?.name || `Product #${item.productId}`;
  const canDecrease = item.quantity > 1 && !isUnavailable && !isOutOfStock && !isUnverified;
  const canIncrease =
    Boolean(product) &&
    !isUnavailable &&
    !isOutOfStock &&
    !isUnverified &&
    item.quantity < stock;

  return (
    <article className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-5">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-start">
        <div className="h-24 w-24 shrink-0 overflow-hidden rounded-xl border border-slate-200 bg-slate-100 sm:h-28 sm:w-28">
          {product && !isUnavailable ? (
            <Link to={`/products/${item.productId}`} className="block h-full w-full">
              <ProductImage src={product.imageUrl} alt={productName} iconSize="h-8 w-8" />
            </Link>
          ) : (
            <ProductImage src={null} alt={productName} iconSize="h-8 w-8" />
          )}
        </div>

        <div className="min-w-0 flex-1">
          <div className="flex flex-col gap-2 sm:flex-row sm:items-start sm:justify-between">
            <div className="min-w-0">
              {product && !isUnavailable ? (
                <Link
                  to={`/products/${item.productId}`}
                  className="text-base font-semibold text-slate-900 transition hover:text-brand-600"
                >
                  {productName}
                </Link>
              ) : (
                <h3 className="text-base font-semibold text-slate-700">{productName}</h3>
              )}

              {product && (
                <p className="mt-0.5 text-xs text-slate-500">
                  {product.brand} &bull; {product.category}
                  {product.sellerName && (
                    <>
                      {' '}
                      &bull; Sold by <span className="font-medium text-slate-700">{product.sellerName}</span>
                    </>
                  )}
                </p>
              )}

              {product && (
                <div className="mt-2 flex flex-wrap items-center gap-3 text-xs">
                  <span className="font-medium text-slate-700">
                    Unit price: {formatINR(product.price)}
                  </span>
                  {stock > 0 ? (
                    <span
                      className={`rounded-full px-2 py-0.5 font-medium ${
                        stock <= 5
                          ? 'bg-amber-50 text-amber-700'
                          : 'bg-emerald-50 text-emerald-700'
                      }`}
                    >
                      {stock} in stock
                    </span>
                  ) : (
                    <span className="rounded-full bg-rose-50 px-2 py-0.5 font-medium text-rose-700">
                      Out of stock
                    </span>
                  )}
                </div>
              )}
            </div>

            <div className="text-left sm:text-right">
              <p className="text-xs font-medium uppercase tracking-wide text-slate-400">
                Subtotal
              </p>
              <p className="mt-0.5 text-lg font-bold tracking-tight text-slate-900">
                {isUnavailable || isOutOfStock ? '—' : formatINR(item.subtotal)}
              </p>
            </div>
          </div>

          {item.issue && (
            <div
              role="alert"
              className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900"
            >
              <div className="flex items-center gap-2">
                <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" />
                <span>{item.issue}</span>
              </div>
              {isInsufficient && stock > 0 && (
                <button
                  type="button"
                  onClick={() => onAdjustToMax(item.productId, stock)}
                  className="rounded-md bg-amber-100 px-2.5 py-1 font-semibold text-amber-900 transition hover:bg-amber-200"
                >
                  Adjust to {stock}
                </button>
              )}
            </div>
          )}

          <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-3">
            <div className="flex items-center gap-2">
              <span className="text-xs font-medium text-slate-500">Quantity</span>
              <div className="inline-flex items-center rounded-lg border border-slate-300 bg-white">
                <button
                  type="button"
                  onClick={() => onDecrement(item.productId)}
                  disabled={!canDecrease}
                  aria-label={`Decrease quantity of ${productName}`}
                  className="flex h-9 w-9 items-center justify-center rounded-l-lg text-slate-600 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  <Minus className="h-3.5 w-3.5" />
                </button>
                <span
                  aria-label={`Selected quantity of ${productName}`}
                  className="min-w-[2.5rem] px-2 text-center text-sm font-semibold text-slate-900"
                >
                  {item.quantity}
                </span>
                <button
                  type="button"
                  onClick={() => onIncrement(item.productId)}
                  disabled={!canIncrease}
                  aria-label={`Increase quantity of ${productName}`}
                  title={
                    product && item.quantity >= stock && stock > 0
                      ? `Maximum available stock (${stock}) reached`
                      : undefined
                  }
                  className="flex h-9 w-9 items-center justify-center rounded-r-lg text-slate-600 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  <Plus className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>

            <button
              type="button"
              onClick={() => onRemove(item.productId)}
              aria-label={`Remove ${productName} from cart`}
              className="inline-flex items-center gap-1.5 rounded-lg border border-rose-200 bg-white px-3 py-2 text-xs font-medium text-rose-600 transition hover:bg-rose-50"
            >
              <Trash2 className="h-3.5 w-3.5" />
              Remove
            </button>
          </div>
        </div>
      </div>
    </article>
  );
}

export default CartItem;
