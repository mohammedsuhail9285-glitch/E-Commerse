import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  CheckCircle2,
  Minus,
  PackageCheck,
  Plus,
  ShoppingCart,
  XCircle,
} from 'lucide-react';
import { getProductById, extractApiError } from '../services/productService';
import { formatINR } from '../utils/formatCurrency';
import { useCart } from '../hooks/useCart';
import ProductGallery from '../components/product/ProductGallery';
import Loading from '../components/common/Loading';
import AlertBanner from '../components/common/AlertBanner';
import ProductReviews from '../components/product/ProductReviews';

export function ProductDetails() {
  const { id } = useParams();
  const [product, setProduct] = useState(null);
  const [selectedQty, setSelectedQty] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const { addToCart, getItemQuantity } = useCart();

  const fetchDetails = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await getProductById(id, false);
      setProduct(data);
      setSelectedQty(1);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load product details.');
      setError(parsed.message);
      setProduct(null);
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    fetchDetails();
  }, [fetchDetails]);

  if (loading) {
    return <Loading label="Loading product details..." />;
  }

  if (error || !product) {
    return (
      <div className="space-y-4">
        <Link
          to="/products"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 transition hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Catalogue
        </Link>
        <AlertBanner
          variant="error"
          message={error || 'Product could not be found.'}
          action={
            <button
              type="button"
              onClick={fetchDetails}
              className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
            >
              Retry
            </button>
          }
        />
      </div>
    );
  }

  const isActive = product.active !== false;
  const stock = Number.isInteger(product.stockQuantity) ? product.stockQuantity : 0;
  const inStock = isActive && stock > 0;
  const inCartQty = getItemQuantity(product.id);
  const remainingAddable = Math.max(0, stock - inCartQty);
  const maxSelectorQty = Math.max(1, remainingAddable);
  const effectiveQty = Math.min(selectedQty, maxSelectorQty);
  const canAdd = inStock && remainingAddable > 0;

  const handleAdd = () => {
    const result = addToCart(product, effectiveQty);
    if (result.ok) {
      setSelectedQty(1);
    }
  };

  return (
    <div className="space-y-6">
      <nav aria-label="Breadcrumb" className="flex items-center gap-2 text-sm text-slate-500">
        <Link to="/products" className="transition hover:text-slate-900">
          Products
        </Link>
        <span>/</span>
        <Link
          to={`/products?category=${encodeURIComponent(product.category)}`}
          className="transition hover:text-slate-900"
        >
          {product.category}
        </Link>
        <span>/</span>
        <span className="truncate font-medium text-slate-900">{product.name}</span>
      </nav>

      <div className="grid grid-cols-1 gap-8 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm lg:grid-cols-2 lg:p-8">
        <ProductGallery product={product} />

        <div className="flex flex-col">
          <div className="flex flex-wrap items-center gap-2">
            <span className="rounded-full bg-brand-50 px-3 py-1 text-xs font-semibold uppercase tracking-wide text-brand-700">
              {product.category}
            </span>
            <span className="text-sm font-medium text-slate-500">
              Brand: <span className="text-slate-800">{product.brand}</span>
            </span>
            {product.sellerName && (
              <span className="text-sm font-medium text-slate-500">
                Sold by: <span className="font-semibold text-slate-800">{product.sellerName}</span>
              </span>
            )}
          </div>

          <h1 className="mt-3 text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            {product.name}
          </h1>

          <div className="mt-5 flex flex-wrap items-baseline gap-4 border-y border-slate-100 py-4">
            <span className="text-3xl font-bold tracking-tight text-slate-900">
              {formatINR(product.price)}
            </span>

            {inStock ? (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700 ring-1 ring-inset ring-emerald-600/20">
                <CheckCircle2 className="h-3.5 w-3.5" />
                In Stock ({stock} available)
              </span>
            ) : (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-3 py-1 text-xs font-semibold text-rose-700 ring-1 ring-inset ring-rose-600/20">
                <XCircle className="h-3.5 w-3.5" />
                Out of Stock
              </span>
            )}
          </div>

          <div className="mt-5 space-y-2">
            <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-700">
              Product Description
            </h2>
            <p className="whitespace-pre-line text-sm leading-relaxed text-slate-600">
              {product.description}
            </p>
          </div>

          <dl className="mt-6 grid grid-cols-2 gap-4 rounded-xl bg-slate-50 p-4 text-sm">
            <div>
              <dt className="text-xs font-medium text-slate-500">SKU</dt>
              <dd className="mt-0.5 font-mono font-semibold text-slate-800">{product.sku}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Availability</dt>
              <dd className="mt-0.5 inline-flex items-center gap-1 font-medium text-slate-800">
                <PackageCheck className="h-4 w-4 text-brand-600" />
                {inStock ? `${stock} units` : 'Restocking soon'}
              </dd>
            </div>
          </dl>

          <div className="mt-auto space-y-4 pt-6">
            {inCartQty > 0 && (
              <p className="text-xs font-medium text-brand-700">
                Currently in cart: {inCartQty} {inCartQty === 1 ? 'unit' : 'units'}
                {remainingAddable === 0 && inStock
                  ? ' (maximum available stock reached).'
                  : `. You can add up to ${remainingAddable} more.`}
              </p>
            )}

            <div className="flex flex-wrap items-center gap-3">
              {canAdd && (
                <div className="inline-flex items-center rounded-lg border border-slate-300 bg-white">
                  <button
                    type="button"
                    disabled={effectiveQty <= 1}
                    onClick={() => setSelectedQty((q) => Math.max(1, q - 1))}
                    aria-label="Decrease selected quantity"
                    className="flex h-10 w-10 items-center justify-center rounded-l-lg text-slate-600 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
                  >
                    <Minus className="h-4 w-4" />
                  </button>
                  <span
                    aria-label="Quantity to add"
                    className="min-w-[2.5rem] px-2 text-center text-sm font-semibold text-slate-900"
                  >
                    {effectiveQty}
                  </span>
                  <button
                    type="button"
                    disabled={effectiveQty >= remainingAddable}
                    onClick={() => setSelectedQty((q) => Math.min(remainingAddable, q + 1))}
                    aria-label="Increase selected quantity"
                    className="flex h-10 w-10 items-center justify-center rounded-r-lg text-slate-600 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
                  >
                    <Plus className="h-4 w-4" />
                  </button>
                </div>
              )}

              <button
                type="button"
                disabled={!canAdd}
                onClick={handleAdd}
                className="inline-flex flex-1 items-center justify-center gap-2 rounded-lg bg-brand-600 px-5 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:bg-slate-200 disabled:text-slate-500 disabled:shadow-none sm:flex-none"
              >
                <ShoppingCart className="h-4 w-4" />
                {!inStock
                  ? 'Out of Stock'
                  : remainingAddable === 0
                    ? 'Max Stock in Cart'
                    : 'Add to Cart'}
              </button>

              {inCartQty > 0 && (
                <Link
                  to="/cart"
                  className="inline-flex items-center justify-center rounded-lg border border-brand-200 bg-brand-50 px-4 py-2.5 text-sm font-semibold text-brand-700 transition hover:bg-brand-100"
                >
                  View Cart
                </Link>
              )}
            </div>

            <div>
              <Link
                to="/products"
                className="inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-50"
              >
                <ArrowLeft className="h-4 w-4" />
                Continue Browsing
              </Link>
            </div>
            <ProductReviews
              productId={product.id}
              productName={product.name}
              averageRating={product.averageRating || 0}
              reviewCount={product.reviewCount || 0}
            />
          </div>
        </div>
      </div>
    </div>
  );
}

export default ProductDetails;
