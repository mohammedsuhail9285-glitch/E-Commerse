import { useCallback, useEffect, useState } from 'react';
import { Ban, ChevronLeft, ChevronRight, Pencil, Plus, Trash2 } from 'lucide-react';
import {
  createProduct,
  deactivateProduct,
  deleteProductImage,
  extractApiError,
  getCategories,
  getProducts,
  permanentlyDeleteProduct,
  reorderProductImages,
  replaceProductImage,
  setPrimaryProductImage,
  updateProduct,
  uploadProductImages,
} from '../services/productService';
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

function ProductActionButtons({ product, onEdit, onDeactivate, onPermanentDelete, wrap = false }) {
  return (
    <div className={`inline-flex items-center gap-2 ${wrap ? 'flex-wrap justify-end' : ''}`}>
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
  statusFilter = 'ALL',
  loading = false,
  listError = '',
  feedback = { variant: 'success', message: '' },
  modalOpen = false,
  editingProduct = null,
  submitting = false,
  formError = '',
  formValidationErrors = {},
  deactivateTarget = null,
  deactivating = false,
  permanentDeleteTarget = null,
  permanentlyDeleting = false,
  onSearchInputChange = () => {},
  onSearchSubmit = () => {},
  onCategoryFilterChange = () => {},
  onStatusFilterChange = () => {},
  onPageChange = () => {},
  onRetryLoad = () => {},
  onDismissFeedback = () => {},
  onOpenAddModal = () => {},
  onOpenEditModal = () => {},
  onCloseModal = () => {},
  onFormSubmit = () => {},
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
                    <th className="px-4 py-3.5">SKU</th>
                    <th className="px-4 py-3.5">Category</th>
                    <th className="px-4 py-3.5">Price</th>
                    <th className="px-4 py-3.5">Stock</th>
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
                          </div>
                        </div>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 font-mono text-xs text-slate-600">
                        {product.sku}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-slate-700">
                        {product.category}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 font-semibold text-slate-900">
                        {formatINR(product.price)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3.5 text-slate-700">
                        {product.stockQuantity}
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
                        <ProductActionButtons
                          product={product}
                          onEdit={onOpenEditModal}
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
                    <p className="mt-0.5 text-xs text-slate-500">
                      {product.brand} &bull; {product.category}
                    </p>
                    <p className="mt-1 font-mono text-xs text-slate-500">SKU: {product.sku}</p>
                    <div className="mt-3 flex flex-col gap-3 border-t border-slate-100 pt-3 sm:flex-row sm:items-center sm:justify-between">
                      <div className="text-sm font-bold text-slate-900">
                        {formatINR(product.price)}{' '}
                        <span className="font-normal text-xs text-slate-500">
                          (Stock: {product.stockQuantity})
                        </span>
                      </div>
                      <ProductActionButtons
                        product={product}
                        onEdit={onOpenEditModal}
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
    </div>
  );
}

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
      const activeParam =
        statusFilter === 'ACTIVE' ? true : statusFilter === 'INACTIVE' ? false : undefined;
      const data = await getProducts({
        search: debouncedSearch,
        category: categoryFilter,
        active: activeParam,
        includeInactive: true,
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
  }, [debouncedSearch, categoryFilter, statusFilter, page]);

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

  const applyGalleryChanges = async (savedProduct, galleryChanges) => {
    const items = Array.isArray(galleryChanges?.items) ? galleryChanges.items : [];
    const removedImageIds = Array.isArray(galleryChanges?.removedImageIds)
      ? galleryChanges.removedImageIds
      : [];

    let latestProduct = savedProduct;
    const productId = savedProduct.id;

    // 1. Replace existing images that have pending replacement files
    for (const item of items) {
      if (item.kind === 'existing' && item.id != null && item.replacementFile) {
        latestProduct = await replaceProductImage(productId, item.id, item.replacementFile);
      }
    }

    // 2. Delete removed existing images
    for (const removedId of removedImageIds) {
      latestProduct = await deleteProductImage(productId, removedId);
    }

    // 3. Collect newly staged uploads (including any replaced legacy image)
    const uploadEntries = [];
    for (const item of items) {
      const pendingFile =
        item.kind === 'staged'
          ? item.file
          : item.kind === 'legacy' && item.replacementFile
            ? item.replacementFile
            : null;
      if (pendingFile) {
        uploadEntries.push({ clientKey: item.clientKey, file: pendingFile });
      }
    }

    const uploadedIdByClientKey = new Map();
    if (uploadEntries.length > 0) {
      const priorIds = new Set(
        (latestProduct.images || []).filter((img) => img.id != null).map((img) => img.id)
      );
      latestProduct = await uploadProductImages(
        productId,
        uploadEntries.map((entry) => entry.file),
        null
      );
      const newlyCreated = (latestProduct.images || []).filter(
        (img) => img.id != null && !priorIds.has(img.id)
      );
      uploadEntries.forEach((entry, index) => {
        if (newlyCreated[index]?.id != null) {
          uploadedIdByClientKey.set(entry.clientKey, newlyCreated[index].id);
        }
      });
    }

    // 4. Resolve ordered DB IDs across existing, uploaded, and materialized legacy items
    const assignedLegacyIds = new Set();
    const resolvedIdByClientKey = new Map();
    const serverImages = latestProduct.images || [];

    for (const item of items) {
      if (item.kind === 'existing' && item.id != null) {
        resolvedIdByClientKey.set(item.clientKey, item.id);
        assignedLegacyIds.add(item.id);
      } else if (uploadedIdByClientKey.has(item.clientKey)) {
        const createdId = uploadedIdByClientKey.get(item.clientKey);
        resolvedIdByClientKey.set(item.clientKey, createdId);
        assignedLegacyIds.add(createdId);
      } else if (item.kind === 'legacy' && !item.replacementFile) {
        const matched = serverImages.find(
          (img) =>
            img.id != null &&
            !assignedLegacyIds.has(img.id) &&
            img.imageUrl === item.previewUrl
        );
        if (matched) {
          resolvedIdByClientKey.set(item.clientKey, matched.id);
          assignedLegacyIds.add(matched.id);
        }
      }
    }

    const orderedIds = items
      .map((item) => resolvedIdByClientKey.get(item.clientKey))
      .filter((id) => id != null);

    if (orderedIds.length > 1) {
      const currentOrder = serverImages.map((img) => img.id).filter((id) => id != null);
      const orderChanged =
        orderedIds.length === currentOrder.length &&
        orderedIds.some((id, idx) => id !== currentOrder[idx]);
      if (orderChanged) {
        latestProduct = await reorderProductImages(productId, orderedIds);
      }
    }

    // 5. Ensure chosen primary image matches the admin's selection
    const desiredPrimaryItem = items.find((item) => item.isPrimary) || items[0];
    const desiredPrimaryId = desiredPrimaryItem
      ? resolvedIdByClientKey.get(desiredPrimaryItem.clientKey)
      : null;

    if (desiredPrimaryId != null) {
      const currentPrimary = (latestProduct.images || []).find((img) => img.primary);
      if (!currentPrimary || currentPrimary.id !== desiredPrimaryId) {
        latestProduct = await setPrimaryProductImage(productId, desiredPrimaryId);
      }
    }

    return latestProduct;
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

      const finalProduct = await applyGalleryChanges(savedProduct, galleryChanges);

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
      statusFilter={statusFilter}
      loading={loading}
      listError={listError}
      feedback={feedback}
      modalOpen={modalOpen}
      editingProduct={editingProduct}
      submitting={submitting}
      formError={formError}
      formValidationErrors={formValidationErrors}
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
