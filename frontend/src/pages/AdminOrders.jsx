import { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ChevronLeft, ChevronRight, RefreshCw, Search, X } from 'lucide-react';
import {
  ORDER_STATUS_OPTIONS,
  PAYMENT_METHOD_OPTIONS,
  PAYMENT_STATUS_OPTIONS,
  extractApiError,
  fetchAdminOrders,
  formatAdminDate,
  formatOrderStatusLabel,
} from '../services/adminService';
import { formatPaymentMethodLabel } from '../services/orderService';
import { formatINR } from '../utils/formatCurrency';
import AdminNav from '../components/admin/AdminNav';
import { OrderStatusBadge, PaymentStatusBadge } from '../components/admin/OrderStatusBadge';
import Loading from '../components/common/Loading';
import AlertBanner from '../components/common/AlertBanner';
import EmptyState from '../components/common/EmptyState';

export function AdminOrdersView({
  ordersPage,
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
  onRetry,
}) {
  const safePage = ordersPage || {
    content: [],
    page: 0,
    size: 10,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  };
  const orders = Array.isArray(safePage.content) ? safePage.content : [];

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
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            Orders Management
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Search, filter, inspect, and manage customer order statuses across COD and Razorpay.
          </p>
        </div>

        {onRetry && (
          <button
            type="button"
            onClick={onRetry}
            disabled={loading}
            className="inline-flex items-center gap-2 self-start rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 shadow-sm transition hover:bg-slate-50 disabled:opacity-60 sm:self-auto"
          >
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            <span>Refresh</span>
          </button>
        )}
      </div>

      <AdminNav />

      {error && (
        <AlertBanner
          variant="error"
          message={error}
          action={
            onRetry && (
              <button
                type="button"
                onClick={onRetry}
                className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
              >
                Retry
              </button>
            )
          }
        />
      )}

      <section
        aria-label="Order search and filters"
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
                aria-label="Search orders by order number or customer email"
                value={searchInput}
                onChange={(event) => onSearchInputChange && onSearchInputChange(event.target.value)}
                placeholder="Search order number or customer email..."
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
              aria-label="Filter by order status"
              value={statusFilter}
              onChange={(event) => onStatusFilterChange && onStatusFilterChange(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">All Order Statuses</option>
              {ORDER_STATUS_OPTIONS.map((status) => (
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
              aria-label="Sort orders by date"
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
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-semibold text-slate-600 transition hover:bg-slate-100"
              >
                <X className="h-3.5 w-3.5" />
                Clear
              </button>
            )}
          </div>
        </div>
      </section>

      {loading ? (
        <Loading label="Loading orders..." />
      ) : orders.length === 0 ? (
        <EmptyState
          title="No orders match your criteria"
          description="Try clearing filters or searching with a different order number or customer email."
          actionLabel={hasActiveFilters ? 'Reset Filters' : undefined}
          onAction={hasActiveFilters ? onClearFilters : undefined}
        />
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm md:block">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Order Number</th>
                    <th className="px-4 py-3">Customer</th>
                    <th className="px-4 py-3">Date</th>
                    <th className="px-4 py-3">Items</th>
                    <th className="px-4 py-3">Checkout Total</th>
                    <th className="px-4 py-3">Payment Method</th>
                    <th className="px-4 py-3">Payment Status</th>
                    <th className="px-4 py-3">Order Status</th>
                    <th className="px-4 py-3 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {orders.map((order) => (
                    <tr key={order.id || order.orderNumber} className="hover:bg-slate-50/70">
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <p className="font-mono text-xs font-bold text-slate-900">
                          {order.orderNumber}
                        </p>
                        {order.sellerOrderCount > 1 && (
                          <p className="mt-0.5 text-[11px] font-medium text-indigo-700">
                            {order.sellerOrderCount} sellers{order.sellerNames ? ` · ${order.sellerNames}` : ''}
                          </p>
                        )}
                      </td>
                      <td className="px-4 py-3.5">
                        <p className="font-medium text-slate-900">{order.customerName}</p>
                        <p className="text-xs text-slate-500">{order.customerEmail}</p>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-xs text-slate-500">
                        {formatAdminDate(order.createdAt)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-xs text-slate-700">
                        {order.totalUnits} {order.totalUnits === 1 ? 'unit' : 'units'}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 font-semibold text-slate-900">
                        {formatINR(order.totalAmount)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-xs font-medium text-slate-700">
                        {formatPaymentMethodLabel(order.paymentMethod)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <PaymentStatusBadge paymentStatus={order.paymentStatus} />
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <OrderStatusBadge status={order.status} />
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-right">
                        <Link
                          to={`/admin/orders/${encodeURIComponent(order.orderNumber)}`}
                          className="inline-flex items-center rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-100"
                        >
                          View Details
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
                key={order.id || order.orderNumber}
                className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="font-mono text-sm font-bold text-slate-900">
                      {order.orderNumber}
                    </p>
                    {order.sellerOrderCount > 1 && (
                      <p className="text-[11px] font-medium text-indigo-700">
                        {order.sellerOrderCount} seller shipments
                      </p>
                    )}
                    <p className="mt-0.5 text-xs font-medium text-slate-800">
                      {order.customerName}
                    </p>
                    <p className="text-xs text-slate-500">{order.customerEmail}</p>
                  </div>
                  <div className="text-right">
                    <p className="text-sm font-bold text-slate-900">
                      {formatINR(order.totalAmount)}
                    </p>
                    <p className="text-xs text-slate-500">
                      {order.totalUnits} {order.totalUnits === 1 ? 'unit' : 'units'}
                    </p>
                  </div>
                </div>

                <div className="mt-3 flex flex-wrap items-center gap-2">
                  <OrderStatusBadge status={order.status} />
                  <PaymentStatusBadge paymentStatus={order.paymentStatus} />
                  <span className="text-xs text-slate-500">
                    {formatPaymentMethodLabel(order.paymentMethod)}
                  </span>
                </div>

                <div className="mt-3 flex items-center justify-between border-t border-slate-100 pt-3 text-xs text-slate-500">
                  <span>{formatAdminDate(order.createdAt)}</span>
                  <Link
                    to={`/admin/orders/${encodeURIComponent(order.orderNumber)}`}
                    className="rounded-lg border border-slate-200 px-3 py-1.5 font-semibold text-slate-700"
                  >
                    View Details
                  </Link>
                </div>
              </div>
            ))}
          </div>

          <nav
            aria-label="Admin orders pagination"
            className="flex flex-col items-center justify-between gap-3 border-t border-slate-200 pt-4 sm:flex-row"
          >
            <p className="text-sm text-slate-600">
              Page <span className="font-semibold text-slate-900">{safePage.page + 1}</span> of{' '}
              <span className="font-semibold text-slate-900">
                {Math.max(safePage.totalPages || 1, 1)}
              </span>{' '}
              &bull; {safePage.totalElements} {safePage.totalElements === 1 ? 'order' : 'orders'}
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

export function AdminOrders() {
  const [searchParams, setSearchParams] = useSearchParams();

  const [ordersPage, setOrdersPage] = useState({
    content: [],
    page: 0,
    size: 10,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  });
  const [searchInput, setSearchInput] = useState(() => searchParams.get('search') || '');
  const [debouncedSearch, setDebouncedSearch] = useState(
    () => searchParams.get('search') || ''
  );
  const [statusFilter, setStatusFilter] = useState(() => searchParams.get('status') || 'ALL');
  const [paymentMethodFilter, setPaymentMethodFilter] = useState(
    () => searchParams.get('paymentMethod') || 'ALL'
  );
  const [paymentStatusFilter, setPaymentStatusFilter] = useState(
    () => searchParams.get('paymentStatus') || 'ALL'
  );
  const [sortDir, setSortDir] = useState(() => searchParams.get('sortDir') || 'desc');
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

  const loadOrders = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchAdminOrders({
        search: debouncedSearch,
        status: statusFilter,
        paymentMethod: paymentMethodFilter,
        paymentStatus: paymentStatusFilter,
        sortDir,
        page,
        size: 10,
      });
      setOrdersPage(data);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load orders.');
      setError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, [debouncedSearch, statusFilter, paymentMethodFilter, paymentStatusFilter, sortDir, page]);

  useEffect(() => {
    loadOrders();
  }, [loadOrders]);

  const handleClearFilters = () => {
    setSearchInput('');
    setDebouncedSearch('');
    setStatusFilter('ALL');
    setPaymentMethodFilter('ALL');
    setPaymentStatusFilter('ALL');
    setSortDir('desc');
    setPage(0);
    if (searchParams.size > 0) {
      setSearchParams({});
    }
  };

  return (
    <AdminOrdersView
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
      onClearFilters={handleClearFilters}
      onPageChange={setPage}
      onRetry={loadOrders}
    />
  );
}

export default AdminOrders;
