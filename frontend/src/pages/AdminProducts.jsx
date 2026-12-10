import { useCallback, useEffect, useState } from 'react';
import {
  Ban,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Pencil,
  Plus,
  Trash2,
  X,
  XCircle,
} from 'lucide-react';
import {
  createProduct,
  deactivateProduct,
  deleteProductImage,
  extractApiError,
  getCategories,
  permanentlyDeleteProduct,
  reorderProductImages,
  replaceProductImage,
  setPrimaryProductImage,
  updateProduct,
  uploadProductImages,
} from '../services/productService';
import {
  approveAdminProduct,
  fetchAdminModerationProducts,
  rejectAdminProduct,
} from '../services/adminService';
import { syncProductGallery } from '../utils/productGallerySync';
import useEscapeKey from '../utils/useEscapeKey';
import { formatINR } from '../utils/formatCurrency';
import { resolvePrimaryImageUrl } from '../utils/productImages';
import ProductImage from '../components/product/ProductImage';
import SearchBar from '../components/product/SearchBar';
import Loading from '../components/common/Loading';
import EmptyState from '../components/common/EmptyState';
import AlertBanner from '../components/common/AlertBanner';
import ConfirmDialog from '../components/common/ConfirmDialog';
import AdminNav from '../components/admin/AdminNav';
import ProductFormModal from '../components/admin/ProductFormModal';
import { ProductApprovalBadge } from '../components/seller/SellerStatusBadge';
import {
  SELLER_STORE_STATUS_META,
  resolveSellerStoreStatusKey,
} from '../services/sellerProductService';

export function SellerStoreStatusBadge({ approvalStatus, active }) {
  const statusKey = resolveSellerStoreStatusKey(approvalStatus, active);
  const meta = statusKey ? SELLER_STORE_STATUS_META[statusKey] : null;
  if (!meta) {
    return null;
  }
  return (
    <span
      title={meta.title}
      className={`inline-flex items-center rounded-full px-2 py-0.5 text-[11px] font-semibold ${meta.className}`}
    >
      {meta.label}
    </span>
  );
}

