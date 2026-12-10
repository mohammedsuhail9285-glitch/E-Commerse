import { useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { RefreshCw, Trash2 } from 'lucide-react';
import { useCart } from '../hooks/useCart';
import { groupItemsBySeller } from '../services/sellerOrderService';
import CartItem from '../components/cart/CartItem';
import CartSummary from '../components/cart/CartSummary';
import CartEmptyState from '../components/cart/CartEmptyState';
import Loading from '../components/common/Loading';
import AlertBanner from '../components/common/AlertBanner';
import ConfirmDialog from '../components/common/ConfirmDialog';

export function Cart() {
  const location = useLocation();
  const {
    items,
    totalItems,
    availableUnits,
    subtotal,
    total,
    hasStockIssues,
    loading,
    syncError,
    refreshCart,
    incrementQuantity,
    decrementQuantity,
    updateQuantity,
    removeItem,
    clearCart,
  } = useCart();

  const [confirmClearOpen, setConfirmClearOpen] = useState(false);
  const [dismissedNotice, setDismissedNotice] = useState('');
  const rawNotice = location.state?.notice || '';
  const notice = rawNotice && rawNotice !== dismissedNotice ? rawNotice : '';

  useEffect(() => {
    refreshCart();
  }, [refreshCart]);

  if ((loading || items.length > 0) && items.length > 0 && items.every((item) => item.status === 'LOADING')) {
    return <Loading label="Verifying cart availability and prices..." />;
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 border-b border-slate-200 pb-6 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            Shopping Cart
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            {items.length === 0
              ? 'Review items before proceeding.'
              : `${totalItems} ${totalItems === 1 ? 'unit' : 'units'} across ${items.length} ${
                  items.length === 1 ? 'product' : 'products'
                }`}
          </p>
        </div>

        {items.length > 0 && (
          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={() => refreshCart(undefined, { force: true })}
              disabled={loading}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:opacity-60"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              {loading ? 'Refreshing...' : 'Refresh Stock'}
            </button>
            <button
              type="button"
              onClick={() => setConfirmClearOpen(true)}
              className="inline-flex items-center gap-1.5 rounded-lg border border-rose-200 bg-white px-3.5 py-2 text-xs font-semibold text-rose-600 transition hover:bg-rose-50"
            >
              <Trash2 className="h-3.5 w-3.5" />
              Clear Cart
            </button>
          </div>
        )}
      </div>

      {notice && (
        <AlertBanner
          variant="info"
          message={notice}
          onDismiss={() => setDismissedNotice(rawNotice)}
        />
      )}

      {syncError && (
        <AlertBanner
          variant="error"
          message={syncError}
          action={
            <button
              type="button"
              onClick={() => refreshCart(undefined, { force: true })}
              className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
            >
              Retry
            </button>
          }
        />
      )}

      {items.length === 0 ? (
        <CartEmptyState />
      ) : (
        <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
          <section className="space-y-4 lg:col-span-8" aria-label="Cart items">
            {items.map((item) => (
              <CartItem
                key={item.productId}
                item={item}
                onIncrement={incrementQuantity}
                onDecrement={decrementQuantity}
                onAdjustToMax={(productId, maxStock) => updateQuantity(productId, maxStock)}
                onRemove={removeItem}
              />
            ))}
          </section>

          <div className="lg:col-span-4">
            <CartSummary
              totalUnits={totalItems}
              availableUnits={availableUnits}
              subtotal={subtotal}
              total={total}
              hasStockIssues={hasStockIssues}
              syncError={syncError}
              sellerGroups={groupItemsBySeller(items)}
            />
          </div>
        </div>
      )}

      <ConfirmDialog
        open={confirmClearOpen}
        title="Clear Shopping Cart"
        message="Are you sure you want to remove all items from your shopping cart?"
        confirmLabel="Clear Cart"
        loadingLabel="Clearing..."
        onConfirm={() => {
          clearCart();
          setConfirmClearOpen(false);
        }}
        onCancel={() => setConfirmClearOpen(false)}
      />
    </div>
  );
}

export default Cart;
