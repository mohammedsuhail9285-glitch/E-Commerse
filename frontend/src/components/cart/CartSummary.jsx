import { Link } from 'react-router-dom';
import { ArrowLeft, Info } from 'lucide-react';
import { formatINR } from '../../utils/formatCurrency';

export function CartSummary({
  totalUnits,
  availableUnits,
  subtotal,
  total,
  hasStockIssues,
}) {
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

      <div className="mt-4 flex items-baseline justify-between">
        <span className="text-base font-semibold text-slate-900">Total</span>
        <span className="text-2xl font-bold tracking-tight text-slate-900">
          {formatINR(total)}
        </span>
      </div>

      {hasStockIssues && (
        <p className="mt-3 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900">
          One or more items in your cart need attention. Adjust quantities or remove unavailable items above.
        </p>
      )}

      <div className="mt-5 flex items-start gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2.5 text-xs text-slate-600">
        <Info className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
        <span>
          Checkout and payment processing will be introduced in upcoming phases.
        </span>
      </div>

      <div className="mt-5">
        <Link
          to="/products"
          className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700"
        >
          <ArrowLeft className="h-4 w-4" />
          Continue Shopping
        </Link>
      </div>
    </aside>
  );
}

export default CartSummary;
