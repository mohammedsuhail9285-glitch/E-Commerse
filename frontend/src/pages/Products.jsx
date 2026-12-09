import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ArrowUpDown, ChevronLeft, ChevronRight, IndianRupee, RotateCcw } from 'lucide-react';
import { getCategories, getProducts, extractApiError } from '../services/productService';
import {
  buildPaginationItems,
  DEFAULT_PAGE_SIZE,
  parsePageParam,
  resolveSortOption,
  SORT_OPTIONS,
  validatePriceRange,
} from '../utils/productDiscovery';
import SearchBar from '../components/product/SearchBar';
import CategoryFilter from '../components/product/CategoryFilter';
import ProductGrid from '../components/product/ProductGrid';
import Loading from '../components/common/Loading';
import EmptyState from '../components/common/EmptyState';
import AlertBanner from '../components/common/AlertBanner';

export function ProductsView({
  categories = [],
  productPage = {
    content: [],
    page: 0,
    size: DEFAULT_PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  },
  searchInput = '',
  urlSearch = '',
  urlCategory = 'ALL',
  minPriceInput = '',
  maxPriceInput = '',
  urlMinPrice = '',
  urlMaxPrice = '',
  selectedSort = 'featured',
  currentPage = 0,
  invalidPageError = '',
  priceError = '',
  loading = false,
  error = '',
  onSearchChange = () => {},
  onSearchSubmit = () => {},
  onSelectCategory = () => {},
  onMinPriceChange = () => {},
  onMaxPriceChange = () => {},
  onApplyPriceFilter = (event) => event.preventDefault(),
  onSortChange = () => {},
  onClearFilters = () => {},
  onPageChange = () => {},
  onRetry = () => {},
}) {
  const safePage = productPage || {
    content: [],
    page: 0,
    size: DEFAULT_PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  };
  const items = Array.isArray(safePage.content) ? safePage.content : [];
  const hasActiveFilters =
    Boolean(urlSearch) ||
    urlCategory !== 'ALL' ||
    Boolean(urlMinPrice) ||
    Boolean(urlMaxPrice) ||
    selectedSort !== 'featured';

  const isOutOfRangePage =
    !loading &&
    !error &&
    !invalidPageError &&
    safePage.totalElements > 0 &&
    items.length === 0 &&
    currentPage >= safePage.totalPages;

  const pageSize = safePage.size || DEFAULT_PAGE_SIZE;
  const rangeStart = items.length > 0 ? safePage.page * pageSize + 1 : 0;
  const rangeEnd = items.length > 0 ? rangeStart + items.length - 1 : 0;
  const paginationItems = buildPaginationItems(safePage.page, safePage.totalPages);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 border-b border-slate-200 pb-6 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            Product Catalogue
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Browse curated active products across categories with transparent INR pricing.
          </p>
        </div>

        <div className="text-sm font-medium text-slate-600" aria-live="polite">
          {loading ? (
            <span>Updating catalogue...</span>
          ) : (
            <span>
              {safePage.totalElements} {safePage.totalElements === 1 ? 'product' : 'products'} found
              {safePage.totalPages > 0 && items.length > 0
                ? ` · Page ${safePage.page + 1} of ${safePage.totalPages}`
                : ''}
            </span>
          )}
        </div>
      </div>

      <section
        aria-label="Search and filter controls"
        className="space-y-4 rounded-xl border border-slate-200 bg-white p-4 shadow-sm"
      >
        <div className="flex flex-col gap-3 lg:flex-row lg:items-end lg:justify-between">
          <div className="w-full lg:max-w-md">
            <SearchBar
              value={searchInput}
              onChange={onSearchChange}
              onSubmit={onSearchSubmit}
              className="w-full"
            />
          </div>

          <div className="flex flex-wrap items-end gap-3">
            <form
              onSubmit={onApplyPriceFilter}
              className="flex flex-wrap items-end gap-2"
              aria-label="Filter by price range"
              noValidate
            >
              <div>
                <label
                  htmlFor="min-price-input"
                  className="mb-1 block text-xs font-medium text-slate-600"
                >
                  Min Price (INR)
                </label>
                <div className="relative">
                  <IndianRupee className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
                  <input
                    id="min-price-input"
                    type="number"
                    min="0"
                    step="1"
                    inputMode="decimal"
                    value={minPriceInput}
                    onChange={(event) => onMinPriceChange(event.target.value)}
                    placeholder="0"
                    className="w-28 rounded-lg border border-slate-300 bg-white py-2 pl-7 pr-2.5 text-sm text-slate-900 placeholder:text-slate-400 transition focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
                  />
                </div>
              </div>

              <div>
                <label
                  htmlFor="max-price-input"
                  className="mb-1 block text-xs font-medium text-slate-600"
                >
                  Max Price (INR)
                </label>
                <div className="relative">
                  <IndianRupee className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
                  <input
                    id="max-price-input"
                    type="number"
                    min="0"
                    step="1"
                    inputMode="decimal"
                    value={maxPriceInput}
                    onChange={(event) => onMaxPriceChange(event.target.value)}
                    placeholder="Any"
                    className="w-28 rounded-lg border border-slate-300 bg-white py-2 pl-7 pr-2.5 text-sm text-slate-900 placeholder:text-slate-400 transition focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
                  />
                </div>
              </div>

              <button
                type="submit"
                className="rounded-lg border border-slate-300 bg-slate-50 px-3.5 py-2 text-sm font-semibold text-slate-700 transition hover:border-slate-400 hover:bg-slate-100"
              >
                Apply
              </button>
            </form>

            <div>
              <label
                htmlFor="sort-select"
                className="mb-1 block text-xs font-medium text-slate-600"
              >
                Sort By
              </label>
              <div className="flex items-center gap-2">
                <ArrowUpDown className="h-4 w-4 text-slate-400" aria-hidden="true" />
                <select
                  id="sort-select"
                  value={selectedSort}
                  onChange={(event) => onSortChange(event.target.value)}
                  className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-700 transition focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
                >
                  {SORT_OPTIONS.map((option) => (
                    <option key={option.value} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            {hasActiveFilters && (
              <button
                type="button"
                onClick={onClearFilters}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm font-medium text-slate-600 transition hover:border-slate-300 hover:bg-slate-50 hover:text-slate-900"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Clear All Filters
              </button>
            )}
          </div>
        </div>

        {priceError && (
          <p role="alert" className="text-xs font-medium text-rose-600">
            {priceError}
          </p>
        )}

        <div className="border-t border-slate-100 pt-3">
          <CategoryFilter
            categories={categories}
            selectedCategory={urlCategory}
            onSelectCategory={onSelectCategory}
          />
        </div>
      </section>

      {error && (
        <AlertBanner
          variant="error"
          message={error}
          action={
            <div className="flex items-center gap-2">
              {hasActiveFilters && (
                <button
                  type="button"
                  onClick={onClearFilters}
                  className="rounded-md border border-rose-300 bg-white px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-50"
                >
                  Reset Filters
                </button>
              )}
              <button
                type="button"
                onClick={onRetry}
                className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
              >
                Retry
              </button>
            </div>
          }
        />
      )}

      {invalidPageError ? (
        <EmptyState
          title="Invalid page requested"
          description={invalidPageError}
          actionLabel="Go to Page 1"
          onAction={() => onPageChange(0)}
        />
      ) : loading ? (
        <Loading variant="grid" count={8} label="Loading products..." />
      ) : isOutOfRangePage ? (
        <EmptyState
          title="Page out of range"
          description={`Page ${currentPage + 1} does not exist. There ${
            safePage.totalPages === 1 ? 'is 1 page' : `are ${safePage.totalPages} pages`
          } of matching products.`}
          actionLabel="Go to Page 1"
          onAction={() => onPageChange(0)}
        />
      ) : items.length === 0 ? (
        <EmptyState
          title="No matching products found"
          description={
            hasActiveFilters
              ? 'No active products match your current search, category, or price filters.'
              : 'There are currently no active products in the store catalogue.'
          }
          actionLabel={hasActiveFilters ? 'Clear All Filters' : undefined}
          onAction={hasActiveFilters ? onClearFilters : undefined}
        />
      ) : (
        <>
          <ProductGrid products={items} />

          {safePage.totalPages > 0 && (
            <nav
              aria-label="Pagination"
              className="flex flex-col gap-3 border-t border-slate-200 pt-6 sm:flex-row sm:items-center sm:justify-between"
            >
              <p className="text-sm text-slate-600">
                Showing{' '}
                <span className="font-semibold text-slate-900">
                  {rangeStart}&ndash;{rangeEnd}
                </span>{' '}
                of <span className="font-semibold text-slate-900">{safePage.totalElements}</span>{' '}
                {safePage.totalElements === 1 ? 'product' : 'products'} &bull; Page{' '}
                <span className="font-semibold text-slate-900">{safePage.page + 1}</span> of{' '}
                <span className="font-semibold text-slate-900">{safePage.totalPages}</span>
              </p>

              {safePage.totalPages > 1 && (
                <div className="flex flex-wrap items-center gap-1.5">
                  <button
                    type="button"
                    disabled={safePage.first}
                    onClick={() => onPageChange(Math.max(0, safePage.page - 1))}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    <ChevronLeft className="h-4 w-4" />
                    Previous
                  </button>

                  {paginationItems.map((entry) =>
                    typeof entry === 'string' ? (
                      <span
                        key={entry}
                        aria-hidden="true"
                        className="px-1.5 text-sm text-slate-400"
                      >
                        ...
                      </span>
                    ) : (
                      <button
                        key={entry}
                        type="button"
                        onClick={() => onPageChange(entry)}
                        aria-current={entry === safePage.page ? 'page' : undefined}
                        className={`min-w-[2.25rem] rounded-lg border px-2.5 py-1.5 text-sm font-medium transition ${
                          entry === safePage.page
                            ? 'border-brand-600 bg-brand-600 text-white shadow-sm'
                            : 'border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
                        }`}
                      >
                        {entry + 1}
                      </button>
                    )
                  )}

                  <button
                    type="button"
                    disabled={safePage.last}
                    onClick={() => onPageChange(safePage.page + 1)}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    Next
                    <ChevronRight className="h-4 w-4" />
                  </button>
                </div>
              )}
            </nav>
          )}
        </>
      )}
    </div>
  );
}

export function Products() {
  const [searchParams, setSearchParams] = useSearchParams();

  const urlSearch = searchParams.get('search') || '';
  const urlCategory = searchParams.get('category') || 'ALL';
  const urlMinPrice = searchParams.get('minPrice') || '';
  const urlMaxPrice = searchParams.get('maxPrice') || '';
  const resolvedSort = resolveSortOption(searchParams.get('sort'));
  const urlSort = resolvedSort.value;
  const pageState = parsePageParam(searchParams.get('page'));

  const [searchInput, setSearchInput] = useState(urlSearch);
  const [minPriceInput, setMinPriceInput] = useState(urlMinPrice);
  const [maxPriceInput, setMaxPriceInput] = useState(urlMaxPrice);
  const [priceError, setPriceError] = useState('');
  const [categories, setCategories] = useState([]);
  const [productPage, setProductPage] = useState({
    content: [],
    page: 0,
    size: DEFAULT_PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    setSearchInput(urlSearch);
  }, [urlSearch]);

  useEffect(() => {
    setMinPriceInput(urlMinPrice);
    setMaxPriceInput(urlMaxPrice);
    setPriceError('');
  }, [urlMinPrice, urlMaxPrice]);

  const updateQueryParams = useCallback(
    (updates) => {
      setSearchParams((prev) => {
        const next = new URLSearchParams(prev);
        Object.entries(updates).forEach(([key, value]) => {
          if (
            value === undefined ||
            value === null ||
            value === '' ||
            value === 'ALL' ||
            (key === 'page' && value === 0) ||
            (key === 'sort' && value === 'featured')
          ) {
            next.delete(key);
          } else {
            next.set(key, String(value));
          }
        });
        return next;
      });
    },
    [setSearchParams]
  );

  // Debounce typed search updates into URL query params while preserving other filters
  useEffect(() => {
    const trimmed = searchInput.trim();
    if (trimmed === urlSearch) {
      return undefined;
    }
    const timer = setTimeout(() => {
      updateQueryParams({ search: trimmed, page: 0 });
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput, urlSearch, updateQueryParams]);

  const loadCategories = useCallback(async () => {
    try {
      const data = await getCategories(false);
      setCategories(Array.isArray(data) ? data : []);
    } catch {
      // Categories fallback cleanly to empty list while product fetch displays error banner
    }
  }, []);

  const loadProducts = useCallback(async () => {
    if (!pageState.valid) {
      setError('');
      setLoading(false);
      return;
    }

    const priceValidation = validatePriceRange(urlMinPrice, urlMaxPrice);
    if (!priceValidation.valid) {
      setError(priceValidation.error);
      setLoading(false);
      return;
    }

    setLoading(true);
    setError('');
    try {
      const data = await getProducts({
        search: urlSearch,
        category: urlCategory,
        minPrice: urlMinPrice,
        maxPrice: urlMaxPrice,
        includeInactive: false,
        sortBy: resolvedSort.sortBy,
        sortDir: resolvedSort.sortDir,
        page: pageState.page,
        size: DEFAULT_PAGE_SIZE,
      });
      setProductPage(data);
    } catch (err) {
      const parsed = extractApiError(
        err,
        'Unable to load products. Please verify the backend is running.'
      );
      setError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, [
    urlSearch,
    urlCategory,
    urlMinPrice,
    urlMaxPrice,
    resolvedSort.sortBy,
    resolvedSort.sortDir,
    pageState.valid,
    pageState.page,
  ]);

  useEffect(() => {
    loadCategories();
  }, [loadCategories]);

  useEffect(() => {
    loadProducts();
  }, [loadProducts]);

  const handleApplyPriceFilter = (event) => {
    event.preventDefault();
    const validation = validatePriceRange(minPriceInput, maxPriceInput);
    if (!validation.valid) {
      setPriceError(validation.error);
      return;
    }
    setPriceError('');
    updateQueryParams({
      minPrice: validation.minPrice === null ? '' : minPriceInput.trim(),
      maxPrice: validation.maxPrice === null ? '' : maxPriceInput.trim(),
      page: 0,
    });
  };

  const handleClearFilters = () => {
    setSearchInput('');
    setMinPriceInput('');
    setMaxPriceInput('');
    setPriceError('');
    setError('');
    setSearchParams({});
  };

  return (
    <ProductsView
      categories={categories}
      productPage={productPage}
      searchInput={searchInput}
      urlSearch={urlSearch}
      urlCategory={urlCategory}
      minPriceInput={minPriceInput}
      maxPriceInput={maxPriceInput}
      urlMinPrice={urlMinPrice}
      urlMaxPrice={urlMaxPrice}
      selectedSort={urlSort}
      currentPage={pageState.page}
      invalidPageError={pageState.valid ? '' : pageState.error}
      priceError={priceError}
      loading={loading}
      error={error}
      onSearchChange={setSearchInput}
      onSearchSubmit={(val) => updateQueryParams({ search: val.trim(), page: 0 })}
      onSelectCategory={(cat) => updateQueryParams({ category: cat, page: 0 })}
      onMinPriceChange={(val) => {
        setMinPriceInput(val);
        if (priceError) setPriceError('');
      }}
      onMaxPriceChange={(val) => {
        setMaxPriceInput(val);
        if (priceError) setPriceError('');
      }}
      onApplyPriceFilter={handleApplyPriceFilter}
      onSortChange={(nextSort) => updateQueryParams({ sort: nextSort, page: 0 })}
      onClearFilters={handleClearFilters}
      onPageChange={(nextPage) => updateQueryParams({ page: nextPage })}
      onRetry={loadProducts}
    />
  );
}

export default Products;
