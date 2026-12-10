import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  Calendar,
  LogOut,
  Mail,
  Package,
  Phone,
  RefreshCw,
  ShieldCheck,
  User,
} from 'lucide-react';
import { useAuth } from '../hooks/useAuth';
import { extractApiError, fetchMyOrders } from '../services/authService';
import { formatPaymentMethodLabel, isOrderPaid, PAYMENT_METHODS } from '../services/orderService';
import { formatINR } from '../utils/formatCurrency';
import AlertBanner from '../components/common/AlertBanner';
import Loading from '../components/common/Loading';

const DATE_FORMATTER = new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium',
  timeStyle: 'short',
});

export function Account() {
  const navigate = useNavigate();
  const { user, isAdmin, isSeller = false, logout } = useAuth();

  const [orders, setOrders] = useState([]);
  const [loadingOrders, setLoadingOrders] = useState(true);
  const [ordersError, setOrdersError] = useState('');
  const [loggingOut, setLoggingOut] = useState(false);

  const loadOrders = useCallback(async () => {
    setLoadingOrders(true);
    setOrdersError('');
    try {
      const data = await fetchMyOrders();
      setOrders(Array.isArray(data) ? data : []);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load your order history right now.');
      setOrdersError(parsed.message);
    } finally {
      setLoadingOrders(false);
    }
  }, []);

  useEffect(() => {
    loadOrders();
  }, [loadOrders]);

  const handleLogout = async () => {
    setLoggingOut(true);
    await logout();
    navigate('/login', {
      replace: true,
      state: { notice: 'You have been signed out successfully.' },
    });
  };

  if (!user) {
    return <Loading label="Loading account..." />;
  }

  const memberSince = user.createdAt
    ? new Intl.DateTimeFormat('en-IN', { dateStyle: 'medium' }).format(new Date(user.createdAt))
    : 'Recently joined';

  return (
    <div className="space-y-8">
      <section className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-start gap-4">
          <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-brand-600">
            <User className="h-6 w-6" />
          </div>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {user.fullName}
              </h1>
              <span
                className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                  isAdmin
                    ? 'bg-indigo-50 text-indigo-700 ring-1 ring-inset ring-indigo-600/20'
                    : isSeller
                    ? 'bg-sky-50 text-sky-700 ring-1 ring-inset ring-sky-600/20'
                    : 'bg-emerald-50 text-emerald-700 ring-1 ring-inset ring-emerald-600/20'
                }`}
              >
                <ShieldCheck className="h-3.5 w-3.5" />
                {user.role}
              </span>
            </div>
            <p className="mt-1 text-sm text-slate-600">{user.email}</p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {isAdmin && (
            <>
              <Link
                to="/admin/dashboard"
                className="inline-flex items-center gap-1.5 rounded-lg bg-brand-600 px-4 py-2 text-xs font-semibold text-white transition hover:bg-brand-700"
              >
                Admin Dashboard
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
              <Link
                to="/admin/orders"
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50"
              >
                Manage Orders
              </Link>
              <Link
                to="/admin/products"
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50"
              >
                Manage Products
              </Link>
              <Link
                to="/admin/sellers"
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50"
              >
                Manage Sellers
              </Link>
            </>
          )}
          {isSeller && (
            <Link
              to="/seller/dashboard"
              className="inline-flex items-center gap-1.5 rounded-lg bg-brand-600 px-4 py-2 text-xs font-semibold text-white transition hover:bg-brand-700"
            >
              Seller Portal
              <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          )}
          <button
            type="button"
            onClick={handleLogout}
            disabled={loggingOut}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:opacity-60"
          >
            <LogOut className="h-3.5 w-3.5" />
            {loggingOut ? 'Signing Out...' : 'Sign Out'}
          </button>
        </div>
      </section>

      <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
        <aside className="lg:col-span-4">
          <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-base font-bold text-slate-900">Profile Details</h2>
            <dl className="mt-4 space-y-4 text-sm">
              <div className="flex items-start gap-3">
                <User className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-xs text-slate-400">Full Name</dt>
                  <dd className="font-medium text-slate-900">{user.fullName}</dd>
                </div>
              </div>
              <div className="flex items-start gap-3">
                <Mail className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-xs text-slate-400">Email</dt>
                  <dd className="font-medium text-slate-900">{user.email}</dd>
                </div>
              </div>
              <div className="flex items-start gap-3">
                <Phone className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-xs text-slate-400">Phone</dt>
                  <dd className="font-medium text-slate-900">
                    {user.phone || <span className="text-slate-400">Not provided</span>}
                  </dd>
                </div>
              </div>
              <div className="flex items-start gap-3">
                <Calendar className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                <div>
                  <dt className="text-xs text-slate-400">Member Since</dt>
                  <dd className="font-medium text-slate-900">{memberSince}</dd>
                </div>
              </div>
            </dl>

            <div className="mt-6 border-t border-slate-100 pt-4">
              <p className="text-xs text-slate-500">
                Placed an order earlier as a guest? Look it up using your order number and checkout email.
              </p>
              <Link
                to="/orders/lookup"
                className="mt-2 inline-flex items-center gap-1 text-xs font-semibold text-brand-600 transition hover:text-brand-700"
              >
                Open Guest Order Lookup
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>
          </div>
        </aside>

        <section className="space-y-4 lg:col-span-8" aria-label="Order history">
          <div className="flex items-center justify-between">
            <h2 className="flex items-center gap-2 text-lg font-bold text-slate-900">
              <Package className="h-5 w-5 text-brand-600" />
              My Order History
            </h2>
            <button
              type="button"
              onClick={loadOrders}
              disabled={loadingOrders}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:opacity-60"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loadingOrders ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>

          {ordersError && (
            <AlertBanner
              variant="error"
              message={ordersError}
              action={
                <button
                  type="button"
                  onClick={loadOrders}
                  className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
                >
                  Retry
                </button>
              }
            />
          )}

          {loadingOrders ? (
            <Loading label="Loading your order history..." />
          ) : orders.length === 0 ? (
            <div className="rounded-xl border border-slate-200 bg-white p-8 text-center shadow-sm">
              <Package className="mx-auto h-10 w-10 text-slate-300" />
              <h3 className="mt-3 text-base font-semibold text-slate-900">No orders yet</h3>
              <p className="mt-1 text-sm text-slate-500">
                Orders you place while signed in will appear here with full item and shipping details.
              </p>
              <Link
                to="/products"
                className="mt-5 inline-flex items-center gap-2 rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white transition hover:bg-brand-700"
              >
                Browse Catalogue
              </Link>
            </div>
          ) : (
            <div className="space-y-3">
              {orders.map((order) => {
                const isCod = (order.paymentMethod || PAYMENT_METHODS.COD) === PAYMENT_METHODS.COD;
                const isPaid = isOrderPaid(order);
                const isCancelled = order.status === 'CANCELLED' || order.paymentStatus === 'CANCELLED';
                const isFailed = order.paymentStatus === 'FAILED';
                const badgeClass = isPaid
                  ? 'bg-emerald-50 text-emerald-700 ring-emerald-600/20'
                  : isCancelled
                    ? 'bg-slate-100 text-slate-700 ring-slate-500/20'
                    : isFailed
                      ? 'bg-rose-50 text-rose-700 ring-rose-600/20'
                      : 'bg-amber-50 text-amber-800 ring-amber-600/20';
                return (
                  <div
                    key={order.id}
                    className="flex flex-col gap-4 rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300 sm:flex-row sm:items-center sm:justify-between"
                  >
                    <div>
                      <div className="flex flex-wrap items-center gap-2.5">
                        <span className="font-mono text-sm font-bold text-slate-900">
                          {order.orderNumber}
                        </span>
                        <span className="inline-flex items-center rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700 ring-1 ring-inset ring-slate-500/20">
                          {formatPaymentMethodLabel(order.paymentMethod)}
                        </span>
                        <span className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${badgeClass}`}>
                          {order.status} &bull; {(order.paymentStatus || (isCod ? 'UNPAID' : 'PENDING'))
                            .toLowerCase().replaceAll('_', ' ').replace(/\b\w/g, (letter) => letter.toUpperCase())}
                        </span>
                      </div>
                      <p className="mt-1 text-xs text-slate-500">
                        Placed {order.createdAt ? DATE_FORMATTER.format(new Date(order.createdAt)) : 'recently'} &bull;{' '}
                        {order.totalUnits} {order.totalUnits === 1 ? 'unit' : 'units'}
                        {order.sellerOrderCount > 1 && ` • ${order.sellerOrderCount} seller shipments`}
                      </p>
                      {order.fulfillmentSummary && order.sellerOrderCount > 1 && (
                        <p className="mt-1 text-xs font-medium text-indigo-700">
                          {order.fulfillmentSummary}
                        </p>
                      )}
                    </div>

                    <div className="flex items-center justify-between gap-4 sm:justify-end">
                      <div className="text-left sm:text-right">
                        <p className="text-xs text-slate-400">Original checkout total</p>
                        <p className="text-base font-bold text-slate-900">
                          {formatINR(order.totalAmount)}
                        </p>
                      </div>
                      <Link
                        to={`/order-confirmation/${encodeURIComponent(order.orderNumber)}`}
                        state={{ customerEmail: user.email, fromAccount: true }}
                        className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50"
                      >
                        View Details
                        <ArrowRight className="h-3.5 w-3.5" />
                      </Link>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

export default Account;
