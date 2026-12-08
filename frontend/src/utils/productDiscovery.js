export const SORT_OPTIONS = [
  { value: 'featured', label: 'Featured', sortBy: 'featured', sortDir: 'desc' },
  { value: 'price-asc', label: 'Price: Low to High', sortBy: 'price', sortDir: 'asc' },
  { value: 'price-desc', label: 'Price: High to Low', sortBy: 'price', sortDir: 'desc' },
  { value: 'createdAt-desc', label: 'Newest First', sortBy: 'createdAt', sortDir: 'desc' },
  { value: 'name-asc', label: 'Name: A to Z', sortBy: 'name', sortDir: 'asc' },
];

export const DEFAULT_PAGE_SIZE = 12;
const PRICE_INPUT_PATTERN = /^\d+(?:\.\d{1,2})?$/;

export function resolveSortOption(sortValue) {
  return SORT_OPTIONS.find((option) => option.value === sortValue) || SORT_OPTIONS[0];
}

export function parsePageParam(rawPage) {
  if (rawPage === null || rawPage === undefined || String(rawPage).trim() === '') {
    return { valid: true, page: 0, error: '' };
  }
  const trimmed = String(rawPage).trim();
  if (!/^\d+$/.test(trimmed)) {
    return { valid: false, page: 0, error: 'The requested page number is invalid.' };
  }
  const parsed = Number.parseInt(trimmed, 10);
  if (!Number.isSafeInteger(parsed) || parsed < 0) {
    return { valid: false, page: 0, error: 'The requested page number is invalid.' };
  }
  return { valid: true, page: parsed, error: '' };
}

export function validatePriceRange(rawMin, rawMax) {
  const minText = rawMin === null || rawMin === undefined ? '' : String(rawMin).trim();
  const maxText = rawMax === null || rawMax === undefined ? '' : String(rawMax).trim();

  let minPrice = null;
  let maxPrice = null;

  if (minText !== '') {
    if (!PRICE_INPUT_PATTERN.test(minText)) {
      return {
        valid: false,
        minPrice: null,
        maxPrice: null,
        error: 'Minimum price must be a non-negative number (up to 2 decimal places).',
      };
    }
    minPrice = Number(minText);
  }

  if (maxText !== '') {
    if (!PRICE_INPUT_PATTERN.test(maxText)) {
      return {
        valid: false,
        minPrice: null,
        maxPrice: null,
        error: 'Maximum price must be a non-negative number (up to 2 decimal places).',
      };
    }
    maxPrice = Number(maxText);
  }

  if (minPrice !== null && maxPrice !== null && minPrice > maxPrice) {
    return {
      valid: false,
      minPrice: null,
      maxPrice: null,
      error: 'Minimum price cannot exceed maximum price.',
    };
  }

  return { valid: true, minPrice, maxPrice, error: '' };
}

export function buildPaginationItems(currentPage, totalPages) {
  if (totalPages <= 1) {
    return totalPages === 1 ? [0] : [];
  }
  if (totalPages <= 7) {
    return Array.from({ length: totalPages }, (_, index) => index);
  }

  const pages = [0];
  const windowStart = Math.max(1, currentPage - 1);
  const windowEnd = Math.min(totalPages - 2, currentPage + 1);

  if (windowStart > 1) {
    pages.push('ellipsis-left');
  }
  for (let p = windowStart; p <= windowEnd; p += 1) {
    pages.push(p);
  }
  if (windowEnd < totalPages - 2) {
    pages.push('ellipsis-right');
  }
  pages.push(totalPages - 1);
  return pages;
}
