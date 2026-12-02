import { Link } from 'react-router-dom';
import { formatINR } from '../../utils/formatCurrency';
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
  const stock = getStockStatus(product.stockQuantity);

  return (
    <article className="group flex h-full flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm transition duration-200 hover:-translate-y-0.5 hover:border-slate-300 hover:shadow-md">
      <Link
        to={`/products/${product.id}`}
        className="block aspect-[4/3] w-full overflow-hidden bg-slate-100"
      >
        <ProductImage
          src={product.imageUrl}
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

        <p className="mt-1 text-xs text-slate-500">{product.brand}</p>

        <div className="mt-auto flex items-center justify-between border-t border-slate-100 pt-4">
          <span className="text-lg font-bold tracking-tight text-slate-900">
            {formatINR(product.price)}
          </span>
          <Link
            to={`/products/${product.id}`}
            className="inline-flex items-center rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-semibold text-slate-700 transition hover:border-brand-600 hover:bg-brand-600 hover:text-white"
          >
            View Details
          </Link>
        </div>
      </div>
    </article>
  );
}

export default ProductCard;
