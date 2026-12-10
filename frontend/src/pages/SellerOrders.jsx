import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  ChevronLeft,
  ChevronRight,
  Clock,
  RefreshCw,
  Search,
  X,
} from 'lucide-react';
import { fetchMySellerProfile, formatSellerApprovalLabel } from '../services/sellerService';
import {
  PAYMENT_METHOD_OPTIONS,
  PAYMENT_STATUS_OPTIONS,
  formatOrderStatusLabel,
} from '../services/adminService';
import {
  SELLER_ORDER_STATUS_OPTIONS,
  extractApiError,
  fetchSellerOrderStats,
  fetchSellerOrders,
  formatAdminDate,
} from '../services/sellerOrderService';
import { formatPaymentMethodLabel } from '../services/orderService';
import { formatINR } from '../utils/formatCurrency';
import SellerNav from '../components/seller/SellerNav';
import { SellerStatusBadge } from '../components/seller/SellerStatusBadge';
import { OrderStatusBadge, PaymentStatusBadge } from '../components/admin/OrderStatusBadge';
import AlertBanner from '../components/common/AlertBanner';
import EmptyState from '../components/common/EmptyState';
import Loading from '../components/common/Loading';

export function SellerOrdersView({
  seller = null,
  stats = null,
  ordersPage = {
    content: [],
    page: 0,
    size: 15,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  },
  searchInput = '',
  statusFilter = 'ALL',
  paymentMethodFilter = 'ALL',
  paymentStatusFilter = 'ALL',
  sortDir = 'desc',
  loading = false,
  error = '',
  onSearchInputChange,
  onSearchSubmit,
  onStatusFilterChange,
  onPaymentMethodFilterChange,
  onPaymentStatusFilterChange,
  onSortDirChange,
  onClearFilters,
  onPageChange,
  onRefresh,
}) {
  const safePage = ordersPage || {
    content: [],
    page: 0,
    size: 15,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  };
  const orders = Array.isArray(safePage.content) ? safePage.content : [];
  const isOperational = Boolean(seller?.operational);
  const hasActiveFilters =
    Boolean(searchInput.trim()) ||
    statusFilter !== 'ALL' ||
    paymentMethodFilter !== 'ALL' ||
    paymentStatusFilter !== 'ALL' ||
    sortDir !== 'desc';

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
              Seller Orders &amp; Fulfilment
            </h1>
            {seller && <SellerStatusBadge status={seller.approvalStatus} />}
          </div>
          <p className="mt-1 text-sm text-slate-600">
            Track shipments allocated to your store, dispatch tracking details, and manage eligible cancellations.
          </p>
        </div>

        {onRefresh && (
          <button
            type="button"
            onClick={onRefresh}
            disabled={loading}
            className="inline-flex items-center gap-2 self-start rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 shadow-sm transition hover:bg-slate-50 disabled:opacity-60 sm:self-auto"
          >
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            <span>Refresh</span>
          </button>
        )}
      </div>

      <SellerNav />

      {seller && !isOperational && (
        <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
          <div className="flex items-start gap-3">
            {seller.approvalStatus === 'SUSPENDED' || seller.approvalStatus === 'REJECTED' ? (
              <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-rose-600" />
            ) : (
              <Clock className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
            )}
            <div>
              <p className="font-semibold">
                Storefront Status: {formatSellerApprovalLabel(seller.approvalStatus)}
              </p>
              <p className="mt-0.5 text-xs text-amber-800">
                Fulfilment updates are paused until your store is approved and active.
              </p>
            </div>
          </div>
        </div>
      )}

      {stats && (
        <section aria-label="Seller order summary" className="grid grid-cols-2 gap-3 lg:grid-cols-4">
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <p className="text-xs font-medium text-slate-500">To Fulfill</p>
            <p className="mt-1 text-2xl font-bold text-slate-900">{stats.actionableOrders ?? 0}</p>
            <p className="mt-0.5 text-[11px] text-slate-500">Placed / Confirmed / Processing</p>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <p className="text-xs font-medium text-slate-500">Shipped</p>
            <p className="mt-1 text-2xl font-bold text-slate-900">{stats.shippedOrders ?? 0}</p>
            <p className="mt-0.5 text-[11px] text-slate-500">In transit to customers</p>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <p className="text-xs font-medium text-slate-500">Delivered</p>
            <p className="mt-1 text-2xl font-bold text-emerald-700">{stats.deliveredOrders ?? 0}</p>
            <p className="mt-0.5 text-[11px] text-slate-500">{stats.cancelledOrders ?? 0} cancelled</p>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <p className="text-xs font-medium text-slate-500">Collected Sales After Commission</p>
            <p className="mt-1 text-2xl font-bold text-slate-900">
              {formatINR(stats.paidNetEarnings ?? 0)}
            </p>
            <p className="mt-0.5 text-[11px] text-slate-500">
              Collected sales before commission: {formatINR(stats.paidGrossRevenue ?? 0)}. Not seller payouts.
            </p>
          </div>
        </section>
      )}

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

      <section
        aria-label="Seller order search and filters"
        className="space-y-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
      >
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
          <form
            onSubmit={(event) => {
              event.preventDefault();
              if (onSearchSubmit) onSearchSubmit(searchInput);
            }}
            className="relative flex w-full gap-2 lg:max-w-md"
          >
            <div className="relative flex-1">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
              <input
                type="search"
                aria-label="Search by shipment number, parent order, or recipient name"
                value={searchInput}
                onChange={(event) => onSearchInputChange && onSearchInputChange(event.target.value)}
                placeholder="Search sub-order, order #, or recipient..."
                className="w-full rounded-lg border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
              />
            </div>
            <button
              type="submit"
              className="rounded-lg bg-brand-600 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-brand-700"
            >
              Search
            </button>
          </form>

          <div className="flex flex-wrap items-center gap-2.5">
            <select
              aria-label="Filter by shipment status"
              value={statusFilter}
              onChange={(event) => onStatusFilterChange && onStatusFilterChange(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">All Shipment Statuses</option>
              {SELLER_ORDER_STATUS_OPTIONS.map((status) => (
                <option key={status} value={status}>
                  {formatOrderStatusLabel(status)}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by payment method"
              value={paymentMethodFilter}
              onChange={(event) =>
                onPaymentMethodFilterChange && onPaymentMethodFilterChange(event.target.value)
              }
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">All Payment Methods</option>
              {PAYMENT_METHOD_OPTIONS.map((method) => (
                <option key={method} value={method}>
                  {method === 'COD' ? 'Cash on Delivery (COD)' : 'Razorpay'}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by payment status"
              value={paymentStatusFilter}
              onChange={(event) =>
                onPaymentStatusFilterChange && onPaymentStatusFilterChange(event.target.value)
              }
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">All Payment Statuses</option>
              {PAYMENT_STATUS_OPTIONS.map((payStatus) => (
                <option key={payStatus} value={payStatus}>
                  {payStatus}
                </option>
              ))}
            </select>

            <select
              aria-label="Sort seller orders"
              value={sortDir}
              onChange={(event) => onSortDirChange && onSortDirChange(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              <option value="desc">Newest First</option>
              <option value="asc">Oldest First</option>
            </select>

            {hasActiveFilters && onClearFilters && (
              <button
                type="button"
                onClick={onClearFilters}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-50"
              >
                <X className="h-3.5 w-3.5" />
                Reset
              </button>
            )}
          </div>
        </div>
      </section>

      {loading && orders.length === 0 ? (
        <Loading label="Loading seller shipments..." />
      ) : orders.length === 0 ? (
        <EmptyState
          title={
            !hasActiveFilters && !isOperational
              ? 'No shipments allocated yet'
              : 'No seller shipments found'
          }
          description={
            hasActiveFilters
              ? 'No shipments matched your search or filters.'
              : !isOperational
                ? 'Shipments will appear here after your storefront is approved and active.'
                : 'Orders containing your approved products will appear here once placed or paid.'
          }
          action={
            hasActiveFilters && onClearFilters ? (
              <button
                type="button"
                onClick={onClearFilters}
                className="rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white hover:bg-brand-700"
              >
                Clear Filters
              </button>
            ) : null
          }
        />
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm md:block">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Shipment</th>
                    <th className="px-4 py-3">Recipient &amp; Destination</th>
                    <th className="px-4 py-3">Date</th>
                    <th className="px-4 py-3">Subtotal / Net</th>
                    <th className="px-4 py-3">Payment</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {orders.map((order) => (
                    <tr key={order.id || order.subOrderNumber} className="hover:bg-slate-50/70">
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <p className="font-mono text-xs font-bold text-slate-900">
                          {order.subOrderNumber}
                        </p>
                        <p className="font-mono text-[11px] text-slate-500">
                          Parent: {order.parentOrderNumber}
                        </p>
                      </td>
                      <td className="px-4 py-3.5">
                        <p className="font-medium text-slate-900">{order.customerName}</p>
                        <p className="text-xs text-slate-500">
                          {[order.shippingCity, order.shippingState].filter(Boolean).join(', ')}
                        </p>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-xs text-slate-500">
                        {formatAdminDate(order.createdAt)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <p className="font-semibold text-slate-900">
                          {formatINR(order.subtotalAmount)}
                        </p>
                        <p className="text-xs text-slate-500">
                          Net {formatINR(order.netSellerAmount)} &bull; {order.totalUnits}{' '}
                          {order.totalUnits === 1 ? 'unit' : 'units'}
                        </p>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <div className="space-y-1">
                          <PaymentStatusBadge paymentStatus={order.paymentStatus} />
                          {order.paymentMethod === 'COD' && (
                            <span className={`text-[11px] font-medium ${order.codCollected ? 'text-emerald-700' : 'text-slate-500'}`}>
                              {order.codCollected
                                ? `Shipment collected ${formatINR(order.codCollectedAmount)}`
                                : 'Shipment COD unpaid'}
                            </span>
                          )}
                          <p className="text-[11px] text-slate-500">
                            {formatPaymentMethodLabel(order.paymentMethod)}
                          </p>
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <OrderStatusBadge status={order.status} />
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-right">
                        <Link
                          to={`/seller/orders/${encodeURIComponent(order.subOrderNumber)}`}
                          className="inline-flex items-center rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-100"
                        >
                          Manage Shipment
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="space-y-3 md:hidden">
            {orders.map((order) => (
              <div
                key={order.id || order.subOrderNumber}
                className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="font-mono text-sm font-bold text-slate-900">
                      {order.subOrderNumber}
                    </p>
                    <p className="font-mono text-[11px] text-slate-500">
                      Parent: {order.parentOrderNumber}
                    </p>
                    <p className="mt-1 text-xs font-medium text-slate-800">
                      {order.customerName} &bull;{' '}
                      {[order.shippingCity, order.shippingState].filter(Boolean).join(', ')}
                    </p>
                  </div>
                  <div className="text-right">
                    <p className="text-sm font-bold text-slate-900">
                      {formatINR(order.subtotalAmount)}
                    </p>
                    <p className="text-xs text-slate-500">
                      Net {formatINR(order.netSellerAmount)}
                    </p>
                  </div>
                </div>

                <div className="mt-3 flex flex-wrap items-center gap-2">
                  <OrderStatusBadge status={order.status} />
                  <PaymentStatusBadge paymentStatus={order.paymentStatus} />
                  {order.paymentMethod === 'COD' && (
                    <span className={`text-xs font-medium ${order.codCollected ? 'text-emerald-700' : 'text-slate-500'}`}>
                      {order.codCollected
                        ? `COD collected ${formatINR(order.codCollectedAmount)}`
                        : 'COD unpaid'}
                    </span>
                  )}
                  <span className="text-xs text-slate-500">
                    {formatPaymentMethodLabel(order.paymentMethod)}
                  </span>
                </div>

                <div className="mt-3 flex items-center justify-between border-t border-slate-100 pt-3 text-xs text-slate-500">
                  <span>{formatAdminDate(order.createdAt)}</span>
                  <Link
                    to={`/seller/orders/${encodeURIComponent(order.subOrderNumber)}`}
                    className="rounded-lg border border-slate-200 px-3 py-1.5 font-semibold text-slate-700"
                  >
                    Manage Shipment
                  </Link>
                </div>
              </div>
            ))}
          </div>

          <nav
            aria-label="Seller orders pagination"
            className="flex flex-col items-center justify-between gap-3 border-t border-slate-200 pt-4 sm:flex-row"
          >
            <p className="text-sm text-slate-600">
              Page <span className="font-semibold text-slate-900">{safePage.page + 1}</span> of{' '}
              <span className="font-semibold text-slate-900">
                {Math.max(safePage.totalPages || 1, 1)}
              </span>{' '}
              &bull; {safePage.totalElements}{' '}
              {safePage.totalElements === 1 ? 'shipment' : 'shipments'}
            </p>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={safePage.first}
                onClick={() => onPageChange && onPageChange(Math.max(0, safePage.page - 1))}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
              >
                <ChevronLeft className="h-4 w-4" />
                Previous
              </button>
              <button
                type="button"
                disabled={safePage.last}
                onClick={() => onPageChange && onPageChange(safePage.page + 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
              >
                Next
                <ChevronRight className="h-4 w-4" />
              </button>
            </div>
          </nav>
        </>
      )}
    </div>
  );
}

export function SellerOrders() {
  const [seller, setSeller] = useState(null);
  const [stats, setStats] = useState(null);
  const [ordersPage, setOrdersPage] = useState({
    content: [],
    page: 0,
    size: 15,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  });

  const [searchInput, setSearchInput] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [paymentMethodFilter, setPaymentMethodFilter] = useState('ALL');
  const [paymentStatusFilter, setPaymentStatusFilter] = useState('ALL');
  const [sortDir, setSortDir] = useState('desc');
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearch(searchInput.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [profileData, statsData, ordersData] = await Promise.all([
        fetchMySellerProfile(),
        fetchSellerOrderStats().catch(() => null),
        fetchSellerOrders({
          search: debouncedSearch,
          status: statusFilter,
          paymentMethod: paymentMethodFilter,
          paymentStatus: paymentStatusFilter,
          sortDir,
          page,
          size: 15,
        }),
      ]);
      setSeller(profileData);
      setStats(statsData);
      setOrdersPage(ordersData);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load your seller orders right now.');
      setError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, [debouncedSearch, statusFilter, paymentMethodFilter, paymentStatusFilter, sortDir, page]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  return (
    <SellerOrdersView
      seller={seller}
      stats={stats}
      ordersPage={ordersPage}
      searchInput={searchInput}
      statusFilter={statusFilter}
      paymentMethodFilter={paymentMethodFilter}
      paymentStatusFilter={paymentStatusFilter}
      sortDir={sortDir}
      loading={loading}
      error={error}
      onSearchInputChange={setSearchInput}
      onSearchSubmit={(val) => {
        setDebouncedSearch(val.trim());
        setPage(0);
      }}
      onStatusFilterChange={(val) => {
        setStatusFilter(val);
        setPage(0);
      }}
      onPaymentMethodFilterChange={(val) => {
        setPaymentMethodFilter(val);
        setPage(0);
      }}
      onPaymentStatusFilterChange={(val) => {
        setPaymentStatusFilter(val);
        setPage(0);
      }}
      onSortDirChange={(val) => {
        setSortDir(val);
        setPage(0);
      }}
      onClearFilters={() => {
        setSearchInput('');
        setDebouncedSearch('');
        setStatusFilter('ALL');
        setPaymentMethodFilter('ALL');
        setPaymentStatusFilter('ALL');
        setSortDir('desc');
        setPage(0);
      }}
      onPageChange={setPage}
      onRefresh={loadAll}
    />
  );
}

export default SellerOrders;
