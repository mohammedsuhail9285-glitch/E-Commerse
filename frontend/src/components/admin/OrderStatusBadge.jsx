import {
  formatOrderStatusLabel,
  formatPaymentStatusLabel,
  getOrderStatusBadgeClass,
  getPaymentStatusBadgeClass,
} from '../../services/adminService.js';

export function OrderStatusBadge({ status }) {
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${getOrderStatusBadgeClass(
        status
      )}`}
    >
      {formatOrderStatusLabel(status)}
    </span>
  );
}

export function PaymentStatusBadge({ paymentStatus }) {
  const display = paymentStatus || 'PENDING';
  return (
    <span
      className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${getPaymentStatusBadgeClass(
        display
      )}`}
    >
      {formatPaymentStatusLabel(display)}
    </span>
  );
}