export function ProductRejectModal({
  target,
  reason,
  submitting,
  error,
  onReasonChange,
  onCancel,
  onConfirm,
}) {
  useEscapeKey(Boolean(target), onCancel, submitting);

  if (!target) {
    return null;
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="reject-product-dialog-title"
    >
      <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-xl">
        <div className="flex items-start justify-between gap-3">
          <div>
            <h3 id="reject-product-dialog-title" className="text-base font-bold text-slate-900">
              Reject Product Listing
            </h3>
            <p className="mt-0.5 text-xs text-slate-500">
              {target.name} ({target.sku})
            </p>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onCancel}
            aria-label="Close rejection dialog"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <form onSubmit={onConfirm} className="mt-4 space-y-4">
          {error && <AlertBanner variant="error" message={error} />}
          <div>
            <label htmlFor="reject-product-reason" className="block text-sm font-medium text-slate-700">
              Rejection Reason <span className="text-rose-500">*</span>
            </label>
            <textarea
              id="reject-product-reason"
              rows={3}
              value={reason}
              onChange={(event) => onReasonChange(event.target.value)}
              placeholder="Explain what the seller needs to update (at least 5 characters)..."
              className="mt-1.5 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
            />
          </div>

          <div className="flex items-center justify-end gap-2 border-t border-slate-100 pt-3">
            <button
              type="button"
              disabled={submitting}
              onClick={onCancel}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-60"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="rounded-lg bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:opacity-60"
            >
              {submitting ? 'Rejecting...' : 'Confirm Rejection'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

function ProductActionButtons({
  product,
  moderatingId,
  onEdit,
  onApprove,
  onOpenReject,
  onDeactivate,
  onPermanentDelete,
  wrap = false,
}) {
  const approvalStatus = product.approvalStatus;
  const canApprove = approvalStatus === 'PENDING_REVIEW' || approvalStatus === 'REJECTED';
  const canReject = approvalStatus === 'PENDING_REVIEW' || approvalStatus === 'APPROVED';
  const isModerating = moderatingId === product.id;

  return (
    <div className={`inline-flex items-center gap-1.5 ${wrap ? 'flex-wrap justify-end' : ''}`}>
      {canApprove && (
        <button
          type="button"
          disabled={isModerating}
          onClick={() => onApprove(product)}
          className="inline-flex items-center gap-1 rounded-lg border border-emerald-200 bg-emerald-50 px-2.5 py-1.5 text-xs font-semibold text-emerald-700 transition hover:bg-emerald-100 disabled:opacity-50"
        >
          <CheckCircle2 className="h-3.5 w-3.5" />
          Approve
        </button>
      )}
      {canReject && (
        <button
          type="button"
          disabled={isModerating}
          onClick={() => onOpenReject(product)}
          className="inline-flex items-center gap-1 rounded-lg border border-rose-200 bg-white px-2.5 py-1.5 text-xs font-medium text-rose-700 transition hover:bg-rose-50 disabled:opacity-50"
        >
          <XCircle className="h-3.5 w-3.5" />
          Reject
        </button>
      )}
      <button
        type="button"
        onClick={() => onEdit(product)}
        className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 transition hover:bg-slate-50"
      >
        <Pencil className="h-3.5 w-3.5" />
        Edit
      </button>
      <button
        type="button"
        disabled={!product.active}
        onClick={() => onDeactivate(product)}
        title={product.active ? 'Deactivate product' : 'Product is already inactive'}
        className="inline-flex items-center gap-1 rounded-lg border border-amber-200 bg-white px-2.5 py-1.5 text-xs font-medium text-amber-700 transition hover:bg-amber-50 disabled:cursor-not-allowed disabled:border-slate-200 disabled:text-slate-400 disabled:hover:bg-white"
      >
        <Ban className="h-3.5 w-3.5" />
        Deactivate
      </button>
      <button
        type="button"
        onClick={() => onPermanentDelete(product)}
        title="Permanently delete product"
        className="inline-flex items-center gap-1 rounded-lg border border-rose-300 bg-rose-50 px-2.5 py-1.5 text-xs font-semibold text-rose-700 transition hover:bg-rose-100"
      >
        <Trash2 className="h-3.5 w-3.5" />
        Delete Permanently
      </button>
    </div>
  );
}

export function AdminProductsView({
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
  loading = false,
  listError = '',
  feedback = { variant: 'success', message: '' },
  modalOpen = false,
  editingProduct = null,
  submitting = false,
  formError = '',
  formValidationErrors = {},
  rejectTarget = null,
  rejectReason = '',
  rejectError = '',
  moderatingId = null,
  rejecting = false,
  deactivateTarget = null,
  deactivating = false,
  permanentDeleteTarget = null,
  permanentlyDeleting = false,
  onSearchInputChange = () => {},
  onSearchSubmit = () => {},
  onCategoryFilterChange = () => {},
  onApprovalFilterChange = () => {},
  onStatusFilterChange = () => {},
  onPageChange = () => {},
  onRetryLoad = () => {},
  onDismissFeedback = () => {},
  onOpenAddModal = () => {},
  onOpenEditModal = () => {},
  onCloseModal = () => {},
  onFormSubmit = () => {},
  onApproveProduct = () => {},
  onOpenRejectDialog = () => {},
  onRejectReasonChange = () => {},
  onCancelReject = () => {},
  onConfirmReject = () => {},
  onSelectDeactivateTarget = () => {},
  onCancelDeactivate = () => {},
  onConfirmDeactivate = () => {},
  onSelectPermanentDeleteTarget = () => {},
  onCancelPermanentDelete = () => {},
  onConfirmPermanentDelete = () => {},
}) {
  const items = Array.isArray(productsPage?.content) ? productsPage.content : [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 border-b border-slate-200 pb-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            Product Management
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Create, update, deactivate, or permanently delete unreferenced catalogue products.
          </p>
        </div>

        <button
          type="button"
          onClick={onOpenAddModal}
          className="inline-flex items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm transition hover:bg-brand-700 focus:outline-none focus:ring-2 focus:ring-brand-500 focus:ring-offset-2"
        >
          <Plus className="h-4 w-4" />
          Add Product
        </button>
      </div>

      <AdminNav />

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
              onClick={onRetryLoad}
              className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
            >
              Retry
            </button>
          }
        />
      )}

      <div className="flex flex-col gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm lg:flex-row lg:items-center lg:justify-between">
        <SearchBar
          value={searchInput}
          onChange={onSearchInputChange}
          onSubmit={onSearchSubmit}
          className="w-full lg:max-w-md"
        />

        <div className="flex flex-wrap items-center gap-3">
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
            aria-label="Filter by product moderation status"
            value={approvalFilter}
            onChange={(event) => onApprovalFilterChange(event.target.value)}
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
          >
            <option value="ALL">All Reviews</option>
            <option value="PENDING_REVIEW">Pending Review</option>
            <option value="APPROVED">Approved</option>
            <option value="REJECTED">Rejected</option>
          </select>

          <select
            aria-label="Filter by product status"
            value={statusFilter}
            onChange={(event) => onStatusFilterChange(event.target.value)}
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 focus:border-brand-600 focus:outline-none"
          >
            <option value="ALL">All Statuses</option>
            <option value="ACTIVE">Active Only</option>
            <option value="INACTIVE">Inactive Only</option>
          </select>
        </div>
      </div>

      {loading ? (
        <Loading label="Loading product inventory..." />
      ) : items.length === 0 ? (
        <EmptyState
          title="No products match your criteria"
          description="Add a new product or adjust your search and status filters."
          actionLabel="Add Product"
          onAction={onOpenAddModal}
        />
      ) : (
        <>
          {/* Desktop table view */}
          <div className="hidden overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm md:block">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-4 py-3.5">Product</th>
                    <th className="px-4 py-3.5">Seller &amp; SKU</th>
                    <th className="px-4 py-3.5">Category</th>
                    <th className="px-4 py-3.5">Price &amp; Stock</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-4 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {items.map((product) => (
                    <tr key={product.id} className="transition hover:bg-slate-50/70">
                      <td className="px-4 py-3.5">
                        <div className="flex items-center gap-3">
                          <div className="h-11 w-11 shrink-0 overflow-hidden rounded-lg border border-slate-200 bg-slate-100">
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
                              <p className="mt-1 max-w-xs text-[11px] text-rose-700">
                                Rejected: {product.moderationReason}
                              </p>
                            )}
                          </div>
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <div className="text-xs font-semibold text-slate-800">
                          {product.sellerName || 'ShopSphere Direct'}
                        </div>
                        <div className="mt-0.5 flex items-center gap-1.5">
                          <SellerStoreStatusBadge
                            approvalStatus={product.sellerApprovalStatus}
                            active={product.sellerActive}
                          />
                          <span className="font-mono text-xs text-slate-500">{product.sku}</span>
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-slate-700">
                        {product.category}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <div className="font-semibold text-slate-900">{formatINR(product.price)}</div>
                        <div className="text-xs text-slate-500">Stock: {product.stockQuantity}</div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5">
                        <div className="flex flex-wrap items-center gap-1.5">
                          {product.approvalStatus && (
                            <ProductApprovalBadge status={product.approvalStatus} />
                          )}
                          {product.active ? (
                            <span className="inline-flex rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700 ring-1 ring-inset ring-emerald-600/20">
                              Active
                            </span>
                          ) : (
                            <span className="inline-flex rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-600 ring-1 ring-inset ring-slate-500/20">
                              Inactive
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-right">
                        <ProductActionButtons
                          product={product}
                          moderatingId={moderatingId}
                          onEdit={onOpenEditModal}
                          onApprove={onApproveProduct}
                          onOpenReject={onOpenRejectDialog}
                          onDeactivate={onSelectDeactivateTarget}
                          onPermanentDelete={onSelectPermanentDeleteTarget}
                        />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {/* Mobile card view */}
          <div className="space-y-3 md:hidden">
            {items.map((product) => (
              <div
                key={product.id}
                className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
              >
                <div className="flex items-start gap-3">
                  <div className="h-14 w-14 shrink-0 overflow-hidden rounded-lg border border-slate-200 bg-slate-100">
                    <ProductImage src={resolvePrimaryImageUrl(product)} alt={product.name} iconSize="h-5 w-5" />
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-start justify-between gap-2">
                      <h3 className="truncate font-semibold text-slate-900">{product.name}</h3>
                      <div className="flex flex-wrap items-center gap-1.5">
                        {product.approvalStatus && (
                          <ProductApprovalBadge status={product.approvalStatus} />
                        )}
                        <span
                          className={`shrink-0 rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                            product.active
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-slate-100 text-slate-600'
                          }`}
                        >
                          {product.active ? 'Active' : 'Inactive'}
                        </span>
                      </div>
                    </div>
                    <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-slate-500">
                      <span>{product.sellerName || 'ShopSphere Direct'}</span>
                      <SellerStoreStatusBadge
                        approvalStatus={product.sellerApprovalStatus}
                        active={product.sellerActive}
                      />
                      <span>
                        &bull; {product.brand} &bull; {product.category}
                      </span>
                    </div>
                    <p className="mt-1 font-mono text-xs text-slate-500">SKU: {product.sku}</p>
                    {product.approvalStatus === 'REJECTED' && product.moderationReason && (
                      <p className="mt-1 text-xs text-rose-700">Rejected: {product.moderationReason}</p>
                    )}
                    <div className="mt-3 flex flex-col gap-3 border-t border-slate-100 pt-3 sm:flex-row sm:items-center sm:justify-between">
                      <div className="text-sm font-bold text-slate-900">
                        {formatINR(product.price)}{' '}
                        <span className="font-normal text-xs text-slate-500">
                          (Stock: {product.stockQuantity})
                        </span>
                      </div>
                      <ProductActionButtons
                        product={product}
                        moderatingId={moderatingId}
                        onEdit={onOpenEditModal}
                        onApprove={onApproveProduct}
                        onOpenReject={onOpenRejectDialog}
                        onDeactivate={onSelectDeactivateTarget}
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
              aria-label="Admin product pagination"
              className="flex items-center justify-between border-t border-slate-200 pt-4"
            >
              <p className="text-sm text-slate-600">
                Page <span className="font-semibold text-slate-900">{productsPage.page + 1}</span> of{' '}
                <span className="font-semibold text-slate-900">{productsPage.totalPages}</span>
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
        onClose={onCloseModal}
        onSubmit={onFormSubmit}
      />

      <ConfirmDialog
        open={Boolean(deactivateTarget)}
        title="Deactivate Product"
        message={
          deactivateTarget
            ? `Are you sure you want to deactivate "${deactivateTarget.name}" (${deactivateTarget.sku})? It will no longer appear in the customer catalogue, but existing data will be preserved.`
            : ''
        }
        confirmLabel="Deactivate Product"
        loadingLabel="Deactivating..."
        loading={deactivating}
        onConfirm={onConfirmDeactivate}
        onCancel={onCancelDeactivate}
      />

      <ConfirmDialog
        open={Boolean(permanentDeleteTarget)}
        title="Permanently Delete Product"
        message={
          permanentDeleteTarget
            ? `Are you sure you want to permanently delete "${permanentDeleteTarget.name}" (${permanentDeleteTarget.sku})? Permanent deletion cannot be undone. Products referenced by existing customer orders cannot be permanently deleted and should be deactivated instead.`
            : ''
        }
        confirmLabel="Delete Permanently"
        loadingLabel="Deleting..."
        variant="danger"
        loading={permanentlyDeleting}
        onConfirm={onConfirmPermanentDelete}
        onCancel={onCancelPermanentDelete}
      />

      <ProductRejectModal
        target={rejectTarget}
        reason={rejectReason}
        submitting={rejecting}
        error={rejectError}
        onReasonChange={onRejectReasonChange}
        onCancel={onCancelReject}
        onConfirm={onConfirmReject}
      />
    </div>
  );
}

const ADMIN_GALLERY_HANDLERS = {
  uploadImages: uploadProductImages,
  replaceImage: replaceProductImage,
  setPrimaryImage: setPrimaryProductImage,
  reorderImages: reorderProductImages,
  deleteImage: deleteProductImage,
};

export function AdminProducts() {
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
  const [approvalFilter, setApprovalFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [categoryFilter, setCategoryFilter] = useState('ALL');
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [listError, setListError] = useState('');
  const [feedback, setFeedback] = useState({ variant: 'success', message: '' });

  // Add / Edit modal state
  const [modalOpen, setModalOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState('');
  const [formValidationErrors, setFormValidationErrors] = useState({});

  // Moderation state
  const [moderatingId, setModeratingId] = useState(null);
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectReason, setRejectReason] = useState('');
  const [rejectError, setRejectError] = useState('');
  const [rejecting, setRejecting] = useState(false);

  // Confirm deactivation dialog state
  const [deactivateTarget, setDeactivateTarget] = useState(null);
  const [deactivating, setDeactivating] = useState(false);

  // Confirm permanent deletion dialog state
  const [permanentDeleteTarget, setPermanentDeleteTarget] = useState(null);
  const [permanentlyDeleting, setPermanentlyDeleting] = useState(false);

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearch(searchInput.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const loadCategories = useCallback(async () => {
    try {
      const data = await getCategories(true);
      setCategories(Array.isArray(data) ? data : []);
    } catch {
      // Handled gracefully if main product load also catches server availability
    }
  }, []);

  const loadProducts = useCallback(async () => {
    setLoading(true);
    setListError('');
    try {
      const data = await fetchAdminModerationProducts({
        search: debouncedSearch,
        category: categoryFilter,
        approvalStatus: approvalFilter,
        active: statusFilter,
        sortBy: 'updatedAt',
        sortDir: 'desc',
        page,
        size: 15,
      });
      setProductsPage(data);
    } catch (err) {
      const parsed = extractApiError(err, 'Failed to load products from backend.');
      setListError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, [debouncedSearch, categoryFilter, approvalFilter, statusFilter, page]);

  useEffect(() => {
    loadCategories();
  }, [loadCategories]);

  useEffect(() => {
    loadProducts();
  }, [loadProducts]);

  const openAddModal = () => {
    setEditingProduct(null);
    setFormError('');
    setFormValidationErrors({});
    setModalOpen(true);
  };

  const openEditModal = (product) => {
    setEditingProduct(product);
    setFormError('');
    setFormValidationErrors({});
    setModalOpen(true);
  };

  const handleFormSubmit = async (payload, galleryChanges) => {
    setSubmitting(true);
    setFormError('');
    setFormValidationErrors({});
    let savedProduct = null;
    try {
      const wasEditing = Boolean(editingProduct);
      savedProduct = wasEditing
        ? await updateProduct(editingProduct.id, payload)
        : await createProduct(payload);

      const finalProduct = await syncProductGallery(
        savedProduct,
        galleryChanges,
        ADMIN_GALLERY_HANDLERS
      );

      setFeedback({
        variant: 'success',
        message: wasEditing
          ? `Updated "${finalProduct.name}" (${finalProduct.sku}) successfully.`
          : `Created "${finalProduct.name}" (${finalProduct.sku}) successfully.`,
      });
      setModalOpen(false);
      await Promise.all([loadProducts(), loadCategories()]);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to save product.');
      if (savedProduct) {
        // Product exists in PostgreSQL, switch modal into editing mode so retry does not hit duplicate SKU
        setEditingProduct(savedProduct);
        setFormError(
          `Product "${savedProduct.name}" was saved, but updating gallery images failed: ${parsed.message}`
        );
        void Promise.all([loadProducts(), loadCategories()]);
      } else {
        setFormError(parsed.message);
        setFormValidationErrors(parsed.validationErrors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleApproveProduct = async (product) => {
    setModeratingId(product.id);
    try {
      const approved = await approveAdminProduct(product.id);
      setFeedback({
        variant: 'success',
        message: `Approved "${approved.name}" (${approved.sku}) for storefront listing.`,
      });
      await loadProducts();
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to approve product.');
      setFeedback({ variant: 'error', message: parsed.message });
    } finally {
      setModeratingId(null);
    }
  };

  const handleOpenRejectDialog = (product) => {
    setRejectTarget(product);
    setRejectReason('');
    setRejectError('');
  };

  const handleConfirmReject = async (event) => {
    event.preventDefault();
    if (!rejectTarget) return;
    if (rejectReason.trim().length < 5) {
      setRejectError('Please provide a rejection reason (at least 5 characters).');
      return;
    }
    setRejecting(true);
    setRejectError('');
    try {
      const rejected = await rejectAdminProduct(rejectTarget.id, rejectReason);
      setFeedback({
        variant: 'success',
        message: `Rejected "${rejected.name}" (${rejected.sku}) and notified the seller.`,
      });
      setRejectTarget(null);
      setRejectReason('');
      await loadProducts();
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to reject product.');
      setRejectError(parsed.validationErrors?.reason || parsed.message);
    } finally {
      setRejecting(false);
    }
  };

  const handleConfirmDeactivate = async () => {
    if (!deactivateTarget) return;
    setDeactivating(true);
    try {
      const deactivated = await deactivateProduct(deactivateTarget.id);
      setFeedback({
        variant: 'success',
        message: `"${deactivated.name}" (${deactivated.sku}) has been deactivated and hidden from the customer catalogue.`,
      });
      setDeactivateTarget(null);
      await Promise.all([loadProducts(), loadCategories()]);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to deactivate product.');
      setFeedback({ variant: 'error', message: parsed.message });
      setDeactivateTarget(null);
    } finally {
      setDeactivating(false);
    }
  };

  const handleConfirmPermanentDelete = async () => {
    if (!permanentDeleteTarget) return;
    setPermanentlyDeleting(true);
    const target = permanentDeleteTarget;
    try {
      const deleted = await permanentlyDeleteProduct(target.id);
      setFeedback({
        variant: 'success',
        message:
          deleted?.message ||
          `Product "${target.name}" (${target.sku}) was permanently deleted.`,
      });
      setPermanentDeleteTarget(null);
      if (productsPage.content.length <= 1 && page > 0) {
        setPage((p) => Math.max(0, p - 1));
        await loadCategories();
      } else {
        await Promise.all([loadProducts(), loadCategories()]);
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
    <AdminProductsView
      productsPage={productsPage}
      categories={categories}
      searchInput={searchInput}
      categoryFilter={categoryFilter}
      approvalFilter={approvalFilter}
      statusFilter={statusFilter}
      loading={loading}
      listError={listError}
      feedback={feedback}
      modalOpen={modalOpen}
      editingProduct={editingProduct}
      submitting={submitting}
      formError={formError}
      formValidationErrors={formValidationErrors}
      rejectTarget={rejectTarget}
      rejectReason={rejectReason}
      rejectError={rejectError}
      moderatingId={moderatingId}
      rejecting={rejecting}
      deactivateTarget={deactivateTarget}
      deactivating={deactivating}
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
      onPageChange={setPage}
      onRetryLoad={loadProducts}
      onDismissFeedback={() => setFeedback({ variant: 'success', message: '' })}
      onOpenAddModal={openAddModal}
      onOpenEditModal={openEditModal}
      onCloseModal={() => !submitting && setModalOpen(false)}
      onFormSubmit={handleFormSubmit}
      onApproveProduct={handleApproveProduct}
      onOpenRejectDialog={handleOpenRejectDialog}
      onRejectReasonChange={setRejectReason}
      onCancelReject={() => !rejecting && setRejectTarget(null)}
      onConfirmReject={handleConfirmReject}
      onSelectDeactivateTarget={setDeactivateTarget}
      onCancelDeactivate={() => !deactivating && setDeactivateTarget(null)}
      onConfirmDeactivate={handleConfirmDeactivate}
      onSelectPermanentDeleteTarget={setPermanentDeleteTarget}
      onCancelPermanentDelete={() => !permanentlyDeleting && setPermanentDeleteTarget(null)}
      onConfirmPermanentDelete={handleConfirmPermanentDelete}
    />
  );
}

export default AdminProducts;
