const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 0,
  maximumFractionDigits: 2,
});

/**
 * Formats a numeric or string amount into Indian Rupees (e.g., ₹14,999).
 */
export function formatINR(amount) {
  const numeric = Number(amount);
  if (!Number.isFinite(numeric)) {
    return '₹0';
  }
  return inrFormatter.format(numeric);
}
