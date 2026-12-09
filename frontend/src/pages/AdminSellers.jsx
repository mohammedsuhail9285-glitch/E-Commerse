import { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ChevronLeft, ChevronRight, RefreshCw, Search, Store, X } from 'lucide-react';
import {
  extractApiError,
  fetchAdminSellers,
  formatAdminDate,
  SELLER_APPROVAL_FILTER_OPTIONS,
} from '../services/adminService';
import { formatBusinessTypeLabel, formatSellerApprovalLabel } from '../services/sellerService';
import AdminNav from '../components/admin/AdminNav';
import { SellerStatusBadge } from '../components/seller/SellerStatusBadge';
import Loading from '../components/common/Loading';
import AlertBanner from '../components/common/AlertBanner';
import EmptyState from '../components/common/EmptyState';

export function AdminSellersView({
  sellersPage,
  searchInput = '',
  statusFilter = 'ALL',
  activeFilter = 'ALL',
  sortDir = 'desc',
  loading = false,
  error = '',
  onSearchInputChange,
  onSearchSubmit,
  onStatusFilterChange,
  onActiveFilterChange,
  onSortDirChange,
  onClearFilters,
  onPageChange,
  onRetry,
}) {
  const safePage = sellersPage || {
    content: [],
    page: 0,
    size: 10,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  };
  const sellers = Array.isArray(safePage.content) ? safePage.content : [];

  const hasActiveFilters =
    Boolean(searchInput.trim()) ||
    statusFilter !== 'ALL' ||
    activeFilter !== 'ALL' ||
    sortDir !== 'desc';

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            Seller Management
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Review marketplace onboarding applications, verify KYC documents, and manage storefront activation.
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
                className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 hover:bg-rose-200"
              >
                Retry
              </button>
            )
          }
        />
      )}

      <section className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:p-5">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center">
          <form onSubmit={onSearchSubmit} className="relative flex-1" role="search">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="search"
              value={searchInput}
              onChange={(event) => onSearchInputChange?.(event.target.value)}
              placeholder="Search by shop name, owner, business name, city, or email..."
              aria-label="Search sellers"
              className="w-full rounded-lg border border-slate-300 bg-white py-2 pl-9 pr-20 text-sm text-slate-900 placeholder:text-slate-400 focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
            />
            <button
              type="submit"
              className="absolute right-1.5 top-1/2 -translate-y-1/2 rounded-md bg-slate-900 px-2.5 py-1 text-xs font-semibold text-white hover:bg-slate-800"
            >
              Search
            </button>
          </form>

          <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-3 lg:flex lg:items-center">
            <select
              aria-label="Filter by seller approval status"
              value={statusFilter}
              onChange={(event) => onStatusFilterChange?.(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-800 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">All Statuses</option>
              {SELLER_APPROVAL_FILTER_OPTIONS.map((status) => (
                <option key={status} value={status}>
                  {formatSellerApprovalLabel(status)}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by storefront active state"
              value={activeFilter}
              onChange={(event) => onActiveFilterChange?.(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-800 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">All Storefronts</option>
              <option value="ACTIVE">Active Only</option>
              <option value="INACTIVE">Inactive Only</option>
            </select>

            <select
              aria-label="Sort sellers"
              value={sortDir}
              onChange={(event) => onSortDirChange?.(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-800 focus:border-brand-600 focus:outline-none"
            >
              <option value="desc">Newest First</option>
              <option value="asc">Oldest First</option>
            </select>

            {hasActiveFilters && onClearFilters && (
              <button
                type="button"
                onClick={onClearFilters}
                className="inline-flex items-center justify-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                <X className="h-3.5 w-3.5" />
                <span>Clear</span>
              </button>
            )}
          </div>
        </div>
      </section>

      {loading && sellers.length === 0 ? (
        <Loading label="Loading sellers..." />
      ) : sellers.length === 0 ? (
        <EmptyState
          title="No sellers match these filters"
          description={
            hasActiveFilters
              ? 'Try clearing your search or status filters to see all registered marketplace stores.'
              : 'Registered seller applications will appear here for verification.'
          }
          action={
            hasActiveFilters &&
            onClearFilters && (
              <button
                type="button"
                onClick={onClearFilters}
                className="rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white hover:bg-brand-700"
              >
                Reset Filters
              </button>
            )
          }
        />
      ) : (
        <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                <tr>
                  <th className="px-4 py-3.5">Store & Business</th>
                  <th className="px-4 py-3.5">Owner / Email</th>
                  <th className="px-4 py-3.5">Location</th>
                  <th className="px-4 py-3.5">KYC</th>
                  <th className="px-4 py-3.5">Commission</th>
                  <th className="px-4 py-3.5">Status</th>
                  <th className="px-4 py-3.5 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {sellers.map((seller) => (
                  <tr key={seller.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3.5">
                      <div className="flex items-center gap-2">
                        <span className="font-semibold text-slate-900">{seller.shopName}</span>
                        {seller.houseSeller && (
                          <span className="inline-flex items-center gap-1 rounded-full bg-brand-50 px-2 py-0.5 text-[11px] font-semibold text-brand-700 ring-1 ring-inset ring-brand-600/20">
                            <Store className="h-3 w-3" /> House Store
                          </span>
                        )}
                      </div>
                      <p className="text-xs text-slate-500">
                        {seller.businessName || seller.slug} · {formatBusinessTypeLabel(seller.businessType)}
                      </p>
                    </td>
                    <td className="px-4 py-3.5">
                      <p className="font-medium text-slate-800">{seller.ownerName || '—'}</p>
                      <p className="text-xs text-slate-500">{seller.accountEmail || 'Platform managed'}</p>
                    </td>
                    <td className="px-4 py-3.5 text-xs text-slate-600">
                      {seller.city}, {seller.state}
                    </td>
                    <td className="px-4 py-3.5 text-xs font-medium text-slate-700">
                      {seller.houseSeller ? 'System Verified' : `${seller.verifiedKycCount}/${seller.totalKycCount} verified`}
                    </td>
                    <td className="px-4 py-3.5 font-mono text-xs font-semibold text-slate-900">
                      {Number(seller.commissionRate ?? 0).toFixed(2)}%
                    </td>
                    <td className="px-4 py-3.5">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <SellerStatusBadge status={seller.approvalStatus} />
                        <span className="text-[11px] text-slate-500">
                          {seller.active ? 'Active' : 'Inactive'}
                        </span>
                      </div>
                      <p className="mt-1 text-[11px] text-slate-400">
                        Joined {formatAdminDate(seller.createdAt)}
                      </p>
                    </td>
                    <td className="px-4 py-3.5 text-right">
                      <Link
                        to={`/admin/sellers/${seller.id}`}
                        className="inline-flex items-center rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-50"
                      >
                        Review Seller
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="flex flex-col gap-3 border-t border-slate-200 bg-slate-50/70 px-4 py-3 sm:flex-row sm:items-center sm:justify-between">
            <p className="text-xs text-slate-600">
              Showing page <span className="font-semibold text-slate-900">{safePage.page + 1}</span> of{' '}
              <span className="font-semibold text-slate-900">{Math.max(1, safePage.totalPages)}</span> ({safePage.totalElements} sellers)
            </p>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={safePage.first || loading}
                onClick={() => onPageChange?.(safePage.page - 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
              >
                <ChevronLeft className="h-3.5 w-3.5" /> Previous
              </button>
              <button
                type="button"
                disabled={safePage.last || loading}
                onClick={() => onPageChange?.(safePage.page + 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
              >
                Next <ChevronRight className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

export function AdminSellers() {
  const [searchParams, setSearchParams] = useSearchParams();
  const [sellersPage, setSellersPage] = useState(null);
  const [searchInput, setSearchInput] = useState(searchParams.get('search') || '');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const search = searchParams.get('search') || '';
  const status = searchParams.get('status') || 'ALL';
  const active = searchParams.get('active') || 'ALL';
  const sortDir = searchParams.get('sortDir') || 'desc';
  const page = Math.max(0, Number.parseInt(searchParams.get('page') || '0', 10) || 0);

  const loadSellers = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchAdminSellers({
        search,
        status,
        active,
        sortDir,
        page,
        size: 10,
      });
      setSellersPage(data);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load sellers right now.');
      setError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, [search, status, active, sortDir, page]);

  useEffect(() => {
    loadSellers();
  }, [loadSellers]);

  const updateParam = (patch) => {
    const next = new URLSearchParams(searchParams);
    Object.entries(patch).forEach(([key, value]) => {
      if (value === null || value === undefined || value === '' || value === 'ALL') {
        next.delete(key);
      } else {
        next.set(key, String(value));
      }
    });
    setSearchParams(next);
  };

  const handleSearchSubmit = (event) => {
    event.preventDefault();
    updateParam({ search: searchInput.trim(), page: 0 });
  };

  return (
    <AdminSellersView
      sellersPage={sellersPage}
      searchInput={searchInput}
      statusFilter={status}
      activeFilter={active}
      sortDir={sortDir}
      loading={loading}
      error={error}
      onSearchInputChange={setSearchInput}
      onSearchSubmit={handleSearchSubmit}
      onStatusFilterChange={(val) => updateParam({ status: val, page: 0 })}
      onActiveFilterChange={(val) => updateParam({ active: val, page: 0 })}
      onSortDirChange={(val) => updateParam({ sortDir: val, page: 0 })}
      onClearFilters={() => {
        setSearchInput('');
        setSearchParams({});
      }}
      onPageChange={(nextPage) => updateParam({ page: nextPage })}
      onRetry={loadSellers}
    />
  );
}

export default AdminSellers;
