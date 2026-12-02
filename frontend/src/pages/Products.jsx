import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ArrowUpDown, ChevronLeft, ChevronRight } from 'lucide-react';
import { getCategories, getProducts, extractApiError } from '../services/productService';
import SearchBar from '../components/product/SearchBar';
import CategoryFilter from '../components/product/CategoryFilter';
import ProductGrid from '../components/product/ProductGrid';
import Loading from '../components/common/Loading';
import EmptyState from '../components/common/EmptyState';
import AlertBanner from '../components/common/AlertBanner';

const SORT_OPTIONS = [
  { value: 'createdAt-desc', label: 'Newest Arrivals', sortBy: 'createdAt', sortDir: 'desc' },
  { value: 'price-asc', label: 'Price: Low to High', sortBy: 'price', sortDir: 'asc' },
  { value: 'price-desc', label: 'Price: High to Low', sortBy: 'price', sortDir: 'desc' },
  { value: 'name-asc', label: 'Name: A to Z', sortBy: 'name', sortDir: 'asc' },
];

export function Products() {
  const [searchParams, setSearchParams] = useSearchParams();

  const urlSearch = searchParams.get('search') || '';
  const urlCategory = searchParams.get('category') || 'ALL';
  const urlSort = searchParams.get('sort') || 'createdAt-desc';
  const urlPage = Math.max(0, Number.parseInt(searchParams.get('page') || '0', 10) || 0);

  const [searchInput, setSearchInput] = useState(urlSearch);
  const [categories, setCategories] = useState([]);
  const [productPage, setProductPage] = useState({
    content: [],
    page: 0,
    size: 12,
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

  const updateQueryParams = useCallback(
    (updates) => {
      const next = new URLSearchParams(searchParams);
      Object.entries(updates).forEach(([key, value]) => {
        if (value === undefined || value === null || value === '' || value === 'ALL' || (key === 'page' && value === 0)) {
          next.delete(key);
        } else {
          next.set(key, String(value));
        }
      });
      setSearchParams(next);
    },
    [searchParams, setSearchParams]
  );

  // Debounce typed search updates into URL query params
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
      // Categories fallback silently to empty list if product fetch also handles error banner
    }
  }, []);

  const loadProducts = useCallback(async () => {
    setLoading(true);
    setError('');
    const sortConfig = SORT_OPTIONS.find((opt) => opt.value === urlSort) || SORT_OPTIONS[0];
    try {
      const data = await getProducts({
        search: urlSearch,
        category: urlCategory,
        includeInactive: false,
        sortBy: sortConfig.sortBy,
        sortDir: sortConfig.sortDir,
        page: urlPage,
        size: 12,
      });
      setProductPage(data);
    } catch (err) {
      const parsed = extractApiError(err, 'Unable to load products. Please verify the backend is running.');
      setError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, [urlSearch, urlCategory, urlSort, urlPage]);

  useEffect(() => {
    loadCategories();
  }, [loadCategories]);

  useEffect(() => {
    loadProducts();
  }, [loadProducts]);

  const handleClearFilters = () => {
    setSearchInput('');
    setSearchParams({});
  };

  const hasActiveFilters = Boolean(urlSearch) || urlCategory !== 'ALL' || urlSort !== 'createdAt-desc';

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 border-b border-slate-200 pb-6 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            Product Catalogue
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Browse curated products across categories with transparent INR pricing.
          </p>
        </div>

        <p className="text-sm font-medium text-slate-600" aria-live="polite">
          {loading
            ? 'Updating catalogue...'
            : `${productPage.totalElements} ${productPage.totalElements === 1 ? 'product' : 'products'} found`}
        </p>
      </div>

      <section aria-label="Search and filter controls" className="space-y-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <SearchBar
            value={searchInput}
            onChange={setSearchInput}
            onSubmit={(val) => updateQueryParams({ search: val.trim(), page: 0 })}
            className="w-full sm:max-w-md"
          />

          <div className="flex items-center gap-2 self-start sm:self-auto">
            <ArrowUpDown className="h-4 w-4 text-slate-400" />
            <label htmlFor="sort-select" className="sr-only">
              Sort products
            </label>
            <select
              id="sort-select"
              value={urlSort}
              onChange={(event) => updateQueryParams({ sort: event.target.value, page: 0 })}
              className="rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-medium text-slate-700 transition focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-500/20"
            >
              {SORT_OPTIONS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        <CategoryFilter
          categories={categories}
          selectedCategory={urlCategory}
          onSelectCategory={(cat) => updateQueryParams({ category: cat, page: 0 })}
        />
      </section>

      {error && (
        <AlertBanner
          variant="error"
          message={error}
          action={
            <button
              type="button"
              onClick={loadProducts}
              className="rounded-md bg-rose-100 px-3 py-1 text-xs font-semibold text-rose-800 transition hover:bg-rose-200"
            >
              Retry
            </button>
          }
        />
      )}

      {loading ? (
        <Loading variant="grid" count={8} label="Loading products..." />
      ) : productPage.content.length === 0 ? (
        <EmptyState
          title="No matching products found"
          description={
            hasActiveFilters
              ? 'No active products match your current search or category filters.'
              : 'There are currently no active products in the store catalogue.'
          }
          actionLabel={hasActiveFilters ? 'Clear All Filters' : undefined}
          onAction={hasActiveFilters ? handleClearFilters : undefined}
        />
      ) : (
        <>
          <ProductGrid products={productPage.content} />

          {productPage.totalPages > 1 && (
            <nav
              aria-label="Pagination"
              className="flex items-center justify-between border-t border-slate-200 pt-6"
            >
              <p className="text-sm text-slate-600">
                Page <span className="font-semibold text-slate-900">{productPage.page + 1}</span> of{' '}
                <span className="font-semibold text-slate-900">{productPage.totalPages}</span>
              </p>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={productPage.first}
                  onClick={() => updateQueryParams({ page: productPage.page - 1 })}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                >
                  <ChevronLeft className="h-4 w-4" />
                  Previous
                </button>
                <button
                  type="button"
                  disabled={productPage.last}
                  onClick={() => updateQueryParams({ page: productPage.page + 1 })}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                >
                  Next
                  <ChevronRight className="h-4 w-4" />
                </button>
              </div>
            </nav>
          )}
        </>
      )}
    </div>
  );
}

export default Products;
