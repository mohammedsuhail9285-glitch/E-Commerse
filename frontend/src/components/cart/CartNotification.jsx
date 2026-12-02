import { Link } from 'react-router-dom';
import { AlertCircle, CheckCircle2, Info, X } from 'lucide-react';
import { useCart } from '../../hooks/useCart';

const VARIANT_STYLES = {
  success: {
    box: 'border-emerald-200 bg-white text-slate-900',
    accent: 'text-emerald-600',
    icon: CheckCircle2,
  },
  error: {
    box: 'border-rose-200 bg-white text-slate-900',
    accent: 'text-rose-600',
    icon: AlertCircle,
  },
  info: {
    box: 'border-slate-200 bg-white text-slate-900',
    accent: 'text-brand-600',
    icon: Info,
  },
};

export function CartNotification() {
  const { notification, dismissNotification } = useCart();

  if (!notification) {
    return null;
  }

  const style = VARIANT_STYLES[notification.variant] || VARIANT_STYLES.info;
  const Icon = style.icon;

  return (
    <div
      role="status"
      aria-live="polite"
      className={`fixed right-4 top-20 z-50 w-[calc(100%-2rem)] max-w-sm rounded-xl border p-4 shadow-lg transition ${style.box}`}
    >
      <div className="flex items-start gap-3">
        <Icon className={`mt-0.5 h-5 w-5 shrink-0 ${style.accent}`} />
        <div className="min-w-0 flex-1">
          <p className="text-sm font-medium leading-snug text-slate-900">
            {notification.message}
          </p>
          {notification.showViewCart && (
            <Link
              to="/cart"
              onClick={dismissNotification}
              className="mt-1.5 inline-block text-xs font-semibold text-brand-600 transition hover:text-brand-700"
            >
              View Cart &rarr;
            </Link>
          )}
        </div>
        <button
          type="button"
          onClick={dismissNotification}
          aria-label="Close notification"
          className="rounded-md p-1 text-slate-400 transition hover:bg-slate-100 hover:text-slate-600"
        >
          <X className="h-4 w-4" />
        </button>
      </div>
    </div>
  );
}

export default CartNotification;
