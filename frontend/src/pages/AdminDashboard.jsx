import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  Banknote,
  CheckCircle2,
  Clock,
  CreditCard,
  IndianRupee,
  Package,
  RefreshCw,
  ShoppingBag,
  Users,
} from 'lucide-react';
import {
  extractApiError,
  fetchAdminDashboardStats,
  fetchAdminOrders,
  formatAdminDate,
} from '../services/adminService';
import { formatPaymentMethodLabel } from '../services/orderService';
import { formatINR } from '../utils/formatCurrency';
import { useAuth } from '../hooks/useAuth';
import AdminNav from '../components/admin/AdminNav';
import AdminChangePasswordSection from '../components/admin/AdminChangePasswordSection';
import { OrderStatusBadge, PaymentStatusBadge } from '../components/admin/OrderStatusBadge';
import Loading from '../components/common/Loading';
import AlertBanner from '../components/common/AlertBanner';
import EmptyState from '../components/common/EmptyState';

const STATUS_SUMMARY_KEYS = [
  { key: 'placedOrders', status: 'PLACED', label: 'Placed (COD)', barClass: 'bg-sky-500' },
  {
    key: 'pendingPaymentOrders',
    status: 'PENDING_PAYMENT',
    label: 'Pending Payment',
    barClass: 'bg-amber-500',
  },
  { key: 'confirmedOrders', status: 'CONFIRMED', label: 'Confirmed', barClass: 'bg-indigo-600' },
  { key: 'processingOrders', status: 'PROCESSING', label: 'Processing', barClass: 'bg-violet-500' },
  { key: 'shippedOrders', status: 'SHIPPED', label: 'Shipped', barClass: 'bg-blue-600' },
  { key: 'deliveredOrders', status: 'DELIVERED', label: 'Delivered', barClass: 'bg-emerald-600' },
  { key: 'cancelledOrders', status: 'CANCELLED', label: 'Cancelled', barClass: 'bg-slate-400' },
];

