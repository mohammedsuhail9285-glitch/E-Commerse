import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  ChevronLeft,
  ChevronRight,
  Clock,
  IndianRupee,
  Package,
  Pencil,
  Plus,
  Power,
  RefreshCw,
  Trash2,
  X,
} from 'lucide-react';
import { fetchMySellerProfile, formatSellerApprovalLabel } from '../services/sellerService';
import {
  createSellerProduct,
  deleteSellerProductImage,
  extractApiError,
  fetchSellerCategories,
  fetchSellerDashboardStats,
  fetchSellerProducts,
  permanentlyDeleteSellerProduct,
  reorderSellerProductImages,
  replaceSellerProductImage,
  setPrimarySellerProductImage,
  updateSellerProduct,
  updateSellerProductInventory,
  validateQuickInventoryForm,
  updateSellerProductStatus,
  uploadSellerProductImages,
} from '../services/sellerProductService';
import { syncProductGallery } from '../utils/productGallerySync';
import useEscapeKey from '../utils/useEscapeKey';
import { formatINR } from '../utils/formatCurrency';
import { resolvePrimaryImageUrl } from '../utils/productImages';
import SellerNav from '../components/seller/SellerNav';
import { ProductApprovalBadge, SellerStatusBadge } from '../components/seller/SellerStatusBadge';
import ProductFormModal from '../components/admin/ProductFormModal';
import ProductImage from '../components/product/ProductImage';
import SearchBar from '../components/product/SearchBar';
import AlertBanner from '../components/common/AlertBanner';
import ConfirmDialog from '../components/common/ConfirmDialog';
import EmptyState from '../components/common/EmptyState';
import Loading from '../components/common/Loading';

const SORT_OPTIONS = [
  { value: 'updatedAt:desc', label: 'Recently Updated' },
  { value: 'createdAt:desc', label: 'Newest First' },
  { value: 'price:asc', label: 'Price: Low to High' },
  { value: 'price:desc', label: 'Price: High to Low' },
  { value: 'stockQuantity:asc', label: 'Stock: Low to High' },
  { value: 'name:asc', label: 'Name: A to Z' },
];

