import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, ArrowRight } from 'lucide-react';
import { formatINR } from '../../utils/formatCurrency';

export function CartSummary({
  totalUnits,
  availableUnits,
  subtotal,
  total,
  hasStockIssues,
  syncError = '',
  sellerGroups = [],
}) {
  const navigate = useNavigate();
  const canProceedToCheckout = availableUnits > 0 && !hasStockIssues && !syncError;

  return (
    <aside
      aria-label="Cart summary"
      className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:sticky lg:top-24"
    >
      <h2 className="text-lg font-bold text-slate-900">Order Summary</h2>

      <dl className="mt-5 space-y-3 border-b border-slate-200 pb-4 text-sm">
        <div className="flex items-center justify-between text-slate-600">
          <dt>
            Items ({totalUnits} {totalUnits === 1 ? 'unit' : 'units'})
          </dt>
          <dd className="font-medium text-slate-900">{formatINR(subtotal)}</dd>
        </div>

        {hasStockIssues && availableUnits !== totalUnits && (
          <div className="flex items-center justify-between text-xs text-amber-700">
            <dt>Available units included</dt>
            <dd className="font-semibold">{availableUnits}</dd>
          </div>
        )}
      </dl>

      {sellerGroups.length > 1 && (
        <div className="mt-4 space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs">
          <p className="font-semibold text-slate-800">
            Split Fulfilment Preview ({sellerGroups.length} sellers)
          </p>
          <p className="text-slate-600">
            Items from multiple sellers are shipped separately by each seller under one checkout.
          </p>
          <ul className="space-y-1 pt-1">
            {sellerGroups.map((group) => (
              <li key={group.sellerKey} className="flex items-center justify-between text-slate-700">
                <span className="truncate pr-2 font-medium">{group.sellerName}</span>
                <span className="shrink-0 font-semibold text-slate-900">
                  {formatINR(group.subtotal)}
                </span>
              </li>
            ))}
          </ul>
        </div>
      )}

      <div className="mt-4 flex items-baseline justify-between">
        <span className="text-base font-semibold text-slate-900">Order Total</span>
        <span className="text-2xl font-bold tracking-tight text-slate-900">
          {formatINR(total)}
        </span>
      </div>

      {hasStockIssues && (
        <p className="mt-3 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
          Resolve unavailable or insufficient-stock items above before proceeding to checkout.
        </p>
      )}

      <div className="mt-5 space-y-3">
        <button
          type="button"
          disabled={!canProceedToCheckout}
          onClick={() => navigate('/checkout')}
          className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:bg-slate-200 disabled:text-slate-500 disabled:shadow-none"
        >
          Proceed to Checkout
          <ArrowRight className="h-4 w-4" />
        </button>

        <Link
          to="/products"
          className="inline-flex w-full items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50"
        >
          <ArrowLeft className="h-4 w-4" />
          Continue Shopping
        </Link>
      </div>
    </aside>
  );
}

export default CartSummary;