export function AdminDashboardView({
  stats,
  recentOrders = [],
  loading = false,
  error = '',
  onRefresh,
  onPasswordChanged,
}) {
  const safeStats = stats || {
    totalOrders: 0,
    totalRevenue: 0,
    totalCustomers: 0,
    totalProducts: 0,
    activeProducts: 0,
    pendingOrders: 0,
    pendingPaymentOrders: 0,
    placedOrders: 0,
    confirmedOrders: 0,
    processingOrders: 0,
    shippedOrders: 0,
    deliveredOrders: 0,
    cancelledOrders: 0,
    codOrders: 0,
    razorpayOrders: 0,
    paidOrders: 0,
    unpaidOrders: 0,
    partiallyPaidOrders: 0,
  };

  const statCards = [
    {
      label: 'Total Orders',
      value: String(safeStats.totalOrders ?? 0),
      hint: `${safeStats.confirmedOrders ?? 0} confirmed · ${safeStats.shippedOrders ?? 0} shipped`,
      icon: ShoppingBag,
      iconClass: 'bg-brand-50 text-brand-600',
    },
    {
      label: 'Total Revenue',
      value: formatINR(safeStats.totalRevenue ?? 0),
      hint: `${safeStats.paidOrders ?? 0} fully paid · ${safeStats.partiallyPaidOrders ?? 0} partially paid; collected COD included`,
      icon: IndianRupee,
      iconClass: 'bg-emerald-50 text-emerald-600',
    },
    {
      label: 'Total Customers',
      value: String(safeStats.totalCustomers ?? 0),
      hint: 'Registered customer accounts',
      icon: Users,
      iconClass: 'bg-indigo-50 text-indigo-600',
    },
    {
      label: 'Total Products',
      value: String(safeStats.totalProducts ?? 0),
      hint: `${safeStats.activeProducts ?? 0} active in catalogue`,
      icon: Package,
      iconClass: 'bg-violet-50 text-violet-600',
    },
    {
      label: 'Pending Orders',
      value: String(safeStats.pendingOrders ?? 0),
      hint: `${safeStats.placedOrders ?? 0} placed · ${safeStats.pendingPaymentOrders ?? 0} awaiting payment`,
      icon: Clock,
      iconClass: 'bg-amber-50 text-amber-700',
    },
    {
      label: 'Delivered Orders',
      value: String(safeStats.deliveredOrders ?? 0),
      hint: `${safeStats.cancelledOrders ?? 0} cancelled total`,
      icon: CheckCircle2,
      iconClass: 'bg-emerald-50 text-emerald-700',
    },
  ];

  const totalOrderDenominator = Math.max(Number(safeStats.totalOrders || 0), 1);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            Admin Dashboard
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Monitor store metrics, verified revenue, payment methods, and customer order activity.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          {onRefresh && (
            <button
              type="button"
              onClick={onRefresh}
              disabled={loading}
              className="inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 shadow-sm transition hover:bg-slate-50 disabled:opacity-60"
            >
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
              <span>Refresh</span>
            </button>
          )}
          <Link
            to="/admin/orders"
            className="inline-flex items-center gap-2 rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700"
          >
            <span>Manage Orders</span>
            <ArrowRight className="h-4 w-4" />
          </Link>
        </div>
      </div>

      <AdminNav />

      {error && (
        <AlertBanner
          variant="error"
          message={error}
          action={
            onRefresh && (
              <button
                type="button"
                onClick={onRefresh}
                className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
              >
                Retry
              </button>
            )
          }
        />
      )}

      {loading && !stats ? (
        <Loading label="Loading store statistics and recent orders..." />
      ) : (
        <>
          <section
            aria-label="Store statistics overview"
            className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3"
          >
            {statCards.map((card) => {
              const Icon = card.icon;
              return (
                <article
                  key={card.label}
                  className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
                >
                  <div className="flex items-start justify-between gap-4">
                    <div className="min-w-0">
                      <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                        {card.label}
                      </p>
                      <p className="mt-2 truncate text-2xl font-bold tracking-tight text-slate-900">
                        {card.value}
                      </p>
                      <p className="mt-1 text-xs text-slate-500">{card.hint}</p>
                    </div>
                    <div
                      className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-xl ${card.iconClass}`}
                    >
                      <Icon className="h-5 w-5" />
                    </div>
                  </div>
                </article>
              );
            })}
          </section>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            <section
              aria-label="Order status summary"
              className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:col-span-5"
            >
              <div className="flex items-center justify-between border-b border-slate-100 pb-4">
                <div>
                  <h2 className="text-base font-bold text-slate-900">Order Status Summary</h2>
                  <p className="text-xs text-slate-500">Live distribution across lifecycle stages</p>
                </div>
                <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700">
                  {safeStats.totalOrders} total
                </span>
              </div>

              <div className="mt-4 space-y-3">
                {STATUS_SUMMARY_KEYS.map(({ key, status, label, barClass }) => {
                  const count = Number(safeStats[key] ?? 0);
                  const pct =
                    safeStats.totalOrders > 0
                      ? Math.round((count / totalOrderDenominator) * 100)
                      : 0;
                  return (
                    <Link
                      key={status}
                      to={`/admin/orders?status=${encodeURIComponent(status)}`}
                      className="block rounded-lg p-1.5 transition hover:bg-slate-50"
                    >
                      <div className="flex items-center justify-between text-xs font-medium text-slate-700">
                        <span>{label}</span>
                        <span className="font-semibold text-slate-900">
                          {count} ({pct}%)
                        </span>
                      </div>
                      <div className="mt-1.5 h-2 w-full overflow-hidden rounded-full bg-slate-100">
                        <div
                          className={`h-full rounded-full ${barClass}`}
                          style={{ width: `${pct}%` }}
                        />
                      </div>
                    </Link>
                  );
                })}
              </div>

              <div className="mt-5 grid grid-cols-2 gap-3 border-t border-slate-100 pt-4">
                <Link
                  to="/admin/orders?paymentMethod=COD"
                  className="flex items-center gap-2.5 rounded-lg border border-slate-200 bg-slate-50/70 p-3 transition hover:border-slate-300"
                >
                  <Banknote className="h-4 w-4 shrink-0 text-emerald-700" />
                  <div>
                    <p className="text-[11px] font-medium text-slate-500">COD Orders</p>
                    <p className="text-sm font-bold text-slate-900">{safeStats.codOrders ?? 0}</p>
                  </div>
                </Link>
                <Link
                  to="/admin/orders?paymentMethod=RAZORPAY"
                  className="flex items-center gap-2.5 rounded-lg border border-slate-200 bg-slate-50/70 p-3 transition hover:border-slate-300"
                >
                  <CreditCard className="h-4 w-4 shrink-0 text-brand-600" />
                  <div>
                    <p className="text-[11px] font-medium text-slate-500">Razorpay Orders</p>
                    <p className="text-sm font-bold text-slate-900">
                      {safeStats.razorpayOrders ?? 0}
                    </p>
                  </div>
                </Link>
              </div>
            </section>

            <section
              aria-label="Recent orders"
              className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:col-span-7"
            >
              <div className="flex items-center justify-between border-b border-slate-100 pb-4">
                <div>
                  <h2 className="text-base font-bold text-slate-900">Recent Orders</h2>
                  <p className="text-xs text-slate-500">Latest customer orders across COD and Razorpay</p>
                </div>
                <Link
                  to="/admin/orders"
                  className="inline-flex items-center gap-1 text-xs font-semibold text-brand-600 transition hover:text-brand-700"
                >
                  <span>View All Orders</span>
                  <ArrowRight className="h-3.5 w-3.5" />
                </Link>
              </div>

              {recentOrders.length === 0 ? (
                <div className="mt-4">
                  <EmptyState
                    title="No orders recorded yet"
                    description="Customer orders placed through Cash on Delivery or Razorpay will appear here automatically."
                  />
                </div>
              ) : (
                <>
                  <div className="mt-4 hidden overflow-x-auto md:block">
                    <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                      <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                        <tr>
                          <th className="px-3 py-2.5">Order</th>
                          <th className="px-3 py-2.5">Customer Email</th>
                          <th className="px-3 py-2.5">Date</th>
                          <th className="px-3 py-2.5">Checkout Total</th>
                          <th className="px-3 py-2.5">Payment</th>
                          <th className="px-3 py-2.5">Status</th>
                          <th className="px-3 py-2.5 text-right">Action</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100">
                        {recentOrders.map((order) => (
                          <tr key={order.id || order.orderNumber} className="hover:bg-slate-50/70">
                            <td className="whitespace-nowrap px-3 py-3 font-mono text-xs font-bold text-slate-900">
                              {order.orderNumber}
                            </td>
                            <td className="max-w-[160px] truncate px-3 py-3 text-xs text-slate-600">
                              {order.customerEmail}
                            </td>
                            <td className="whitespace-nowrap px-3 py-3 text-xs text-slate-500">
                              {formatAdminDate(order.createdAt)}
                            </td>
                            <td className="whitespace-nowrap px-3 py-3 text-xs font-semibold text-slate-900">
                              {formatINR(order.totalAmount)}
                            </td>
                            <td className="px-3 py-3">
                              <div className="flex flex-col gap-1">
                                <span className="text-[11px] font-medium text-slate-600">
                                  {formatPaymentMethodLabel(order.paymentMethod)}
                                </span>
                                <PaymentStatusBadge paymentStatus={order.paymentStatus} />
                              </div>
                            </td>
                            <td className="px-3 py-3">
                              <OrderStatusBadge status={order.status} />
                            </td>
                            <td className="whitespace-nowrap px-3 py-3 text-right">
                              <Link
                                to={`/admin/orders/${encodeURIComponent(order.orderNumber)}`}
                                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-100"
                              >
                                View Details
                              </Link>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>

                  <div className="mt-4 space-y-3 md:hidden">
                    {recentOrders.map((order) => (
                      <div
                        key={order.id || order.orderNumber}
                        className="rounded-lg border border-slate-200 p-3.5"
                      >
                        <div className="flex items-start justify-between gap-2">
                          <div>
                            <p className="font-mono text-xs font-bold text-slate-900">
                              {order.orderNumber}
                            </p>
                            <p className="mt-0.5 text-xs text-slate-600">{order.customerEmail}</p>
                          </div>
                          <p className="mt-2 text-[11px] text-slate-400">Checkout total</p>
                          <span className="text-sm font-bold text-slate-900">
                            {formatINR(order.totalAmount)}
                          </span>
                        </div>
                        <div className="mt-2.5 flex flex-wrap items-center gap-2">
                          <OrderStatusBadge status={order.status} />
                          <PaymentStatusBadge paymentStatus={order.paymentStatus} />
                          <span className="text-xs text-slate-500">
                            {formatPaymentMethodLabel(order.paymentMethod)}
                          </span>
                        </div>
                        <div className="mt-3 flex items-center justify-between border-t border-slate-100 pt-2.5 text-xs text-slate-500">
                          <span>{formatAdminDate(order.createdAt)}</span>
                          <Link
                            to={`/admin/orders/${encodeURIComponent(order.orderNumber)}`}
                            className="font-semibold text-brand-600 hover:text-brand-700"
                          >
                            View Details &rarr;
                          </Link>
                        </div>
                      </div>
                    ))}
                  </div>
                </>
              )}
            </section>
          </div>
        </>
      )}

      <AdminChangePasswordSection onPasswordChanged={onPasswordChanged} />
    </div>
  );
}

export function AdminDashboard() {
  const navigate = useNavigate();
  const { invalidateLocalSession } = useAuth();
  const [stats, setStats] = useState(null);
  const [recentOrders, setRecentOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [statsData, ordersPage] = await Promise.all([
        fetchAdminDashboardStats(),
        fetchAdminOrders({ page: 0, size: 5, sortDir: 'desc' }),
      ]);
      setStats(statsData);
      setRecentOrders(Array.isArray(ordersPage?.content) ? ordersPage.content : []);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load admin dashboard data.');
      setError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const handlePasswordChanged = useCallback(
    (result) => {
      const notice =
        result?.message ||
        'Password changed successfully. Please sign in again with your new password.';
      invalidateLocalSession();
      navigate('/login', {
        replace: true,
        state: {
          notice,
          noticeVariant: 'success',
          from: '/admin/dashboard',
        },
      });
    },
    [invalidateLocalSession, navigate]
  );

  return (
    <AdminDashboardView
      stats={stats}
      recentOrders={recentOrders}
      loading={loading}
      error={error}
      onRefresh={loadDashboard}
      onPasswordChanged={handlePasswordChanged}
    />
  );
}

export default AdminDashboard;