export function QuickInventoryModal({
  target,
  values,
  saving,
  error,
  fieldErrors = {},
  onChange,
  onClose,
  onSubmit,
}) {
  useEscapeKey(Boolean(target), onClose, saving);

  if (!target) {
    return null;
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="quick-inventory-modal-title"
    >
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
          <div>
            <h2 id="quick-inventory-modal-title" className="text-base font-bold text-slate-900">
              Update Price &amp; Stock
            </h2>
            <p className="mt-0.5 truncate text-xs text-slate-500">
              {target.name} ({target.sku})
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={saving}
            aria-label="Close inventory update dialog"
            className="rounded-lg p-1.5 text-slate-400 transition hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={onSubmit} noValidate className="space-y-4 p-6">
          <AlertBanner
            variant="info"
            message="Price and stock updates take effect without requiring admin re-approval."
          />

          {error && <AlertBanner variant="error" message={error} />}

          <div>
            <label htmlFor="quick-inv-price" className="block text-sm font-medium text-slate-700">
              Selling Price (INR) <span className="text-rose-500">*</span>
            </label>
            <input
              id="quick-inv-price"
              type="number"
              step="0.01"
              min="0.01"
              value={values.price}
              aria-invalid={Boolean(fieldErrors.price)}
              aria-describedby={fieldErrors.price ? 'quick-inv-price-error' : 'quick-inv-price-hint'}
              onChange={(event) => onChange({ ...values, price: event.target.value }, 'price')}
              className={`mt-1.5 w-full rounded-lg border px-3.5 py-2 text-sm text-slate-900 focus:outline-none focus:ring-2 ${
                fieldErrors.price
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20'
              }`}
            />
            {fieldErrors.price ? (
              <p id="quick-inv-price-error" className="mt-1 text-xs text-rose-600">
                {fieldErrors.price}
              </p>
            ) : (
              <p id="quick-inv-price-hint" className="mt-1 text-xs text-slate-500">
                Maximum 2 decimal places (minimum ₹0.01).
              </p>
            )}
          </div>

          <div>
            <label htmlFor="quick-inv-stock" className="block text-sm font-medium text-slate-700">
              Stock Quantity <span className="text-rose-500">*</span>
            </label>
            <input
              id="quick-inv-stock"
              type="number"
              step="1"
              min="0"
              value={values.stockQuantity}
              aria-invalid={Boolean(fieldErrors.stockQuantity)}
              aria-describedby={fieldErrors.stockQuantity ? 'quick-inv-stock-error' : undefined}
              onChange={(event) => onChange({ ...values, stockQuantity: event.target.value }, 'stockQuantity')}
              className={`mt-1.5 w-full rounded-lg border px-3.5 py-2 text-sm text-slate-900 focus:outline-none focus:ring-2 ${
                fieldErrors.stockQuantity
                  ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-500/20'
                  : 'border-slate-300 focus:border-brand-600 focus:ring-brand-500/20'
              }`}
            />
            {fieldErrors.stockQuantity && (
              <p id="quick-inv-stock-error" className="mt-1 text-xs text-rose-600">
                {fieldErrors.stockQuantity}
              </p>
            )}
          </div>

          <div className="flex items-center justify-end gap-3 border-t border-slate-200 pt-4">
            <button
              type="button"
              onClick={onClose}
              disabled={saving}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:opacity-60"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              className="rounded-lg bg-brand-600 px-4 py-2 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:opacity-60"
            >
              {saving ? 'Updating...' : 'Save Inventory'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

function SellerProductActions({
  product,
  operational,
  onEdit,
  onQuickInventory,
  onToggleStatus,
  onPermanentDelete,
  wrap = false,
}) {
  const active = Boolean(product.active);
  return (
    <div className={`inline-flex items-center gap-1.5 ${wrap ? 'flex-wrap justify-end' : ''}`}>
      <button
        type="button"
        disabled={!operational}
        onClick={() => onEdit(product)}
        className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
      >
        <Pencil className="h-3.5 w-3.5" />
        Edit
      </button>
      <button
        type="button"
        disabled={!operational}
        onClick={() => onQuickInventory(product)}
        title="Quick update selling price and stock"
        className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-indigo-50/70 px-2.5 py-1.5 text-xs font-medium text-indigo-700 transition hover:bg-indigo-100 disabled:cursor-not-allowed disabled:opacity-50"
      >
        <IndianRupee className="h-3.5 w-3.5" />
        Price / Stock
      </button>
      <button
        type="button"
        disabled={!operational}
        onClick={() => onToggleStatus(product)}
        className={`inline-flex items-center gap-1 rounded-lg border px-2.5 py-1.5 text-xs font-medium transition disabled:cursor-not-allowed disabled:opacity-50 ${
          active
            ? 'border-amber-200 bg-white text-amber-700 hover:bg-amber-50'
            : 'border-emerald-200 bg-white text-emerald-700 hover:bg-emerald-50'
        }`}
      >
        <Power className="h-3.5 w-3.5" />
        {active ? 'Deactivate' : 'Activate'}
      </button>
      <button
        type="button"
        disabled={!operational}
        onClick={() => onPermanentDelete(product)}
        className="inline-flex items-center gap-1 rounded-lg border border-rose-300 bg-rose-50 px-2.5 py-1.5 text-xs font-semibold text-rose-700 transition hover:bg-rose-100 disabled:cursor-not-allowed disabled:opacity-50"
      >
        <Trash2 className="h-3.5 w-3.5" />
        Delete Permanently
      </button>
    </div>
  );
}

export function SellerProductsView({
  seller = null,
  stats = null,
  productsPage = {
    content: [],
    page: 0,
    size: 15,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  },
  categories = [],
  searchInput = '',
  categoryFilter = 'ALL',
  approvalFilter = 'ALL',
  statusFilter = 'ALL',
  stockFilter = 'ALL',
  sortOption = 'updatedAt:desc',
  loading = false,
  listError = '',
  feedback = { variant: 'success', message: '' },
  modalOpen = false,
  editingProduct = null,
  submitting = false,
  formError = '',
  formValidationErrors = {},
  inventoryTarget = null,
  inventoryForm = { price: '', stockQuantity: '' },
  inventorySaving = false,
  inventoryError = '',
  inventoryFieldErrors = {},
  statusTarget = null,
  statusUpdating = false,
  permanentDeleteTarget = null,
  permanentlyDeleting = false,
  onSearchInputChange = () => {},
  onSearchSubmit = () => {},
  onCategoryFilterChange = () => {},
  onApprovalFilterChange = () => {},
  onStatusFilterChange = () => {},
  onStockFilterChange = () => {},
  onSortOptionChange = () => {},
  onClearFilters = () => {},
  onPageChange = () => {},
  onRefresh = () => {},
  onDismissFeedback = () => {},
  onOpenAddModal = () => {},
  onOpenEditModal = () => {},
  onCloseModal = () => {},
  onFormSubmit = () => {},
  onOpenInventoryModal = () => {},
  onInventoryFormChange = () => {},
  onCloseInventoryModal = () => {},
  onSubmitInventory = () => {},
  onSelectStatusTarget = () => {},
  onCancelStatusToggle = () => {},
  onConfirmStatusToggle = () => {},
  onSelectPermanentDeleteTarget = () => {},
  onCancelPermanentDelete = () => {},
  onConfirmPermanentDelete = () => {},
}) {
  const items = Array.isArray(productsPage?.content) ? productsPage.content : [];
  const isOperational = Boolean(seller?.operational);
  const hasFilters =
    Boolean(searchInput.trim()) ||
    categoryFilter !== 'ALL' ||
    approvalFilter !== 'ALL' ||
    statusFilter !== 'ALL' ||
    stockFilter !== 'ALL' ||
    sortOption !== 'updatedAt:desc';

  const modalNotice = editingProduct
    ? 'Changes to product name, description, category, brand, SKU, or images submit the listing for admin re-approval. Price, stock, and active status updates stay live.'
    : 'New products start in Pending Review and appear on the ShopSphere storefront after admin approval.';

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
              Seller Product Catalogue
            </h1>
            {seller && <SellerStatusBadge status={seller.approvalStatus} />}
          </div>
          <p className="mt-1 text-sm text-slate-600">
            Add products, manage Cloudinary photos, adjust pricing and stock, and monitor admin review status.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <button
            type="button"
            onClick={onRefresh}
            disabled={loading}
            className="inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 shadow-sm transition hover:bg-slate-50 disabled:opacity-60"
          >
            <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            <span>Refresh</span>
          </button>
          <button
            type="button"
            disabled={!isOperational}
            onClick={onOpenAddModal}
            className="inline-flex items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 disabled:cursor-not-allowed disabled:bg-slate-300"
          >
            <Plus className="h-4 w-4" />
            <span>Add Product</span>
          </button>
        </div>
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
            <div className="space-y-1">
              <p className="font-semibold">
                Storefront Status: {formatSellerApprovalLabel(seller.approvalStatus)}
              </p>
              <p className="text-xs text-amber-800">
                Adding, editing, or modifying products unlocks only when your store is approved and active.{' '}
                <Link to="/seller/kyc" className="font-semibold underline hover:text-amber-950">
                  Check KYC verification
                </Link>
                .
              </p>
            </div>
          </div>
        </div>
      )}

      {feedback?.message && (
        <AlertBanner
          variant={feedback.variant}
          message={feedback.message}
          onDismiss={onDismissFeedback}
        />
      )}

      {listError && (
        <AlertBanner
          variant="error"
          message={listError}
          action={
            <button
              type="button"
              onClick={onRefresh}
              className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 hover:bg-rose-200"
            >
              Retry
            </button>
          }
        />
      )}

      {stats && (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <p className="text-xs font-medium text-slate-500">Total Products</p>
            <p className="mt-1 text-2xl font-bold text-slate-900">{stats.totalProducts ?? 0}</p>
          </div>
          <div className="rounded-xl border border-emerald-200 bg-emerald-50/50 p-4 shadow-sm">
            <p className="text-xs font-medium text-emerald-800">Approved &amp; Live</p>
            <p className="mt-1 text-2xl font-bold text-emerald-900">{stats.liveProducts ?? 0}</p>
          </div>
          <div className="rounded-xl border border-amber-200 bg-amber-50/50 p-4 shadow-sm">
            <p className="text-xs font-medium text-amber-800">Pending Review</p>
            <p className="mt-1 text-2xl font-bold text-amber-900">
              {stats.pendingReviewProducts ?? 0}
            </p>
          </div>
          <div className="rounded-xl border border-rose-200 bg-rose-50/50 p-4 shadow-sm">
            <p className="text-xs font-medium text-rose-800">Rejected</p>
            <p className="mt-1 text-2xl font-bold text-rose-900">{stats.rejectedProducts ?? 0}</p>
          </div>
          <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <p className="text-xs font-medium text-slate-500">Low / Out of Stock</p>
            <p className="mt-1 text-2xl font-bold text-slate-900">
              {(stats.lowStockProducts ?? 0) + (stats.outOfStockProducts ?? 0)}
            </p>
          </div>
        </div>
      )}

      <section className="space-y-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
        <div className="flex flex-col gap-3 lg:flex-row lg:items-center">
          <SearchBar
            value={searchInput}
            onChange={onSearchInputChange}
            onSubmit={onSearchSubmit}
            className="w-full lg:max-w-sm"
          />

          <div className="flex flex-wrap items-center gap-2.5">
            <select
              aria-label="Filter by category"
              value={categoryFilter}
              onChange={(event) => onCategoryFilterChange(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">All Categories</option>
              {categories.map((cat) => (
                <option key={cat} value={cat}>
                  {cat}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by review status"
              value={approvalFilter}
              onChange={(event) => onApprovalFilterChange(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">All Review States</option>
              <option value="APPROVED">Approved</option>
              <option value="PENDING_REVIEW">Pending Review</option>
              <option value="REJECTED">Rejected</option>
            </select>

            <select
              aria-label="Filter by storefront status"
              value={statusFilter}
              onChange={(event) => onStatusFilterChange(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">Active &amp; Inactive</option>
              <option value="ACTIVE">Active Only</option>
              <option value="INACTIVE">Inactive Only</option>
            </select>

            <select
              aria-label="Filter by stock availability"
              value={stockFilter}
              onChange={(event) => onStockFilterChange(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              <option value="ALL">All Stock Levels</option>
              <option value="IN_STOCK">In Stock</option>
              <option value="LOW_STOCK">Low Stock (1-5)</option>
              <option value="OUT_OF_STOCK">Out of Stock</option>
            </select>

            <select
              aria-label="Sort seller products"
              value={sortOption}
              onChange={(event) => onSortOptionChange(event.target.value)}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
            >
              {SORT_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>

            {hasFilters && (
              <button
                type="button"
                onClick={onClearFilters}
                className="rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-slate-600 transition hover:bg-slate-50"
              >
                Clear Filters
              </button>
            )}
          </div>
        </div>
      </section>

      {loading ? (
        <Loading label="Loading seller products..." />
      ) : items.length === 0 ? (
        <EmptyState
          title={hasFilters ? 'No products match these filters' : 'No products in your store yet'}
          description={
            hasFilters
              ? 'Try clearing or adjusting your search, stock, or review filters.'
              : isOperational
                ? 'Create your first listing with images, INR price, and inventory count.'
                : 'Once an administrator approves your store, you can list products here.'
          }
          actionLabel={hasFilters ? 'Clear Filters' : isOperational ? 'Add Product' : undefined}
          onAction={hasFilters ? onClearFilters : isOperational ? onOpenAddModal : undefined}
        />
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm lg:block">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-4 py-3.5">Product</th>
                    <th className="px-4 py-3.5">SKU &amp; Category</th>
                    <th className="px-4 py-3.5">Price &amp; Stock</th>
                    <th className="px-4 py-3.5">Moderation</th>
                    <th className="px-4 py-3.5">Visibility</th>
                    <th className="px-4 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {items.map((product) => (
                    <tr key={product.id} className="transition hover:bg-slate-50/70">
                      <td className="px-4 py-3.5">
                        <div className="flex items-start gap-3">
                          <div className="h-12 w-12 shrink-0 overflow-hidden rounded-lg border border-slate-200 bg-slate-100">
                            <ProductImage
                              src={resolvePrimaryImageUrl(product)}
                              alt={product.name}
                              iconSize="h-4 w-4"
                            />
                          </div>
                          <div className="min-w-0">
                            <div className="max-w-xs truncate font-semibold text-slate-900">
                              {product.name}
                            </div>
                            <div className="text-xs text-slate-500">{product.brand}</div>
                            {product.approvalStatus === 'REJECTED' && product.moderationReason && (
                              <p className="mt-1 max-w-xs rounded bg-rose-50 px-2 py-1 text-[11px] font-medium text-rose-700">
                                Rejected: {product.moderationReason}
                              </p>
                            )}
                          </div>
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <div className="font-mono text-xs font-semibold text-slate-700">
                          {product.sku}
                        </div>
                        <div className="text-xs text-slate-500">{product.category}</div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <div className="font-semibold text-slate-900">{formatINR(product.price)}</div>
                        <div
                          className={`text-xs font-medium ${
                            product.stockQuantity <= 0
                              ? 'text-rose-600'
                              : product.stockQuantity <= 5
                                ? 'text-amber-700'
                                : 'text-slate-500'
                          }`}
                        >
                          Stock: {product.stockQuantity}
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <ProductApprovalBadge status={product.approvalStatus} />
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        {product.active ? (
                          <span className="inline-flex rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700 ring-1 ring-inset ring-emerald-600/20">
                            Active
                          </span>
                        ) : (
                          <span className="inline-flex rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-600 ring-1 ring-inset ring-slate-500/20">
                            Inactive
                          </span>
                        )}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-right">
                        <SellerProductActions
                          product={product}
                          operational={isOperational}
                          onEdit={onOpenEditModal}
                          onQuickInventory={onOpenInventoryModal}
                          onToggleStatus={onSelectStatusTarget}
                          onPermanentDelete={onSelectPermanentDeleteTarget}
                        />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="space-y-3 lg:hidden">
            {items.map((product) => (
              <div
                key={product.id}
                className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm"
              >
                <div className="flex items-start gap-3">
                  <div className="h-14 w-14 shrink-0 overflow-hidden rounded-lg border border-slate-200 bg-slate-100">
                    <ProductImage
                      src={resolvePrimaryImageUrl(product)}
                      alt={product.name}
                      iconSize="h-5 w-5"
                    />
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <h3 className="truncate font-semibold text-slate-900">{product.name}</h3>
                      <div className="flex flex-wrap items-center gap-1.5">
                        <ProductApprovalBadge status={product.approvalStatus} />
                        <span
                          className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                            product.active
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-slate-100 text-slate-600'
                          }`}
                        >
                          {product.active ? 'Active' : 'Inactive'}
                        </span>
                      </div>
                    </div>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {product.brand} &bull; {product.category}
                    </p>
                    <p className="mt-1 font-mono text-xs text-slate-500">SKU: {product.sku}</p>
                    {product.approvalStatus === 'REJECTED' && product.moderationReason && (
                      <p className="mt-2 rounded-lg border border-rose-200 bg-rose-50 px-2.5 py-1.5 text-xs text-rose-700">
                        Rejected: {product.moderationReason}
                      </p>
                    )}
                    <div className="mt-3 flex flex-col gap-3 border-t border-slate-100 pt-3 sm:flex-row sm:items-center sm:justify-between">
                      <div className="text-sm font-bold text-slate-900">
                        {formatINR(product.price)}{' '}
                        <span className="text-xs font-normal text-slate-500">
                          (Stock: {product.stockQuantity})
                        </span>
                      </div>
                      <SellerProductActions
                        product={product}
                        operational={isOperational}
                        onEdit={onOpenEditModal}
                        onQuickInventory={onOpenInventoryModal}
                        onToggleStatus={onSelectStatusTarget}
                        onPermanentDelete={onSelectPermanentDeleteTarget}
                        wrap
                      />
                    </div>
                  </div>
                </div>
              </div>
            ))}
          </div>

          {productsPage.totalPages > 1 && (
            <nav
              aria-label="Seller product pagination"
              className="flex flex-col items-center justify-between gap-3 border-t border-slate-200 pt-4 sm:flex-row"
            >
              <p className="text-sm text-slate-600">
                Showing page{' '}
                <span className="font-semibold text-slate-900">{productsPage.page + 1}</span> of{' '}
                <span className="font-semibold text-slate-900">{productsPage.totalPages}</span> (
                {productsPage.totalElements} products)
              </p>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={productsPage.first}
                  onClick={() => onPageChange(Math.max(0, productsPage.page - 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 disabled:opacity-50"
                >
                  <ChevronLeft className="h-4 w-4" />
                  Previous
                </button>
                <button
                  type="button"
                  disabled={productsPage.last}
                  onClick={() => onPageChange(productsPage.page + 1)}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 disabled:opacity-50"
                >
                  Next
                  <ChevronRight className="h-4 w-4" />
                </button>
              </div>
            </nav>
          )}
        </>
      )}

      <ProductFormModal
        open={modalOpen}
        product={editingProduct}
        submitting={submitting}
        serverError={formError}
        serverValidationErrors={formValidationErrors}
        moderationNotice={modalNotice}
        onClose={onCloseModal}
        onSubmit={onFormSubmit}
      />

      <QuickInventoryModal
        target={inventoryTarget}
        values={inventoryForm}
        saving={inventorySaving}
        error={inventoryError}
        fieldErrors={inventoryFieldErrors}
        onChange={onInventoryFormChange}
        onClose={onCloseInventoryModal}
        onSubmit={onSubmitInventory}
      />

      <ConfirmDialog
        open={Boolean(statusTarget)}
        title={statusTarget?.active ? 'Deactivate Product' : 'Activate Product'}
        message={
          statusTarget
            ? statusTarget.active
              ? `Deactivate "${statusTarget.name}" (${statusTarget.sku})? It will stay hidden from buyers until reactivated, while keeping your current approval status.`
              : `Activate "${statusTarget.name}" (${statusTarget.sku})? Approved products will immediately return to the customer storefront without requiring re-approval.`
            : ''
        }
        confirmLabel={statusTarget?.active ? 'Deactivate' : 'Activate'}
        loadingLabel={statusTarget?.active ? 'Deactivating...' : 'Activating...'}
        variant={statusTarget?.active ? 'danger' : 'primary'}
        loading={statusUpdating}
        onConfirm={onConfirmStatusToggle}
        onCancel={onCancelStatusToggle}
      />

      <ConfirmDialog
        open={Boolean(permanentDeleteTarget)}
        title="Permanently Delete Product"
        message={
          permanentDeleteTarget
            ? `Are you sure you want to permanently delete "${permanentDeleteTarget.name}" (${permanentDeleteTarget.sku})? Permanent deletion cannot be undone. Products referenced by customer orders cannot be deleted and must be deactivated instead.`
            : ''
        }
        confirmLabel="Delete Permanently"
        loadingLabel="Deleting..."
        variant="danger"
        loading={permanentlyDeleting}
        onConfirm={onConfirmPermanentDelete}
        onCancel={onCancelPermanentDelete}
      />
    </div>
  );
}

const SELLER_GALLERY_HANDLERS = {
  uploadImages: uploadSellerProductImages,
  replaceImage: replaceSellerProductImage,
  setPrimaryImage: setPrimarySellerProductImage,
  reorderImages: reorderSellerProductImages,
  deleteImage: deleteSellerProductImage,
};

export function SellerProducts() {
  const [seller, setSeller] = useState(null);
  const [stats, setStats] = useState(null);
  const [productsPage, setProductsPage] = useState({
    content: [],
    page: 0,
    size: 15,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  });
  const [categories, setCategories] = useState([]);
  const [searchInput, setSearchInput] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('ALL');
  const [approvalFilter, setApprovalFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [stockFilter, setStockFilter] = useState('ALL');
  const [sortOption, setSortOption] = useState('updatedAt:desc');
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [listError, setListError] = useState('');
  const [feedback, setFeedback] = useState({ variant: 'success', message: '' });

  const [modalOpen, setModalOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState('');
  const [formValidationErrors, setFormValidationErrors] = useState({});

  const [inventoryTarget, setInventoryTarget] = useState(null);
  const [inventoryForm, setInventoryForm] = useState({ price: '', stockQuantity: '' });
  const [inventorySaving, setInventorySaving] = useState(false);
  const [inventoryError, setInventoryError] = useState('');
  const [inventoryFieldErrors, setInventoryFieldErrors] = useState({});

  const [statusTarget, setStatusTarget] = useState(null);
  const [statusUpdating, setStatusUpdating] = useState(false);

  const [permanentDeleteTarget, setPermanentDeleteTarget] = useState(null);
  const [permanentlyDeleting, setPermanentlyDeleting] = useState(false);

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearch(searchInput.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const loadSellerMetadata = useCallback(async () => {
    try {
      const [profileData, statsData, cats] = await Promise.all([
        fetchMySellerProfile(),
        fetchSellerDashboardStats().catch(() => null),
        fetchSellerCategories().catch(() => []),
      ]);
      setSeller(profileData);
      setStats(statsData);
      setCategories(cats);
    } catch (err) {
      const parsed = extractApiError(err, 'Failed to load seller portal metadata.');
      setListError((prev) => prev || parsed.message);
    }
  }, []);

  const loadProducts = useCallback(async () => {
    setLoading(true);
    setListError('');
    try {
      const [sortBy, sortDir] = sortOption.split(':');
      const activeParam =
        statusFilter === 'ACTIVE' ? true : statusFilter === 'INACTIVE' ? false : undefined;
      const pageData = await fetchSellerProducts({
        search: debouncedSearch,
        category: categoryFilter,
        active: activeParam,
        approvalStatus: approvalFilter,
        stockStatus: stockFilter,
        sortBy,
        sortDir,
        page,
        size: 15,
      });
      setProductsPage(pageData);
    } catch (err) {
      const parsed = extractApiError(err, 'Failed to load your products.');
      setListError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, [debouncedSearch, categoryFilter, approvalFilter, statusFilter, stockFilter, sortOption, page]);

  useEffect(() => {
    loadSellerMetadata();
  }, [loadSellerMetadata]);

  useEffect(() => {
    loadProducts();
  }, [loadProducts]);

  const refreshAll = async () => {
    await Promise.all([loadProducts(), loadSellerMetadata()]);
  };

  const handleFormSubmit = async (payload, galleryChanges) => {
    setSubmitting(true);
    setFormError('');
    setFormValidationErrors({});
    let savedProduct = null;
    try {
      const wasEditing = Boolean(editingProduct);
      savedProduct = wasEditing
        ? await updateSellerProduct(editingProduct.id, payload)
        : await createSellerProduct(payload);

      const finalProduct = await syncProductGallery(
        savedProduct,
        galleryChanges,
        SELLER_GALLERY_HANDLERS
      );

      const statusNote =
        finalProduct.approvalStatus === 'PENDING_REVIEW'
          ? ' Submitted for admin review before storefront display.'
          : ' Remains live on storefront.';

      setFeedback({
        variant: 'success',
        message: `${wasEditing ? 'Updated' : 'Created'} "${finalProduct.name}" (${finalProduct.sku}).${statusNote}`,
      });
      setModalOpen(false);
      await refreshAll();
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to save product.');
      if (savedProduct) {
        setEditingProduct(savedProduct);
        setFormError(
          `Product "${savedProduct.name}" was saved, but updating gallery images failed: ${parsed.message}`
        );
        void refreshAll();
      } else {
        setFormError(parsed.message);
        setFormValidationErrors(parsed.validationErrors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleOpenInventoryModal = (product) => {
    setInventoryTarget(product);
    setInventoryForm({
      price: product.price != null ? String(product.price) : '',
      stockQuantity: product.stockQuantity != null ? String(product.stockQuantity) : '0',
    });
    setInventoryError('');
    setInventoryFieldErrors({});
  };

  const handleInventoryFormChange = (nextValues, changedField) => {
    setInventoryForm(nextValues);
    if (changedField) {
      setInventoryFieldErrors((prev) => {
        if (!prev[changedField]) return prev;
        const copy = { ...prev };
        delete copy[changedField];
        return copy;
      });
    }
    if (inventoryError) {
      setInventoryError('');
    }
  };

  const handleSubmitInventory = async (event) => {
    event.preventDefault();
    if (!inventoryTarget) return;

    const clientErrors = validateQuickInventoryForm(inventoryForm);
    if (Object.keys(clientErrors).length > 0) {
      setInventoryFieldErrors(clientErrors);
      setInventoryError('Please fix the highlighted pricing and stock fields.');
      return;
    }

    const priceNum = Number(String(inventoryForm.price).trim());
    const stockNum = Number(String(inventoryForm.stockQuantity).trim());

    setInventorySaving(true);
    setInventoryError('');
    setInventoryFieldErrors({});
    try {
      const updated = await updateSellerProductInventory(inventoryTarget.id, {
        price: priceNum,
        stockQuantity: stockNum,
      });
      setFeedback({
        variant: 'success',
        message: `Updated price (${formatINR(updated.price)}) and stock (${updated.stockQuantity}) for "${updated.name}".`,
      });
      setInventoryTarget(null);
      await refreshAll();
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to update price and stock.');
      setInventoryError(parsed.message);
      setInventoryFieldErrors(parsed.validationErrors || {});
    } finally {
      setInventorySaving(false);
    }
  };

  const handleConfirmStatusToggle = async () => {
    if (!statusTarget) return;
    setStatusUpdating(true);
    try {
      const nextActive = !statusTarget.active;
      const updated = await updateSellerProductStatus(statusTarget.id, nextActive);
      setFeedback({
        variant: 'success',
        message: `"${updated.name}" (${updated.sku}) is now ${updated.active ? 'active' : 'inactive'}.`,
      });
      setStatusTarget(null);
      await refreshAll();
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to update product status.');
      setFeedback({ variant: 'error', message: parsed.message });
      setStatusTarget(null);
    } finally {
      setStatusUpdating(false);
    }
  };

  const handleConfirmPermanentDelete = async () => {
    if (!permanentDeleteTarget) return;
    setPermanentlyDeleting(true);
    const target = permanentDeleteTarget;
    try {
      const res = await permanentlyDeleteSellerProduct(target.id);
      setFeedback({
        variant: 'success',
        message: res?.message || `Product "${target.name}" (${target.sku}) was permanently deleted.`,
      });
      setPermanentDeleteTarget(null);
      if (productsPage.content.length <= 1 && page > 0) {
        setPage((p) => Math.max(0, p - 1));
        await loadSellerMetadata();
      } else {
        await refreshAll();
      }
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to permanently delete product.');
      setFeedback({ variant: 'error', message: parsed.message });
      setPermanentDeleteTarget(null);
    } finally {
      setPermanentlyDeleting(false);
    }
  };

  return (
    <SellerProductsView
      seller={seller}
      stats={stats}
      productsPage={productsPage}
      categories={categories}
      searchInput={searchInput}
      categoryFilter={categoryFilter}
      approvalFilter={approvalFilter}
      statusFilter={statusFilter}
      stockFilter={stockFilter}
      sortOption={sortOption}
      loading={loading}
      listError={listError}
      feedback={feedback}
      modalOpen={modalOpen}
      editingProduct={editingProduct}
      submitting={submitting}
      formError={formError}
      formValidationErrors={formValidationErrors}
      inventoryTarget={inventoryTarget}
      inventoryForm={inventoryForm}
      inventorySaving={inventorySaving}
      inventoryError={inventoryError}
      inventoryFieldErrors={inventoryFieldErrors}
      statusTarget={statusTarget}
      statusUpdating={statusUpdating}
      permanentDeleteTarget={permanentDeleteTarget}
      permanentlyDeleting={permanentlyDeleting}
      onSearchInputChange={setSearchInput}
      onSearchSubmit={(val) => {
        setDebouncedSearch(val.trim());
        setPage(0);
      }}
      onCategoryFilterChange={(val) => {
        setCategoryFilter(val);
        setPage(0);
      }}
      onApprovalFilterChange={(val) => {
        setApprovalFilter(val);
        setPage(0);
      }}
      onStatusFilterChange={(val) => {
        setStatusFilter(val);
        setPage(0);
      }}
      onStockFilterChange={(val) => {
        setStockFilter(val);
        setPage(0);
      }}
      onSortOptionChange={(val) => {
        setSortOption(val);
        setPage(0);
      }}
      onClearFilters={() => {
        setSearchInput('');
        setDebouncedSearch('');
        setCategoryFilter('ALL');
        setApprovalFilter('ALL');
        setStatusFilter('ALL');
        setStockFilter('ALL');
        setSortOption('updatedAt:desc');
        setPage(0);
      }}
      onPageChange={setPage}
      onRefresh={refreshAll}
      onDismissFeedback={() => setFeedback({ variant: 'success', message: '' })}
      onOpenAddModal={() => {
        setEditingProduct(null);
        setFormError('');
        setFormValidationErrors({});
        setModalOpen(true);
      }}
      onOpenEditModal={(product) => {
        setEditingProduct(product);
        setFormError('');
        setFormValidationErrors({});
        setModalOpen(true);
      }}
      onCloseModal={() => !submitting && setModalOpen(false)}
      onFormSubmit={handleFormSubmit}
      onOpenInventoryModal={handleOpenInventoryModal}
      onInventoryFormChange={handleInventoryFormChange}
      onCloseInventoryModal={() => {
        if (!inventorySaving) {
          setInventoryTarget(null);
          setInventoryFieldErrors({});
        }
      }}
      onSubmitInventory={handleSubmitInventory}
      onSelectStatusTarget={setStatusTarget}
      onCancelStatusToggle={() => !statusUpdating && setStatusTarget(null)}
      onConfirmStatusToggle={handleConfirmStatusToggle}
      onSelectPermanentDeleteTarget={setPermanentDeleteTarget}
      onCancelPermanentDelete={() => !permanentlyDeleting && setPermanentDeleteTarget(null)}
      onConfirmPermanentDelete={handleConfirmPermanentDelete}
    />
  );
}

export default SellerProducts;
